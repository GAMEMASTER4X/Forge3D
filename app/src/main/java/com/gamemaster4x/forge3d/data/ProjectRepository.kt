package com.gamemaster4x.forge3d.data

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.SecureRandom
import java.util.UUID

data class ForgeProject(
    val id: String,
    val name: String,
    val updatedAt: Long,
    val objectCount: Int,
    val triCount: Int,
    val starterTypeId: Int = 0,
    val lastBackupAt: Long = 0L,
    val thumbnailPath: String? = null
)

class ProjectRepository(context: Context) {
    private val rootDir = File(context.filesDir, "forge3d_projects").apply { mkdirs() }
    private val metaFile = File(rootDir, "projects_meta.json")
    private val rng = SecureRandom()

    fun generateUniqueProjectName(): String {
        val existingNames = listProjects().map { it.name }.toSet()
        repeat(20) {
            val digits = buildString(10) {
                repeat(10) { append(rng.nextInt(10)) }
            }
            val candidate = "Project_$digits"
            if (candidate !in existingNames) return candidate
        }
        return "Project_${System.currentTimeMillis().toString().takeLast(10)}"
    }

    fun thumbnailFile(projectId: String): File = File(rootDir, "${projectId}_thumb.png")

    fun saveThumbnail(projectId: String, bitmap: Bitmap) {
        try {
            val targetW = 360
            val targetH = ((bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1)) * targetW).toInt().coerceIn(140, 260)
            val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
            FileOutputStream(thumbnailFile(projectId)).use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
            if (scaled !== bitmap) scaled.recycle()
        } catch (_: Throwable) {
            // Non-fatal thumbnail capture error
        }
    }

    fun listProjects(): List<ForgeProject> {
        if (!metaFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(metaFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val pid = o.getString("id")
                    val thumb = thumbnailFile(pid)
                    add(
                        ForgeProject(
                            id = pid,
                            name = o.getString("name"),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                            objectCount = o.optInt("objectCount", 1),
                            triCount = o.optInt("triCount", 12),
                            starterTypeId = o.optInt("starterTypeId", 0),
                            lastBackupAt = o.optLong("lastBackupAt", 0L),
                            thumbnailPath = if (thumb.exists()) thumb.absolutePath else null
                        )
                    )
                }
            }.sortedByDescending { it.updatedAt }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun saveMeta(projects: List<ForgeProject>) {
        val arr = JSONArray()
        projects.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("updatedAt", p.updatedAt)
                    put("objectCount", p.objectCount)
                    put("triCount", p.triCount)
                    put("starterTypeId", p.starterTypeId)
                    put("lastBackupAt", p.lastBackupAt)
                }
            )
        }
        metaFile.writeText(arr.toString(), Charsets.UTF_8)
    }

    private fun sceneFile(projectId: String): File = File(rootDir, "$projectId.f3d")

    fun createProject(
        name: String,
        starterTypeId: Int,
        f3dJson: String,
        objectCount: Int,
        triCount: Int
    ): ForgeProject {
        val cleanName = name.trim().ifEmpty { generateUniqueProjectName() }
        val project = ForgeProject(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            updatedAt = System.currentTimeMillis(),
            objectCount = objectCount,
            triCount = triCount,
            starterTypeId = starterTypeId
        )
        sceneFile(project.id).writeText(f3dJson, Charsets.UTF_8)
        val updated = listOf(project) + listProjects()
        saveMeta(updated)
        return project
    }

    fun saveProjectScene(projectId: String, f3dJson: String, objectCount: Int, triCount: Int) {
        sceneFile(projectId).writeText(f3dJson, Charsets.UTF_8)
        val updated = listProjects().map { p ->
            if (p.id == projectId) {
                p.copy(
                    updatedAt = System.currentTimeMillis(),
                    objectCount = objectCount,
                    triCount = triCount
                )
            } else p
        }
        saveMeta(updated)
    }

    fun renameProject(projectId: String, newName: String): ForgeProject? {
        val clean = newName.trim()
        if (clean.isEmpty()) return null
        var renamed: ForgeProject? = null
        val updated = listProjects().map { p ->
            if (p.id == projectId) {
                p.copy(name = clean, updatedAt = System.currentTimeMillis()).also { renamed = it }
            } else p
        }
        saveMeta(updated)
        return renamed
    }

    fun markBackedUp(projectId: String) {
        val updated = listProjects().map { p ->
            if (p.id == projectId) p.copy(lastBackupAt = System.currentTimeMillis()) else p
        }
        saveMeta(updated)
    }

    fun duplicateProject(projectId: String): ForgeProject? {
        val src = listProjects().firstOrNull { it.id == projectId } ?: return null
        val f3d = readProjectF3d(projectId) ?: return null
        val created = createProject(
            name = "${src.name}_copy",
            starterTypeId = src.starterTypeId,
            f3dJson = f3d,
            objectCount = src.objectCount,
            triCount = src.triCount
        )
        val srcThumb = thumbnailFile(projectId)
        if (srcThumb.exists()) {
            try { srcThumb.copyTo(thumbnailFile(created.id), overwrite = true) } catch (_: Throwable) {}
        }
        return created
    }

    fun deleteProject(projectId: String) {
        sceneFile(projectId).delete()
        thumbnailFile(projectId).delete()
        saveMeta(listProjects().filterNot { it.id == projectId })
    }

    fun readProjectF3d(projectId: String): String? {
        val f = sceneFile(projectId)
        return if (f.exists()) f.readText(Charsets.UTF_8) else null
    }
}
