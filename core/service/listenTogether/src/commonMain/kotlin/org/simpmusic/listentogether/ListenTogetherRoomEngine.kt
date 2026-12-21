package org.simpmusic.listentogether

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface RoomClientConnection {
    val connectionId: String

    suspend fun send(
        msgType: String,
        payload: Any? = null,
    )
}

/**
 * Authoritative Listen Together room & community voting engine.
 *
 * Enforces every security, permission, voting, tie-breaking, blocklist, and timeline rule
 * on the server side so untrusted clients cannot forge votes, bypass Host Only / Approved
 * permissions, spam duplicates, or desync playback state.
 */
class ListenTogetherRoomEngine(
    private val serverVersion: String = "PRVN-17.0",
    private val nowMs: () -> Long,
) {
    private val lock = Mutex()

    private data class VotingEntry(
        val suggestionId: String,
        val fromUserId: String,
        val fromUsername: String,
        val trackInfo: TrackInfo,
        val submittedSeq: Long,
        val voters: MutableSet<String> = linkedSetOf(),
    ) {
        fun toPayload(): VotingCandidatePayload =
            VotingCandidatePayload(
                suggestionId = suggestionId,
                fromUserId = fromUserId,
                fromUsername = fromUsername,
                trackInfo = trackInfo,
                voterUserIds = voters.toList(),
                submittedSeq = submittedSeq,
            )
    }

    private data class ServerMember(
        val userId: String,
        val username: String,
        val sessionToken: String,
        var connection: RoomClientConnection?,
        var isConnected: Boolean = true,
    )

    private data class PendingJoinEntry(
        val userId: String,
        val username: String,
        val connection: RoomClientConnection,
    )

    private data class RoomInstance(
        val roomCode: String,
        var roomName: String,
        var isPublic: Boolean,
        var hostUserId: String,
        var roomPermission: String = RoomPermissions.HOST_ONLY,
        val approvedControlUserIds: MutableSet<String> = linkedSetOf(),
        val blockedUsernames: MutableSet<String> = linkedSetOf(),
        val members: LinkedHashMap<String, ServerMember> = linkedMapOf(),
        val pendingJoins: LinkedHashMap<String, PendingJoinEntry> = linkedMapOf(),
        val candidates: MutableList<VotingEntry> = mutableListOf(),
        var currentTrack: TrackInfo? = null,
        var queue: List<TrackInfo> = emptyList(),
        var isPlaying: Boolean = false,
        var positionMs: Long = 0L,
        var lastUpdateServerTime: Long = 0L,
        var volume: Float = 1f,
        var revision: Long = 0L,
    ) {
        fun livePosition(now: Long): Long =
            if (isPlaying && lastUpdateServerTime > 0L) {
                (positionMs + (now - lastUpdateServerTime).coerceAtLeast(0L)).coerceAtLeast(0L)
            } else {
                positionMs.coerceAtLeast(0L)
            }

        fun canControl(userId: String): Boolean =
            userId == hostUserId ||
                roomPermission == RoomPermissions.EVERYONE ||
                (roomPermission == RoomPermissions.APPROVED_MEMBERS && userId in approvedControlUserIds)

        fun sortedCandidates(): List<VotingEntry> =
            candidates.sortedWith(
                compareByDescending<VotingEntry> { it.voters.size }
                    .thenBy { it.submittedSeq }
                    .thenBy { it.suggestionId },
            )

        fun toRoomState(now: Long): RoomState =
            RoomState(
                roomCode = roomCode,
                hostId = hostUserId,
                users =
                    members.values.map { m ->
                        UserInfo(
                            userId = m.userId,
                            username = m.username,
                            isHost = m.userId == hostUserId,
                            isConnected = m.isConnected,
                        )
                    },
                currentTrack = currentTrack,
                isPlaying = isPlaying,
                position = livePosition(now),
                lastUpdate = now,
                volume = volume,
                queue = queue,
                revision = revision,
            )
    }

    private data class SessionRef(
        val roomCode: String,
        val userId: String,
        val username: String,
        val sessionToken: String,
    )

    private val rooms = linkedMapOf<String, RoomInstance>()
    private val sessionsByToken = linkedMapOf<String, SessionRef>()
    private val connectionToUser = linkedMapOf<String, Pair<String, String>>() // connId -> (roomCode, userId)
    private var idSeq = 0L
    private var suggestionSeq = 0L

    private fun nextId(prefix: String): String = "${prefix}_${++idSeq}"

    private fun generateRoomCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        while (true) {
            val seed = ++idSeq * 6364136223846793005L + nowMs()
            val sb = StringBuilder(8)
            var x = if (seed == 0L) 1337L else seed
            repeat(8) {
                x = x xor (x ushr 12)
                x = x xor (x shl 25)
                x = x xor (x ushr 27)
                val idx = ((x ushr 16) % alphabet.length).toInt().let { if (it < 0) -it else it }
                sb.append(alphabet[idx])
            }
            val code = sb.toString()
            if (code !in rooms) return code
        }
    }

    suspend fun onDisconnected(connection: RoomClientConnection) {
        val notifyList = mutableListOf<Pair<RoomClientConnection, Pair<String, Any?>>>()
        lock.withLock {
            val binding = connectionToUser.remove(connection.connectionId) ?: return@withLock
            val (roomCode, userId) = binding
            val room = rooms[roomCode] ?: return@withLock
            val member = room.members[userId] ?: return@withLock
            if (member.connection?.connectionId == connection.connectionId) {
                member.isConnected = false
                member.connection = null
                room.members.values
                    .filter { it.isConnected && it.userId != userId }
                    .forEach { other ->
                        other.connection?.let {
                            notifyList += it to (MessageTypes.USER_DISCONNECTED to UserDisconnectedPayload(userId, member.username))
                        }
                    }
            }
        }
        notifyList.forEach { (conn, msg) -> conn.send(msg.first, msg.second) }
    }

    suspend fun handleMessage(
        connection: RoomClientConnection,
        msgType: String,
        payload: Any?,
    ) {
        val outbound = mutableListOf<Pair<RoomClientConnection, Pair<String, Any?>>>()

        lock.withLock {
            when (msgType) {
                MessageTypes.CLIENT_CAPABILITIES -> {
                    val caps = payload as? ClientCapabilities
                    if (caps == null || !caps.supportsProtobuf) {
                        outbound += connection to (MessageTypes.ERROR to ErrorPayload("unsupported_client", "Protobuf required"))
                    } else {
                        outbound += connection to (
                            MessageTypes.SERVER_CAPABILITIES to
                                ServerCapabilities(
                                    supportsProtobuf = true,
                                    supportsCompression = true,
                                    serverVersion = serverVersion,
                                )
                        )
                    }
                }

                MessageTypes.PING -> {
                    val p = payload as? PingPayload ?: return@withLock
                    val now = nowMs()
                    outbound += connection to (
                        MessageTypes.PONG to
                            PongPayload(
                                clientTime = p.clientTime,
                                serverReceiveTime = now,
                                serverSendTime = nowMs(),
                                sequence = p.sequence,
                            )
                    )
                }

                MessageTypes.LIST_PUBLIC_ROOMS -> {
                    val query = (payload as? ListPublicRoomsPayload)?.query?.trim().orEmpty()
                    val publicList =
                        rooms.values
                            .filter { it.isPublic && it.members.values.any { m -> m.isConnected } }
                            .filter {
                                query.isEmpty() ||
                                    it.roomName.contains(query, ignoreCase = true) ||
                                    it.roomCode.contains(query, ignoreCase = true) ||
                                    it.members[it.hostUserId]?.username?.contains(query, ignoreCase = true) == true
                            }.map { room ->
                                PublicRoomSummaryPayload(
                                    roomCode = room.roomCode,
                                    roomName = room.roomName.ifBlank { "${room.members[room.hostUserId]?.username.orEmpty()}'s Room" },
                                    hostUsername = room.members[room.hostUserId]?.username.orEmpty(),
                                    memberCount = room.members.values.count { it.isConnected },
                                    currentTrackTitle = room.currentTrack?.title.orEmpty(),
                                    isPlaying = room.isPlaying,
                                    roomPermission = room.roomPermission,
                                )
                            }
                    outbound += connection to (MessageTypes.PUBLIC_ROOMS to PublicRoomsPayload(publicList))
                }

                MessageTypes.CREATE_ROOM -> {
                    val p = payload as? CreateRoomPayload ?: return@withLock
                    val name = p.username.trim().take(50)
                    if (name.isEmpty()) {
                        outbound += connection to (MessageTypes.ERROR to ErrorPayload("invalid_username", "Display name required"))
                        return@withLock
                    }
                    val roomCode = generateRoomCode()
                    val userId = nextId("usr")
                    val token = nextId("tok")
                    val room =
                        RoomInstance(
                            roomCode = roomCode,
                            roomName = "$name's Room",
                            isPublic = false,
                            hostUserId = userId,
                            lastUpdateServerTime = nowMs(),
                        )
                    room.members[userId] = ServerMember(userId = userId, username = name, sessionToken = token, connection = connection)
                    rooms[roomCode] = room
                    sessionsByToken[token] = SessionRef(roomCode, userId, name, token)
                    connectionToUser[connection.connectionId] = roomCode to userId
                    outbound += connection to (MessageTypes.ROOM_CREATED to RoomCreatedPayload(roomCode, userId, token))
                }

                MessageTypes.UPDATE_ROOM_VISIBILITY -> {
                    val p = payload as? UpdateRoomVisibilityPayload ?: return@withLock
                    val (room, userId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (userId != room.hostUserId) {
                        outbound += connection to (MessageTypes.ERROR to ErrorPayload("permission_denied", "Only host can update room visibility"))
                        return@withLock
                    }
                    room.isPublic = p.isPublic
                    if (p.roomName.isNotBlank()) room.roomName = p.roomName.trim().take(64)
                    if (p.roomPermission.isNotBlank()) room.roomPermission = p.roomPermission
                    broadcastRoom(room, MessageTypes.UPDATE_ROOM_VISIBILITY, UpdateRoomVisibilityPayload(room.isPublic, room.roomName, room.roomPermission), outbound)
                }

                MessageTypes.UPDATE_BLOCKLIST -> {
                    val p = payload as? UpdateBlocklistPayload ?: return@withLock
                    val (room, userId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (userId != room.hostUserId) return@withLock
                    room.blockedUsernames.clear()
                    p.blockedUsernames.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.forEach {
                        room.blockedUsernames.add(it)
                    }
                }

                MessageTypes.JOIN_ROOM -> {
                    val p = payload as? JoinRoomPayload ?: return@withLock
                    val code = p.roomCode.trim().uppercase()
                    val name = p.username.trim().take(50)
                    val room = rooms[code]
                    if (room == null) {
                        outbound += connection to (MessageTypes.JOIN_REJECTED to JoinRejectedPayload("Room not found"))
                        return@withLock
                    }
                    if (name.isEmpty()) {
                        outbound += connection to (MessageTypes.JOIN_REJECTED to JoinRejectedPayload("Display name required"))
                        return@withLock
                    }
                    if (name.lowercase() in room.blockedUsernames) {
                        outbound += connection to (MessageTypes.JOIN_REJECTED to JoinRejectedPayload("You are blocked from this room"))
                        return@withLock
                    }
                    val reqUserId = nextId("usr")
                    room.pendingJoins[reqUserId] = PendingJoinEntry(reqUserId, name, connection)
                    val hostConn = room.members[room.hostUserId]?.connection
                    if (hostConn != null) {
                        outbound += hostConn to (MessageTypes.JOIN_REQUEST to JoinRequestPayload(reqUserId, name))
                    } else {
                        outbound += connection to (MessageTypes.JOIN_REJECTED to JoinRejectedPayload("Host is disconnected"))
                        room.pendingJoins.remove(reqUserId)
                    }
                }

                MessageTypes.APPROVE_JOIN -> {
                    val p = payload as? ApproveJoinPayload ?: return@withLock
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (senderId != room.hostUserId) {
                        outbound += connection to (MessageTypes.ERROR to ErrorPayload("permission_denied", "Only the host can approve joins"))
                        return@withLock
                    }
                    val pending = room.pendingJoins.remove(p.userId) ?: return@withLock
                    if (pending.username.lowercase() in room.blockedUsernames) {
                        outbound += pending.connection to (MessageTypes.JOIN_REJECTED to JoinRejectedPayload("Blocked by host"))
                        return@withLock
                    }
                    val token = nextId("tok")
                    val newMember = ServerMember(pending.userId, pending.username, token, pending.connection, isConnected = true)
                    room.members[pending.userId] = newMember
                    sessionsByToken[token] = SessionRef(room.roomCode, pending.userId, pending.username, token)
                    connectionToUser[pending.connection.connectionId] = room.roomCode to pending.userId

                    val now = nowMs()
                    val state = room.toRoomState(now)
                    outbound += pending.connection to (MessageTypes.JOIN_APPROVED to JoinApprovedPayload(room.roomCode, pending.userId, token, state))
                    outbound += pending.connection to (MessageTypes.SET_ROOM_PERMISSION to SetRoomPermissionPayload(room.roomPermission))
                    room.approvedControlUserIds.forEach { allowedId ->
                        outbound += pending.connection to (MessageTypes.GRANT_CONTROL to GrantControlPayload(allowedId))
                    }
                    if (room.candidates.isNotEmpty()) {
                        outbound += pending.connection to (MessageTypes.VOTING_QUEUE_UPDATED to VotingQueueUpdatedPayload(room.sortedCandidates().map { it.toPayload() }))
                    }
                    room.members.values
                        .filter { it.userId != pending.userId && it.isConnected }
                        .forEach { existing ->
                            existing.connection?.let {
                                outbound += it to (MessageTypes.USER_JOINED to UserJoinedPayload(pending.userId, pending.username))
                            }
                        }
                }

                MessageTypes.REJECT_JOIN -> {
                    val p = payload as? RejectJoinPayload ?: return@withLock
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (senderId != room.hostUserId) return@withLock
                    val pending = room.pendingJoins.remove(p.userId) ?: return@withLock
                    outbound += pending.connection to (
                        MessageTypes.JOIN_REJECTED to JoinRejectedPayload(p.reason.ifBlank { "The host declined" })
                    )
                }

                MessageTypes.LEAVE_ROOM -> {
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    connectionToUser.remove(connection.connectionId)
                    val member = room.members.remove(senderId) ?: return@withLock
                    sessionsByToken.remove(member.sessionToken)
                    room.approvedControlUserIds.remove(senderId)
                    room.candidates.forEach { it.voters.remove(senderId) }
                    if (senderId == room.hostUserId && room.members.isNotEmpty()) {
                        val nextHost = room.members.values.first()
                        room.hostUserId = nextHost.userId
                        broadcastRoom(room, MessageTypes.HOST_CHANGED, HostChangedPayload(nextHost.userId, nextHost.username), outbound)
                    } else if (room.members.isEmpty()) {
                        rooms.remove(room.roomCode)
                        return@withLock
                    }
                    broadcastRoom(room, MessageTypes.USER_LEFT, UserLeftPayload(senderId, member.username), outbound)
                    if (room.candidates.isNotEmpty()) {
                        broadcastRoom(room, MessageTypes.VOTING_QUEUE_UPDATED, VotingQueueUpdatedPayload(room.sortedCandidates().map { it.toPayload() }), outbound)
                    }
                }

                MessageTypes.RECONNECT -> {
                    val p = payload as? ReconnectPayload ?: return@withLock
                    val ref = sessionsByToken[p.sessionToken]
                    val room = ref?.let { rooms[it.roomCode] }
                    val member = room?.members?.get(ref.userId)
                    if (ref == null || room == null || member == null || ref.username.lowercase() in room.blockedUsernames) {
                        outbound += connection to (MessageTypes.ERROR to ErrorPayload("session_expired", "Session expired; please rejoin"))
                        return@withLock
                    }
                    member.connection = connection
                    member.isConnected = true
                    connectionToUser[connection.connectionId] = room.roomCode to member.userId
                    val now = nowMs()
                    val state = room.toRoomState(now)
                    outbound += connection to (
                        MessageTypes.RECONNECTED to
                            ReconnectedPayload(
                                roomCode = room.roomCode,
                                userId = member.userId,
                                state = state,
                                isHost = member.userId == room.hostUserId,
                            )
                    )
                    outbound += connection to (MessageTypes.SET_ROOM_PERMISSION to SetRoomPermissionPayload(room.roomPermission))
                    room.approvedControlUserIds.forEach { allowedId ->
                        outbound += connection to (MessageTypes.GRANT_CONTROL to GrantControlPayload(allowedId))
                    }
                    if (room.candidates.isNotEmpty()) {
                        outbound += connection to (MessageTypes.VOTING_QUEUE_UPDATED to VotingQueueUpdatedPayload(room.sortedCandidates().map { it.toPayload() }))
                    }
                    room.members.values
                        .filter { it.userId != member.userId && it.isConnected }
                        .forEach { other ->
                            other.connection?.let {
                                outbound += it to (MessageTypes.USER_RECONNECTED to UserReconnectedPayload(member.userId, member.username))
                            }
                        }
                }

                MessageTypes.SET_ROOM_PERMISSION -> {
                    val p = payload as? SetRoomPermissionPayload ?: return@withLock
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (senderId != room.hostUserId) {
                        outbound += connection to (MessageTypes.ERROR to ErrorPayload("permission_denied", "Only the host can change room permissions"))
                        return@withLock
                    }
                    if (p.permission !in setOf(RoomPermissions.HOST_ONLY, RoomPermissions.EVERYONE, RoomPermissions.APPROVED_MEMBERS)) return@withLock
                    room.roomPermission = p.permission
                    broadcastRoom(room, MessageTypes.SET_ROOM_PERMISSION, p, outbound)
                }

                MessageTypes.GRANT_CONTROL -> {
                    val p = payload as? GrantControlPayload ?: return@withLock
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (senderId != room.hostUserId) {
                        outbound += connection to (MessageTypes.ERROR to ErrorPayload("permission_denied", "Only the host can grant control"))
                        return@withLock
                    }
                    if (p.userId !in room.members) return@withLock
                    room.approvedControlUserIds += p.userId
                    broadcastRoom(room, MessageTypes.GRANT_CONTROL, p, outbound)
                }

                MessageTypes.REVOKE_CONTROL -> {
                    val p = payload as? RevokeControlPayload ?: return@withLock
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (senderId != room.hostUserId) {
                        outbound += connection to (MessageTypes.ERROR to ErrorPayload("permission_denied", "Only the host can revoke control"))
                        return@withLock
                    }
                    room.approvedControlUserIds -= p.userId
                    broadcastRoom(room, MessageTypes.REVOKE_CONTROL, p, outbound)
                }

                MessageTypes.KICK_USER -> {
                    val p = payload as? KickUserPayload ?: return@withLock
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (senderId != room.hostUserId || p.userId == room.hostUserId) return@withLock
                    val target = room.members.remove(p.userId) ?: return@withLock
                    sessionsByToken.remove(target.sessionToken)
                    room.approvedControlUserIds.remove(target.userId)
                    target.connection?.let { targetConn ->
                        connectionToUser.remove(targetConn.connectionId)
                        outbound += targetConn to (MessageTypes.KICKED to KickedPayload(p.reason.ifBlank { "Removed by host" }))
                    }
                    broadcastRoom(room, MessageTypes.USER_LEFT, UserLeftPayload(target.userId, target.username), outbound)
                }

                MessageTypes.TRANSFER_HOST -> {
                    val p = payload as? TransferHostPayload ?: return@withLock
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (senderId != room.hostUserId) return@withLock
                    val nextHost = room.members[p.newHostId] ?: return@withLock
                    room.hostUserId = nextHost.userId
                    broadcastRoom(room, MessageTypes.HOST_CHANGED, HostChangedPayload(nextHost.userId, nextHost.username), outbound)
                }

                MessageTypes.REQUEST_SYNC -> {
                    val (room, _) = resolveRoomAndUser(connection) ?: return@withLock
                    val now = nowMs()
                    outbound += connection to (
                        MessageTypes.SYNC_STATE to
                            SyncStatePayload(
                                currentTrack = room.currentTrack,
                                isPlaying = room.isPlaying,
                                position = room.livePosition(now),
                                lastUpdate = now,
                                queue = room.queue,
                                volume = room.volume,
                                revision = room.revision,
                            )
                    )
                }

                MessageTypes.PLAYBACK_ACTION -> {
                    val p = payload as? PlaybackActionPayload ?: return@withLock
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (!room.canControl(senderId)) {
                        outbound += connection to (
                            MessageTypes.ERROR to
                                ErrorPayload("permission_denied", "You do not have permission to control playback in this room")
                        )
                        return@withLock
                    }
                    val now = nowMs()
                    room.revision++
                    when (p.action) {
                        PlaybackActions.CHANGE_TRACK -> {
                            room.currentTrack = p.trackInfo ?: room.currentTrack
                            if (p.queue.isNotEmpty()) room.queue = p.queue
                            room.positionMs = p.position.coerceAtLeast(0L)
                            room.lastUpdateServerTime = now
                        }
                        PlaybackActions.PLAY -> {
                            room.isPlaying = true
                            room.positionMs = p.position.coerceAtLeast(0L)
                            room.lastUpdateServerTime = now
                        }
                        PlaybackActions.PAUSE -> {
                            room.isPlaying = false
                            room.positionMs = p.position.coerceAtLeast(0L)
                            room.lastUpdateServerTime = now
                        }
                        PlaybackActions.SEEK -> {
                            room.positionMs = p.position.coerceAtLeast(0L)
                            room.lastUpdateServerTime = now
                        }
                        PlaybackActions.SYNC_QUEUE -> {
                            room.queue = p.queue
                        }
                        PlaybackActions.SET_VOLUME -> {
                            room.volume = p.volume.coerceIn(0f, 1f)
                        }
                    }
                    val broadcastPayload =
                        p.copy(
                            serverTime = now,
                            capturedAtServerTime = now,
                            revision = room.revision,
                        )
                    broadcastRoom(room, MessageTypes.SYNC_PLAYBACK, broadcastPayload, outbound)
                }

                MessageTypes.SUGGEST_TRACK -> {
                    val p = payload as? SuggestTrackPayload ?: return@withLock
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    val sender = room.members[senderId] ?: return@withLock
                    val track = p.trackInfo?.takeIf { it.id.isNotBlank() && it.title.isNotBlank() } ?: return@withLock
                    if (room.candidates.any { it.trackInfo.id == track.id }) {
                        outbound += connection to (
                            MessageTypes.ERROR to
                                ErrorPayload("duplicate_candidate", "\"${track.title}\" is already in the voting queue")
                        )
                        return@withLock
                    }
                    val id = nextId("sug")
                    val entry =
                        VotingEntry(
                            suggestionId = id,
                            fromUserId = senderId,
                            fromUsername = sender.username,
                            trackInfo = track.copy(suggestedBy = sender.username),
                            submittedSeq = ++suggestionSeq,
                            voters = linkedSetOf(senderId),
                        )
                    room.candidates += entry
                    val sorted = room.sortedCandidates().map { it.toPayload() }
                    broadcastRoom(room, MessageTypes.VOTING_QUEUE_UPDATED, VotingQueueUpdatedPayload(sorted), outbound)
                    room.members[room.hostUserId]?.connection?.let { hostConn ->
                        outbound += hostConn to (
                            MessageTypes.SUGGESTION_RECEIVED to
                                SuggestionReceivedPayload(id, senderId, sender.username, entry.trackInfo)
                        )
                    }
                }

                MessageTypes.VOTE_SUGGESTION -> {
                    val p = payload as? VoteSuggestionPayload ?: return@withLock
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    val entry = room.candidates.firstOrNull { it.suggestionId == p.suggestionId } ?: return@withLock
                    // Server-authoritative 1-vote-per-account invariant: LinkedHashSet prevents duplicates.
                    if (p.vote) {
                        entry.voters.add(senderId)
                    } else {
                        entry.voters.remove(senderId)
                    }
                    val sorted = room.sortedCandidates().map { it.toPayload() }
                    broadcastRoom(room, MessageTypes.VOTING_QUEUE_UPDATED, VotingQueueUpdatedPayload(sorted), outbound)
                }

                MessageTypes.APPROVE_SUGGESTION -> {
                    val p = payload as? ApproveSuggestionPayload ?: return@withLock
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (!room.canControl(senderId)) {
                        outbound += connection to (MessageTypes.ERROR to ErrorPayload("permission_denied", "Not authorized to approve songs"))
                        return@withLock
                    }
                    val idx = room.candidates.indexOfFirst { it.suggestionId == p.suggestionId }
                    if (idx < 0) return@withLock
                    val entry = room.candidates.removeAt(idx)
                    room.queue = room.queue + entry.trackInfo
                    val now = nowMs()
                    room.revision++
                    val sorted = room.sortedCandidates().map { it.toPayload() }
                    broadcastRoom(room, MessageTypes.VOTING_QUEUE_UPDATED, VotingQueueUpdatedPayload(sorted), outbound)
                    broadcastRoom(
                        room,
                        MessageTypes.SYNC_PLAYBACK,
                        PlaybackActionPayload(
                            action = PlaybackActions.SYNC_QUEUE,
                            queue = room.queue,
                            serverTime = now,
                            capturedAtServerTime = now,
                            revision = room.revision,
                        ),
                        outbound,
                    )
                    room.members[entry.fromUserId]?.connection?.let { reqConn ->
                        outbound += reqConn to (MessageTypes.SUGGESTION_APPROVED to SuggestionApprovedPayload(entry.suggestionId, entry.trackInfo))
                    }
                }

                MessageTypes.REJECT_SUGGESTION -> {
                    val p = payload as? RejectSuggestionPayload ?: return@withLock
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (senderId != room.hostUserId) return@withLock
                    val idx = room.candidates.indexOfFirst { it.suggestionId == p.suggestionId }
                    if (idx < 0) return@withLock
                    val entry = room.candidates.removeAt(idx)
                    val sorted = room.sortedCandidates().map { it.toPayload() }
                    broadcastRoom(room, MessageTypes.VOTING_QUEUE_UPDATED, VotingQueueUpdatedPayload(sorted), outbound)
                    room.members[entry.fromUserId]?.connection?.let { reqConn ->
                        outbound += reqConn to (MessageTypes.SUGGESTION_REJECTED to SuggestionRejectedPayload(entry.suggestionId, p.reason))
                    }
                }

                MessageTypes.PLAY_WINNING_CANDIDATE -> {
                    val (room, senderId) = resolveRoomAndUser(connection) ?: return@withLock
                    if (!room.canControl(senderId)) {
                        outbound += connection to (MessageTypes.ERROR to ErrorPayload("permission_denied", "Not authorized to advance winning track"))
                        return@withLock
                    }
                    val winner = room.sortedCandidates().firstOrNull() ?: return@withLock
                    room.candidates.removeAll { it.suggestionId == winner.suggestionId }
                    val now = nowMs()
                    room.revision++
                    room.currentTrack = winner.trackInfo
                    room.positionMs = 0L
                    room.isPlaying = true
                    room.lastUpdateServerTime = now
                    val sorted = room.sortedCandidates().map { it.toPayload() }
                    broadcastRoom(room, MessageTypes.VOTING_QUEUE_UPDATED, VotingQueueUpdatedPayload(sorted), outbound)
                    broadcastRoom(
                        room,
                        MessageTypes.SYNC_PLAYBACK,
                        PlaybackActionPayload(
                            action = PlaybackActions.CHANGE_TRACK,
                            trackId = winner.trackInfo.id,
                            position = 0L,
                            trackInfo = winner.trackInfo,
                            queue = room.queue,
                            serverTime = now,
                            capturedAtServerTime = now,
                            revision = room.revision,
                        ),
                        outbound,
                    )
                    broadcastRoom(
                        room,
                        MessageTypes.SYNC_PLAYBACK,
                        PlaybackActionPayload(
                            action = PlaybackActions.PLAY,
                            trackId = "",
                            position = 0L,
                            serverTime = now,
                            capturedAtServerTime = now,
                            revision = room.revision,
                        ),
                        outbound,
                    )
                }
            }
        }

        outbound.forEach { (conn, msg) -> conn.send(msg.first, msg.second) }
    }

    private fun resolveRoomAndUser(connection: RoomClientConnection): Pair<RoomInstance, String>? {
        val (roomCode, userId) = connectionToUser[connection.connectionId] ?: return null
        val room = rooms[roomCode] ?: return null
        return room to userId
    }

    private fun broadcastRoom(
        room: RoomInstance,
        msgType: String,
        payload: Any?,
        outbound: MutableList<Pair<RoomClientConnection, Pair<String, Any?>>>,
    ) {
        room.members.values
            .filter { it.isConnected }
            .forEach { member ->
                member.connection?.let { conn ->
                    outbound += conn to (msgType to payload)
                }
            }
    }
}
