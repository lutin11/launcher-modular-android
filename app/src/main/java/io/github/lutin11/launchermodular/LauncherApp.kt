package io.github.lutin11.launchermodular

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import io.github.lutin11.launchermodular.data.BackgroundMode
import io.github.lutin11.launchermodular.data.LauncherPage
import io.github.lutin11.launchermodular.data.PageType
import io.github.lutin11.launchermodular.data.blurWallpaper
import io.github.lutin11.launchermodular.data.decodeWallpaper
import io.github.lutin11.launchermodular.ui.CalendarPage
import io.github.lutin11.launchermodular.ui.ClockFullScreenOverlay
import io.github.lutin11.launchermodular.ui.ClockPage
import io.github.lutin11.launchermodular.ui.FoldersPage
import io.github.lutin11.launchermodular.ui.HomePage
import io.github.lutin11.launchermodular.ui.HomeSettingsScreen
import io.github.lutin11.launchermodular.ui.HomeViewModel
import io.github.lutin11.launchermodular.ui.KodiPage
import io.github.lutin11.launchermodular.ui.MusicPage
import io.github.lutin11.launchermodular.ui.NewFeaturesScreen
import io.github.lutin11.launchermodular.ui.NextcloudCalendarPage
import io.github.lutin11.launchermodular.ui.NextcloudFoldersPage
import io.github.lutin11.launchermodular.ui.OnboardingScreen
import io.github.lutin11.launchermodular.ui.PicturePage
import io.github.lutin11.launchermodular.ui.RssPage
import io.github.lutin11.launchermodular.ui.TodoPage
import io.github.lutin11.launchermodular.ui.TvGuidePage
import io.github.lutin11.launchermodular.ui.TvheadendPage
import io.github.lutin11.launchermodular.ui.VideosPage
import io.github.lutin11.launchermodular.ui.appVersionName
import io.github.lutin11.launchermodular.data.ClockSettings
import io.github.lutin11.launchermodular.data.appContainer
import io.github.lutin11.launchermodular.ui.AppDrawer
import io.github.lutin11.launchermodular.ui.ManagePagesDialog
import io.github.lutin11.launchermodular.ui.NotesPage
import io.github.lutin11.launchermodular.ui.pageIconRes
import io.github.lutin11.launchermodular.ui.pageTypeLabel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

