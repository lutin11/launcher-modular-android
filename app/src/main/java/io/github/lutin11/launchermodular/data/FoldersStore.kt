package io.github.lutin11.launchermodular.data

import android.content.Context
import androidx.core.content.edit

class FoldersStore(context: Context) {
    private val preferences =
        context.getSharedPreferences("launcher_folders", Context.MODE_PRIVATE)

    fun treeUri(): String? = preferences.getString("tree_uri", null)

    fun saveTree(uri: String) {
        preferences.edit { putString("tree_uri", uri) }
    }

    fun clearTree() {
        preferences.edit { remove("tree_uri") }
    }
}
