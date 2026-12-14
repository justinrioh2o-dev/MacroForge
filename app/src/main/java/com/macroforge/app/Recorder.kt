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

    private class Slot(val spot: Boolean) {
        var cond: AutoRule? = null
        var condDone = false
        var action: Step? = null
        var rule: AutoRule? = null
    }

    private var overlay: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var windowManager: WindowManager? = null
    private var autoMode = false
    private val steps = mutableListOf<Step>()
    private val slots = mutableListOf<Slot>()
    private var waitingForSpot: Slot? = null
    private var lastEndTime = 0L
    private var pictureCount = 0
    private var prefix = "p"
    private var onStatus: (String) -> Unit = {}

    // false = tap on the thing it finds, true = tap at a spot you choose
    var spotMode = false

    val active: Boolean
        get() = overlay != null

    val pictureMode: Boolean
        get() = autoMode

    // Returns an error message, or null when recording started.
    fun start(auto: Boolean, status: (String) -> Unit): String? {
        if (overlay != null) return "Already recording"
        if (auto && ScreenCaptureService.instance == null) {
            return "Screen capture is OFF. Open a macro in the app and tap Start screen capture first."
        }
        val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        autoMode = auto
        steps.clear()
        slots.clear()
        waitingForSpot = null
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
                    downFrame = if (autoMode) ScreenCaptureService.instance?.capture() else null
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
        slots.clear()
        waitingForSpot = null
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

    // Looks at the area around the tap. Text under the finger gives a text rule,
    // otherwise a picture is saved.
    private fun detect(frame: Bitmap, x: Int, y: Int, done: (AutoRule?) -> Unit) {
        Thread {
            var textRule: AutoRule? = null
            try {
                val w = minOf(640, frame.width)
                val h = minOf(320, frame.height)
                val l = (x - w / 2).coerceIn(0, frame.width - w)
                val t = (y - h / 2).coerceIn(0, frame.height - h)
                val crop = Bitmap.createBitmap(frame, l, t, w, h)
                val hit = Ocr.at(Ocr.read(crop), x - l, y - t)
                if (hit != null) {
                    val text = hit.text.trim()
                    if (text.length >= 2 && text.any { it.isLetterOrDigit() }) {
                        textRule = AutoRule(
                            "",
                            kind = "text",
                            text = text,
                            rx = (l + hit.box.left - 80).coerceAtLeast(0),
                            ry = (t + hit.box.top - 50).coerceAtLeast(0),
                            rw = hit.box.width() + 160,
                            rh = hit.box.height() + 100
                        )
                    }
                }
            } catch (e: Throwable) {
            }
            mainHandler.post {
                val rule = textRule ?: run {
                    val name = savePicture(frame, x, y)
                    if (name.isEmpty()) null else AutoRule(name)
                }
                done(rule)
            }
        }.start()
    }

    private fun tryBuild(slot: Slot) {
        val c = slot.cond ?: return
        val g = slot.action ?: return
        val tx = if (slot.spot) g.x else -1
        val ty = if (slot.spot) g.y else -1
        slot.rule = when (g.type) {
            "hold" -> c.copy(
                action = "hold",
                holdMs = g.ms,
                tapX = tx,
                tapY = ty,
                recX = g.x,
                recY = g.y
            )
            "swipe" -> c.copy(
                action = "swipe",
                holdMs = g.ms,
                dx = g.x2 - g.x,
                dy = g.y2 - g.y,
                tapX = tx,
                tapY = ty,
                recX = g.x,
                recY = g.y
            )
            else -> c.copy(
                action = "tap",
                tapX = tx,
                tapY = ty,
                recX = g.x,
                recY = g.y
            )
        }
    }

    private fun builtCount(): Int = slots.count { it.rule != null }

    // Returns true when the gesture should also be pressed in the app.
    private fun handleAuto(gesture: Step, frame: Bitmap?, x: Int, y: Int): Boolean {
        val waiting = waitingForSpot
        if (spotMode && waiting != null) {
            waiting.action = gesture
            waitingForSpot = null
            tryBuild(waiting)
            onStatus("Auto Rec: ${builtCount()} rules. Next: tap what to watch for.")
            return true
        }
        if (slots.size >= 50) {
            onStatus("Limit reached. Press Save.")
            return !spotMode
        }
        if (frame == null) {
            onStatus("No screen picture yet. Try that tap again.")
            return !spotMode
        }
        val slot = Slot(spotMode)
        slots.add(slot)
        if (spotMode) {
            waitingForSpot = slot
        } else {
            slot.action = gesture
        }
        detect(frame, x, y) { cond ->
            slot.cond = cond
            slot.condDone = true
            tryBuild(slot)
            if (cond == null) {
                onStatus("Could not save that one. Try again.")
            } else {
                val what = if (cond.kind == "text") "text '${cond.text}'" else "a picture"
                val next = if (slot.spot && slot.action == null) " Now tap the spot to press." else ""
                onStatus("Saved $what (${builtCount()} rules).$next")
            }
        }
        if (spotMode) {
            onStatus("Reading what you tapped. Now tap the spot to press.")
        }
        return !spotMode
    }

    private fun handleMacro(gesture: Step, startMs: Long, endMs: Long) {
        if (steps.size >= 95) {
            onStatus("Step limit reached. Press Save.")
            return
        }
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
        val press = if (autoMode) {
            handleAuto(gesture, frame, x1.toInt(), y1.toInt())
        } else {
            handleMacro(gesture, startMs, endMs)
            true
        }
        if (press) replay(gesture)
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
        if (autoMode) {
            if (slots.any { !it.condDone }) {
                return "Still reading your last tap. Press Save again in a second."
            }
            removeOverlay()
            val rules = slots.mapNotNull { it.rule }
            val dropped = slots.size - rules.size
            slots.clear()
            waitingForSpot = null
            if (rules.isEmpty()) return "Nothing was recorded"
            val sets = AutoStore.load(service).toMutableList()
            val id = System.currentTimeMillis()
            val name = "Auto ${sets.size + 1}"
            sets.add(AutoSet(id, name, rules))
            AutoStore.save(service, sets)
            AutoStore.setActive(service, id)
            MacroBus.version += 1
            val textCount = rules.count { it.kind == "text" }
            val picCount = rules.size - textCount
            val note = if (dropped > 0) " ($dropped unfinished dropped)" else ""
            return "Saved '$name': ${rules.size} rules ($textCount text, $picCount picture)$note. Press Auto to start."
        }
        removeOverlay()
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
