package io.github.lutin11.launchermodular.data

import android.app.Application
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.lutin11.launchermodular.AppLog
import io.github.lutin11.launchermodular.R
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class AudioItem(
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val folder: String,
    val displayName: String
)

data class SavedPlaylist(
    val name: String,
    val tracks: List<AudioItem>
)

enum class RepeatMode { NONE, ONE, ALL }

/**
 * A folder the music page may browse, with its display label.
 *
 * @property key stable key of the configured root, used for equality
 * @property directory absolute folder on the device
 * @property label volume and path shown to the user
 */
data class MusicRoot(val key: String, val directory: File, val label: String)

/**
 * One folder row of the music page.
 *
 * @property path absolute path opened when the row is tapped
 * @property label text shown on the row
 */
data class MusicFolder(val path: String, val label: String)

/**
 * Stores named playlists in the app-private preferences, as a JSON array.
 * Saving a playlist with an existing name replaces it, like the former
 * INSERT OR REPLACE used by the QML version.
 */
class PlaylistStore(context: Context) {

    private val preferences = context.applicationContext
        .getSharedPreferences("launcher_playlists", Context.MODE_PRIVATE)

    fun loadAll(): List<SavedPlaylist> {
        val raw = preferences.getString("playlists", null) ?: return emptyList()
        return runCatching { parse(raw) }.getOrDefault(emptyList())
    }

    fun save(name: String, tracks: List<AudioItem>) {
        val cleaned = name.trim().take(MAX_NAME_LENGTH)
        if (cleaned.isEmpty() || tracks.isEmpty())
            return
        val playlists = loadAll().toMutableList()
        playlists.removeAll { it.name == cleaned }
        playlists.add(SavedPlaylist(cleaned, tracks))
        persist(playlists.sortedBy { it.name.lowercase(Locale.ROOT) })
    }

    fun delete(name: String) {
        persist(loadAll().filterNot { it.name == name })
    }

    private fun persist(playlists: List<SavedPlaylist>) {
        val array = JSONArray()
        playlists.forEach { playlist ->
            val tracks = JSONArray()
            playlist.tracks.forEach { track ->
                tracks.put(
                    JSONObject()
                        .put("uri", track.uri.toString())
                        .put("title", track.title)
                        .put("artist", track.artist)
                        .put("album", track.album)
                        .put("duration", track.duration)
                        .put("folder", track.folder)
                        .put("display_name", track.displayName)
                )
            }
            array.put(JSONObject().put("name", playlist.name).put("tracks", tracks))
        }
        preferences.edit { putString("playlists", array.toString()) }
    }

    private fun parse(raw: String): List<SavedPlaylist> {
        val array = JSONArray(raw)
        val result = mutableListOf<SavedPlaylist>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val name = item.optString("name").trim()
            if (name.isEmpty())
                continue
            val tracksArray = item.optJSONArray("tracks") ?: JSONArray()
            val tracks = mutableListOf<AudioItem>()
            for (trackIndex in 0 until tracksArray.length()) {
                val track = tracksArray.optJSONObject(trackIndex) ?: continue
                val uri = track.optString("uri")
                if (uri.isEmpty())
                    continue
                tracks.add(
                    AudioItem(
                        uri = uri.toUri(),
                        title = track.optString("title"),
                        artist = track.optString("artist"),
                        album = track.optString("album"),
                        duration = track.optLong("duration"),
                        folder = track.optString("folder"),
                        displayName = track.optString("display_name")
                    )
                )
            }
            result.add(SavedPlaylist(name, tracks))
        }
        return result.sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    companion object {
        const val MAX_NAME_LENGTH = 25
    }
}

/**
 * Audio container/codec extensions listed by the Music page. Everything the
 * platform MediaPlayer decodes on the supported API levels; no MediaStore
 * indexing is required, so any format the device can decode is reachable.
 */
private val AUDIO_EXTENSIONS = setOf(
    "mp3", "ogg", "oga", "opus", "flac", "m4a", "m4b", "aac", "wav", "weba"
)

