package io.github.lutin11.launchermodular.data

import android.content.Context
import androidx.core.content.edit

/*
 * Whether the Markdown tutorial has already been shown. Moved from
 * ui/Markdown.kt so the data layer can hold it (audit P1-2).
 */
class MarkdownTutorialStore(context: Context) {

    private val preferences =
        context.getSharedPreferences("launcher_markdown_help", Context.MODE_PRIVATE)

    fun hasSeen(): Boolean = preferences.getBoolean("seen", false)

    fun markSeen() {
        preferences.edit { putBoolean("seen", true) }
    }
}
