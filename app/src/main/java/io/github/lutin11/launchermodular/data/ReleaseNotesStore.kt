package io.github.lutin11.launchermodular.data

import android.content.Context
import androidx.core.content.edit

class ReleaseNotesStore(context: Context) {

    private val preferences =
        context.getSharedPreferences("launcher_release_notes", Context.MODE_PRIVATE)

    fun lastSeen(): String? = preferences.getString("last_seen_version", null)

    fun markSeen(version: String) {
        preferences.edit { putString("last_seen_version", version) }
    }
}
