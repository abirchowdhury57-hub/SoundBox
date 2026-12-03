package com.example.viewmodel

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppDestination
import com.example.AudioEqualizerManager
import com.example.EqualizerUiState
import com.example.MusicController
import com.example.ui.theme.AppThemeMode
import com.example.MusicPlaybackService
import com.example.MusicScanner
import com.example.PlaybackUiState
import com.example.ServiceDiagnostics
import android.net.Uri
import com.example.data.AlbumGroup
import com.example.data.AppDatabase
import com.example.data.ArtistGroup
import com.example.data.CustomCoverManager
import com.example.data.FolderGroup
import com.example.data.GenreGroup
import com.example.data.LibrarySortOrder
import com.example.data.LibraryTab
import com.example.data.MusicRepository
import com.example.data.MusicTrack
import com.example.data.PlaybackSettingsBridge
import com.example.data.PlaylistUiModel
import com.example.data.QaCheckEntity
import com.example.data.QaStatus
import com.example.data.SetAsResult
import com.example.data.SetAsType
import com.example.data.SoundboxSettings
import com.example.data.TrackMetadataHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SamsungMusicTab(val label: String) {
    FAVOURITES("Favorites"),
    PLAYLISTS("Playlists"),
    TRACKS("Tracks"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    GENRES("Genres"),
    FOLDERS("Folders")
}

@Immutable
data class SleepTimerState(
    val remainingMs: Long? = null,
    val stopAfterCurrentTrack: Boolean = false
) {
    val isActive: Boolean get() = remainingMs != null || stopAfterCurrentTrack
}

@Immutable
data class LibraryDetailFilter(
    val title: String,
    val subtitle: String,
    val tracks: List<MusicTrack>
)

class MusicViewModel(application: Application) : AndroidViewModel(application) {

    private val scanner = MusicScanner(application)
    private val repository = MusicRepository(AppDatabase.getInstance(application).musicDao())
    private val coverManager = CustomCoverManager(application)
    private val themePrefs = application.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)

    private var sleepTimerJob: Job? = null

    val musicController: MusicController = MusicController(
        context = application,
        onTrackStarted = { track ->
            if (_sleepTimerState.value.stopAfterCurrentTrack) {
                cancelSleepTimer(silent = true)
                musicController.pausePlayback()
                emitMessage("Sleep timer paused playback after track")
            }
            viewModelScope.launch {
                repository.recordTrackPlayed(track.contentUri.toString())
            }
        }
    )

    val playbackState: StateFlow<PlaybackUiState> = musicController.state
    val serviceDiagnostics: StateFlow<ServiceDiagnostics> = MusicPlaybackService.diagnostics
    val equalizerState: StateFlow<EqualizerUiState> = AudioEqualizerManager.state
    val settings: StateFlow<SoundboxSettings> = PlaybackSettingsBridge.settings

    private val _rawScannedTracks = MutableStateFlow<List<MusicTrack>>(emptyList())
    private val _customCoverOverrides = MutableStateFlow<Map<String, Uri>>(emptyMap())
    val customCoverOverrides: StateFlow<Map<String, Uri>> = _customCoverOverrides.asStateFlow()

    val allTracks: StateFlow<List<MusicTrack>> = combine(
        _rawScannedTracks,
        _customCoverOverrides
    ) { tracks, overrides ->
        applyCoverOverrides(tracks, overrides)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _hasDemoTracks = MutableStateFlow(false)
    val hasDemoTracks: StateFlow<Boolean> = _hasDemoTracks.asStateFlow()

    private val _currentDestination = MutableStateFlow(AppDestination.HOME)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _selectedLibraryTab = MutableStateFlow(LibraryTab.SONGS)
    val selectedLibraryTab: StateFlow<LibraryTab> = _selectedLibraryTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOrder = MutableStateFlow(LibrarySortOrder.TITLE_ASC)
    val sortOrder: StateFlow<LibrarySortOrder> = _sortOrder.asStateFlow()

    private val _selectedDashboardTab = MutableStateFlow(SamsungMusicTab.TRACKS)
    val selectedDashboardTab: StateFlow<SamsungMusicTab> = _selectedDashboardTab.asStateFlow()

    private val _isSearchActive = MutableStateFlow(false)
    val isSearchActive: StateFlow<Boolean> = _isSearchActive.asStateFlow()

    private val _isQaScreenOpen = MutableStateFlow(false)
    val isQaScreenOpen: StateFlow<Boolean> = _isQaScreenOpen.asStateFlow()

    private val _sleepTimerState = MutableStateFlow(SleepTimerState())
    val sleepTimerState: StateFlow<SleepTimerState> = _sleepTimerState.asStateFlow()

    val isSleepTimerActive: StateFlow<Boolean> = _sleepTimerState
        .map { it.isActive }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val isEqualizerActive: StateFlow<Boolean> = equalizerState
        .map { it.isEnabled }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _themeMode = MutableStateFlow(loadSavedThemeMode())
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _isFullPlayerExpanded = MutableStateFlow(false)
    val isFullPlayerExpanded: StateFlow<Boolean> = _isFullPlayerExpanded.asStateFlow()

    private val _isEqualizerOpen = MutableStateFlow(false)
    val isEqualizerOpen: StateFlow<Boolean> = _isEqualizerOpen.asStateFlow()

    private val _isSettingsOpen = MutableStateFlow(false)
    val isSettingsOpen: StateFlow<Boolean> = _isSettingsOpen.asStateFlow()

    val visibleDashboardTabs: StateFlow<List<SamsungMusicTab>> = settings
        .map { s ->
            val visible = SamsungMusicTab.entries.filter { it.name !in s.hiddenTabs }
            visible.ifEmpty { listOf(SamsungMusicTab.TRACKS) }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, SamsungMusicTab.entries)

    private val _activeLibraryDetail = MutableStateFlow<LibraryDetailFilter?>(null)
    val activeLibraryDetail: StateFlow<LibraryDetailFilter?> = _activeLibraryDetail.asStateFlow()

    private val _selectedPlaylistId = MutableStateFlow<Long?>(null)
    val selectedPlaylistId: StateFlow<Long?> = _selectedPlaylistId.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val favouriteUris: StateFlow<Set<String>> = repository.favouriteUrisFlow
        .map { it.toSet() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val recentlyPlayedTracks: StateFlow<List<MusicTrack>> = combine(
        repository.recentlyPlayedFlow,
        allTracks
    ) { recentEntities, tracks ->
        val trackMap = tracks.associateBy { it.contentUri.toString() }
        recentEntities.mapNotNull { trackMap[it.trackUri] }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mostPlayedTracks: StateFlow<List<MusicTrack>> = combine(
        repository.recentlyPlayedFlow,
        allTracks
    ) { recentEntities, tracks ->
        val trackMap = tracks.associateBy { it.contentUri.toString() }
        recentEntities
            .sortedWith(compareByDescending<com.example.data.RecentlyPlayedEntity> { it.playCount }.thenByDescending { it.playedAt })
            .mapNotNull { trackMap[it.trackUri] }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyAddedTracks: StateFlow<List<MusicTrack>> = allTracks
        .map { tracks -> tracks.sortedByDescending { it.dateAddedSec }.take(25) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredSortedTracks: StateFlow<List<MusicTrack>> = combine(
        allTracks,
        _searchQuery,
        _sortOrder
    ) { tracks, query, sort ->
        val q = query.trim()
        val matched = if (q.isEmpty()) {
            tracks
        } else {
            tracks.filter { track ->
                track.title.contains(q, ignoreCase = true) ||
                    track.artist.contains(q, ignoreCase = true) ||
                    track.album.contains(q, ignoreCase = true) ||
                    track.folderName.contains(q, ignoreCase = true) ||
                    track.genre.contains(q, ignoreCase = true)
            }
        }
        when (sort) {
            LibrarySortOrder.TITLE_ASC -> matched.sortedWith(
                compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            LibrarySortOrder.ARTIST_ASC -> matched.sortedWith(
                compareBy(String.CASE_INSENSITIVE_ORDER, MusicTrack::artist)
                    .thenBy(String.CASE_INSENSITIVE_ORDER, MusicTrack::title)
            )
            LibrarySortOrder.DATE_ADDED_DESC -> matched.sortedByDescending { it.dateAddedSec }
            LibrarySortOrder.DURATION_DESC -> matched.sortedByDescending { it.durationMs }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favouriteTracks: StateFlow<List<MusicTrack>> = combine(
        filteredSortedTracks,
        favouriteUris
    ) { tracks, favs ->
        if (favs.isEmpty()) emptyList() else tracks.filter { it.contentUri.toString() in favs }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albumGroups: StateFlow<List<AlbumGroup>> = filteredSortedTracks
        .map { tracks ->
            tracks.groupBy { it.album }
                .map { (albumName, albumTracks) ->
                    AlbumGroup(
                        albumName = albumName,
                        artistName = albumTracks.firstOrNull()?.artist ?: "Unknown Artist",
                        artworkUri = albumTracks.firstNotNullOfOrNull { it.artworkUri },
                        tracks = albumTracks
                    )
                }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.albumName })
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artistGroups: StateFlow<List<ArtistGroup>> = filteredSortedTracks
        .map { tracks ->
            tracks.groupBy { it.artist }
                .map { (artistName, artistTracks) ->
                    ArtistGroup(
                        artistName = artistName,
                        artworkUri = artistTracks.firstNotNullOfOrNull { it.artworkUri },
                        albumCount = artistTracks.mapTo(HashSet()) { it.album }.size,
                        tracks = artistTracks
                    )
                }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.artistName })
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val genreGroups: StateFlow<List<GenreGroup>> = filteredSortedTracks
        .map { tracks ->
            tracks.groupBy { it.genre }
                .map { (genreName, genreTracks) -> GenreGroup(genreName, genreTracks) }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.genreName })
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folderGroups: StateFlow<List<FolderGroup>> = filteredSortedTracks
        .map { tracks ->
            tracks.groupBy { it.folderPath }
                .map { (path, folderTracks) ->
                    FolderGroup(
                        folderName = folderTracks.firstOrNull()?.folderName ?: "Music",
                        folderPath = path,
                        tracks = folderTracks
                    )
                }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.folderName })
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistUiModel>> = combine(
        repository.playlistsFlow,
        repository.playlistTracksFlow,
        allTracks
    ) { playlistEntities, trackLinks, tracks ->
        val trackByUri = tracks.associateBy { it.contentUri.toString() }
        val linksByPlaylist = trackLinks.groupBy { it.playlistId }
        playlistEntities.map { pl ->
            val orderedTracks = linksByPlaylist[pl.id]
                .orEmpty()
                .sortedBy { it.position }
                .mapNotNull { link -> trackByUri[link.trackUri] }
            PlaylistUiModel(
                id = pl.id,
                name = pl.name,
                createdAt = pl.createdAt,
                updatedAt = pl.updatedAt,
                tracks = orderedTracks
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val qaChecklist: StateFlow<List<QaCheckEntity>> = repository.qaChecklistFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        PlaybackSettingsBridge.initialize(application)
        AudioEqualizerManager.initialize(application)
        musicController.connect()
        ensureSelectedTabVisible()
        viewModelScope.launch {
            repository.ensureQaChecklistSeeded()
        }
        viewModelScope.launch {
            val (overrides, hasDemo) = withContext(Dispatchers.IO) {
                coverManager.loadCoverOverrides() to scanner.hasDemoTracksInstalled()
            }
            _customCoverOverrides.value = overrides
            _hasDemoTracks.value = hasDemo
            rescanLibrary(silent = true)
        }
    }

    private fun applyCoverOverrides(
        tracks: List<MusicTrack>,
        overrides: Map<String, Uri>
    ): List<MusicTrack> {
        if (overrides.isEmpty()) return tracks
        return tracks.map { track ->
            val resolved = CustomCoverManager.resolveArtworkUri(track, overrides)
            if (resolved != track.artworkUri) track.copy(artworkUri = resolved) else track
        }
    }

    private fun ensureSelectedTabVisible() {
        val visible = SamsungMusicTab.entries.filter { it.name !in settings.value.hiddenTabs }
            .ifEmpty { listOf(SamsungMusicTab.TRACKS) }
        if (_selectedDashboardTab.value !in visible) {
            _selectedDashboardTab.value = visible.first()
        }
    }

    fun rescanLibrary(silent: Boolean = false) {
        viewModelScope.launch {
            _isScanning.value = true
            val scanned = scanner.scanDeviceMusic()
            val hasDemo = withContext(Dispatchers.IO) { scanner.hasDemoTracksInstalled() }
            val resolvedTracks = withContext(Dispatchers.Default) {
                applyCoverOverrides(scanned, _customCoverOverrides.value)
            }
            _rawScannedTracks.value = scanned
            _hasDemoTracks.value = hasDemo
            musicController.updateTrackCatalog(resolvedTracks)
            _isScanning.value = false
            if (!silent) {
                emitMessage("Library synced: ${scanned.size} local track${if (scanned.size == 1) "" else "s"}")
            }
        }
    }

    fun installOfflineDemoTracks() {
        viewModelScope.launch {
            _isScanning.value = true
            val scanned = scanner.installOfflineDemoTracks()
            val hasDemo = withContext(Dispatchers.IO) { scanner.hasDemoTracksInstalled() }
            val resolvedTracks = withContext(Dispatchers.Default) {
                applyCoverOverrides(scanned, _customCoverOverrides.value)
            }
            _rawScannedTracks.value = scanned
            _hasDemoTracks.value = hasDemo
            musicController.updateTrackCatalog(resolvedTracks)
            _isScanning.value = false
            emitMessage("Offline demo tracks ready (${scanned.size} tracks)")
        }
    }

    fun clearOfflineDemoTracks() {
        viewModelScope.launch {
            _isScanning.value = true
            val scanned = scanner.clearOfflineDemoTracks()
            val hasDemo = withContext(Dispatchers.IO) { scanner.hasDemoTracksInstalled() }
            val resolvedTracks = withContext(Dispatchers.Default) {
                applyCoverOverrides(scanned, _customCoverOverrides.value)
            }
            _rawScannedTracks.value = scanned
            _hasDemoTracks.value = hasDemo
            musicController.updateTrackCatalog(resolvedTracks)
            _isScanning.value = false
            emitMessage("Removed offline demo tracks")
        }
    }

    fun selectDestination(destination: AppDestination) {
        _currentDestination.value = destination
        if (destination != AppDestination.LIBRARY) {
            _activeLibraryDetail.value = null
        }
        if (destination != AppDestination.PLAYLISTS) {
            _selectedPlaylistId.value = null
        }
    }

    fun openLibraryTab(tab: LibraryTab) {
        _selectedLibraryTab.value = tab
        _activeLibraryDetail.value = null
        _currentDestination.value = AppDestination.LIBRARY
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSortOrder(order: LibrarySortOrder) {
        _sortOrder.value = order
    }

    fun openLibraryDetail(title: String, subtitle: String, tracks: List<MusicTrack>) {
        _activeLibraryDetail.value = LibraryDetailFilter(title, subtitle, tracks)
    }

    fun closeLibraryDetail() {
        _activeLibraryDetail.value = null
    }

    fun openPlaylistDetail(playlistId: Long) {
        _selectedPlaylistId.value = playlistId
    }

    fun closePlaylistDetail() {
        _selectedPlaylistId.value = null
    }

    fun selectDashboardTab(tab: SamsungMusicTab) {
        _selectedDashboardTab.value = tab
        _activeLibraryDetail.value = null
        if (tab != SamsungMusicTab.PLAYLISTS) {
            _selectedPlaylistId.value = null
        }
    }

    fun openSearch() {
        _isSearchActive.value = true
    }

    fun closeSearch() {
        _isSearchActive.value = false
        _searchQuery.value = ""
    }

    fun openQaScreen() {
        _isQaScreenOpen.value = true
    }

    fun closeQaScreen() {
        _isQaScreenOpen.value = false
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            cancelSleepTimer()
            return
        }
        val totalMs = minutes * 60_000L
        _sleepTimerState.value = SleepTimerState(remainingMs = totalMs, stopAfterCurrentTrack = false)
        emitMessage("Sleep timer set for $minutes min")
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalMs
            while (isActive && remaining > 0L) {
                delay(1000L)
                remaining = (remaining - 1000L).coerceAtLeast(0L)
                _sleepTimerState.value = SleepTimerState(remainingMs = remaining, stopAfterCurrentTrack = false)
            }
            if (isActive) {
                _sleepTimerState.value = SleepTimerState()
                musicController.pausePlayback()
                emitMessage("Sleep timer ended — playback paused")
            }
        }
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        _sleepTimerState.value = SleepTimerState(remainingMs = null, stopAfterCurrentTrack = true)
        emitMessage("Playback will pause after this track")
    }

    fun cancelSleepTimer(silent: Boolean = false) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerState.value = SleepTimerState()
        if (!silent) {
            emitMessage("Sleep timer turned off")
        }
    }

    fun setPlaybackSpeed(speed: Float, silent: Boolean = false) {
        val clamped = ((speed * 20f).toInt() / 20f).coerceIn(0.5f, 2.0f)
        PlaybackSettingsBridge.update(getApplication()) { it.copy(playbackSpeed = clamped) }
        musicController.setPlaybackSpeed(clamped)
        if (!silent) {
            val formatted = String.format(java.util.Locale.US, "%.2fx", clamped).removeSuffix("0").replace(".x", ".0x")
            emitMessage("Playback speed $formatted")
        }
    }

    fun openSettings() {
        _isSettingsOpen.value = true
    }

    fun closeSettings() {
        _isSettingsOpen.value = false
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        PlaybackSettingsBridge.update(getApplication()) { it.copy(crossfadeEnabled = enabled) }
    }

    fun setCrossfadeDurationSec(seconds: Int) {
        val clamped = seconds.coerceIn(0, 12)
        PlaybackSettingsBridge.update(getApplication()) {
            it.copy(
                crossfadeDurationSec = clamped,
                crossfadeEnabled = if (clamped == 0) false else it.crossfadeEnabled
            )
        }
    }

    fun setSkipSilenceEnabled(enabled: Boolean) {
        PlaybackSettingsBridge.update(getApplication()) { it.copy(skipSilenceEnabled = enabled) }
        emitMessage(if (enabled) "Skip silence enabled" else "Skip silence off")
    }

    fun setLockScreenControlsEnabled(enabled: Boolean) {
        PlaybackSettingsBridge.update(getApplication()) { it.copy(lockScreenControlsEnabled = enabled) }
        emitMessage(if (enabled) "Lock screen controls enabled" else "Lock screen controls disabled")
    }

    fun setTtPodLockScreenEnabled(enabled: Boolean) {
        PlaybackSettingsBridge.update(getApplication()) { it.copy(ttPodLockScreenEnabled = enabled) }
        emitMessage(if (enabled) "TTPod Lock Screen Player enabled" else "TTPod Lock Screen Player off")
    }

    fun setDontAllowDuplicateSongs(enabled: Boolean) {
        PlaybackSettingsBridge.update(getApplication()) { it.copy(dontAllowDuplicateSongs = enabled) }
    }

    fun setTabVisible(tab: SamsungMusicTab, visible: Boolean) {
        val currentHidden = settings.value.hiddenTabs
        if (!visible) {
            val remainingVisible = SamsungMusicTab.entries.count { it.name !in currentHidden && it != tab }
            if (remainingVisible < 1) {
                emitMessage("At least one tab must remain visible")
                return
            }
        }
        val nextHidden = if (visible) currentHidden - tab.name else currentHidden + tab.name
        PlaybackSettingsBridge.update(getApplication()) { it.copy(hiddenTabs = nextHidden) }
        ensureSelectedTabVisible()
    }

    fun hasCustomCover(track: MusicTrack): Boolean =
        CustomCoverManager.hasCustomCover(track, _customCoverOverrides.value)

    fun saveCustomCover(pickedImageUri: Uri, track: MusicTrack, applyToAlbum: Boolean = true) {
        viewModelScope.launch {
            val savedUri = coverManager.saveCustomCover(pickedImageUri, track, applyToAlbum)
            if (savedUri != null) {
                val updatedOverrides = withContext(Dispatchers.IO) { coverManager.loadCoverOverrides() }
                _customCoverOverrides.value = updatedOverrides
                val updatedTracks = withContext(Dispatchers.Default) {
                    applyCoverOverrides(_rawScannedTracks.value, updatedOverrides)
                }
                musicController.updateTrackCatalog(updatedTracks)
                refreshActiveDetailCovers(updatedTracks)
                emitMessage(if (applyToAlbum && CustomCoverManager.albumKeyIfSpecific(track) != null) {
                    "Updated album cover locally"
                } else {
                    "Updated track cover locally"
                })
            } else {
                emitMessage("Could not load selected image")
            }
        }
    }

    fun resetCustomCover(track: MusicTrack, clearAlbum: Boolean = true) {
        viewModelScope.launch {
            val cleared = coverManager.clearCustomCover(track, clearAlbum)
            if (cleared) {
                val updatedOverrides = withContext(Dispatchers.IO) { coverManager.loadCoverOverrides() }
                _customCoverOverrides.value = updatedOverrides
                val updatedTracks = withContext(Dispatchers.Default) {
                    applyCoverOverrides(_rawScannedTracks.value, updatedOverrides)
                }
                musicController.updateTrackCatalog(updatedTracks)
                refreshActiveDetailCovers(updatedTracks)
                emitMessage("Restored original cover artwork")
            }
        }
    }

    private fun refreshActiveDetailCovers(updatedTracks: List<MusicTrack>) {
        val detail = _activeLibraryDetail.value ?: return
        val mapById = updatedTracks.associateBy { it.id }
        val refreshed = detail.tracks.map { mapById[it.id] ?: it }
        _activeLibraryDetail.value = detail.copy(tracks = refreshed)
    }

    fun setTrackAsSystemSound(
        track: MusicTrack,
        type: SetAsType,
        onResult: (SetAsResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = TrackMetadataHelper.setTrackAsSystemSound(getApplication(), track, type)
            if (result is SetAsResult.Success) {
                emitMessage(result.message)
            }
            onResult(result)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        themePrefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        emitMessage("Theme: ${mode.label}")
    }

    private fun loadSavedThemeMode(): AppThemeMode {
        val raw = themePrefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)
        return runCatching { AppThemeMode.valueOf(raw ?: AppThemeMode.SYSTEM.name) }
            .getOrDefault(AppThemeMode.SYSTEM)
    }

    fun setFullPlayerExpanded(expanded: Boolean) {
        _isFullPlayerExpanded.value = expanded
    }

    fun openEqualizer() {
        _isEqualizerOpen.value = true
    }

    fun closeEqualizer() {
        _isEqualizerOpen.value = false
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        AudioEqualizerManager.setEnabled(enabled)
    }

    fun selectEqualizerPreset(presetName: String) {
        AudioEqualizerManager.selectPreset(presetName)
    }

    fun setEqualizerBandLevel(bandIndex: Int, levelMb: Int) {
        AudioEqualizerManager.setBandLevel(bandIndex, levelMb)
    }

    fun setBassBoostStrength(strength: Int) {
        AudioEqualizerManager.setBassBoostStrength(strength)
    }

    fun resetEqualizer() {
        AudioEqualizerManager.resetToFlat()
        emitMessage("Equalizer reset to Normal")
    }

    // Playback operations — never disturb Mini/Full gesture state unnecessarily
    fun playTrackList(tracks: List<MusicTrack>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) {
            emitMessage("No tracks available to play")
            return
        }
        musicController.playTracks(tracks, startIndex, shuffle)
    }

    fun playSingleTrackInLibrary(track: MusicTrack, contextList: List<MusicTrack> = allTracks.value) {
        val list = if (contextList.isNotEmpty()) contextList else listOf(track)
        val idx = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        musicController.playTracks(list, idx, shuffle = false)
    }

    fun addPlayNext(track: MusicTrack) {
        val addedNew = musicController.addPlayNext(track)
        if (addedNew) {
            emitMessage("Queued next: ${track.title}")
        } else {
            emitMessage("Moved \"${track.title}\" up next (duplicates prevented)")
        }
    }

    // Favourites
    fun toggleFavourite(track: MusicTrack) {
        viewModelScope.launch {
            val isNowFav = repository.toggleFavourite(track.contentUri.toString())
            emitMessage(if (isNowFav) "Added to Favourites" else "Removed from Favourites")
        }
    }

    // Local Playlists (Phase 4)
    fun createPlaylist(name: String, initialTrack: MusicTrack? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val newId = repository.createPlaylist(trimmed)
            if (initialTrack != null) {
                repository.addTrackToPlaylist(newId, initialTrack.contentUri.toString())
                emitMessage("Created \"$trimmed\" with ${initialTrack.title}")
            } else {
                emitMessage("Created playlist \"$trimmed\"")
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, trimmed)
            emitMessage("Renamed playlist to \"$trimmed\"")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            if (_selectedPlaylistId.value == playlistId) {
                _selectedPlaylistId.value = null
            }
            repository.deletePlaylist(playlistId)
            emitMessage("Playlist deleted")
        }
    }

    fun addTrackToPlaylist(playlistId: Long, playlistName: String, track: MusicTrack) {
        viewModelScope.launch {
            val added = repository.addTrackToPlaylist(playlistId, track.contentUri.toString())
            if (added) {
                emitMessage("Added to \"$playlistName\"")
            } else {
                emitMessage("Already in \"$playlistName\"")
            }
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, track: MusicTrack) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, track.contentUri.toString())
            emitMessage("Removed \"${track.title}\"")
        }
    }

    fun moveTrackInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            repository.moveTrackInPlaylist(playlistId, fromIndex, toIndex)
        }
    }

    // Phase 1 QA Checklist
    fun cycleQaStatus(item: QaCheckEntity) {
        val current = runCatching { QaStatus.valueOf(item.status) }.getOrDefault(QaStatus.UNTESTED)
        val next = when (current) {
            QaStatus.UNTESTED -> QaStatus.PASSED
            QaStatus.PASSED -> QaStatus.FAILED
            QaStatus.FAILED -> QaStatus.UNTESTED
        }
        viewModelScope.launch {
            repository.updateQaStatus(item.id, next)
        }
    }

    fun setQaStatus(itemId: String, status: QaStatus) {
        viewModelScope.launch {
            repository.updateQaStatus(itemId, status)
        }
    }

    fun saveQaNotes(itemId: String, notes: String) {
        viewModelScope.launch {
            repository.updateQaNotes(itemId, notes.trim())
            emitMessage("Saved QA note")
        }
    }

    fun resetQaChecklist() {
        viewModelScope.launch {
            repository.resetQaChecklist()
            emitMessage("QA checklist reset")
        }
    }

    fun runRapidSkipStressTest() {
        musicController.runRapidSkipStressTest { summary ->
            emitMessage(summary)
        }
    }

    private fun emitMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    override fun onCleared() {
        sleepTimerJob?.cancel()
        musicController.release()
        super.onCleared()
    }

    companion object {
        private const val THEME_PREFS_NAME = "acdc_theme_prefs"
        private const val KEY_THEME_MODE = "app_theme_mode"
    }
}
