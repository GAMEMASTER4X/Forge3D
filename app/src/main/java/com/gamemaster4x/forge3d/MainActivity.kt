package com.gamemaster4x.forge3d

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gamemaster4x.forge3d.ui.ForgeStudioScreen

class MainActivity : ComponentActivity() {

    private var pendingExportData: String = ""

    private val saveDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(pendingExportData.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(this, "Exported successfully!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableFullscreenImmersive()

        setContent {
            ForgeStudioScreen(
                onRequestExportObj = {
                    pendingExportData = NativeEngine.exportOBJ()
                    saveDocLauncher.launch("forge3d_model.obj")
                },
                onRequestExportF3d = {
                    pendingExportData = NativeEngine.exportF3D()
                    saveDocLauncher.launch("forge3d_scene.f3d")
                }
            )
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