fun isAudioFileName(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase(Locale.ROOT) in AUDIO_EXTENSIONS

/**
 * Resolves the configured [MediaRoot] entries to folder paths.
 *
 * The volume and the relative path are mapped through the real mount points,
 * so an SD card added under Android 9 and an SD card exposed by MediaStore
 * from Android 10 both resolve to the same folder.
 *
 * @param context context used to read the volume labels and mount points
 * @param roots configured roots, possibly empty
 * @return browsable roots in configured order; a root on an unmounted volume
 *     is skipped
 */
internal fun musicRoots(context: Context, roots: List<MediaRoot>): List<MusicRoot> {
    val internalLabel = context.getString(R.string.media_volume_internal)
    return musicRoots(roots, legacyVolumeRoots(context)) { volume ->
        if (volume == PRIMARY_VOLUME)
            internalLabel
        else
            mediaVolumeLabel(context, volume) ?: volume
    }
}

/**
 * Pure variant of [musicRoots] used by the tests with explicit mount points.
 *
 * @param roots configured roots
 * @param mounts volume identifier to absolute mount point
 * @param volumeLabel readable label of a volume identifier
 * @return resolvable roots in configured order
 */
internal fun musicRoots(
    roots: List<MediaRoot>,
    mounts: Map<String, String>,
    volumeLabel: (String) -> String = { it }
): List<MusicRoot> = roots.mapNotNull { root ->
    val volume = normalizeVolume(root.volume)
    val mount = mounts[volume] ?: return@mapNotNull null
    val base = File(mount)
    val directory = if (root.path.isBlank()) base else File(base, root.path)
    val label = volumeLabel(volume)
    MusicRoot(
        key = root.key,
        directory = directory,
        label = if (root.path.isBlank()) label else "$label · ${root.path}"
    )
}

fun relativeFolderOf(file: File, root: File): String {
    val directory = file.absolutePath.trimEnd('/')
    val base = root.absolutePath.trimEnd('/')
    return when {
        directory == base -> ""
        directory.startsWith("$base/") -> normalizeFolder(directory.substring(base.length + 1))
        else -> ""
    }
}

private fun normalizeFolder(path: String): String =
    path.replace('\\', '/')
        .split('/')
        .filter { it.isNotEmpty() }
        .joinToString("/")

/**
 * Lists one directory of the Music tree: sub-directories first (hidden ones
 * excluded), then the audio files, each described from its embedded tags with
 * a fallback to the file name. Runs off the main thread. A directory that
 * cannot be listed raises an error instead of looking empty.
 */
fun readFileDirectory(directory: File, root: File): Pair<List<File>, List<AudioItem>> {
    val entries = directory.listFiles()
        ?: throw IllegalStateException("cannot list ${directory.path}")
    val folders = entries
        .filter { it.isDirectory && !it.name.startsWith(".") }
        .sortedBy { it.name.lowercase(Locale.ROOT) }
    val tracks = entries
        .filter { it.isFile && !it.name.startsWith(".") && isAudioFileName(it.name) }
        .map { audioItemFromFile(it, root) }
        .sortedBy { it.title.lowercase(Locale.ROOT) }
    return folders to tracks
}

/**
 * Searches the whole Music tree for files whose name matches the query,
 * whatever the depth. Matching is on the file name (reading the tags of the
 * entire tree for every keystroke would be too slow). Runs off the main
 * thread; results are capped so a huge library cannot stall the page.
 */
fun searchAudioFiles(root: File, query: String, limit: Int = 200): List<AudioItem> {
    val needle = query.trim().lowercase(Locale.ROOT)
    if (needle.isEmpty())
        return emptyList()
    val matches = mutableListOf<AudioItem>()
    val pending = ArrayDeque<File>()
    pending.addLast(root)
    while (pending.isNotEmpty() && matches.size < limit) {
        val entries = pending.removeLast().listFiles() ?: continue
        entries.forEach { entry ->
            when {
                entry.isDirectory && !entry.name.startsWith(".") -> pending.addLast(entry)
                entry.isFile && !entry.name.startsWith(".") && isAudioFileName(entry.name) -> {
                    if (entry.name.lowercase(Locale.ROOT).contains(needle))
                        matches.add(audioItemFromFile(entry, root))
                }
            }
        }
    }
    return matches.sortedBy { it.title.lowercase(Locale.ROOT) }
}

private fun audioItemFromFile(file: File, root: File): AudioItem {
    var title = file.name.substringBeforeLast('.')
    var artist = ""
    var album = ""
    var durationMs = 0L
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.absolutePath)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?.let { title = it }
        artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
        album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
        durationMs = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
            ?: 0L
    } catch (error: Exception) {
        // Un média illisible garde simplement ses valeurs par défaut.
        AppLog.warn("Music", error)
    }
    try {
        retriever.release()
    } catch (error: Exception) {
        AppLog.warn("Music", error)
    }
    return AudioItem(
        uri = Uri.fromFile(file),
        title = title,
        artist = artist,
        album = album,
        duration = durationMs,
        folder = relativeFolderOf(file.parentFile ?: root, root),
        displayName = file.name
    )
}

