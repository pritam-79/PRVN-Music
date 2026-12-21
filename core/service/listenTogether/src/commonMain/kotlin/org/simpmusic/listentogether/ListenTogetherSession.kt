package org.simpmusic.listentogether

import com.maxrave.logger.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext

private const val TAG = "ListenTogetherSession"

/** Where the socket is, independent of whether a room has been joined. */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState

    data object Connecting : ConnectionState

    data class Connected(val serverVersion: String) : ConnectionState

    /** Retries are exhausted or the server refused us; the user has to act. */
    data class Failed(val reason: String) : ConnectionState
}

/** One person in the room, as the UI needs them. */
data class RoomMember(
    val userId: String,
    val username: String,
    val isHost: Boolean,
    val isConnected: Boolean,
    /** True while this member has not answered `buffer_ready` for the current track. */
    val isBuffering: Boolean = false,
    val hasControlAccess: Boolean = false,
)

data class PendingJoin(
    val userId: String,
    val username: String,
)

data class PendingSuggestion(
    val suggestionId: String,
    val fromUsername: String,
    val track: TrackInfo,
    val votes: Set<String> = emptySet(),
    val fromUserId: String = "",
    val submittedSeq: Long = 0L,
) {
    val voteCount: Int get() = votes.size
}

data class PublicRoomInfo(
    val roomCode: String,
    val roomName: String,
    val hostUsername: String,
    val memberCount: Int,
    val currentTrackTitle: String,
    val isPlaying: Boolean,
    val roomPermission: String = RoomPermissions.HOST_ONLY,
)

data class ListenTogetherState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    /** Null until a room is created or joined. */
    val roomCode: String? = null,
    val roomName: String = "",
    val isPublic: Boolean = false,
    val publicRooms: List<PublicRoomInfo> = emptyList(),
    val selfUserId: String = "",
    val isHost: Boolean = false,
    val members: List<RoomMember> = emptyList(),
    val joinRequests: List<PendingJoin> = emptyList(),
    val suggestions: List<PendingSuggestion> = emptyList(),
    val currentTrack: TrackInfo? = null,
    val isPlaying: Boolean = false,
    val position: Long = 0L,
    /**
     * The room's queue, in the host's order.
     *
     * Without this a guest only ever knows the *current* track, so the moment it ends they carry
     * on with whatever their own player had queued — which is everyone listening to something
     * different one track later.
     */
    val queue: List<TrackInfo> = emptyList(),
    /** Non-empty while the room is held at the buffer barrier. */
    val waitingFor: List<String> = emptyList(),
    /** Server time the last transport command was captured at; 0 when unknown. */
    val lastActionServerTime: Long = 0L,
    /**
     * The code we asked to join and have not heard back about.
     *
     * Joining is not immediate — the host has to approve it — and without this the UI has nothing
     * to show between sending `join_room` and `join_approved` arriving, so a wrong code and a host
     * who simply has not looked at their phone are indistinguishable: both look like nothing
     * happened.
     */
    val pendingJoinCode: String? = null,
    /** Set once and cleared by the UI, so a transient failure cannot wedge the screen. */
    val error: String? = null,
    val roomPermission: String = RoomPermissions.HOST_ONLY,
    val approvedControlUserIds: Set<String> = emptySet(),
    val volume: Float = 1f,
) {
    val inRoom: Boolean get() = roomCode != null
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val canControlPlayback: Boolean
        get() = isHost || roomPermission == RoomPermissions.EVERYONE || (roomPermission == RoomPermissions.APPROVED_MEMBERS && selfUserId in approvedControlUserIds)

    /** Names, not ids — "Waiting for Long" is the only useful phrasing of the barrier. */
    val waitingForNames: List<String>
        get() = waitingFor.mapNotNull { id -> members.firstOrNull { it.userId == id }?.username }
}

/**
 * The room state machine.
 *
 * Consumes [ListenTogetherClient.events] and never touches a frame, which is what keeps it
 * testable without a socket and identical on Android and Desktop — the two platforms run entirely
 * separate player handlers, so anything that reached into playback from here would have to be
 * written twice.
 */
