package io.github.lutin11.launchermodular

import android.util.Log

/**
 * Single funnel for the errors the app swallows on purpose (audit P3-10).
 *
 * Most failures degrade quietly by design: a damaged store reads back
 * empty, a failed request maps to a typed failure, the weather widget
 * disappears. The throwable itself vanishes, which leaves no trace of
 * why. A debug build logs it here and nowhere else: no Timber, and no
 * release-time logging because a message can carry user data (an OkHttp
 * message embeds the URL, which embeds the Nextcloud user name).
 */
object AppLog {

    /** Logs [error] with [tag] on debug builds only; never throws. */
    fun warn(tag: String, error: Throwable) {
        if (BuildConfig.DEBUG)
            Log.w(tag, error)
    }
}
