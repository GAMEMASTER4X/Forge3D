package com.gamemaster4x.forge3d.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

data class PluginSetting(
    val key: String,
    val label: String,
    val type: String, // "slider" or "toggle"
    val value: Float,
    val min: Float = 0f,
    val max: Float = 100f,
    val unit: String = ""
)

data class InstalledPlugin(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val iconPath: String?,
    val enabled: Boolean,
    val settings: List<PluginSetting>
)

/**
 * Offline .F3P / .ZIP Plugin Repository for Forge3D.
 * Reads standard manifest.json + icon.png from plugin packs and persists
 * enabled states & setting values cleanly in local storage.
 */
class PluginRepository(context: Context) {
    private val pluginsDir = File(context.filesDir, "forge3d_plugins").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("forge3d_plugins_prefs", Context.MODE_PRIVATE)

    fun listPlugins(): List<InstalledPlugin> {
        val dirs = pluginsDir.listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.sortedBy { it.name.lowercase() }.mapNotNull { dir ->
            readPluginFromDir(dir)
        }
    }

    private fun readPluginFromDir(dir: File): InstalledPlugin? {
        val manifestFile = File(dir, "manifest.json")
        if (!manifestFile.exists()) return null
        return try {
            val json = JSONObject(manifestFile.readText(Charsets.UTF_8))
            val id = dir.name
            val name = json.optString("name", id).ifBlank { id }
            val version = json.optString("version", "1.0").ifBlank { "1.0" }
            val author = json.optString("author", "Community").ifBlank { "Community" }
            val desc = json.optString("description", "")
            val iconFile = File(dir, "icon.png")
            val iconPath = if (iconFile.exists() && iconFile.length() > 0L) iconFile.absolutePath else null
            val enabled = prefs.getBoolean("enabled_$id", true)

            val settings = mutableListOf<PluginSetting>()
            val arr: JSONArray? = json.optJSONArray("settings")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    val key = s.optString("key", "opt_$i")
                    val label = s.optString("label", key)
                    val type = s.optString("type", "slider").lowercase()
                    val min = s.optDouble("min", 0.0).toFloat()
                    val max = s.optDouble("max", 100.0).toFloat().coerceAtLeast(min + 1f)
                    val defVal = s.optDouble("default", if (type == "toggle") 1.0 else ((min + max) * 0.5)).toFloat()
                    val unit = s.optString("unit", "")
                    val savedVal = prefs.getFloat("setting_${id}_$key", defVal).coerceIn(min, max)
                    settings.add(PluginSetting(key, label, type, savedVal, min, max, unit))
                }
            }

            InstalledPlugin(
                id = id,
                name = name,
                version = version,
                author = author,
                description = desc,
                iconPath = iconPath,
                enabled = enabled,
                settings = settings
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun installPluginFromStream(inputStream: InputStream, fallbackName: String): Result<InstalledPlugin> {
        return try {
            var manifestBytes: ByteArray? = null
            var iconBytes: ByteArray? = null

            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val lower = entry.name.substringAfterLast('/').lowercase()
                        if (lower == "manifest.json" || lower == "plugin.json") {
                            manifestBytes = zis.readBytes()
                        } else if (lower == "icon.png" || lower == "logo.png") {
                            iconBytes = zis.readBytes()
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val rawManifest = manifestBytes
                ?: return Result.failure(IllegalArgumentException("No manifest.json found inside .f3p/.zip"))

            val json = JSONObject(String(rawManifest, Charsets.UTF_8))
            val rawId = json.optString("id", "").ifBlank {
                json.optString("name", fallbackName)
            }
            val safeId = rawId.lowercase()
                .replace(Regex("[^a-z0-9_\\-]"), "_")
                .trim('_')
                .ifBlank { "plugin_${System.currentTimeMillis()}" }

            val targetDir = File(pluginsDir, safeId).apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }
            File(targetDir, "manifest.json").writeBytes(rawManifest)
            iconBytes?.let { bytes ->
                if (bytes.isNotEmpty()) {
                    File(targetDir, "icon.png").writeBytes(bytes)
                }
            }
            prefs.edit().putBoolean("enabled_$safeId", true).apply()

            val installed = readPluginFromDir(targetDir)
                ?: return Result.failure(IllegalStateException("Invalid manifest.json format"))
            Result.success(installed)
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    fun setEnabled(id: String, enabled: Boolean) {
        prefs.edit().putBoolean("enabled_$id", enabled).apply()
    }

    fun updateSetting(id: String, key: String, value: Float) {
        prefs.edit().putFloat("setting_${id}_$key", value).apply()
    }

    fun uninstallPlugin(id: String) {
        val dir = File(pluginsDir, id)
        if (dir.exists()) dir.deleteRecursively()
        val editor = prefs.edit()
        editor.remove("enabled_$id")
        prefs.all.keys.filter { it.startsWith("setting_${id}_") }.forEach { editor.remove(it) }
        editor.apply()
    }
}
