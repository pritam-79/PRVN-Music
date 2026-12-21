package com.maxrave.data.listentogether

import com.maxrave.domain.data.model.listentogether.ListenTogetherRoom
import com.maxrave.domain.data.model.listentogether.PublicRoomSummary
import com.maxrave.domain.data.model.listentogether.RoomConnection
import com.maxrave.domain.data.model.listentogether.RoomJoinRequest
import com.maxrave.domain.data.model.listentogether.RoomMember
import com.maxrave.domain.data.model.listentogether.RoomSuggestion
import com.maxrave.domain.data.model.listentogether.RoomTrack
import com.maxrave.domain.repository.ListenTogetherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.simpmusic.listentogether.ConnectionState
import org.simpmusic.listentogether.ListenTogetherSession
import org.simpmusic.listentogether.ListenTogetherState
import org.simpmusic.listentogether.PendingJoin
import org.simpmusic.listentogether.PendingSuggestion
import org.simpmusic.listentogether.PublicRoomInfo
import org.simpmusic.listentogether.RoomMember as ProtocolMember
import org.simpmusic.listentogether.TrackInfo

/**
 * The only place in the app that knows the Listen Together protocol exists.
 *
 * Everything above talks to [ListenTogetherRepository] in domain types; the protocol types stay
 * behind this boundary because they are not ours to change â€” they mirror Metrolist's `.proto`, and
 * a renamed field there is a client that cannot join a room.
 */
class ListenTogetherRepositoryImpl(
    private val session: ListenTogetherSession,
    scope: CoroutineScope,
) : ListenTogetherRepository {
    private val _room = MutableStateFlow(ListenTogetherRoom())
    override val room: StateFlow<ListenTogetherRoom> = _room.asStateFlow()

    override var autoApproveJoins: Boolean
        get() = session.autoApproveJoins
        set(value) {
            session.autoApproveJoins = value
        }

    override var autoApproveSuggestions: Boolean
        get() = session.autoApproveSuggestions
        set(value) {
            session.autoApproveSuggestions = value
        }

    init {
        scope.launch { session.state.collect { _room.value = it.toDomain() } }
    }

    override fun connect() = session.connect()

    override fun disconnect() = session.disconnect()

    override fun createRoom(
        username: String,
        isPublic: Boolean,
        roomName: String,
    ) {
        session.createRoom(username, isPublic = isPublic, roomName = roomName)
    }

    override fun refreshPublicRooms(query: String) {
        session.refreshPublicRooms(query)
    }

    override fun updateRoomVisibility(
        isPublic: Boolean,
        roomName: String,
    ) {
        session.updateRoomVisibility(isPublic, roomName)
    }

    override fun playWinningCandidate() {
        session.playWinningCandidate()
    }

    override fun syncBlocklist(blockedUsernames: List<String>) {
        session.syncBlocklist(blockedUsernames)
    }

    override fun joinRoom(
        roomCode: String,
        username: String,
    ) {
        session.joinRoom(roomCode, username)
    }

    override fun cancelJoin() = session.cancelJoin()

    override fun leaveRoom() {
        session.leaveRoom()
    }

    override fun approveJoin(userId: String) {
        session.approveJoin(userId)
    }

    override fun rejectJoin(userId: String) {
        session.rejectJoin(userId)
    }

    override fun approveSuggestion(suggestionId: String) {
        session.approveSuggestion(suggestionId)
    }

    override fun rejectSuggestion(suggestionId: String) {
        session.rejectSuggestion(suggestionId)
    }

    override fun voteSuggestion(suggestionId: String, userId: String) {
        session.voteSuggestion(suggestionId, userId)
    }

    override fun kickUser(userId: String) {
        session.kickUser(userId)
    }

    override fun transferHost(userId: String) {
        session.transferHost(userId)
    }

    override fun setRoomPermission(permission: String) {
        session.setRoomPermission(permission)
    }

    override fun grantControl(userId: String) {
        session.grantControl(userId)
    }

    override fun revokeControl(userId: String) {
        session.revokeControl(userId)
    }

    override fun suggestTrack(track: RoomTrack) {
        session.suggestTrack(track.toProtocol())
    }

    override fun requestSync() {
        session.requestSync()
    }

    override fun clearError() = session.clearError()
}

private fun ListenTogetherState.toDomain() =
    ListenTogetherRoom(
        connection = connection.toDomain(),
        roomCode = roomCode,
        roomName = roomName,
        isPublic = isPublic,
        publicRooms = publicRooms.map { it.toDomain() },
        selfUserId = selfUserId,
        isHost = isHost,
        members = members.map { it.toDomain() },
        joinRequests = joinRequests.map { it.toDomain() },
        suggestions = suggestions.map { it.toDomain() },
        currentTrack = currentTrack?.toDomain(),
        queue = queue.map { it.toDomain() },
        isPlaying = isPlaying,
        position = position,
        lastActionServerTime = lastActionServerTime,
        waitingFor = waitingFor,
        pendingJoinCode = pendingJoinCode,
        error = error,
        roomPermission = roomPermission,
        approvedControlUserIds = approvedControlUserIds,
        volume = volume,
    )

private fun PublicRoomInfo.toDomain() =
    PublicRoomSummary(
        roomCode = roomCode,
        roomName = roomName,
        hostUsername = hostUsername,
        memberCount = memberCount,
        currentTrackTitle = currentTrackTitle,
        isPlaying = isPlaying,
        roomPermission = roomPermission,
    )

private fun ConnectionState.toDomain(): RoomConnection =
    when (this) {
        ConnectionState.Disconnected -> RoomConnection.Disconnected
        ConnectionState.Connecting -> RoomConnection.Connecting
        is ConnectionState.Connected -> RoomConnection.Connected(serverVersion)
        is ConnectionState.Failed -> RoomConnection.Failed(reason)
    }

private fun ProtocolMember.toDomain() =
    RoomMember(
        userId = userId,
        username = username,
        isHost = isHost,
        isConnected = isConnected,
        isBuffering = isBuffering,
        hasControlAccess = hasControlAccess,
    )

private fun PendingJoin.toDomain() = RoomJoinRequest(userId = userId, username = username)

private fun PendingSuggestion.toDomain() =
    RoomSuggestion(
        suggestionId = suggestionId,
        fromUserId = fromUserId,
        fromUsername = fromUsername,
        track = track.toDomain(),
        votes = votes,
        submittedSeq = submittedSeq,
    )

private fun TrackInfo.toDomain() =
    RoomTrack(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = duration,
        thumbnail = thumbnail,
    )

private fun RoomTrack.toProtocol() =
    TrackInfo(
        id = id,
        title = title,
        artist = artist,
        album = album,
        duration = durationMs,
        thumbnail = thumbnail,
    )
