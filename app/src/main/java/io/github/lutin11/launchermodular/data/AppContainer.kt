package io.github.lutin11.launchermodular.data

import android.app.Application
import android.content.Context
import io.github.lutin11.launchermodular.LauncherApplication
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
 * Migration state (the `remember { Store(context) }` list must shrink at
 * every lot): the pages and the small local stores (folders, clock,
 * calendar) are all wired here now, the guide and Nextcloud caches
 * included; `LauncherApp` still builds its own stores, and `PageCache`
 * and `NotificationFeed` (pattern C of the audit) follow with it.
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

    val foldersStore: FoldersStore by lazy { FoldersStore(application) }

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