/**
 * Playback state and directory browsing state. The view model is scoped to
 * the activity so the current track keeps playing when the user swipes to
 * another launcher page.
 */
class MusicViewModel(application: Application) : AndroidViewModel(application) {

    var folders by mutableStateOf<List<MusicFolder>>(emptyList())
        private set
    var tracks by mutableStateOf<List<AudioItem>>(emptyList())
        private set
    var roots by mutableStateOf<List<MusicRoot>>(emptyList())
        private set
    private var configuredRoots: List<MediaRoot> = emptyList()
    var loading by mutableStateOf(false)
        private set
    var loadFailed by mutableStateOf(false)
        private set
    var currentFolder by mutableStateOf("")
        private set
    var searching by mutableStateOf(false)
        private set
    var searchResults by mutableStateOf<List<AudioItem>>(emptyList())
        private set
    var playlist by mutableStateOf<List<AudioItem>>(emptyList())
        private set
    var currentIndex by mutableIntStateOf(-1)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var position by mutableLongStateOf(0L)
        private set
    var duration by mutableLongStateOf(0L)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeatMode by mutableStateOf(RepeatMode.NONE)
        private set
    var savedPlaylists by mutableStateOf<List<SavedPlaylist>>(emptyList())
        private set

    private val store = PlaylistStore(application)
    private var player: MediaPlayer? = null
    private var hasLoaded = false
    private var loadToken = 0
    private var searchJob: Job? = null
    private val history = mutableListOf<Int>()
    private var historyPosition = -1

    init {
        savedPlaylists = store.loadAll()
    }

    /**
     * Applies the configured roots and reloads the browsing state.
     *
     * A root whose volume is unmounted, or whose folder no longer exists, is
     * skipped. Changing the roots goes back to the top-level list so the
     * page never keeps a folder that is no longer configured.
     *
     * @param roots roots saved by the page; an empty list clears the page
     * @param force reload even when the roots did not change
     */
    fun setRoots(roots: List<MediaRoot>, force: Boolean = false) {
        if (!force && roots == configuredRoots)
            return
        configuredRoots = roots
        this.roots = musicRoots(getApplication(), roots)
            .filter { it.directory.isDirectory }
        currentFolder = ""
        hasLoaded = false
        loadDirectory(force = true)
    }

