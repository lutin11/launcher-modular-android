package io.github.lutin11.launchermodular

import android.app.Application
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.lutin11.launchermodular.data.BackgroundSettings
import io.github.lutin11.launchermodular.data.WallpaperStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppEntry(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap
)

/**
 * Loads the launchable applications once and keeps them across configuration
 * changes. The list is refreshed explicitly (M0: at creation).
 *
 * Owns the wallpaper background too (audit P2-6): the settings are read from
 * the preferences here, at creation, instead of inside the composition where
 * every entry to the pager re-read the disk synchronously.
 */
class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val wallpaperStore: WallpaperStore =
        (application as LauncherApplication).container.wallpaperStore

    private val _background = MutableStateFlow(wallpaperStore.load())
    val background: StateFlow<BackgroundSettings> = _background.asStateFlow()

    init {
        refresh()
    }

    /**
     * Replaces the background and persists it, as the composable did with
     * `remember` plus a direct `store.save`.
     *
     * @param settings full background set, produced with `copy`
     */
    fun updateBackground(settings: BackgroundSettings) {
        _background.value = settings
        wallpaperStore.save(settings)
    }

    /** Restores the default background in memory and in the preferences. */
    fun resetBackground() {
        wallpaperStore.reset()
        _background.value = BackgroundSettings.DEFAULT
    }

    fun refresh() {
        viewModelScope.launch {
            _loading.value = true
            _apps.value = withContext(Dispatchers.IO) { loadApplications() }
            _loading.value = false
        }
    }

    private fun loadApplications(): List<AppEntry> {
        val context = getApplication<Application>()
        val packageManager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, 0)
            .mapNotNull { resolveInfo ->
                val activityInfo = resolveInfo.activityInfo ?: return@mapNotNull null
                if (activityInfo.packageName == context.packageName)
                    return@mapNotNull null
                val label = activityInfo.loadLabel(packageManager).toString()
                val icon = activityInfo.loadIcon(packageManager)
                    .toBitmap(96, 96)
                    .asImageBitmap()
                AppEntry(activityInfo.packageName, label, icon)
            }
            .distinctBy { it.packageName }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }
}
