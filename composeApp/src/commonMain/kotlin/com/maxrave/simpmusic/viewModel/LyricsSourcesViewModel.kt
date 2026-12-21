package com.maxrave.simpmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.model.lyrics.LyricsSource
import com.maxrave.domain.data.model.lyrics.LyricsSourceSetting
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.repository.SpotifyRepository
import com.maxrave.simpmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The user's lyrics sources: their order, which are on, and "Prefer word by word". */
class LyricsSourcesViewModel(
    private val dataStoreManager: DataStoreManager,
    private val spotifyRepository: SpotifyRepository,
) : BaseViewModel() {
    private val _sources = MutableStateFlow<List<LyricsSourceSetting>>(emptyList())
    val sources: StateFlow<List<LyricsSourceSetting>> = _sources

    private val _preferWordSynced = MutableStateFlow(false)
    val preferWordSynced: StateFlow<Boolean> = _preferWordSynced

    private val _spotifyLoggedIn = MutableStateFlow(false)
    val spotifyLoggedIn: StateFlow<Boolean> = _spotifyLoggedIn

    init {
        viewModelScope.launch {
            dataStoreManager.lyricsSources.collect { list ->
                // Spotify Color Lyrics is unavailable via official Web API; reflect honestly.
                _sources.value = list.map { if (it.source == LyricsSource.SPOTIFY) it.copy(enabled = false) else it }
            }
        }
        viewModelScope.launch { dataStoreManager.preferWordSyncedLyrics.collect { _preferWordSynced.value = it } }
        viewModelScope.launch { spotifyRepository.loggedIn.collect { _spotifyLoggedIn.value = it } }
    }

    /** The song playing is asked for again as soon as the list changes (SharedViewModel watches it). */
    fun setSources(sources: List<LyricsSourceSetting>) {
        viewModelScope.launch { dataStoreManager.setLyricsSources(sources) }
    }

    fun setPreferWordSynced(prefer: Boolean) {
        viewModelScope.launch { dataStoreManager.setPreferWordSyncedLyrics(prefer) }
    }
}
