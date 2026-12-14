package com.macroforge.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.hypot

class Recorder(private val service: MacroAccessibilityService) {

    private var overlay: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var windowManager: WindowManager? = null
    private var picMode = false
    private val steps = mutableListOf<Step>()
    private val rules = mutableListOf<AutoRule>()
    private var lastEndTime = 0L
    private var pictureCount = 0
    private var prefix = "p"
    private var onStatus: (String) -> Unit = {}

    val active: Boolean
        get() = overlay != null

    val pictureMode: Boolean
        get() = picMode

    // Returns an error message, or null when recording started.
    fun start(pictures: Boolean, status: (String) -> Unit): String? {
        if (overlay != null) return "Already recording"
        if (pictures && ScreenCaptureService.instance == null) {
            return "Screen capture is OFF. Open a macro in the app and tap Start screen capture first."
        }
        val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        picMode = pictures
        steps.clear()
        rules.clear()
        lastEndTime = 0L
        pictureCount = 0
        prefix = "p" + (System.currentTimeMillis() % 1000000)
        onStatus = status

        val view = View(service)
        view.setBackgroundColor(Color.argb(28, 255, 0, 0))
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )

        var downX = 0f
        var downY = 0f
        var lastX = 0f
        var lastY = 0f
        var downTime = 0L
        var downFrame: Bitmap? = null
        view.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    lastX = downX
                    lastY = downY
                    downTime = System.currentTimeMillis()
                    downFrame = if (picMode) ScreenCaptureService.instance?.capture() else null
                }
                MotionEvent.ACTION_MOVE -> {
                    lastX = e.rawX
                    lastY = e.rawY
                }
                MotionEvent.ACTION_UP -> {
                    lastX = e.rawX
                    lastY = e.rawY
                    finishGesture(
                        downX,
                        downY,
                        lastX,
                        lastY,
                        downTime,
                        System.currentTimeMillis(),
                        downFrame
                    )
                    downFrame = null
                }
            }
            true
        }

        wm.addView(view, params)
        overlay = view
        overlayParams = params
        return null
    }

    private fun removeOverlay() {
        val v = overlay
        if (v != null) {
            try {
                windowManager?.removeView(v)
            } catch (e: Exception) {
            }
        }
        overlay = null
        overlayParams = null
    }

    fun cancel() {
        removeOverlay()
        steps.clear()
        rules.clear()
    }

    private fun savePicture(frame: Bitmap, cx: Int, cy: Int): String {
        val size = 160
        if (frame.width < size || frame.height < size) return ""
        val left = (cx - size / 2).coerceIn(0, frame.width - size)
        val top = (cy - size / 2).coerceIn(0, frame.height - size)
        return try {
            val crop = Bitmap.createBitmap(frame, left, top, size, size)
            pictureCount += 1
            val name = "${prefix}_$pictureCount"
            Thread { TargetStore.save(service, name, crop) }.start()
            name
        } catch (e: Exception) {
            ""
        }
    }

    private fun finishGesture(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        startMs: Long,
        endMs: Long,
        frame: Bitmap?
    ) {
        val dur = endMs - startMs
        val isTap = hypot(x2 - x1, y2 - y1) < 40f
        val gesture = if (isTap) {
            if (dur < 500) {
                Step("tap", x = x1.toInt(), y = y1.toInt())
            } else {
                Step("hold", x = x1.toInt(), y = y1.toInt(), ms = dur.coerceIn(100L, 10000L))
            }
        } else {
            Step(
                "swipe",
                x = x1.toInt(),
                y = y1.toInt(),
                x2 = x2.toInt(),
                y2 = y2.toInt(),
                ms = dur.coerceIn(100L, 5000L)
            )
        }

        if (picMode) {
            val pic = if (frame != null) savePicture(frame, x1.toInt(), y1.toInt()) else ""
            if (pic.isEmpty()) {
                onStatus("No picture saved. Try that tap again.")
            } else if (rules.size >= 50) {
                onStatus("Limit reached. Press Save.")
            } else {
                val rule = when (gesture.type) {
                    "tap" -> AutoRule(pic, "tap")
                    "hold" -> AutoRule(pic, "hold", gesture.ms)
                    else -> AutoRule(
                        pic,
                        "swipe",
                        gesture.ms,
                        gesture.x2 - gesture.x,
                        gesture.y2 - gesture.y
                    )
                }
                rules.add(rule)
                onStatus("Pic Rec: ${rules.size} pictures")
            }
        } else {
            if (steps.size >= 95) {
                onStatus("Step limit reached. Press Save.")
            } else {
                if (lastEndTime != 0L) {
                    val wait = (startMs - lastEndTime) - 350
                    if (wait >= 100) {
                        steps.add(Step("wait", ms = wait.coerceAtMost(60000L)))
                    }
                }
                steps.add(gesture)
                lastEndTime = endMs
                onStatus("Rec: ${steps.size} steps")
            }
        }
        replay(gesture)
    }

    // Lets the gesture pass through to the app under the red layer.
    private fun replay(step: Step) {
        val v = overlay ?: return
        val p = overlayParams ?: return
        val wm = windowManager ?: return
        p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        try {
            wm.updateViewLayout(v, p)
        } catch (e: Exception) {
            return
        }
        val restore: (Boolean) -> Unit = {
            if (overlay === v) {
                p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                try {
                    wm.updateViewLayout(v, p)
                } catch (e: Exception) {
                }
            }
        }
        mainHandler.postDelayed({
            when (step.type) {
                "tap" -> service.tap(step.x.toFloat(), step.y.toFloat(), 50, restore)
                "hold" -> service.tap(step.x.toFloat(), step.y.toFloat(), step.ms, restore)
                else -> service.swipe(
                    step.x.toFloat(),
                    step.y.toFloat(),
                    step.x2.toFloat(),
                    step.y2.toFloat(),
                    step.ms,
                    restore
                )
            }
        }, 80)
    }

    fun finish(): String {
        val pictures = picMode
        removeOverlay()
        if (pictures) {
            if (rules.isEmpty()) return "Nothing was recorded"
            val sets = AutoStore.load(service).toMutableList()
            val id = System.currentTimeMillis()
            val name = "Auto ${sets.size + 1}"
            val count = rules.size
            sets.add(AutoSet(id, name, rules.toList()))
            AutoStore.save(service, sets)
            AutoStore.setActive(service, id)
            rules.clear()
            MacroBus.version += 1
            return "Saved '$name' ($count pictures). Press Auto to start it."
        }
        if (steps.isEmpty()) return "Nothing was recorded"
        val macros = MacroStore.load(service).toMutableList()
        val id = System.currentTimeMillis()
        val name = "Recording ${macros.size + 1}"
        val count = steps.size
        macros.add(Macro(id, name, steps.toList()))
        MacroStore.save(service, macros)
        FloatingPrefs.setId(service, id)
        steps.clear()
        MacroBus.version += 1
        return "Saved '$name' ($count steps). Press Play to run it."
    }
}
