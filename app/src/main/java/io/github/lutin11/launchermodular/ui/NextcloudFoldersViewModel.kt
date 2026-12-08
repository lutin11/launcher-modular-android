package io.github.lutin11.launchermodular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.AppContainer
import io.github.lutin11.launchermodular.data.DavEntry
import io.github.lutin11.launchermodular.data.FoldersCacheKey
import io.github.lutin11.launchermodular.data.NextcloudAccount
import io.github.lutin11.launchermodular.data.NextcloudFoldersRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * State and actions of the Nextcloud folders page (audit P1-2 migration,
 * shared account + listing cache pattern).
 *
 * The listing rules are the ones the composable held: an unconfigured
 * account never queries, a cached listing is shown without touching the
 * network unless the refresh forces it, a failed query keeps the entries on
 * screen and only shows the error, a navigation clears the listing and the
 * selection, saving settings clears the whole cache only when the account
 * or the starting folder actually changed. The page's start-up effect that
 * triggers a load still observes the state from the composable, so the
 * trigger order is unchanged. `showSettings` stays page-local, and the
 * share intent is fired from the page's own helper (the chooser already
 * carries its task flag).
 */
class NextcloudFoldersViewModel(
    application: Application,
    private val pageId: String,
    private val repository: NextcloudFoldersRepository
) : AndroidViewModel(application) {

    data class UiState(
        val account: NextcloudAccount = NextcloudAccount(),
        val basePath: String = "/",
        val currentPath: String = "/",
        val history: List<String> = emptyList(),
        val entries: List<DavEntry> = emptyList(),
        val selected: Set<String> = emptySet(),
        val loading: Boolean = false,
        val error: String? = null,
        val downloadMessage: String? = null,
        val downloading: Boolean = false
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        val account = repository.loadAccount()
        val basePath = repository.loadBasePath(pageId)
        _state.value = UiState(
            account = account,
            basePath = basePath,
            currentPath = basePath,
            entries = repository.listCached(
                pageId,
                cacheKeyOf(account, basePath),
                basePath
            ) ?: emptyList()
        )
    }

    private fun cacheKeyOf(
        account: NextcloudAccount,
        basePath: String
    ) = FoldersCacheKey(account.url, account.user, basePath)

    /** Shows the cached listing when there is one; [force] always queries. */
    fun load(path: String, force: Boolean = false) {
        val current = _state.value
        if (!current.account.configured)
            return
        if (!force) {
            val stored = repository.listCached(
                pageId,
                cacheKeyOf(current.account, current.basePath),
                path
            )
            if (stored != null) {
                _state.value = current.copy(entries = stored, error = null)
                return
            }
        }
        val account = current.account
        val basePath = current.basePath
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            val result = repository.list(account, basePath, path)
            if (result.failure == null) {
                repository.putCached(
                    pageId,
                    cacheKeyOf(account, basePath),
                    path,
                    result.entries
                )
            }
            val state = _state.value
            _state.value = if (result.failure == null) {
                state.copy(loading = false, entries = result.entries)
            } else {
                state.copy(
                    loading = false,
                    error = foldersErrorMessage(
                        getApplication(),
                        result.failure,
                        result.httpCode
                    )
                )
            }
        }
    }

    /** The refresh button: drop the selection and the download note first. */
    fun refresh() {
        _state.value = _state.value.copy(selected = emptySet(), downloadMessage = null)
        load(_state.value.currentPath, force = true)
    }

    fun openFolder(entry: DavEntry) {
        if (!entry.isFolder)
            return
        val current = _state.value
        _state.value = current.copy(
            history = current.history + current.currentPath,
            entries = emptyList(),
            error = null,
            currentPath = entry.path,
            selected = emptySet()
        )
    }

    fun goBack() {
        val current = _state.value
        if (current.history.isEmpty())
            return
        _state.value = current.copy(
            entries = emptyList(),
            error = null,
            currentPath = current.history.last(),
            history = current.history.dropLast(1),
            selected = emptySet()
        )
    }

    fun toggleSelected(path: String) {
        val current = _state.value
        _state.value = current.copy(
            selected = if (current.selected.contains(path))
                current.selected - path
            else
                current.selected + path
        )
    }

    fun saveSettings(updatedAccount: NextcloudAccount, updatedBasePath: String) {
        val current = _state.value
        repository.saveAccount(updatedAccount)
        repository.saveBasePath(pageId, updatedBasePath)
        if (updatedAccount != current.account || updatedBasePath != current.basePath)
            repository.clearCache(pageId)
        _state.value = current.copy(
            account = updatedAccount,
            basePath = updatedBasePath,
            currentPath = updatedBasePath,
            history = emptyList(),
            entries = emptyList(),
            selected = emptySet(),
            error = null
        )
    }

    /** Zips one folder, then hands the archive to the share sheet. */
    fun downloadFolder(entry: DavEntry) {
        val current = _state.value
        if (!entry.isFolder || current.downloading || !current.account.configured)
            return
        val application = getApplication<Application>()
        _state.value = current.copy(
            downloading = true,
            downloadMessage = application.getString(R.string.folders_downloading)
        )
        viewModelScope.launch {
            val target = repository.downloadFolderZip(
                current.account,
                current.basePath,
                entry
            )
            _state.value = if (target != null) {
                val shared = shareFiles(application, listOf(target))
                _state.value.copy(
                    downloading = false,
                    downloadMessage = if (shared)
                        null
                    else
                        application.getString(R.string.folders_share_failed)
                )
            } else {
                _state.value.copy(
                    downloading = false,
                    downloadMessage = application.getString(R.string.folders_download_failed)
                )
            }
        }
    }

    /** Downloads every selected file at once, then shares them together. */
    fun downloadSelected() {
        val current = _state.value
        val chosen = current.entries.filter {
            current.selected.contains(it.path) && !it.isFolder
        }
        if (chosen.isEmpty() || !current.account.configured)
            return
        val application = getApplication<Application>()
        _state.value = current.copy(
            downloading = true,
            downloadMessage = application.getString(R.string.folders_downloading)
        )
        viewModelScope.launch {
            val files = repository.downloadFiles(
                current.account,
                current.basePath,
                chosen
            )
            val message = if (files.first.isNotEmpty()) {
                val shared = shareFiles(application, files.first)
                when {
                    !shared -> application.getString(R.string.folders_share_failed)
                    files.second -> application.getString(R.string.folders_download_failed)
                    else -> null
                }
            } else {
                application.getString(R.string.folders_download_failed)
            }
            _state.value = _state.value.copy(downloading = false, downloadMessage = message)
        }
    }

    companion object {
        fun factory(container: AppContainer, pageId: String) = viewModelFactory {
            initializer {
                NextcloudFoldersViewModel(
                    container.application,
                    pageId,
                    container.nextcloudFoldersRepository
                )
            }
        }
    }
}
