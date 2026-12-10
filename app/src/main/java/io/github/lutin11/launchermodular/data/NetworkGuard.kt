package io.github.lutin11.launchermodular.data

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

/**
 * OkHttp follows redirects to another host by default and keeps the
 * Authorization header (an Authenticator would even answer the new host's
 * Basic challenge with the plaintext password). The authenticated clients of
 * the launcher talk to one server configured by the user, so a redirect away
 * from that host must never carry credentials: this guard follows redirects
 * only while the host is unchanged (the usual http to https upgrade of the
 * same server keeps working) and hands the 3xx response back to the caller
 * otherwise, which every caller already treats as a failure.
 *
 * Requires `followRedirects(false)` on the OkHttpClient so the internal
 * redirect following cannot bypass the guard.
 */
class SameHostRedirectGuard : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        var request = chain.request()
        repeat(MAX_HOPS) {
            val response = chain.proceed(request)
            if (!REDIRECT_CODES.contains(response.code))
                return response
            val location = response.header("Location")
            val next = location?.let { request.url.resolve(it) }
            if (next == null || !canFollow(request.url, next))
                return response
            response.close()
            request = if (response.code == 303)
                request.newBuilder().url(next).get().build()
            else
                request.newBuilder().url(next).build()
        }
        throw IOException("Too many redirects")
    }

    companion object {
        private const val MAX_HOPS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

        /**
         * Follow only redirects that stay on the configured server: same
         * host, never a downgrade out of https, and a port change only for
         * the usual http to https upgrade (Nextcloud sends one when TLS is
         * enabled). Anything else must not see the credentials.
         */
        private fun canFollow(from: okhttp3.HttpUrl, to: okhttp3.HttpUrl): Boolean {
            if (to.host != from.host)
                return false
            if (from.scheme == "https" && to.scheme != "https")
                return false
            val httpsUpgrade = from.scheme == "http" && to.scheme == "https"
            return httpsUpgrade || to.port == from.port
        }
    }
}
