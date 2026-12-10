package io.github.lutin11.launchermodular.data

import android.content.Context
import androidx.core.content.edit

data class CalendarSettings(
    val limitDays: Int = 31,
    val allCalendars: Boolean = true,
    val selectedIds: Set<Long> = emptySet()
)

class CalendarSettingsStore(context: Context) {
    private val preferences =
        context.getSharedPreferences("launcher_calendar", Context.MODE_PRIVATE)

    fun load(): CalendarSettings = CalendarSettings(
        limitDays = preferences.getInt("limit_days", 31).coerceIn(1, 366),
        allCalendars = preferences.getBoolean("all_calendars", true),
        selectedIds = preferences.getStringSet("selected_ids", emptySet())
            .orEmpty()
            .mapNotNull { it.toLongOrNull() }
            .toSet()
    )

    fun save(settings: CalendarSettings) {
        preferences.edit {
            putInt("limit_days", settings.limitDays)
            putBoolean("all_calendars", settings.allCalendars)
            putStringSet("selected_ids", settings.selectedIds.map { it.toString() }.toSet())
        }
    }
}