@Composable
fun LauncherApp() {
    val context = LocalContext.current
    val container = appContainer(context)
    val repository = container.pageRepository
    val pages = remember {
        mutableStateListOf<LauncherPage>().apply { addAll(repository.loadPages()) }
    }

    val versionName = remember { appVersionName(context) }
    val releaseNotesStore = container.releaseNotesStore
    val onboardingStore = container.onboardingStore
    var onboardingCompleted by remember { mutableStateOf(onboardingStore.isCompleted()) }
    if (!onboardingCompleted) {
        val initialAccount = container.nextcloudAccountStore.load()
        OnboardingScreen(
            initialSelected = pages
                .map { it.type }
                .filter { it != PageType.HOME }
                .toSet(),
            initialAccount = initialAccount,
            onFinish = { selected, account ->
                val pageConfigs = container.pageConfigStore
                pages
                    .filter { it.type != PageType.HOME && it.type !in selected }
                    .forEach {
                        pageConfigs.remove(it.id)
                        appContainer(context).nextcloudCalendarCache.clear(it.id)
                    }

                val home = pages.firstOrNull { it.type == PageType.HOME }
                    ?: LauncherPage(UUID.randomUUID().toString(), PageType.HOME)
                val existing = pages
                    .filter { it.type != PageType.HOME }
                    .associateBy { it.type }
                val orderedExisting = pages
                    .map { it.type }
                    .filter { it != PageType.HOME && it in selected }
                    .distinct()
                val newTypes = PageType.values().filter {
                    it != PageType.HOME && it in selected && it !in orderedExisting
                }
                val updated = buildList {
                    add(home)
                    orderedExisting.forEach { type -> existing[type]?.let { add(it) } }
                    newTypes.forEach { add(LauncherPage(UUID.randomUUID().toString(), it)) }
                }
                pages.clear()
                pages.addAll(updated)
                repository.savePages(updated)
                repository.saveCurrentPage(0)
                account?.let { container.nextcloudAccountStore.save(it) }
                onboardingStore.complete()
                releaseNotesStore.markSeen(versionName)
                onboardingCompleted = true
            },
            onSkip = {
                repository.savePages(pages)
                onboardingStore.complete()
                releaseNotesStore.markSeen(versionName)
                onboardingCompleted = true
            }
        )
        return
    }

    var showNewFeatures by remember {
        mutableStateOf(releaseNotesStore.lastSeen() != versionName)
    }
    if (showNewFeatures) {
        NewFeaturesScreen(
            version = versionName,
            onClose = {
                releaseNotesStore.markSeen(versionName)
                showNewFeatures = false
            }
        )
        return
    }

    val initialPage = remember {
        repository.loadCurrentPage().coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { pages.size }
    )
    val scope = rememberCoroutineScope()

    val viewModel: LauncherViewModel = viewModel()
    val homeViewModel: HomeViewModel = viewModel()
    val apps by viewModel.apps.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        homeViewModel.refresh()
    }
    val requestPermissions: (Array<String>) -> Unit = { permissions ->
        permissionLauncher.launch(permissions)
    }

    val background by viewModel.background.collectAsState()
    val wallpaperPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (error: Exception) {
                AppLog.warn("Wallpaper", error)
            }
            viewModel.updateBackground(
                background.copy(
                    mode = BackgroundMode.IMAGE,
                    imageUri = uri.toString()
                )
            )
        }
    }
    val wallpaper by produceState<ImageBitmap?>(
        initialValue = null,
        background.mode,
        background.imageUri,
        background.blur
    ) {
        value = if (background.mode != BackgroundMode.IMAGE) {
            null
        } else {
            background.imageUri?.let { stored ->
                withContext(Dispatchers.IO) {
                    decodeWallpaper(context, stored.toUri())?.let { decoded ->
                        val blurred = blurWallpaper(decoded, background.blur)
                        if (blurred !== decoded)
                            decoded.recycle()
                        blurred.asImageBitmap()
                    }
                }
            }
        }
    }

    var showDrawer by rememberSaveable { mutableStateOf(false) }
    var showHomeSettings by rememberSaveable { mutableStateOf(false) }
    var clockFullScreenSettings by remember { mutableStateOf<ClockSettings?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var showManagePages by remember { mutableStateOf(false) }
    var pageToRemove by remember { mutableStateOf<LauncherPage?>(null) }
    // Adding the Notes page from the picker must not open its tutorial: the
    // page is shown behind the dialog, so wait for a later real visit.
    var justAddedNotesPageId by remember { mutableStateOf<String?>(null) }

    // Applications installed or removed while the launcher is in the
    // background appear when the user comes back.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
                homeViewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(pagerState.currentPage) {
        repository.saveCurrentPage(pagerState.currentPage)
        val currentId = pages.getOrNull(pagerState.currentPage)?.id
        if (currentId != justAddedNotesPageId)
            justAddedNotesPageId = null
    }
    LaunchedEffect(pages.size) {
        if (pages.isNotEmpty() && pagerState.currentPage > pages.lastIndex)
            pagerState.scrollToPage(pages.lastIndex)
    }

    fun addPage(type: PageType) {
        if (type == PageType.HOME && pages.any { it.type == PageType.HOME })
            return
        val page = LauncherPage(UUID.randomUUID().toString(), type)
        pages.add(page)
        repository.savePages(pages)
        if (type == PageType.NOTES)
            justAddedNotesPageId = page.id
        scope.launch { pagerState.animateScrollToPage(pages.lastIndex) }
    }

    fun movePage(from: Int, to: Int) {
        if (from == to || from !in pages.indices || to !in pages.indices)
            return
        val currentId = pages.getOrNull(pagerState.currentPage)?.id
        val moved = pages.removeAt(from)
        pages.add(to, moved)
        repository.savePages(pages)
        val target = pages.indexOfFirst { it.id == currentId }
        if (target >= 0)
            scope.launch { pagerState.scrollToPage(target) }
    }

    fun removePage(page: LauncherPage) {
        if (pages.size <= 1) {
            pageToRemove = null
            return
        }
        val index = pages.indexOf(page)
        pages.remove(page)
        container.pageConfigStore.remove(page.id)
        appContainer(context).nextcloudCalendarCache.clear(page.id)
        if (pages.isEmpty())
            pages.add(LauncherPage(UUID.randomUUID().toString(), PageType.HOME))
        repository.savePages(pages)
        pageToRemove = null
        scope.launch { pagerState.scrollToPage(index.coerceIn(0, pages.lastIndex)) }
    }

    BackHandler(enabled = showDrawer && !showHomeSettings) { showDrawer = false }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when (background.mode) {
            BackgroundMode.IMAGE -> {
                wallpaper?.let { bitmap ->
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = background.overlay))
                    )
                }
            }
            BackgroundMode.COLOR -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(background.color))
                )
            }
            BackgroundMode.NONE -> Unit
        }

        if (showHomeSettings) {
            HomeSettingsScreen(
                homeViewModel = homeViewModel,
                apps = apps,
                wallpaper = wallpaper,
                background = background,
                onChooseWallpaper = { wallpaperPicker.launch(arrayOf("image/*")) },
                onRemoveWallpaper = {
                    background.imageUri?.let { stored ->
                        try {
                            context.contentResolver.releasePersistableUriPermission(
                                stored.toUri(),
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (error: Exception) {
                            AppLog.warn("Wallpaper", error)
                        }
                    }
                    viewModel.updateBackground(
                        background.copy(
                            mode = BackgroundMode.NONE,
                            imageUri = null
                        )
                    )
                },
                onColorSelected = { color ->
                    viewModel.updateBackground(
                        background.copy(
                            mode = BackgroundMode.COLOR,
                            color = color
                        )
                    )
                },
                onOverlayChange = { value ->
                    viewModel.updateBackground(background.copy(overlay = value))
                },
                onBlurChange = { value ->
                    viewModel.updateBackground(background.copy(blur = value))
                },
                onResetBackground = {
                    background.imageUri?.let { stored ->
                        try {
                            context.contentResolver.releasePersistableUriPermission(
                                stored.toUri(),
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (error: Exception) {
                            AppLog.warn("Wallpaper", error)
                        }
                    }
                    viewModel.resetBackground()
                },
                onBack = { showHomeSettings = false },
                onReplayOnboarding = {
                    showHomeSettings = false
                    onboardingCompleted = false
                },
                onRequestPermissions = requestPermissions
            )
        } else if (showDrawer) {
            AppDrawer(
                apps = apps,
                loading = loading,
                query = query,
                onQueryChange = { query = it },
                onBack = { showDrawer = false }
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                            )
                        )
                ) { pageIndex ->
                    val page = pages.getOrNull(pageIndex)
                    if (page != null) {
                        key(page.id) {
                            PageContent(
                                page = page,
                                homeViewModel = homeViewModel,
                                apps = apps,
                                onOpenSettings = { showHomeSettings = true },
                                onRequestPermissions = requestPermissions,
                                onEnterClockFullScreen = { clockFullScreenSettings = it },
                                // Do not open the Notes tutorial while the
                                // page picker is covering the page, nor right
                                // after the page was added from it.
                                autoShowNotesHelp = page.type == PageType.NOTES &&
                                    pageIndex == pagerState.currentPage &&
                                    !showManagePages &&
                                    page.id != justAddedNotesPageId
                            )
                        }
                    }
                }
                LauncherBar(
                    pages = pages,
                    pagerState = pagerState,
                    onManagePages = { showManagePages = true }
                )
            }
        }

        clockFullScreenSettings?.let { settings ->
            ClockFullScreenOverlay(
                settings = settings,
                onClose = { clockFullScreenSettings = null }
            )
        }
    }

    if (showManagePages) {
        ManagePagesDialog(
            pages = pages,
            onMove = { from, to -> movePage(from, to) },
            onAdd = { type -> addPage(type) },
            onRemove = { page ->
                showManagePages = false
                pageToRemove = page
            },
            onDismiss = { showManagePages = false }
        )
    }
    pageToRemove?.let { page ->
        AlertDialog(
            onDismissRequest = { pageToRemove = null },
            title = { Text(stringResource(R.string.remove_page_title)) },
            text = { Text(stringResource(R.string.remove_page_text)) },
            confirmButton = {
                TextButton(onClick = { removePage(page) }) {
                    Text(stringResource(R.string.remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { pageToRemove = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun PageContent(
    page: LauncherPage,
    homeViewModel: HomeViewModel,
    apps: List<AppEntry>,
    onOpenSettings: () -> Unit,
    onRequestPermissions: (Array<String>) -> Unit,
    onEnterClockFullScreen: (ClockSettings) -> Unit,
    autoShowNotesHelp: Boolean
) {
    when (page.type) {
        PageType.HOME -> HomePage(
            homeViewModel = homeViewModel,
            apps = apps,
            onOpenSettings = onOpenSettings,
            onRequestPermissions = onRequestPermissions
        )
        PageType.CLOCK -> ClockPage(onEnterFullScreen = onEnterClockFullScreen)
        PageType.NOTES -> NotesPage(autoShowHelp = autoShowNotesHelp)
        PageType.NEXTCLOUD_FOLDERS -> NextcloudFoldersPage(page.id)
        PageType.TODO -> TodoPage()
        PageType.CALENDAR -> CalendarPage(onRequestPermissions)
        PageType.VIDEOS -> VideosPage(onRequestPermissions)
        PageType.PICTURE -> PicturePage(onRequestPermissions)
        PageType.MUSIC -> MusicPage(onRequestPermissions)
        PageType.RSS -> RssPage()
        PageType.FOLDERS -> FoldersPage()
        PageType.NEXTCLOUD_CALENDAR -> NextcloudCalendarPage(page.id)
        PageType.TV_GUIDE -> TvGuidePage()
        PageType.KODI -> KodiPage()
        PageType.TVHEADEND -> TvheadendPage()
    }
}

@Composable
private fun LauncherBar(
    pages: List<LauncherPage>,
    pagerState: PagerState,
    onManagePages: () -> Unit
) {
    val scope = rememberCoroutineScope()
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(48.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                pages.forEachIndexed { index, page ->
                    val selected = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                scope.launch { pagerState.scrollToPage(index) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(pageIconRes(page.type)),
                            contentDescription = pageTypeLabel(page.type),
                            tint = if (selected)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            IconButton(onClick = onManagePages) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.manage_pages)
                )
            }
            }
        }
    }
}

fun launchApp(context: Context, packageName: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        ?: Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(packageName)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (error: ActivityNotFoundException) {
        // The application disappeared between the refresh and the click.
        AppLog.warn("Launcher", error)
    }
}

internal fun openAppInfo(context: Context, packageName: String) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (error: ActivityNotFoundException) {
        // No system settings activity: nothing else to offer.
        AppLog.warn("Launcher", error)
    }
}

/** Unwraps the activity behind a Compose [Context]. */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
