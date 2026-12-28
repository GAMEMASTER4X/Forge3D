package com.gamemaster4x.forge3d

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.hypot

@SuppressLint("ViewConstructor")
class ForgeViewport(
    context: Context,
    private val onSceneMutated: () -> Unit,
    private val onViewportTouchDown: () -> Boolean = { false }
) : GLSurfaceView(context) {

    private var prevX = 0f
    private var prevY = 0f
    private var downX = 0f
    private var downY = 0f
    private var prevSpan = 0f
    private var prevMidX = 0f
    private var prevMidY = 0f
    private var moved = false
    private var multiTouch = false
    private var lockedAxis = -1
    private var dismissedOverlayOnDown = false
    private var lastOrbitSyncNs = 0L

    @Volatile
    private var surfaceW = 0
    @Volatile
    private var surfaceH = 0
    private val mainHandler = Handler(Looper.getMainLooper())

    init {
        setEGLContextClientVersion(3)
        // Phase 1.13.4: Request 4x MSAA + 24-bit Depth Buffer for razor-sharp 1080p edges & zero Z-fighting
        setEGLConfigChooser(object : EGLConfigChooser {
            override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
                val eglOpenglEs3Bit = 0x0040
                val attempts = listOf(
                    intArrayOf(
                        EGL10.EGL_RENDERABLE_TYPE, eglOpenglEs3Bit,
                        EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
                        EGL10.EGL_DEPTH_SIZE, 24,
                        EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, 4,
                        EGL10.EGL_NONE
                    ),
                    intArrayOf(
                        EGL10.EGL_RENDERABLE_TYPE, eglOpenglEs3Bit,
                        EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
                        EGL10.EGL_DEPTH_SIZE, 24,
                        EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, 2,
                        EGL10.EGL_NONE
                    ),
                    intArrayOf(
                        EGL10.EGL_RENDERABLE_TYPE, eglOpenglEs3Bit,
                        EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
                        EGL10.EGL_DEPTH_SIZE, 24,
                        EGL10.EGL_NONE
                    ),
                    intArrayOf(
                        EGL10.EGL_RENDERABLE_TYPE, eglOpenglEs3Bit,
                        EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                        EGL10.EGL_DEPTH_SIZE, 16,
                        EGL10.EGL_NONE
                    )
                )
                val numConfig = IntArray(1)
                for (spec in attempts) {
                    if (egl.eglChooseConfig(display, spec, null, 0, numConfig) && numConfig[0] > 0) {
                        val configs = arrayOfNulls<EGLConfig>(numConfig[0])
                        if (egl.eglChooseConfig(display, spec, configs, numConfig[0], numConfig)) {
                            configs.firstOrNull()?.let { return it }
                        }
                    }
                }
                throw IllegalStateException("No matching OpenGL ES 3.0 EGLConfig found")
            }
        })
        setRenderer(object : Renderer {
            override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
                NativeEngine.onSurfaceCreated()
            }

            override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
                surfaceW = width
                surfaceH = height
                NativeEngine.onSurfaceChanged(width, height)
            }

            override fun onDrawFrame(gl: GL10?) {
                NativeEngine.onDrawFrame()
            }
        })
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    /**
     * Captures the live OpenGL ES 3.0 framebuffer safely on the GL thread.
     * When cleanRender == true, temporarily hides grid/gizmos/outlines/helpers for a clean PNG render!
     */
    fun captureFrame(cleanRender: Boolean, onCaptured: (Bitmap?) -> Unit) {
        val w = surfaceW
        val h = surfaceH
        if (w <= 0 || h <= 0) {
            mainHandler.post { onCaptured(null) }
            return
        }
        queueEvent {
            val bmp = try {
                if (cleanRender) NativeEngine.setCleanRenderMode(true)
                NativeEngine.onDrawFrame()
                GLES30.glFinish()

                val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
                GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)

                if (cleanRender) NativeEngine.setCleanRenderMode(false)

                val rgba = ByteArray(w * h * 4)
                buf.rewind()
                buf.get(rgba)

                val pixels = IntArray(w * h)
                for (y in 0 until h) {
                    val srcRow = (h - 1 - y) * w
                    val dstRow = y * w
                    for (x in 0 until w) {
                        val idx = (srcRow + x) * 4
                        val r = rgba[idx].toInt() and 0xFF
                        val g = rgba[idx + 1].toInt() and 0xFF
                        val b = rgba[idx + 2].toInt() and 0xFF
                        val a = rgba[idx + 3].toInt() and 0xFF
                        pixels[dstRow + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
                Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
            } catch (_: Throwable) {
                if (cleanRender) NativeEngine.setCleanRenderMode(false)
                null
            }
            mainHandler.post { onCaptured(bmp) }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dismissedOverlayOnDown = onViewportTouchDown()
                prevX = event.x; prevY = event.y
                downX = event.x; downY = event.y
                moved = false
                multiTouch = false
                if (!dismissedOverlayOnDown && width > 0 && height > 0) {
                    lockedAxis = NativeEngine.onTouchDown(event.x / width.toFloat(), event.y / height.toFloat())
                    if (lockedAxis != -1) onSceneMutated()
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2) {
                    multiTouch = true
                    if (lockedAxis != -1) {
                        NativeEngine.onTouchUp()
                        lockedAxis = -1
                    }
                    prevSpan = span(event)
                    prevMidX = (event.getX(0) + event.getX(1)) * 0.5f
                    prevMidY = (event.getY(0) + event.getY(1)) * 0.5f
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2) {
                    val curSpan = span(event)
                    val midX = (event.getX(0) + event.getX(1)) * 0.5f
                    val midY = (event.getY(0) + event.getY(1)) * 0.5f
                    if (prevSpan > 10f && curSpan > 10f) {
                        NativeEngine.zoom(curSpan / prevSpan)
                    }
                    NativeEngine.pan(midX - prevMidX, midY - prevMidY)
                    prevSpan = curSpan
                    prevMidX = midX
                    prevMidY = midY
                    moved = true
                } else if (!multiTouch) {
                    val dx = event.x - prevX
                    val dy = event.y - prevY
                    if (hypot(event.x - downX, event.y - downY) > 10f) moved = true
                    if (moved) {
                        NativeEngine.onTouchDrag(dx, dy)
                        if (lockedAxis != -1) {
                            onSceneMutated()
                        } else {
                            val nowNs = System.nanoTime()
                            if (nowNs - lastOrbitSyncNs > 28_000_000L) {
                                lastOrbitSyncNs = nowNs
                                onSceneMutated()
                            }
                        }
                    }
                    prevX = event.x
                    prevY = event.y
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasLocked = lockedAxis != -1
                val wasDismiss = dismissedOverlayOnDown
                dismissedOverlayOnDown = false
                NativeEngine.onTouchUp()
                lockedAxis = -1
                if (!moved && !multiTouch && !wasLocked && !wasDismiss && width > 0 && height > 0) {
                    NativeEngine.tapSelect(event.x / width.toFloat(), event.y / height.toFloat())
                }
                onSceneMutated()
                multiTouch = false
            }
        }
        return true
    }

    private fun span(e: MotionEvent): Float =
        hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))
}
