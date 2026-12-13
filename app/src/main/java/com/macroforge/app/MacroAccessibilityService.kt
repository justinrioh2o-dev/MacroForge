package com.macroforge.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot

class MacroAccessibilityService : AccessibilityService() {

    companion object {
        var instance: MacroAccessibilityService? = null
    }

    private var panel: View? = null
    private var windowManager: WindowManager? = null
    private var overlay: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private val recorded = mutableListOf<Step>()
    private var lastEndTime = 0L
    private var pictureCount = 0
    private var recPrefix = "rec"
    private var injectUntil = 0L
    private var recordStatus: (String) -> Unit = {}

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        hidePanel()
        instance = null
        return super.onUnbind(intent)
    }

    private fun dispatch(path: Path, durationMs: Long, onResult: ((Boolean) -> Unit)?) {
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onResult?.invoke(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                onResult?.invoke(false)
            }
        }, null)
    }

    fun tap(x: Float, y: Float, durationMs: Long = 50, onResult: ((Boolean) -> Unit)? = null) {
        val path = Path().apply { moveTo(x, y) }
        dispatch(path, durationMs, onResult)
    }

    fun swipe(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long,
        onResult: ((Boolean) -> Unit)? = null
    ) {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        dispatch(path, durationMs, onResult)
    }

    // ---------- Recording ----------

    private fun cancelRecording() {
        val v = overlay
        if (v != null) {
            try {
                windowManager?.removeView(v)
            } catch (e: Exception) {
            }
        }
        overlay = null
        overlayParams = null
        recorded.clear()
    }

    private fun startRecording(onStatus: (String) -> Unit) {
        if (overlay != null) return
        val wm = windowManager ?: return
        recorded.clear()
        lastEndTime = 0L
        pictureCount = 0
        injectUntil = 0L
        recPrefix = "rec" + (System.currentTimeMillis() % 1000000)
        recordStatus = onStatus

        val view = View(this)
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
            if (System.currentTimeMillis() < injectUntil) {
                return@setOnTouchListener true
            }
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    lastX = downX
                    lastY = downY
                    downTime = System.currentTimeMillis()
                    downFrame = ScreenCaptureService.instance?.capture()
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
    }

    private fun savePicture(frame: Bitmap, cx: Int, cy: Int): String {
        val size = 160
        if (frame.width < size || frame.height < size) return ""
        val left = (cx - size / 2).coerceIn(0, frame.width - size)
        val top = (cy - size / 2).coerceIn(0, frame.height - size)
        return try {
            val crop = Bitmap.createBitmap(frame, left, top, size, size)
            pictureCount += 1
            val name = "${recPrefix}_$pictureCount"
            Thread { TargetStore.save(this@MacroAccessibilityService, name, crop) }.start()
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
        val full = recorded.size >= 95
        val dur = endMs - startMs
        val dist = hypot(x2 - x1, y2 - y1)
        if (!full && lastEndTime != 0L) {
            val wait = (startMs - lastEndTime) - 350
            if (wait >= 100) {
                recorded.add(Step("wait", ms = wait.coerceAtMost(60000L)))
            }
        }
        var pic = ""
        if (!full && dist < 40f && frame != null) {
            pic = savePicture(frame, x1.toInt(), y1.toInt())
        }
        val step = if (dist < 40f) {
            if (dur < 500) {
                Step("tap", x = x1.toInt(), y = y1.toInt(), target = pic)
            } else {
                Step(
                    "hold",
                    x = x1.toInt(),
                    y = y1.toInt(),
                    ms = dur.coerceIn(100L, 10000L),
                    target = pic
                )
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
        if (full) {
            recordStatus("Step limit reached. Press Save.")
        } else {
            recorded.add(step)
            lastEndTime = endMs
            recordStatus("Recording: ${recorded.size} steps, $pictureCount pictures")
        }
        replay(step)
    }

    // Lets the gesture pass through to the app under the red layer.
    private fun replay(step: Step) {
        val v = overlay ?: return
        val p = overlayParams ?: return
        val wm = windowManager ?: return
        injectUntil = System.currentTimeMillis() + 1500
        p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        try {
            wm.updateViewLayout(v, p)
        } catch (e: Exception) {
            return
        }
        val restore: (Boolean) -> Unit = {
            injectUntil = System.currentTimeMillis() + 120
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
                "tap" -> tap(step.x.toFloat(), step.y.toFloat(), 20, restore)
                "hold" -> tap(step.x.toFloat(), step.y.toFloat(), step.ms, restore)
                else -> swipe(
                    step.x.toFloat(),
                    step.y.toFloat(),
                    step.x2.toFloat(),
                    step.y2.toFloat(),
                    step.ms,
                    restore
                )
            }
        }, 25)
    }

    private fun finishRecording(): String {
        val v = overlay
        if (v != null) {
            try {
                windowManager?.removeView(v)
            } catch (e: Exception) {
            }
        }
        overlay = null
        overlayParams = null
        if (recorded.isEmpty()) return "Nothing was recorded"
        val macros = MacroStore.load(this).toMutableList()
        val id = System.currentTimeMillis()
        val name = "Recording ${macros.size + 1}"
        val count = recorded.size
        val pics = pictureCount
        macros.add(Macro(id, name, recorded.toList()))
        MacroStore.save(this, macros)
        FloatingPrefs.setId(this, id)
        MacroBus.version += 1
        recorded.clear()
        return "Saved '$name' ($count steps, $pics pictures). Press Play to run it."
    }

    // ---------- Floating panel ----------

    fun isPanelShown(): Boolean = panel != null

    fun hidePanel() {
        cancelRecording()
        val p = panel ?: return
        try {
            windowManager?.removeView(p)
        } catch (e: Exception) {
        }
        panel = null
    }

    private fun makeButton(label: String, onClick: () -> Unit): Button {
        val d = resources.displayMetrics.density
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(90, 70, 160))
            minWidth = 0
            minHeight = 0
            minimumWidth = 0
            minimumHeight = 0
            setPadding((10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt())
            setOnClickListener { onClick() }
        }
    }

    fun showPanel() {
        if (panel != null) return
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(230, 30, 30, 40))
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        val title = TextView(this).apply {
            text = "MacroForge  (drag here)"
            setTextColor(Color.WHITE)
            textSize = 12f
        }
        val statusView = TextView(this).apply {
            text = "Ready"
            setTextColor(Color.LTGRAY)
            textSize = 12f
            maxWidth = dp(230)
            maxLines = 3
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(8)
            y = dp(140)
        }

        var counting = false
        var countToken = 0
        var recCounting = false
        var recToken = 0
        var recButton: Button? = null

        val play = makeButton("Play") {
            val id = FloatingPrefs.getId(this@MacroAccessibilityService)
            val macro = MacroStore.load(this@MacroAccessibilityService).firstOrNull { it.id == id }
            if (overlay != null || recCounting) {
                statusView.text = "Finish recording first"
            } else if (counting || MacroRunner.running) {
                statusView.text = "Already running"
            } else if (macro == null) {
                statusView.text = "Choose a macro with the Panel button in the app"
            } else if (macro.steps.isEmpty()) {
                statusView.text = "That macro has no steps"
            } else {
                counting = true
                countToken += 1
                val myToken = countToken
                fun tick(n: Int) {
                    if (myToken != countToken) return
                    if (n == 0) {
                        counting = false
                        statusView.text = "Playing '${macro.name}'"
                        MacroRunner.run(
                            this@MacroAccessibilityService,
                            this@MacroAccessibilityService,
                            macro.steps,
                            { statusView.text = it },
                            { },
                            macro.repeat,
                            macro.gapMs
                        )
                        return
                    }
                    statusView.text = "Starting in $n..."
                    mainHandler.postDelayed({ tick(n - 1) }, 1000)
                }
                tick(3)
            }
        }
        val stop = makeButton("Stop") {
            countToken += 1
            counting = false
            recToken += 1
            recCounting = false
            if (overlay != null) {
                cancelRecording()
                recButton?.text = "Rec"
                statusView.text = "Recording discarded"
            } else {
                MacroRunner.stop()
                statusView.text = "Stopped"
            }
        }
        val rec = makeButton("Rec") {
            if (overlay != null) {
                statusView.text = finishRecording()
                recButton?.text = "Rec"
            } else if (recCounting) {
                recToken += 1
                recCounting = false
                statusView.text = "Recording cancelled"
            } else if (counting || MacroRunner.running) {
                statusView.text = "Stop the running macro first"
            } else {
                recCounting = true
                recToken += 1
                val myToken = recToken
                fun tick(n: Int) {
                    if (myToken != recToken || panel == null) return
                    if (n == 0) {
                        recCounting = false
                        startRecording { statusView.text = it }
                        statusView.text = if (ScreenCaptureService.instance != null) {
                            "Recording with pictures. Press Save when done."
                        } else {
                            "Recording taps only (screen capture is off). Press Save when done."
                        }
                        recButton?.text = "Save"
                        try {
                            wm.removeView(root)
                            wm.addView(root, params)
                        } catch (e: Exception) {
                        }
                        return
                    }
                    statusView.text = "Recording starts in $n..."
                    mainHandler.postDelayed({ tick(n - 1) }, 1000)
                }
                tick(3)
            }
        }
        recButton = rec
        val hide = makeButton("Hide") { hidePanel() }

        val gap = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { rightMargin = dp(6) }
        row.addView(play, gap)
        row.addView(stop, gap)
        row.addView(rec, gap)
        row.addView(hide)

        root.addView(title)
        root.addView(statusView)
        root.addView(row)

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        title.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = e.rawX
                    touchY = e.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (e.rawX - touchX).toInt()
                    params.y = startY + (e.rawY - touchY).toInt()
                    wm.updateViewLayout(root, params)
                    true
                }
                else -> false
            }
        }

        wm.addView(root, params)
        panel = root
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}
}
