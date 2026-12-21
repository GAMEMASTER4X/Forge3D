package com.gamemaster4x.forge3d

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.hypot

@SuppressLint("ViewConstructor")
class ForgeViewport(
    context: Context,
    private val isTransformDragMode: () -> Boolean,
    private val onSceneMutated: () -> Unit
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

    init {
        setEGLContextClientVersion(3)
        setRenderer(object : Renderer {
            override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
                NativeEngine.onSurfaceCreated()
            }

            override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
                NativeEngine.onSurfaceChanged(width, height)
            }

            override fun onDrawFrame(gl: GL10?) {
                NativeEngine.onDrawFrame()
            }
        })
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                prevX = event.x; prevY = event.y
                downX = event.x; downY = event.y
                moved = false
                multiTouch = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2) {
                    multiTouch = true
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
                    if (hypot(event.x - downX, event.y - downY) > 12f) moved = true
                    if (moved) {
                        if (isTransformDragMode()) {
                            NativeEngine.dragActiveTool(dx, dy)
                            onSceneMutated()
                        } else {
                            NativeEngine.orbit(dx, dy)
                        }
                    }
                    prevX = event.x
                    prevY = event.y
                }
            }
            MotionEvent.ACTION_UP -> {
                if (!moved && !multiTouch && width > 0 && height > 0) {
                    NativeEngine.tapSelect(event.x / width.toFloat(), event.y / height.toFloat())
                    onSceneMutated()
                }
                multiTouch = false
            }
        }
        return true
    }

    private fun span(e: MotionEvent): Float =
        hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))
}
