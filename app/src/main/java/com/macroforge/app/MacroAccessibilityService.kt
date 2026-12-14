package com.macroforge.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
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

class MacroAccessibilityService : AccessibilityService() {

    companion object {
        var instance: MacroAccessibilityService? = null
    }

    private var panel: View? = null
    private var windowManager: WindowManager? = null
    private val recorder = Recorder(this)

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

    fun isPanelShown(): Boolean = panel != null

    fun hidePanel() {
        recorder.cancel()
        AutoRunner.stop()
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
        val me = this@MacroAccessibilityService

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
            maxWidth = dp(260)
            maxLines = 4
        }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }
        val row3 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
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
        var autoCounting = false
        var autoToken = 0
        var recButton: Button? = null
        var autoRecButton: Button? = null
        var autoButton: Button? = null
        var orderButton: Button? = null
        var spotButton: Button? = null

        fun busy(): Boolean =
            counting || recCounting || autoCounting ||
                MacroRunner.running || AutoRunner.running || recorder.active

        fun refreshOrderLabel() {
            val s = AutoStore.active(me)
            orderButton?.text = if (s?.ordered == true) "In order" else "Any order"
        }

        fun beginRecording(auto: Boolean) {
            if (busy()) {
                statusView.text = "Press Stop first"
                return
            }
            if (auto && ScreenCaptureService.instance == null) {
                statusView.text =
                    "Screen capture is OFF. Open a macro in the app and tap Start screen capture first."
                return
            }
            recCounting = true
            recToken += 1
            val myToken = recToken
            fun tick(n: Int) {
                if (myToken != recToken || panel == null) return
                if (n == 0) {
                    recCounting = false
                    val error = recorder.start(auto) { statusView.text = it }
                    if (error != null) {
                        statusView.text = error
                        return
                    }
                    statusView.text = if (!auto) {
                        "Rec on. Do your taps. Press Save when done."
                    } else if (recorder.spotMode) {
                        "Auto Rec (spot). Tap what to watch for (not pressed), then tap the spot to press. Press Save when done."
                    } else {
                        "Auto Rec on. Tap things you want it to find (pictures or text). Press Save when done."
                    }
                    if (auto) autoRecButton?.text = "Save" else recButton?.text = "Save"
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

        val play = makeButton("Play") {
            val id = FloatingPrefs.getId(me)
            val macro = MacroStore.load(me).firstOrNull { it.id == id }
            if (busy()) {
                statusView.text = "Press Stop first"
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
                            me,
                            me,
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
            autoToken += 1
            autoCounting = false
            AutoRunner.stop()
            autoButton?.text = "Auto"
            if (recorder.active) {
                recorder.cancel()
                recButton?.text = "Rec"
                autoRecButton?.text = "Auto Rec"
                statusView.text = "Recording discarded"
            } else {
                MacroRunner.stop()
                statusView.text = "Stopped"
            }
        }

        val rec = makeButton("Rec") {
            if (recorder.active) {
                if (recorder.pictureMode) {
                    statusView.text = "Finish Auto Rec first (press its Save)"
                } else {
                    statusView.text = recorder.finish()
                    recButton?.text = "Rec"
                }
            } else if (recCounting) {
                recToken += 1
                recCounting = false
                statusView.text = "Recording cancelled"
            } else {
                beginRecording(false)
            }
        }
        recButton = rec

        val hide = makeButton("Hide") { hidePanel() }

        val autoRec = makeButton("Auto Rec") {
            if (recorder.active) {
                if (!recorder.pictureMode) {
                    statusView.text = "Finish Rec first (press its Save)"
                } else {
                    val message = recorder.finish()
                    statusView.text = message
                    if (!message.startsWith("Still reading")) {
                        autoRecButton?.text = "Auto Rec"
                        refreshOrderLabel()
                    }
                }
            } else if (recCounting) {
                recToken += 1
                recCounting = false
                statusView.text = "Recording cancelled"
            } else {
                beginRecording(true)
            }
        }
        autoRecButton = autoRec

        val auto = makeButton("Auto") {
            if (AutoRunner.running || autoCounting) {
                autoToken += 1
                autoCounting = false
                AutoRunner.stop()
                autoButton?.text = "Auto"
                statusView.text = "Auto stopped"
            } else if (busy()) {
                statusView.text = "Press Stop first"
            } else {
                val set = AutoStore.active(me)
                if (set == null || set.rules.isEmpty()) {
                    statusView.text = "No Auto set yet. Use Auto Rec first."
                } else if (ScreenCaptureService.instance == null) {
                    statusView.text =
                        "Screen capture is OFF. Open a macro in the app and tap Start screen capture first."
                } else {
                    autoCounting = true
                    autoToken += 1
                    val myToken = autoToken
                    autoButton?.text = "Auto off"
                    fun tick(n: Int) {
                        if (myToken != autoToken) return
                        if (n == 0) {
                            autoCounting = false
                            AutoRunner.start(
                                me,
                                set,
                                { statusView.text = it },
                                { autoButton?.text = "Auto" }
                            )
                            return
                        }
                        statusView.text = "Auto '${set.name}' starts in $n..."
                        mainHandler.postDelayed({ tick(n - 1) }, 1000)
                    }
                    tick(3)
                }
            }
        }
        autoButton = auto

        val order = makeButton("Any order") {
            val set = AutoStore.active(me)
            if (set == null) {
                statusView.text = "No Auto set yet. Use Auto Rec first."
            } else {
                val updated = set.copy(ordered = !set.ordered)
                AutoStore.save(me, AutoStore.load(me).map { if (it.id == set.id) updated else it })
                refreshOrderLabel()
                statusView.text = if (updated.ordered) {
                    "Auto: in order (rule 1, then 2, then 3...)"
                } else {
                    "Auto: any order (whichever shows up)"
                }
                if (AutoRunner.running) {
                    statusView.text = statusView.text.toString() + ". Restart Auto to apply."
                }
            }
        }
        orderButton = order
        refreshOrderLabel()

        val spot = makeButton(if (recorder.spotMode) "Tap: a spot" else "Tap: on it") {
            if (recorder.active || recCounting) {
                statusView.text = "Change this before you start recording"
            } else {
                recorder.spotMode = !recorder.spotMode
                spotButton?.text = if (recorder.spotMode) "Tap: a spot" else "Tap: on it"
                statusView.text = if (recorder.spotMode) {
                    "Spot mode: when you record, the first tap picks what to watch for (not pressed), the second tap picks the spot to press."
                } else {
                    "On-it mode: Auto taps the thing it finds."
                }
            }
        }
        spotButton = spot

        val gap = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { rightMargin = dp(6) }
        row1.addView(play, gap)
        row1.addView(stop, gap)
        row1.addView(rec, gap)
        row1.addView(hide)
        row2.addView(autoRec, gap)
        row2.addView(auto, gap)
        row2.addView(order)
        row3.addView(spot)

        root.addView(title)
        root.addView(statusView)
        root.addView(row1)
        root.addView(row2)
        root.addView(row3)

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
