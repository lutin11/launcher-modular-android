package io.github.lutin11.launchermodular.data

import android.content.Context

/**
 * Reads the single Storage Access Framework tree saved by the previous
 * folders page.
 *
 * Kept only for the one-time migration to [MediaRootsStore]: the folders page
 * now stores a list of roots and nothing writes here anymore.
 */
class FoldersStore(context: Context) {
    private val preferences =
        context.getSharedPreferences("launcher_folders", Context.MODE_PRIVATE)

    /**
     * Returns the tree URI of the previous configuration.
     *
     * @return the persisted tree URI, or null when the page was never set
     */
    fun treeUri(): String? = preferences.getString("tree_uri", null)
}
