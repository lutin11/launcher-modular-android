package io.github.lutin11.launchermodular.data

import io.github.lutin11.launchermodular.AppLog
import java.io.File
import java.io.IOException

/// Supprime [this] en journalisant un échec réel.
///
/// `File.delete()` ne lève pas d'exception : il retourne faux quand le
/// fichier ne peut pas être supprimé. Un fichier déjà absent n'est pas une
/// erreur ; les autres échecs sont tracés en debug via [AppLog].
///
/// @param tag tag du journal
/// @return vrai quand le fichier n'existe plus à la fin de l'appel
internal fun File.deleteLogged(tag: String): Boolean = try {
    if (!exists() || delete())
        true
    else {
        AppLog.warn(tag, IOException("Cannot delete $name"))
        false
    }
} catch (error: Exception) {
    AppLog.warn(tag, error)
    false
}