    fun loadDirectory(force: Boolean = false) {
        if (!force && (loading || hasLoaded))
            return
        // A forced reload may supersede a listing still running on the old
        // roots; only the newest one is allowed to publish its result.
        val token = ++loadToken
        loading = true
        loadFailed = false
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { listCurrentFolder() }
            }
            if (token != loadToken)
                return@launch
            loading = false
            result.onSuccess { listing ->
                folders = listing.first
                tracks = listing.second
                hasLoaded = true
            }.onFailure {
                loadFailed = true
            }
        }
    }

    private fun listCurrentFolder(): Pair<List<MusicFolder>, List<AudioItem>> {
        if (currentFolder.isEmpty()) {
            val list = roots.map {
                MusicFolder(it.directory.absolutePath, it.label)
            }
            return list to emptyList()
        }
        val root = rootOf(currentFolder)
            ?: throw IllegalStateException("folder outside the configured roots")
        val listing = readFileDirectory(File(currentFolder), root.directory)
        return listing.first.map { MusicFolder(it.absolutePath, it.name) } to
            listing.second
    }

    /**
     * Returns the label of the current location: the root label followed by
     * the relative folder, or an empty string at the top-level list.
     */
    val currentLocation: String
        get() {
            if (currentFolder.isEmpty())
                return ""
            val root = rootOf(currentFolder) ?: return currentFolder
            val relative = currentFolder
                .removePrefix(root.directory.absolutePath.trimEnd('/'))
                .trim('/')
            return if (relative.isEmpty()) root.label else "${root.label} · $relative"
        }

    private fun rootOf(path: String): MusicRoot? {
        val clean = path.trimEnd('/')
        // Roots may be nested: the innermost one owns the folder.
        return roots
            .filter { root ->
                val base = root.directory.absolutePath.trimEnd('/')
                clean == base || clean.startsWith("$base/")
            }
            .maxByOrNull { it.directory.absolutePath.length }
    }

    fun enterFolder(path: String) {
        currentFolder = path
        loadDirectory(force = true)
    }

    fun goUp() {
        if (currentFolder.isEmpty())
            return
        val root = rootOf(currentFolder)
        val parent = File(currentFolder).parentFile
        currentFolder = when {
            root == null -> ""
            currentFolder.trimEnd('/') == root.directory.absolutePath.trimEnd('/') -> ""
            parent == null -> ""
            else -> parent.absolutePath
        }
        loadDirectory(force = true)
    }

    fun search(query: String) {
        val needle = query.trim()
        searchJob?.cancel()
        if (needle.isEmpty()) {
            searching = false
            searchResults = emptyList()
            return
        }
        searching = true
        searchJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    roots
                        .flatMap { searchAudioFiles(it.directory, needle) }
                        .distinctBy { it.uri }
                        .sortedBy { it.title.lowercase(Locale.ROOT) }
                }
            }
            searching = false
            result.onSuccess { found ->
                searchResults = found
            }.onFailure {
                searchResults = emptyList()
            }
        }
    }

    fun isSelected(item: AudioItem): Boolean =
        playlist.any { it.uri == item.uri }

    fun toggleSelection(item: AudioItem) {
        if (isSelected(item))
            removeFromPlaylist(item)
        else
            addToPlaylist(item)
    }

    fun addToPlaylist(item: AudioItem) {
        if (isSelected(item))
            return
        playlist = playlist + item
        if (currentIndex == -1)
            loadTrack(playlist.lastIndex, autoPlay = false)
    }

    fun removeFromPlaylist(item: AudioItem) {
        val index = playlist.indexOfFirst { it.uri == item.uri }
        if (index >= 0)
            removeAt(index)
    }

    private fun removeAt(index: Int) {
        if (index !in playlist.indices)
            return
        val wasPlaying = isPlaying
        val removingCurrent = index == currentIndex
        val updated = playlist.toMutableList().apply { removeAt(index) }
        playlist = updated
        if (updated.isEmpty()) {
            stopPlayback()
            return
        }
        if (removingCurrent) {
            val next = index.coerceAtMost(updated.lastIndex)
            loadTrack(next, autoPlay = wasPlaying)
        } else if (index < currentIndex) {
            currentIndex--
        }
    }

    fun selectAll(items: List<AudioItem>) {
        val known = playlist.mapTo(mutableSetOf()) { it.uri }
        val added = items.filter { known.add(it.uri) }
        if (added.isEmpty())
            return
        playlist = playlist + added
        if (currentIndex == -1)
            loadTrack(0, autoPlay = false)
    }

    fun deselectAll(items: List<AudioItem>) {
        val selected = items.mapTo(mutableSetOf()) { it.uri }
        val indices = playlist.indices
            .filter { playlist[it].uri in selected }
            .sortedDescending()
        indices.forEach { removeAt(it) }
    }

    fun playTrack(item: AudioItem) {
        val index = playlist.indexOfFirst { it.uri == item.uri }
        if (index >= 0) {
            if (index == currentIndex && player != null) {
                if (isPlaying) pause() else resume()
            } else {
                loadTrack(index, autoPlay = true)
            }
        } else {
            playlist = playlist + item
            loadTrack(playlist.lastIndex, autoPlay = true)
        }
    }

    /**
     * Plays a track with the visible list (current folder or search results)
     * as the queue. A track already in the queue keeps it and just toggles.
     */
    fun playFrom(items: List<AudioItem>, item: AudioItem) {
        if (isSelected(item)) {
            playTrack(item)
            return
        }
        val index = items.indexOfFirst { it.uri == item.uri }
        if (index >= 0)
            playAll(items, autoPlay = true, startIndex = index)
    }

    fun playAll(items: List<AudioItem>, autoPlay: Boolean = false, startIndex: Int = 0) {
        if (items.isEmpty())
            return
        stopPlayback()
        playlist = items
        val start = if (shuffle) items.indices.random() else startIndex.coerceIn(0, items.lastIndex)
        loadTrack(start, autoPlay)
    }

    fun togglePlayPause() {
        if (isPlaying)
            pause()
        else
            startPlayback()
    }

    fun pause() {
        try {
            player?.pause()
        } catch (error: Exception) {
            AppLog.warn("Music", error)
        }
        isPlaying = false
    }

    fun resume() {
        val current = player
        if (current != null) {
            try {
                current.start()
                isPlaying = true
            } catch (error: Exception) {
                AppLog.warn("Music", error)
                isPlaying = false
            }
        } else if (currentIndex >= 0) {
            loadTrack(currentIndex, autoPlay = true, record = false)
        } else {
            startPlayback()
        }
    }

    fun startPlayback() {
        if (playlist.isEmpty())
            return
        if (currentIndex in playlist.indices && player != null) {
            resume()
        } else {
            val start = if (shuffle) playlist.indices.random() else 0
            loadTrack(start, autoPlay = true)
        }
    }

    fun stopPlayback() {
        releasePlayer()
        currentIndex = -1
        history.clear()
        historyPosition = -1
    }

    fun clearPlaylist() {
        stopPlayback()
        playlist = emptyList()
    }

    fun next() {
        if (playlist.isEmpty())
            return
        if (shuffle) {
            if (historyPosition < history.lastIndex) {
                historyPosition++
                loadTrack(history[historyPosition], autoPlay = true, record = false)
                return
            }
            val random = randomIndex()
            if (random >= 0) {
                loadTrack(random, autoPlay = true)
            } else if (repeatMode == RepeatMode.ALL && currentIndex >= 0) {
                loadTrack(currentIndex, autoPlay = true, record = false)
            }
        } else if (currentIndex < playlist.lastIndex) {
            loadTrack(currentIndex + 1, autoPlay = true)
        } else if (repeatMode == RepeatMode.ALL) {
            loadTrack(0, autoPlay = true)
        }
    }

    fun previous() {
        if (playlist.isEmpty())
            return
        if (shuffle) {
            if (historyPosition > 0) {
                historyPosition--
                loadTrack(history[historyPosition], autoPlay = true, record = false)
            }
        } else if (currentIndex > 0) {
            loadTrack(currentIndex - 1, autoPlay = true)
        }
    }

    fun toggleShuffle() {
        shuffle = !shuffle
        history.clear()
        historyPosition = -1
        if (shuffle && currentIndex >= 0) {
            history.add(currentIndex)
            historyPosition = 0
        }
    }

    fun toggleRepeat() {
        repeatMode = when (repeatMode) {
            RepeatMode.NONE -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.NONE
        }
    }

    fun refreshPosition() {
        val current = player ?: return
        if (!isPlaying)
            return
        position = runCatching { current.currentPosition.toLong() }.getOrDefault(position)
        duration = runCatching { current.duration.toLong() }.getOrDefault(duration)
    }

    fun seekTo(milliseconds: Long) {
        val current = player ?: return
        val target = milliseconds.coerceIn(0L, duration.coerceAtLeast(0L))
        try {
            current.seekTo(target.toInt())
        } catch (error: Exception) {
            AppLog.warn("Music", error)
        }
        position = target
    }

    fun saveCurrentPlaylist(name: String): Boolean {
        if (playlist.isEmpty() || name.isBlank())
            return false
        store.save(name, playlist)
        savedPlaylists = store.loadAll()
        return true
    }

    fun deletePlaylist(name: String) {
        store.delete(name)
        savedPlaylists = store.loadAll()
    }

    fun loadSavedPlaylist(saved: SavedPlaylist) {
        playAll(saved.tracks, autoPlay = true)
    }

    private fun loadTrack(index: Int, autoPlay: Boolean, record: Boolean = true) {
        val item = playlist.getOrNull(index) ?: return
        releasePlayer()
        val mediaPlayer = runCatching {
            MediaPlayer.create(getApplication(), item.uri)
        }.getOrNull()
        currentIndex = index
        position = 0
        duration = item.duration
        if (mediaPlayer == null) {
            isPlaying = false
            return
        }
        mediaPlayer.setOnCompletionListener { onCompleted() }
        mediaPlayer.setOnErrorListener { _, _, _ ->
            isPlaying = false
            true
        }
        player = mediaPlayer
        duration = runCatching { mediaPlayer.duration.toLong() }
            .getOrDefault(item.duration)
        if (record)
            recordHistory(index)
        if (autoPlay) {
            try {
                mediaPlayer.start()
                isPlaying = true
            } catch (error: Exception) {
                AppLog.warn("Music", error)
                isPlaying = false
            }
        } else {
            isPlaying = false
        }
    }

    private fun releasePlayer() {
        try {
            player?.release()
        } catch (error: Exception) {
            AppLog.warn("Music", error)
        }
        player = null
        isPlaying = false
        position = 0
        duration = 0
    }

    private fun onCompleted() {
        if (repeatMode == RepeatMode.ONE) {
            try {
                player?.seekTo(0)
                player?.start()
                isPlaying = true
            } catch (error: Exception) {
                AppLog.warn("Music", error)
                isPlaying = false
            }
            return
        }
        advance()
    }

    private fun advance() {
        if (playlist.isEmpty()) {
            stopPlayback()
            return
        }
        if (shuffle) {
            if (historyPosition < history.lastIndex) {
                historyPosition++
                loadTrack(history[historyPosition], autoPlay = true, record = false)
                return
            }
            val random = randomIndex()
            if (random >= 0) {
                loadTrack(random, autoPlay = true)
            } else if (repeatMode == RepeatMode.ALL && currentIndex >= 0) {
                loadTrack(currentIndex, autoPlay = true, record = false)
            } else {
                stopPlayback()
            }
        } else if (currentIndex < playlist.lastIndex) {
            loadTrack(currentIndex + 1, autoPlay = true)
        } else if (repeatMode == RepeatMode.ALL) {
            loadTrack(0, autoPlay = true)
        } else {
            stopPlayback()
        }
    }

    private fun randomIndex(): Int {
        if (playlist.size <= 1)
            return -1
        var candidate: Int
        do {
            candidate = playlist.indices.random()
        } while (candidate == currentIndex)
        return candidate
    }

    private fun recordHistory(index: Int) {
        if (!shuffle)
            return
        if (historyPosition >= 0 && history.getOrNull(historyPosition) == index)
            return
        if (historyPosition < history.lastIndex && history.getOrNull(historyPosition + 1) == index) {
            historyPosition++
            return
        }
        while (history.size > historyPosition + 1)
            history.removeAt(history.lastIndex)
        history.add(index)
        historyPosition = history.lastIndex
    }

    override fun onCleared() {
        releasePlayer()
    }
}
