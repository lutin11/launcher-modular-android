package io.github.lutin11.launchermodular.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exports and restores every `launcher_*` preference file as one JSON
 * document, so a user can move the whole configuration between installs.
 *
 * The document keeps the SharedPreferences types instead of flattening
 * everything to strings: booleans, integers, longs, floats, strings and
 * string sets are written back with their original type. When a key is
 * missing or carries an unknown type, [restore] fails before touching any
 * preference, so a partial backup is never applied.
 *
 * The file includes account passwords and API keys. The settings screen
 * warns the user before exporting it.
 */
class SettingsBackup(context: Context) {

    private val context = context.applicationContext

    /** Number of preference files and entries read by [inspect] or [restore]. */
    data class Snapshot(val files: Int, val entries: Int)

    /**
     * Serialises every known preference file.
     *
     * @return a pretty-printed JSON document with the format marker and the
     *     version.
     */
    fun export(): String {
        val files = JSONObject()
        preferenceNames().forEach { name ->
            val entries = JSONObject()
            context.getSharedPreferences(name, Context.MODE_PRIVATE)
                .all
                .forEach { (key, value) ->
                    entries.put(key, encode(value))
                }
            files.put(name, entries)
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("files", files)
            .toString(2)
    }

    /**
     * Validates [json] without writing anything.
     *
     * @throws IllegalArgumentException when the document is not a launcher
     *     backup of a supported version, or contains an unknown preference
     *     file or value type.
     */
    fun inspect(json: String): Snapshot {
        val parsed = parse(json)
        return Snapshot(parsed.size, parsed.values.sumOf { it.size })
    }

    /**
     * Replaces the preferences present in [json] with the saved values.
     * Files absent from the document are left untouched.
     *
     * @throws IllegalArgumentException when the document is invalid; in that
     *     case no preference has been written.
     */
    fun restore(json: String): Snapshot {
        val parsed = parse(json)
        parsed.forEach { (name, entries) ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit {
                clear()
                entries.forEach { (key, stored) -> stored.write(this, key) }
            }
        }
        return Snapshot(parsed.size, parsed.values.sumOf { it.size })
    }

    private fun parse(json: String): Map<String, Map<String, StoredValue>> {
        val root = runCatching { JSONObject(json) }
            .getOrElse { throw IllegalArgumentException("invalid JSON", it) }
        require(root.optString("format") == FORMAT) { "unknown format" }
        require(root.optInt("version") == VERSION) { "unknown version" }
        val files = root.optJSONObject("files")
            ?: throw IllegalArgumentException("missing files")

        val parsed = linkedMapOf<String, Map<String, StoredValue>>()
        files.keys().forEach { name ->
            require(PREF_NAME.matches(name)) { "unknown preference file: $name" }
            val entries = files.optJSONObject(name)
                ?: throw IllegalArgumentException("invalid file: $name")
            val values = linkedMapOf<String, StoredValue>()
            entries.keys().forEach { key ->
                val value = entries.optJSONObject(key)
                    ?: throw IllegalArgumentException("invalid value: $key")
                values[key] = decode(value)
            }
            parsed[name] = values
        }
        return parsed
    }

    private fun encode(value: Any?): JSONObject = when (value) {
        is Boolean -> JSONObject().put("type", "boolean").put("value", value)
        is Int -> JSONObject().put("type", "int").put("value", value)
        is Long -> JSONObject().put("type", "long").put("value", value)
        is Float -> JSONObject().put("type", "float").put("value", value.toDouble())
        is String -> JSONObject().put("type", "string").put("value", value)
        is Set<*> -> JSONObject()
            .put("type", "string_set")
            .put("value", JSONArray(value.map { it.toString() }))
        else -> throw IllegalArgumentException("unsupported preference type")
    }

    private fun decode(entry: JSONObject): StoredValue = try {
        val type = entry.getString("type")
        when (type) {
            "boolean" -> StoredValue(type, entry.getBoolean("value"))
            "int" -> StoredValue(type, entry.getInt("value"))
            "long" -> StoredValue(type, entry.getLong("value"))
            "float" -> StoredValue(type, entry.getDouble("value").toFloat())
            "string" -> StoredValue(type, entry.getString("value"))
            "string_set" -> {
                val array = entry.getJSONArray("value")
                val values = (0 until array.length()).map { array.getString(it) }.toSet()
                StoredValue(type, values)
            }
            else -> throw IllegalArgumentException("unknown type: $type")
        }
    } catch (error: Exception) {
        throw IllegalArgumentException("invalid value", error)
    }

    /**
     * Lists the preference files created by the application. Reading the
     * directory instead of a hand-maintained list keeps future pages in the
     * backup automatically.
     */
    private fun preferenceNames(): List<String> =
        File(context.dataDir, "shared_prefs")
            .listFiles()
            .orEmpty()
            .map { it.name.removeSuffix(".xml") }
            .filter { PREF_NAME.matches(it) }
            .sorted()

    private data class StoredValue(val type: String, val value: Any) {

        /** Writes this value into [editor] under [key]. */
        fun write(editor: SharedPreferences.Editor, key: String) {
            when (type) {
                "boolean" -> editor.putBoolean(key, value as Boolean)
                "int" -> editor.putInt(key, value as Int)
                "long" -> editor.putLong(key, value as Long)
                "float" -> editor.putFloat(key, value as Float)
                "string" -> editor.putString(key, value as String)
                "string_set" -> editor.putStringSet(
                    key,
                    (value as Set<*>).map { it.toString() }.toSet()
                )
                else -> throw IllegalArgumentException("unknown type: $type")
            }
        }
    }

    private companion object {
        const val FORMAT = "launchermodular.settings"
        const val VERSION = 1
        val PREF_NAME = Regex("launcher_[a-z0-9_]+")
    }
}
