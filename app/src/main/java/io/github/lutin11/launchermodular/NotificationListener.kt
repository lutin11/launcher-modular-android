package io.github.lutin11.launchermodular

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class NotificationEntry(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postedAt: Long
)

/**
 * Receives the notifications posted on the device through the listener
 * service, keeps the most recent ones and persists them so the Home widget is
 * not empty after a restart. The user must grant notification access in the
 * system settings first.
 *
 * The container holds the one instance (audit P1-2, pattern C): the listener
 * service reaches it through [LauncherApplication], the Home page through
 * `appContainer(context)`, so both share the same list.
 */
class NotificationFeed(context: Context) {

    private val appContext = context.applicationContext

    private val _items = MutableStateFlow<List<NotificationEntry>>(emptyList())
    val items: StateFlow<List<NotificationEntry>> = _items.asStateFlow()

    private var loaded = false

    fun ensureLoaded() {
        if (loaded)
            return
        loaded = true
        val preferences = preferences()
        val raw = preferences.getString(ITEMS_KEY, null) ?: return
        _items.value = runCatching { parse(raw) }.getOrDefault(emptyList())
    }

    fun record(notification: StatusBarNotification) {
        val posted = notification.notification ?: return
        val extras = posted.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)
            )?.toString().orEmpty()
        if (title.isBlank() && text.isBlank())
            return
        val key = notification.key ?: "${notification.packageName}:${notification.id}"
        val entry = NotificationEntry(
            key = key,
            packageName = notification.packageName,
            appLabel = appLabel(notification.packageName),
            title = title.ifBlank { appLabel(notification.packageName) },
            text = text,
            postedAt = notification.postTime
        )
        val updated = (listOf(entry) + _items.value.filterNot { it.key == key })
            .take(MAX_ITEMS)
        _items.value = updated
        persist(updated)
    }

    fun remove(key: String?) {
        if (key == null)
            return
        val updated = _items.value.filterNot { it.key == key }
        if (updated.size == _items.value.size)
            return
        _items.value = updated
        persist(updated)
    }

    fun clear() {
        _items.value = emptyList()
        persist(emptyList())
    }

    private fun appLabel(packageName: String): String =
        runCatching {
            val info = appContext.packageManager.getApplicationInfo(packageName, 0)
            appContext.packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)

    private fun preferences() =
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun persist(entries: List<NotificationEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("key", entry.key)
                    .put("package", entry.packageName)
                    .put("label", entry.appLabel)
                    .put("title", entry.title)
                    .put("text", entry.text)
                    .put("posted", entry.postedAt)
            )
        }
        preferences().edit { putString(ITEMS_KEY, array.toString()) }
    }

    private fun parse(raw: String): List<NotificationEntry> {
        val array = JSONArray(raw)
        val result = mutableListOf<NotificationEntry>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val key = item.optString("key")
            if (key.isBlank())
                continue
            result.add(
                NotificationEntry(
                    key = key,
                    packageName = item.optString("package"),
                    appLabel = item.optString("label"),
                    title = item.optString("title"),
                    text = item.optString("text"),
                    postedAt = item.optLong("posted", 0L)
                )
            )
        }
        return result
    }

    companion object {

        private const val PREFS = "launcher_notifications"
        private const val ITEMS_KEY = "items"
        private const val MAX_ITEMS = 20

        fun isAccessGranted(context: Context): Boolean {
            val expected =
                ComponentName(context, LauncherNotificationListener::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            return enabled.split(':').any {
                ComponentName.unflattenFromString(it) == expected
            }
        }

        fun openSettings(context: Context) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (error: Exception) {
                AppLog.warn("Notifications", error)
            }
        }
    }
}

class LauncherNotificationListener : NotificationListenerService() {

    private val feed: NotificationFeed
        get() = (application as LauncherApplication).container.notificationFeed

    override fun onListenerConnected() {
        feed.ensureLoaded()
        activeNotifications?.forEach { notification ->
            if (!notification.isOngoing)
                feed.record(notification)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.isOngoing)
            return
        val flags = sbn.notification?.flags ?: 0
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0)
            return
        feed.record(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        feed.remove(sbn.key)
    }
}
