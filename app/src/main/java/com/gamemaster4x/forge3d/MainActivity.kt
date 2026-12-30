package com.gamemaster4x.forge3d

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gamemaster4x.forge3d.audio.ForgeSoundEngine
import com.gamemaster4x.forge3d.audio.UiSfx
import com.gamemaster4x.forge3d.data.ForgeProject
import com.gamemaster4x.forge3d.data.ModelImporter
import kotlin.math.abs
import com.gamemaster4x.forge3d.data.PluginRepository
import com.gamemaster4x.forge3d.data.ProjectRepository
import com.gamemaster4x.forge3d.ui.ForgeStudioScreen
import com.gamemaster4x.forge3d.ui.HomeScreen
import com.gamemaster4x.forge3d.ui.OrangePulseSplashOverlay
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private lateinit var repo: ProjectRepository
    private lateinit var pluginRepo: PluginRepository
    private var onPluginsChanged: (() -> Unit)? = null
    private var pendingExportData: String = ""
    private var pendingExportPngBytes: ByteArray? = null
    private var pendingBackupProjectId: String? = null
        private var pendingImportMode: String = "ADD_TO_SCENE"
    private var pendingImportProjectName: String = ""
    private var pendingPbrObjId: Int = -1
    private var pendingPbrSlotIdx: Int = 0
    private var pendingPbrMapType: Int = 0
    private var onPbrMapLoaded: ((String, Bitmap) -> Unit)? = null

    private var onProjectsChanged: (() -> Unit)? = null
    private var onSceneImported: ((ForgeProject?) -> Unit)? = null
    private var onPauseAutoSave: (() -> Unit)? = null

    override fun onPause() {
        onPauseAutoSave?.invoke()
        super.onPause()
    }

    override fun onDestroy() {
        ForgeSoundEngine.release()
        super.onDestroy()
    }

    private val saveDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { out ->
                    val png = pendingExportPngBytes
                    if (png != null) {
                        out.write(png)
                    } else {
                        out.write(pendingExportData.toByteArray(Charsets.UTF_8))
                    }
                }
                pendingBackupProjectId?.let { id ->
                    repo.markBackedUp(id)
                    onProjectsChanged?.invoke()
                }
                val wasPng = pendingExportPngBytes != null
                pendingExportPngBytes = null
                pendingBackupProjectId = null
                Toast.makeText(
                    this,
                    if (wasPng) "Rendered PNG saved!" else "Saved to storage successfully!",
                    Toast.LENGTH_SHORT
                ).show()
            } catch (e: Exception) {
                pendingExportPngBytes = null
                Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        } else {
            pendingExportPngBytes = null
        }
    }

    private val openDocLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            handleImportedUri(uri)
        }
    }

    // Phase 1.13.6 Part 2: Install .f3p / .zip Forge3D Plugin Packs
    private val pickPluginLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val fileName = resolveDisplayName(uri)
                contentResolver.openInputStream(uri)?.use { stream ->
                    val res = pluginRepo.installPluginFromStream(stream, fileName)
                    res.onSuccess { installed ->
                        ForgeSoundEngine.play(UiSfx.PRIMARY)
                        onPluginsChanged?.invoke()
                        Toast.makeText(
                            this,
                            "Installed ${installed.name} v${installed.version}!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { err ->
                        ForgeSoundEngine.play(UiSfx.CLOSE)
                        Toast.makeText(
                            this,
                            "Plugin install failed: ${err.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                ForgeSoundEngine.play(UiSfx.CLOSE)
                Toast.makeText(this, "Plugin error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Phase 1.13.5: Loads any gallery image directly into a PBR Material Texture Map slot (0..5)
    private val pickPbrMapLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val rawBmp = contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
                if (rawBmp == null) {
                    Toast.makeText(this, "Could not decode texture image.", Toast.LENGTH_SHORT).show()
                    return@registerForActivityResult
                }
                val maxDim = 1024
                val srcW = rawBmp.width.coerceAtLeast(1)
                val srcH = rawBmp.height.coerceAtLeast(1)
                val scale = minOf(1f, maxDim.toFloat() / max(srcW, srcH).toFloat())
                val dstW = (srcW * scale).roundToInt().coerceAtLeast(2)
                val dstH = (srcH * scale).roundToInt().coerceAtLeast(2)
                val scaled = if (dstW != srcW || dstH != srcH) {
                    Bitmap.createScaledBitmap(rawBmp, dstW, dstH, true)
                } else {
                    rawBmp
                }
                val argb = IntArray(dstW * dstH)
                scaled.getPixels(argb, 0, dstW, 0, 0, dstW, dstH)
                val rgba = ByteArray(dstW * dstH * 4)
                var j = 0
                for (i in argb.indices) {
                    val p = argb[i]
                    rgba[j++] = ((p ushr 16) and 0xFF).toByte()
                    rgba[j++] = ((p ushr 8) and 0xFF).toByte()
                    rgba[j++] = (p and 0xFF).toByte()
                    rgba[j++] = ((p ushr 24) and 0xFF).toByte()
                }
                val thumb = Bitmap.createScaledBitmap(scaled, 96, 96, true)
                if (scaled !== rawBmp) scaled.recycle()
                rawBmp.recycle()

                NativeEngine.setMaterialSlotTexture(pendingPbrSlotIdx, pendingPbrMapType, dstW, dstH, rgba)
                val mapKey = "${pendingPbrObjId}_${pendingPbrSlotIdx}_${pendingPbrMapType}"
                onPbrMapLoaded?.invoke(mapKey, thumb)
                onSceneImported?.invoke(null)
                Toast.makeText(this, "PBR texture applied!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Texture load error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Phase 1.10: Loads gallery image directly as a real 3D textured plane resting on the XY ground grid
    private val pickRefImageLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val rawBmp = contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
                if (rawBmp == null) {
                    Toast.makeText(this, "Could not decode selected image.", Toast.LENGTH_SHORT).show()
                    return@registerForActivityResult
                }
                val maxDim = 768
                val srcW = rawBmp.width.coerceAtLeast(1)
                val srcH = rawBmp.height.coerceAtLeast(1)
                val scale = minOf(1f, maxDim.toFloat() / max(srcW, srcH).toFloat())
                val dstW = (srcW * scale).roundToInt().coerceAtLeast(2)
                val dstH = (srcH * scale).roundToInt().coerceAtLeast(2)
                val scaled = if (dstW != srcW || dstH != srcH) {
                    Bitmap.createScaledBitmap(rawBmp, dstW, dstH, true)
                } else {
                    rawBmp
                }
                val argb = IntArray(dstW * dstH)
                scaled.getPixels(argb, 0, dstW, 0, 0, dstW, dstH)
                val rgba = ByteArray(dstW * dstH * 4)
                var j = 0
                for (i in argb.indices) {
                    val p = argb[i]
                    rgba[j++] = ((p ushr 16) and 0xFF).toByte()
                    rgba[j++] = ((p ushr 8) and 0xFF).toByte()
                    rgba[j++] = (p and 0xFF).toByte()
                    rgba[j++] = ((p ushr 24) and 0xFF).toByte()
                }
                if (scaled !== rawBmp) scaled.recycle()
                rawBmp.recycle()

                val baseName = resolveDisplayName(uri)
                    .substringBeforeLast('.')
                    .ifBlank { "Ref Image" }
                    .take(24)
                val id = NativeEngine.addImagePlane(rgba, dstW, dstH, baseName)
                if (id >= 0) {
                    onSceneImported?.invoke(null)
                    Toast.makeText(this, "3D Reference Image Plane added!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Failed to create 3D Image Plane.", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Could not load image: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        var name = "ImportedModel"
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = cursor.getString(idx) ?: name
            }
        }
        return name
    }

    private fun handleImportedUri(uri: Uri) {
        try {
            val fileName = resolveDisplayName(uri)
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val baseName = fileName.substringBeforeLast('.').ifBlank { "Imported" }
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null || bytes.isEmpty()) {
                Toast.makeText(this, "File is empty or unreadable.", Toast.LENGTH_SHORT).show()
                return
            }

            var untouchedDefaultCubeId = -1
            if (pendingImportMode == "NEW_PROJECT") {
                NativeEngine.resetScene(-1)
            } else if (pendingImportMode == "ADD_TO_SCENE") {
                val preSnap = NativeEngine.fetchSnapshot()
                val meshObjs = preSnap.objects.filter { it.type == 0 }
                if (meshObjs.size == 1) {
                    val onlyMesh = meshObjs[0]
                    val isDefaultCube = (onlyMesh.name == "Cube" || onlyMesh.name == "Cube.1") &&
                        abs(onlyMesh.px) < 0.01f && abs(onlyMesh.py) < 0.01f &&
                        abs(onlyMesh.rx) < 0.1f && abs(onlyMesh.ry) < 0.1f && abs(onlyMesh.rz) < 0.1f &&
                        abs(onlyMesh.sx - 1f) < 0.01f && abs(onlyMesh.sy - 1f) < 0.01f && abs(onlyMesh.sz - 1f) < 0.01f
                    if (isDefaultCube) untouchedDefaultCubeId = onlyMesh.id
                }
            }

            val result = ModelImporter.importBytes(fileName, bytes)
            if (!result.success) {
                Toast.makeText(
                    this,
                    "Unsupported or invalid 3D file (.glb / .gltf / .zip / .obj / .stl / .ply / .f3d).",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            if (untouchedDefaultCubeId >= 0 && result.importedObjectIds.isNotEmpty()) {
                NativeEngine.selectObjectById(untouchedDefaultCubeId)
                NativeEngine.deleteSelected()
                NativeEngine.selectObjectById(result.importedObjectIds.first())
            }
            if (result.importedObjectIds.isNotEmpty()) {
                NativeEngine.focusSelected()
            }
            result.thumbnails.forEach { (key, bmp) ->
                onPbrMapLoaded?.invoke(key, bmp)
            }

            val snap = NativeEngine.fetchSnapshot()
            if (pendingImportMode == "NEW_PROJECT" || pendingImportMode == "RESTORE_BACKUP") {
                val projName = if (pendingImportProjectName.isNotBlank()) pendingImportProjectName else baseName
                val created = repo.createProject(
                    name = projName,
                    starterTypeId = -1,
                    f3dJson = NativeEngine.exportF3D(),
                    objectCount = snap.objects.size,
                    triCount = snap.totalTris
                )
                onProjectsChanged?.invoke()
                onSceneImported?.invoke(created)
                Toast.makeText(this, "Opened $projName!", Toast.LENGTH_SHORT).show()
            } else {
                onSceneImported?.invoke(null)
                val suffix = if (result.summary.isNotBlank()) " (${result.summary})" else ""
                Toast.makeText(this, "Imported $fileName$suffix", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Import error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ForgeSoundEngine.init(applicationContext)
        enableFullscreenImmersive()
        repo = ProjectRepository(this)
        pluginRepo = PluginRepository(this)

        setContent {
            var showSplash by remember { mutableStateOf(true) }
            var projects by remember { mutableStateOf(repo.listProjects()) }
            var plugins by remember { mutableStateOf(pluginRepo.listPlugins()) }
            var activeProject by remember { mutableStateOf<ForgeProject?>(null) }
            var initialStudioTool by remember { mutableIntStateOf(1) } // 1=Move (new), 0=Hand/Select (reopen)
            var sceneVersion by remember { mutableIntStateOf(0) }
            val pbrThumbnails = remember { mutableStateMapOf<String, Bitmap>() }
            var suggestedName by remember { mutableStateOf(repo.generateUniqueProjectName()) }

            fun reloadProjects() {
                projects = repo.listProjects()
                suggestedName = repo.generateUniqueProjectName()
                activeProject?.let { cur ->
                    activeProject = projects.firstOrNull { it.id == cur.id } ?: cur
                }
            }

            fun persistActiveProject(thumbnail: Bitmap? = null) {
                val proj = activeProject ?: return
                val snap = NativeEngine.fetchSnapshot()
                repo.saveProjectScene(
                    projectId = proj.id,
                    f3dJson = NativeEngine.exportF3D(),
                    objectCount = snap.objects.size,
                    triCount = snap.totalTris
                )
                if (thumbnail != null) {
                    repo.saveThumbnail(proj.id, thumbnail)
                }
                projects = repo.listProjects()
            }

            DisposableEffect(Unit) {
                onProjectsChanged = { reloadProjects() }
                onPluginsChanged = { plugins = pluginRepo.listPlugins() }
                onPauseAutoSave = { persistActiveProject(null) }
                onPbrMapLoaded = { key, bmp -> pbrThumbnails[key] = bmp }
                onSceneImported = { created ->
                    if (created != null) {
                        initialStudioTool = 0 // Safe Hand/Select when opening imported/restored scene
                        activeProject = created
                    } else {
                        persistActiveProject()
                    }
                    sceneVersion++
                }
                onDispose {
                    onProjectsChanged = null
                    onPluginsChanged = null
                    onSceneImported = null
                    onPauseAutoSave = null
                    onPbrMapLoaded = null
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                val current = activeProject
                if (current == null) {
                    HomeScreen(
                        projects = projects,
                        suggestedProjectName = suggestedName,
                        onRefreshSuggestedName = {
                            val next = repo.generateUniqueProjectName()
                            suggestedName = next
                            next
                        },
                        onCreateProject = { name, starterTypeId ->
                            NativeEngine.resetScene(starterTypeId)
                            val snap = NativeEngine.fetchSnapshot()
                            val created = repo.createProject(
                                name = name,
                                starterTypeId = starterTypeId,
                                f3dJson = NativeEngine.exportF3D(),
                                objectCount = snap.objects.size,
                                triCount = snap.totalTris
                            )
                            reloadProjects()
                            initialStudioTool = 1 // New project starts with Move tool selected
                            activeProject = created
                            sceneVersion++
                        },
                        onOpenProject = { proj ->
                            initialStudioTool = 0 // Reopening existing project defaults to Hand/Select tool
                            val savedF3d = repo.readProjectF3d(proj.id)
                            if (savedF3d != null && NativeEngine.loadF3D(savedF3d)) {
                                activeProject = proj
                                sceneVersion++
                            } else {
                                NativeEngine.resetScene(proj.starterTypeId)
                                activeProject = proj
                                sceneVersion++
                            }
                        },
                        onRenameProject = { proj, newName ->
                            repo.renameProject(proj.id, newName)
                            reloadProjects()
                        },
                        onDuplicateProject = { proj ->
                            repo.duplicateProject(proj.id)
                            reloadProjects()
                        },
                        onDeleteProject = { proj ->
                            repo.deleteProject(proj.id)
                            reloadProjects()
                        },
                        onBackupProjectF3d = { proj ->
                            val f3d = repo.readProjectF3d(proj.id) ?: NativeEngine.exportF3D()
                            pendingExportPngBytes = null
                            pendingExportData = f3d
                            pendingBackupProjectId = proj.id
                            saveDocLauncher.launch("${proj.name}.f3d")
                        },
                        onExportProjectObj = { proj ->
                            val savedF3d = repo.readProjectF3d(proj.id)
                            if (savedF3d != null) NativeEngine.loadF3D(savedF3d)
                            pendingExportPngBytes = null
                            pendingExportData = NativeEngine.exportOBJ(2)
                            pendingBackupProjectId = null
                            saveDocLauncher.launch("${proj.name}.obj")
                        },
                        onRequestImportFile = { projName ->
                            pendingImportMode = "NEW_PROJECT"
                            pendingImportProjectName = projName
                            openDocLauncher.launch(arrayOf("*/*"))
                        },
                        onRequestRestoreBackup = {
                            pendingImportMode = "RESTORE_BACKUP"
                            pendingImportProjectName = ""
                            openDocLauncher.launch(arrayOf("*/*"))
                        },
                        plugins = plugins,
                        onRequestInstallPlugin = {
                            pickPluginLauncher.launch(arrayOf("*/*"))
                        },
                        onTogglePlugin = { id, enabled ->
                            pluginRepo.setEnabled(id, enabled)
                            plugins = pluginRepo.listPlugins()
                        },
                        onUpdatePluginSetting = { id, key, value ->
                            pluginRepo.updateSetting(id, key, value)
                            plugins = pluginRepo.listPlugins()
                        },
                        onUninstallPlugin = { id ->
                            pluginRepo.uninstallPlugin(id)
                            plugins = pluginRepo.listPlugins()
                            Toast.makeText(this@MainActivity, "Plugin uninstalled", Toast.LENGTH_SHORT).show()
                        }
                    )
                } else {
                    ForgeStudioScreen(
                        projectName = current.name,
                        sceneVersion = sceneVersion,
                        initialTool = initialStudioTool,
                        onRequestImportImagePlane = {
                            pickRefImageLauncher.launch(arrayOf("image/*"))
                        },
                        pbrThumbnails = pbrThumbnails,
                        onRequestPickPbrMap = { objId, slotIdx, mapType ->
                            pendingPbrObjId = objId
                            pendingPbrSlotIdx = slotIdx
                            pendingPbrMapType = mapType
                            pickPbrMapLauncher.launch(arrayOf("image/*"))
                        },
                        onClearPbrMapThumb = { mapKey ->
                            pbrThumbnails.remove(mapKey)
                        },
                        onBackHome = { thumbBmp ->
                            persistActiveProject(thumbBmp)
                            activeProject = null
                            reloadProjects()
                        },
                        onRenameProject = { newName ->
                            val updated = repo.renameProject(current.id, newName)
                            if (updated != null) activeProject = updated
                            reloadProjects()
                        },
                        onSaveLocalNow = { thumbBmp ->
                            persistActiveProject(thumbBmp)
                        },
                        onRequestExportObj = { upAxis ->
                            pendingExportPngBytes = null
                            pendingExportData = NativeEngine.exportOBJ(upAxis)
                            pendingBackupProjectId = null
                            saveDocLauncher.launch("${current.name}.obj")
                        },
                        onRequestBackupF3d = {
                            persistActiveProject()
                            pendingExportPngBytes = null
                            pendingExportData = NativeEngine.exportF3D()
                            pendingBackupProjectId = current.id
                            saveDocLauncher.launch("${current.name}.f3d")
                        },
                        onRequestSaveRenderPng = { renderedBitmap ->
                            val baos = ByteArrayOutputStream()
                            renderedBitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
                            pendingExportPngBytes = baos.toByteArray()
                            pendingBackupProjectId = null
                            saveDocLauncher.launch("${current.name}_render.png")
                        },
                        onRequestImportFile = {
                            pendingImportMode = "ADD_TO_SCENE"
                            pendingImportProjectName = ""
                            openDocLauncher.launch(arrayOf("*/*"))
                        }
                    )
                }

                if (showSplash) {
                    OrangePulseSplashOverlay(onFinished = { showSplash = false })
                }
            }
        }
    }

    private fun enableFullscreenImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}
