package io.github.lutin11.launchermodular.data

import android.app.Application
import android.content.Context
import io.github.lutin11.launchermodular.LauncherApplication
import io.github.lutin11.launchermodular.NotificationFeed
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Manual dependency container, reached through
 * [io.github.lutin11.launchermodular.LauncherApplication].
 *
 * Screens used to build their own stores and OkHttp clients inside the
 * composition (audit P1-2). A migrated page instead takes a ViewModel wired
 * from this container: one store instance, one client per service, a
 * repository a JVM test can construct. Every entry is lazy, so pages that
 * still build their store locally cost nothing at startup.
 *
 * Every store, client and cache of the app lives here, reached through
 * [LauncherApplication]: one instance each, a repository a JVM test can
 * construct. No screen builds its store in the composition anymore, and no
 * global mutable object is left: the page display cache and the
 * notification feed, the last two (audit pattern C), are entries here.
 */
class AppContainer(val application: Application) {

    val todoStore: TodoStore by lazy { TodoStore(application) }

    val notesStore: NotesStore by lazy { NotesStore(application) }

    val notesSyncSettingsStore: NotesSyncSettingsStore by lazy {
        NotesSyncSettingsStore(application)
    }

    val markdownTutorialStore: MarkdownTutorialStore by lazy {
        MarkdownTutorialStore(application)
    }

    val notesRepository: NotesRepository by lazy {
        NotesRepository(notesStore, notesSyncSettingsStore, markdownTutorialStore)
    }

    val kodiStore: KodiStore by lazy { KodiStore(application) }

    val kodiRepository: KodiRepository by lazy { KodiRepository(kodiStore) }

    val tvheadendStore: TvheadendStore by lazy { TvheadendStore(application) }

    val tvheadendCache: TvheadendCache by lazy { TvheadendCache() }

    val tvheadendRepository: TvheadendRepository by lazy {
        TvheadendRepository(tvheadendStore, tvheadendCache)
    }

    val nextcloudAccountStore: NextcloudAccountStore by lazy {
        NextcloudAccountStore(application)
    }

    val pageConfigStore: PageConfigStore by lazy { PageConfigStore(application) }

    val nextcloudFoldersCache: NextcloudFoldersCache by lazy {
        NextcloudFoldersCache(application)
    }

    val nextcloudFoldersRepository: NextcloudFoldersRepository by lazy {
        NextcloudFoldersRepository(
            nextcloudAccountStore,
            pageConfigStore,
            nextcloudFoldersCache,
            File(application.cacheDir, "nextcloud-downloads")
        )
    }

    val nextcloudCalendarCache: NextcloudCalendarCache by lazy {
        NextcloudCalendarCache(application)
    }

    val nextcloudCalendarRepository: NextcloudCalendarRepository by lazy {
        NextcloudCalendarRepository(
            pageConfigStore,
            nextcloudAccountStore,
            nextcloudCalendarCache
        )
    }

    val pageRepository: PageRepository by lazy { PageRepository(application) }

    val releaseNotesStore: ReleaseNotesStore by lazy {
        ReleaseNotesStore(application)
    }

    val onboardingStore: OnboardingStore by lazy { OnboardingStore(application) }

    val wallpaperStore: WallpaperStore by lazy { WallpaperStore(application) }

    val pageCache: PageCache by lazy { PageCache() }

    val mediaRootsStore: MediaRootsStore by lazy { MediaRootsStore(application) }

    val notificationFeed: NotificationFeed by lazy {
        NotificationFeed(application)
    }

    val clockSettingsStore: ClockSettingsStore by lazy {
        ClockSettingsStore(application)
    }

    val calendarSettingsStore: CalendarSettingsStore by lazy {
        CalendarSettingsStore(application)
    }

    val tvGuideRepository: TvGuideRepository by lazy {
        TvGuideRepository(application)
    }

    val rssStore: RssStore by lazy { RssStore(application) }

    /** Client of the feed page; the builder is the one the composable used. */
    val rssClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    val rssRepository: RssRepository by lazy { RssRepository(rssStore, rssClient) }
}

/** Container of the running application, from any [Context]. */
fun appContainer(context: Context): AppContainer =
    (context.applicationContext as LauncherApplication).container
