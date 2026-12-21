package com.maxrave.simpmusic.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxrave.data.listentogether.ListenTogetherPlaybackBridge
import com.maxrave.data.listentogether.ListenTogetherPrefs
import com.maxrave.domain.data.model.listentogether.ListenTogetherRoom
import com.maxrave.domain.data.model.listentogether.RoomTrack
import com.maxrave.domain.data.model.searchResult.songs.SongsResult
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.repository.ListenTogetherRepository
import com.maxrave.domain.repository.SearchRepository
import com.maxrave.domain.utils.Resource
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Screen state for Listen Together community rooms, track search, and voting.
 */
class ListenTogetherViewModel(
    private val repository: ListenTogetherRepository,
    private val dataStore: DataStoreManager,
    bridge: ListenTogetherPlaybackBridge,
    private val searchRepository: SearchRepository,
) : ViewModel() {
    init {
        bridge.start()

        viewModelScope.launch {
            dataStore.getString(ListenTogetherPrefs.AUTO_APPROVE_JOINS).collect {
                repository.autoApproveJoins = it == ListenTogetherPrefs.TRUE
            }
        }
        viewModelScope.launch {
            dataStore.getString(ListenTogetherPrefs.AUTO_APPROVE_SUGGESTIONS).collect {
                repository.autoApproveSuggestions = it == ListenTogetherPrefs.TRUE
            }
        }
        viewModelScope.launch {
            combine(
                repository.room.map { it.inRoom && it.isHost },
                dataStore.getString(ListenTogetherPrefs.BLOCKLIST),
            ) { isHostInRoom, raw ->
                isHostInRoom to raw.orEmpty()
            }.collect { (isHostInRoom, raw) ->
                if (isHostInRoom) {
                    val names =
                        raw.split(ListenTogetherPrefs.BLOCKLIST_SEPARATOR)
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                    repository.syncBlocklist(names)
                }
            }
        }
    }

    val state: StateFlow<ListenTogetherRoom> =
        repository.room.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListenTogetherRoom())

    val configuredServerUrl: StateFlow<String> =
        dataStore
            .getString(ListenTogetherPrefs.SERVER_URL)
            .map { it.orEmpty().trim() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    private val _displayName = MutableStateFlow("")
    val displayName: StateFlow<String> = _displayName.asStateFlow()

    private val _roomCodeInput = MutableStateFlow("")
    val roomCodeInput: StateFlow<String> = _roomCodeInput.asStateFlow()

    private val _isPublicRoom = MutableStateFlow(false)
    val isPublicRoom: StateFlow<Boolean> = _isPublicRoom.asStateFlow()

    private val _roomNameInput = MutableStateFlow("")
    val roomNameInput: StateFlow<String> = _roomNameInput.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<SongsResult>>(emptyList())
    val searchResults: StateFlow<List<SongsResult>> = _searchResults.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private var searchJob: Job? = null

    fun onDisplayNameChange(value: String) {
        _displayName.value = value.take(MAX_USERNAME_LENGTH)
    }

    fun onRoomCodeChange(value: String) {
        _roomCodeInput.value =
            value.uppercase().filter { it.isLetterOrDigit() }.take(ROOM_CODE_LENGTH)
    }

    fun onPublicRoomChange(isPublic: Boolean) {
        _isPublicRoom.value = isPublic
    }

    fun onRoomNameChange(value: String) {
        _roomNameInput.value = value.take(MAX_ROOM_NAME_LENGTH)
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
        if (query.isBlank()) {
            searchJob?.cancel()
            _searchResults.value = emptyList()
            _searching.value = false
        }
    }

    fun searchSongsToSuggest() {
        val q = _searchQuery.value.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        searchJob =
            viewModelScope.launch {
                _searching.value = true
                searchRepository.getSearchDataSong(q).collectLatest { res ->
                    when (res) {
                        is Resource.Success -> {
                            _searchResults.value = res.data.orEmpty().take(12)
                            _searching.value = false
                        }
                        is Resource.Error -> {
                            _searching.value = false
                        }
                    }
                }
            }
    }

    fun suggestSearchResult(song: SongsResult) {
        val track =
            RoomTrack(
                id = song.videoId,
                title = song.title.orEmpty(),
                artist = song.artists.orEmpty().joinToString(", ") { it.name },
                album = song.album?.name.orEmpty(),
                durationMs = (song.durationSeconds ?: 0).toLong() * 1000L,
                thumbnail = song.thumbnails?.lastOrNull()?.url.orEmpty(),
            )
        suggestTrack(track)
        _searchQuery.value = ""
        _searchResults.value = emptyList()
    }

    fun connect() = repository.connect()

    fun disconnect() = repository.disconnect()

    fun createRoom() {
        repository.createRoom(
            username = _displayName.value,
            isPublic = _isPublicRoom.value,
            roomName = _roomNameInput.value,
        )
    }

    fun refreshPublicRooms(query: String = "") {
        repository.refreshPublicRooms(query)
    }

    fun joinRoom() {
        repository.joinRoom(_roomCodeInput.value, _displayName.value)
    }

    fun joinPublicRoom(roomCode: String) {
        _roomCodeInput.value = roomCode.uppercase().filter { it.isLetterOrDigit() }.take(ROOM_CODE_LENGTH)
        if (_displayName.value.isBlank()) return
        repository.joinRoom(_roomCodeInput.value, _displayName.value)
    }

    fun toggleRoomVisibility(isPublic: Boolean) {
        repository.updateRoomVisibility(isPublic = isPublic, roomName = state.value.roomName)
    }

    fun leaveRoom() {
        repository.leaveRoom()
        _roomCodeInput.value = ""
        _searchQuery.value = ""
        _searchResults.value = emptyList()
    }

    fun approveJoin(userId: String) = repository.approveJoin(userId)

    fun rejectJoin(userId: String) = repository.rejectJoin(userId)

    fun approveSuggestion(id: String) = repository.approveSuggestion(id)

    fun rejectSuggestion(id: String) = repository.rejectSuggestion(id)

    fun playWinningCandidate() = repository.playWinningCandidate()

    fun voteSuggestion(id: String) {
        val selfId = state.value.selfUserId
        repository.voteSuggestion(id, selfId)
    }

    fun suggestTrack(track: RoomTrack) = repository.suggestTrack(track)

    fun kickUser(userId: String) = repository.kickUser(userId)

    fun blockAndKick(
        userId: String,
        username: String,
    ) {
        viewModelScope.launch {
            val current =
                dataStore
                    .getString(ListenTogetherPrefs.BLOCKLIST)
                    .first()
                    .orEmpty()
                    .split(ListenTogetherPrefs.BLOCKLIST_SEPARATOR)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            val updated =
                if (current.none { it.equals(username, ignoreCase = true) }) {
                    current + username
                } else {
                    current
                }
            dataStore.putString(
                ListenTogetherPrefs.BLOCKLIST,
                updated.joinToString(ListenTogetherPrefs.BLOCKLIST_SEPARATOR),
            )
            repository.syncBlocklist(updated)
            repository.kickUser(userId)
        }
    }

    fun transferHost(userId: String) = repository.transferHost(userId)

    fun setRoomPermission(permission: String) = repository.setRoomPermission(permission)

    fun grantControl(userId: String) = repository.grantControl(userId)

    fun revokeControl(userId: String) = repository.revokeControl(userId)

    fun cancelJoin() = repository.cancelJoin()

    fun clearError() = repository.clearError()

    companion object {
        const val ROOM_CODE_LENGTH = 8
        private const val MAX_USERNAME_LENGTH = 50
        private const val MAX_ROOM_NAME_LENGTH = 64
    }
}