class ListenTogetherSession(
    private val client: ListenTogetherClient,
    dispatcher: CoroutineContext = Dispatchers.Default,
) : CoroutineScope {
    override val coroutineContext: CoroutineContext = SupervisorJob() + dispatcher

    private val _state = MutableStateFlow(ListenTogetherState())
    val state: StateFlow<ListenTogetherState> = _state.asStateFlow()

    private var pump: Job? = null

    /** Host-side conveniences from settings; both default off, matching the design's toggles. */
    var autoApproveJoins: Boolean = false
    var autoApproveSuggestions: Boolean = false
    private var pendingRoomIsPublic: Boolean = false
    private var pendingRoomName: String = ""

    /** Opens the socket. Joining a room is a separate, later step. */
    fun connect() {
        if (pump == null) {
            pump = launch(start = CoroutineStart.UNDISPATCHED) { client.events.collect(::onEvent) }
        }
        _state.update { it.copy(connection = ConnectionState.Connecting, error = null) }
        client.connect()
    }

    fun disconnect() {
        client.disconnect()
        _state.value = ListenTogetherState()
    }

    fun createRoom(
        username: String,
        isPublic: Boolean = false,
        roomName: String = "",
    ) =
        launch {
            pendingUsername = username.trim()
            pendingRoomIsPublic = isPublic
            pendingRoomName = roomName.trim()
            client.send(MessageTypes.CREATE_ROOM, CreateRoomPayload(username = pendingUsername))
        }

    fun refreshPublicRooms(query: String = "") {
        if (!supportsPrvnExtensions()) return
        launch {
            client.send(MessageTypes.LIST_PUBLIC_ROOMS, ListPublicRoomsPayload(query = query))
        }
    }

    fun updateRoomVisibility(
        isPublic: Boolean,
        roomName: String = _state.value.roomName,
    ) {
        if (!supportsPrvnExtensions()) return
        launch {
            client.send(
                MessageTypes.UPDATE_ROOM_VISIBILITY,
                UpdateRoomVisibilityPayload(
                    isPublic = isPublic,
                    roomName = roomName,
                    roomPermission = _state.value.roomPermission,
                ),
            )
        }
    }

    fun syncBlocklist(blockedUsernames: List<String>) {
        if (!supportsPrvnExtensions()) return
        launch {
            client.send(MessageTypes.UPDATE_BLOCKLIST, UpdateBlocklistPayload(blockedUsernames))
        }
    }

    fun playWinningCandidate() {
        if (!supportsPrvnExtensions()) return
        launch {
            client.send(MessageTypes.PLAY_WINNING_CANDIDATE, PlayWinningCandidatePayload())
        }
    }

    fun joinRoom(
        roomCode: String,
        username: String,
    ) = launch {
        pendingUsername = username.trim()
        val code = roomCode.trim().uppercase()
        _state.update { it.copy(pendingJoinCode = code, error = null) }
        val sent = client.send(MessageTypes.JOIN_ROOM, JoinRoomPayload(roomCode = code, username = pendingUsername))
        if (!sent) {
            _state.update { it.copy(pendingJoinCode = null, error = "Not connected") }
        }
    }

    /** Gives up on a join that has not been answered. Local only — the server needs no message. */
    fun cancelJoin() = _state.update { it.copy(pendingJoinCode = null) }

    fun leaveRoom() =
        launch {
            client.send(MessageTypes.LEAVE_ROOM, LeaveRoomPayload())
            // The server sends nothing back for leave_room, so the local state is cleared here —
            // waiting for a confirmation that never arrives would leave the room UI on screen.
            _state.update {
                it.copy(
                    roomCode = null,
                    isHost = false,
                    members = emptyList(),
                    joinRequests = emptyList(),
                    suggestions = emptyList(),
                    currentTrack = null,
                    waitingFor = emptyList(),
                )
            }
        }

    fun approveJoin(userId: String) =
        launch {
            client.send(MessageTypes.APPROVE_JOIN, ApproveJoinPayload(userId = userId))
            _state.update { s -> s.copy(joinRequests = s.joinRequests.filterNot { it.userId == userId }) }
        }

    fun rejectJoin(userId: String) =
        launch {
            client.send(MessageTypes.REJECT_JOIN, RejectJoinPayload(userId = userId))
            _state.update { s -> s.copy(joinRequests = s.joinRequests.filterNot { it.userId == userId }) }
        }

    fun approveSuggestion(suggestionId: String) =
        launch {
            client.send(MessageTypes.APPROVE_SUGGESTION, ApproveSuggestionPayload(suggestionId = suggestionId))
            dropSuggestion(suggestionId)
        }

    fun rejectSuggestion(suggestionId: String) =
        launch {
            client.send(MessageTypes.REJECT_SUGGESTION, RejectSuggestionPayload(suggestionId = suggestionId))
            dropSuggestion(suggestionId)
        }

    fun kickUser(userId: String) =
        launch { client.send(MessageTypes.KICK_USER, KickUserPayload(userId = userId)) }

    fun transferHost(userId: String) =
        launch { client.send(MessageTypes.TRANSFER_HOST, TransferHostPayload(newHostId = userId)) }

    fun suggestTrack(track: TrackInfo) =
        launch { client.send(MessageTypes.SUGGEST_TRACK, SuggestTrackPayload(trackInfo = track)) }

    fun voteSuggestion(
        suggestionId: String,
        userId: String,
    ) {
        val current = _state.value.suggestions.firstOrNull { it.suggestionId == suggestionId }
        val effectiveUserId = userId.ifBlank { _state.value.selfUserId }
        val shouldVote = current == null || !current.votes.contains(effectiveUserId)
        _state.update { s ->
            s.copy(
                suggestions =
                    s.suggestions
                        .map {
                            if (it.suggestionId == suggestionId && effectiveUserId.isNotBlank()) {
                                val newVotes = if (shouldVote) it.votes + effectiveUserId else it.votes - effectiveUserId
                                it.copy(votes = newVotes)
                            } else {
                                it
                            }
                        }.sortedWith(
                            compareByDescending<PendingSuggestion> { it.voteCount }
                                .thenBy { it.submittedSeq }
                                .thenBy { it.suggestionId },
                        ),
            )
        }
        launch {
            client.send(MessageTypes.VOTE_SUGGESTION, VoteSuggestionPayload(suggestionId = suggestionId, vote = shouldVote))
        }
    }

    fun popWinningCandidate(): PendingSuggestion? {
        val candidate =
            _state.value.suggestions.minWithOrNull(
                compareByDescending<PendingSuggestion> { it.voteCount }
                    .thenBy { it.submittedSeq }
                    .thenBy { it.suggestionId },
            )
        if (candidate != null) {
            playWinningCandidate()
        }
        return candidate
    }

    fun setRoomPermission(permission: String) {
        _state.update { it.copy(roomPermission = permission) }
        launch { client.send(MessageTypes.SET_ROOM_PERMISSION, SetRoomPermissionPayload(permission = permission)) }
    }

    fun grantControl(userId: String) {
        _state.update { s ->
            s.copy(
                approvedControlUserIds = s.approvedControlUserIds + userId,
                members = s.members.map { if (it.userId == userId) it.copy(hasControlAccess = true) else it },
            )
        }
        launch { client.send(MessageTypes.GRANT_CONTROL, GrantControlPayload(userId = userId)) }
    }

    fun revokeControl(userId: String) {
        _state.update { s ->
            s.copy(
                approvedControlUserIds = s.approvedControlUserIds - userId,
                members = s.members.map { if (it.userId == userId) it.copy(hasControlAccess = false) else it },
            )
        }
        launch { client.send(MessageTypes.REVOKE_CONTROL, RevokeControlPayload(userId = userId)) }
    }

    fun canControlPlayback(): Boolean = _state.value.canControlPlayback

    /**
     * Publishes one transport command to the room. Host or members with control permission.
     *
     * `capturedAtServerTime` is what lets a late-arriving PLAY still land on the right position:
     * the receiver advances [position] by however long the frame spent in flight, measured on the
     * SERVER's clock rather than its own. Sending 0 (an uncalibrated clock) is safe — the receiver
     * treats it as "unknown" and uses the raw position.
     */
    fun sendPlaybackAction(
        action: String,
        trackId: String,
        position: Long,
        trackInfo: TrackInfo?,
        queue: List<TrackInfo> = emptyList(),
        queueTitle: String = "",
    ) = launch {
        client.send(
            MessageTypes.PLAYBACK_ACTION,
            PlaybackActionPayload(
                action = action,
                trackId = trackId,
                position = position,
                trackInfo = trackInfo,
                // Carried on the SAME message as the track deliberately. Sent separately they are
                // two independent sends with no ordering guarantee, and a queue arriving after the
                // track means the guest has already committed to a one-track queue — it then plays
                // its own next song and the room splits one track later.
                queue = queue,
                queueTitle = queueTitle,
                capturedAtServerTime = client.serverNow() ?: 0L,
            ),
        )
    }

    /** Publishes the whole queue. Host only; guests take the host's order verbatim. */
    fun sendQueue(
        tracks: List<TrackInfo>,
        queueTitle: String,
    ) = launch {
        client.send(
            MessageTypes.PLAYBACK_ACTION,
            PlaybackActionPayload(
                action = PlaybackActions.SYNC_QUEUE,
                queue = tracks,
                queueTitle = queueTitle,
                capturedAtServerTime = client.serverNow() ?: 0L,
            ),
        )
    }

    /** See `ServerClock.positionAt` — corrects a room position for time spent in flight. */
    fun positionAt(
        position: Long,
        isPlaying: Boolean,
    ): Long = client.positionAt(position, _state.value.lastActionServerTime, isPlaying)

    /**
     * Asks the server for the room's current state.
     *
     * This is how a guest rejoins the room's timeline after driving its own transport: the server
     * answers `sync_state` with the live position, so pressing play lands where everyone else
     * actually is rather than where this device happened to stop.
     */
    fun requestSync() =
        launch {
            client.send(MessageTypes.REQUEST_SYNC, null)
        }

    /** Answers the buffer barrier for [trackId]; until every member does, nobody hears anything. */
    fun reportBufferReady(trackId: String) =
        launch { client.send(MessageTypes.BUFFER_READY, BufferReadyPayload(trackId = trackId)) }

    fun clearError() = _state.update { it.copy(error = null) }

    fun release() {
        client.release()
        pump = null
    }

    private fun dropSuggestion(id: String) =
        _state.update { s -> s.copy(suggestions = s.suggestions.filterNot { it.suggestionId == id }) }

    private fun onEvent(event: ListenTogetherEvent) {
        when (event) {
            is ListenTogetherEvent.Connected -> {
                _state.update { it.copy(connection = ConnectionState.Connected(event.serverVersion)) }
                if (event.serverVersion.startsWith("PRVN", ignoreCase = true)) {
                    launch { client.send(MessageTypes.LIST_PUBLIC_ROOMS, ListPublicRoomsPayload()) }
                }
            }

            is ListenTogetherEvent.ClockReady -> Unit

            is ListenTogetherEvent.Disconnected ->
                _state.update {
                    if (event.willRetry) {
                        it.copy(connection = ConnectionState.Connecting)
                    } else {
                        // Losing the socket loses the room with it; leaving the room UI up would
                        // offer controls that silently do nothing.
                        ListenTogetherState(connection = ConnectionState.Failed(event.reason ?: "Disconnected"))
                    }
                }

            is ListenTogetherEvent.Message -> onMessage(event.type, event.payload)
        }
    }

    private fun onMessage(
        type: String,
        payload: Any?,
    ) {
        when (type) {
            MessageTypes.ROOM_CREATED -> {
                val p = payload as? RoomCreatedPayload ?: return
                val wantPublic = pendingRoomIsPublic
                val wantName = pendingRoomName
                _state.update {
                    it.copy(
                        roomCode = p.roomCode,
                        roomName = wantName.ifBlank { "$pendingUsername's Room" },
                        isPublic = wantPublic,
                        selfUserId = p.userId,
                        isHost = true,
                        members = listOf(RoomMember(p.userId, pendingUsername, isHost = true, isConnected = true)),
                    )
                }
                if (wantPublic || wantName.isNotBlank()) {
                    updateRoomVisibility(isPublic = wantPublic, roomName = wantName)
                }
            }

            MessageTypes.JOIN_APPROVED -> {
                val p = payload as? JoinApprovedPayload ?: return
                // Ask for the current state explicitly: JoinApproved carries whatever the server
                // last heard, which is nothing at all if the host has not issued a command yet.
                launch { client.send(MessageTypes.REQUEST_SYNC, null) }
                _state.update {
                    it.copy(
                        roomCode = p.roomCode,
                        selfUserId = p.userId,
                        isHost = false,
                        pendingJoinCode = null,
                        members = p.state?.users.orEmpty().map { u -> u.toMember() },
                        queue = p.state?.queue.orEmpty(),
                        currentTrack = p.state?.currentTrack,
                        isPlaying = p.state?.isPlaying ?: false,
                        position = p.state?.position ?: 0L,
                    )
                }
            }

            MessageTypes.JOIN_REJECTED ->
                _state.update {
                    it.copy(
                        pendingJoinCode = null,
                        error = (payload as? JoinRejectedPayload)?.reason?.ifBlank { null } ?: "The host declined",
                    )
                }

            MessageTypes.JOIN_REQUEST -> {
                val p = payload as? JoinRequestPayload ?: return
                if (autoApproveJoins) {
                    approveJoin(p.userId)
                    return
                }
                _state.update { s ->
                    if (s.joinRequests.any { it.userId == p.userId }) {
                        s
                    } else {
                        s.copy(joinRequests = s.joinRequests + PendingJoin(p.userId, p.username))
                    }
                }
            }

            MessageTypes.USER_JOINED -> {
                val p = payload as? UserJoinedPayload ?: return
                _state.update { s ->
                    if (s.members.any { it.userId == p.userId }) {
                        s
                    } else {
                        s.copy(members = s.members + RoomMember(p.userId, p.username, isHost = false, isConnected = true))
                    }
                }
            }

            MessageTypes.USER_LEFT -> {
                val p = payload as? UserLeftPayload ?: return
                _state.update { s -> s.copy(members = s.members.filterNot { it.userId == p.userId }) }
            }

            MessageTypes.USER_DISCONNECTED -> {
                val p = payload as? UserDisconnectedPayload ?: return
                _state.update { s -> s.copy(members = s.members.map { if (it.userId == p.userId) it.copy(isConnected = false) else it }) }
            }

            MessageTypes.USER_RECONNECTED -> {
                val p = payload as? UserReconnectedPayload ?: return
                _state.update { s -> s.copy(members = s.members.map { if (it.userId == p.userId) it.copy(isConnected = true) else it }) }
            }

            MessageTypes.HOST_CHANGED -> {
                val p = payload as? HostChangedPayload ?: return
                _state.update { s ->
                    s.copy(
                        isHost = p.newHostId == s.selfUserId,
                        members = s.members.map { it.copy(isHost = it.userId == p.newHostId) },
                    )
                }
            }

            MessageTypes.KICKED ->
                _state.value =
                    ListenTogetherState(
                        connection = _state.value.connection,
                        error = (payload as? KickedPayload)?.reason ?: "Removed from the room",
                    )

            MessageTypes.BUFFER_WAIT -> {
                val p = payload as? BufferWaitPayload ?: return
                _state.update { s ->
                    s.copy(
                        waitingFor = p.waitingFor,
                        members = s.members.map { it.copy(isBuffering = it.userId in p.waitingFor) },
                    )
                }
            }

            MessageTypes.BUFFER_COMPLETE ->
                _state.update { s -> s.copy(waitingFor = emptyList(), members = s.members.map { it.copy(isBuffering = false) }) }

            MessageTypes.SYNC_STATE -> {
                val p = payload as? SyncStatePayload ?: return
                _state.update {
                    it.copy(
                        currentTrack = p.currentTrack,
                        isPlaying = p.isPlaying,
                        position = p.position,
                        // Only replace the queue when the server actually sent one — sync_state
                        // with an empty queue means "nothing to say", not "the queue is empty".
                        queue = p.queue.ifEmpty { it.queue },
                        volume = if (p.volume > 0f) p.volume else it.volume,
                        lastActionServerTime = if (p.lastUpdate > 0L) p.lastUpdate else (client.serverNow() ?: it.lastActionServerTime),
                    )
                }
            }

            MessageTypes.RECONNECTED -> {
                val p = payload as? ReconnectedPayload ?: return
                _state.update {
                    it.copy(
                        roomCode = p.roomCode.ifBlank { it.roomCode },
                        selfUserId = p.userId.ifBlank { it.selfUserId },
                        isHost = p.isHost,
                        pendingJoinCode = null,
                        members = p.state?.users?.map { u -> u.toMember() } ?: it.members,
                        queue = p.state?.queue?.ifEmpty { it.queue } ?: it.queue,
                        currentTrack = p.state?.currentTrack ?: it.currentTrack,
                        isPlaying = p.state?.isPlaying ?: it.isPlaying,
                        position = p.state?.position ?: it.position,
                        lastActionServerTime = p.state?.lastUpdate?.takeIf { t -> t > 0L } ?: it.lastActionServerTime,
                    )
                }
            }

            MessageTypes.SYNC_PLAYBACK, MessageTypes.PLAYBACK_ACTION -> {
                val p = payload as? PlaybackActionPayload ?: return
                _state.update {
                    it.copy(
                        currentTrack = p.trackInfo ?: it.currentTrack,
                        isPlaying =
                            when (p.action) {
                                PlaybackActions.PAUSE -> false
                                PlaybackActions.PLAY -> true
                                else -> it.isPlaying
                            },
                        position = if (p.action == PlaybackActions.SYNC_QUEUE || p.action == PlaybackActions.SET_VOLUME) it.position else p.position,
                        queue = p.queue.ifEmpty { it.queue },
                        volume = if (p.action == PlaybackActions.SET_VOLUME || p.volume > 0f) p.volume else it.volume,
                        lastActionServerTime =
                            when {
                                p.capturedAtServerTime > 0L -> p.capturedAtServerTime
                                p.serverTime > 0L -> p.serverTime
                                else -> client.serverNow() ?: it.lastActionServerTime
                            },
                    )
                }
            }

            MessageTypes.VOTING_QUEUE_UPDATED -> {
                val p = payload as? VotingQueueUpdatedPayload ?: return
                val mapped =
                    p.candidates
                        .mapNotNull { c ->
                            val track = c.trackInfo ?: return@mapNotNull null
                            PendingSuggestion(
                                suggestionId = c.suggestionId,
                                fromUserId = c.fromUserId,
                                fromUsername = c.fromUsername,
                                track = track,
                                votes = c.voterUserIds.toSet(),
                                submittedSeq = c.submittedSeq,
                            )
                        }.sortedWith(
                            compareByDescending<PendingSuggestion> { it.voteCount }
                                .thenBy { it.submittedSeq }
                                .thenBy { it.suggestionId },
                        )
                _state.update { it.copy(suggestions = mapped) }
            }

            MessageTypes.PUBLIC_ROOMS -> {
                val p = payload as? PublicRoomsPayload ?: return
                _state.update { s ->
                    s.copy(
                        publicRooms =
                            p.rooms.map { r ->
                                PublicRoomInfo(
                                    roomCode = r.roomCode,
                                    roomName = r.roomName,
                                    hostUsername = r.hostUsername,
                                    memberCount = r.memberCount,
                                    currentTrackTitle = r.currentTrackTitle,
                                    isPlaying = r.isPlaying,
                                    roomPermission = r.roomPermission,
                                )
                            },
                    )
                }
            }

            MessageTypes.UPDATE_ROOM_VISIBILITY -> {
                val p = payload as? UpdateRoomVisibilityPayload ?: return
                _state.update {
                    it.copy(
                        isPublic = p.isPublic,
                        roomName = p.roomName.ifBlank { it.roomName },
                        roomPermission = p.roomPermission.ifBlank { it.roomPermission },
                    )
                }
            }

            MessageTypes.SUGGESTION_RECEIVED -> {
                val p = payload as? SuggestionReceivedPayload ?: return
                val track = p.trackInfo ?: return
                if (autoApproveSuggestions) {
                    approveSuggestion(p.suggestionId)
                    return
                }
                _state.update { s ->
                    if (s.suggestions.any { it.suggestionId == p.suggestionId }) {
                        s
                    } else {
                        val added =
                            s.suggestions +
                                PendingSuggestion(
                                    suggestionId = p.suggestionId,
                                    fromUserId = p.fromUserId,
                                    fromUsername = p.fromUsername,
                                    track = track,
                                    votes = if (p.fromUserId.isNotBlank()) setOf(p.fromUserId) else emptySet(),
                                )
                        s.copy(
                            suggestions =
                                added.sortedWith(
                                    compareByDescending<PendingSuggestion> { it.voteCount }
                                        .thenBy { it.submittedSeq }
                                        .thenBy { it.suggestionId },
                                ),
                        )
                    }
                }
            }

            MessageTypes.SET_ROOM_PERMISSION -> {
                val p = payload as? SetRoomPermissionPayload ?: return
                _state.update { it.copy(roomPermission = p.permission) }
            }

            MessageTypes.GRANT_CONTROL -> {
                val p = payload as? GrantControlPayload ?: return
                _state.update { s ->
                    s.copy(
                        approvedControlUserIds = s.approvedControlUserIds + p.userId,
                        members = s.members.map { if (it.userId == p.userId) it.copy(hasControlAccess = true) else it },
                    )
                }
            }

            MessageTypes.REVOKE_CONTROL -> {
                val p = payload as? RevokeControlPayload ?: return
                _state.update { s ->
                    s.copy(
                        approvedControlUserIds = s.approvedControlUserIds - p.userId,
                        members = s.members.map { if (it.userId == p.userId) it.copy(hasControlAccess = false) else it },
                    )
                }
            }

            MessageTypes.ERROR -> {
                val p = payload as? ErrorPayload ?: return
                val isOptionalExtensionUnsupported =
                    p.code == "unknown_message_type" &&
                        PRVN_EXTENSION_TYPES.any { ext -> ext in p.message }
                // `rate_limited` and optional PRVN extension fallbacks on legacy v2 relays are non-fatal
                // and must not alarm the user with a red error banner.
                if (p.code != "rate_limited" && !isOptionalExtensionUnsupported) {
                    Logger.w(TAG, "Server error ${p.code}: ${p.message}")
                    // An error while waiting to be let in ends that wait — most often a bad code.
                    _state.update {
                        it.copy(pendingJoinCode = null, error = p.message.ifBlank { p.code })
                    }
                } else if (isOptionalExtensionUnsupported) {
                    Logger.i(TAG, "Relay does not implement optional extension: ${p.message}")
                }
            }
        }
    }

    private fun supportsPrvnExtensions(): Boolean =
        (_state.value.connection as? ConnectionState.Connected)
            ?.serverVersion
            ?.startsWith("PRVN", ignoreCase = true) == true

    private companion object {
        val PRVN_EXTENSION_TYPES =
            listOf(
                MessageTypes.LIST_PUBLIC_ROOMS,
                MessageTypes.UPDATE_BLOCKLIST,
                MessageTypes.UPDATE_ROOM_VISIBILITY,
                MessageTypes.VOTE_SUGGESTION,
                MessageTypes.PLAY_WINNING_CANDIDATE,
            )
    }

    /**
     * The name the user typed, kept so ROOM_CREATED can name the host.
     *
     * The server echoes the room code and user id back but not the username it was given, and the
     * host has to appear in their own member list like everyone else.
     */
    private var pendingUsername: String = ""
}

private fun UserInfo.toMember() =
    RoomMember(
        userId = userId,
        username = username,
        isHost = isHost,
        isConnected = isConnected,
    )
