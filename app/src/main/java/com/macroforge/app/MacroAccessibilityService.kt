package com.macroforge.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot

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
        panel = null
        try {
            windowManager?.removeView(p)
        } catch (e: Exception) {
        }
    }

    private fun bg(
        color: Int,
        radius: Int,
        oval: Boolean = false,
        strokeColor: Int = 0,
        strokeWidth: Int = 0
    ): GradientDrawable {
        return GradientDrawable().apply {
            if (oval) {
                shape = GradientDrawable.OVAL
            } else {
                cornerRadius = radius.toFloat()
            }
            setColor(color)
            if (strokeWidth > 0) setStroke(strokeWidth, strokeColor)
        }
    }

    private fun makeButton(label: String, color: Int, onClick: () -> Unit): Button {
        val d = resources.displayMetrics.density
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            background = bg(color, (14 * d).toInt())
            stateListAnimator = null
            minWidth = 0
            minHeight = 0
            minimumWidth = 0
            minimumHeight = 0
            setPadding((8 * d).toInt(), (9 * d).toInt(), (8 * d).toInt(), (9 * d).toInt())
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

        val purple = Color.rgb(103, 80, 164)
        val green = Color.rgb(46, 125, 50)
        val red = Color.rgb(198, 40, 40)
        val blue = Color.rgb(21, 101, 192)
        val neutral = Color.rgb(64, 59, 88)

        val container = FrameLayout(this)
        val panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg(
                Color.argb(244, 27, 25, 40),
                dp(20),
                strokeColor = Color.argb(70, 255, 255, 255),
                strokeWidth = dp(1)
            )
            setPadding(dp(12), dp(8), dp(12), dp(12))
            minimumWidth = dp(250)
        }
        val bubble = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            text = "M"
        }
        container.addView(
            panelView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        container.addView(bubble, FrameLayout.LayoutParams(dp(52), dp(52)))
        bubble.visibility = View.GONE

        val title = TextView(this).apply {
            text = "MacroForge"
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(8), 0, dp(8))
        }
        val minimize = TextView(this).apply {
            text = "–"
            setTextColor(Color.WHITE)
            textSize = 20f
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }
        val close = TextView(this).apply {
            text = "×"
            setTextColor(Color.rgb(255, 138, 128))
            textSize = 20f
            setPadding(dp(12), dp(4), dp(4), dp(4))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(minimize)
        header.addView(close)

        val statusView = TextView(this).apply {
            text = "Ready"
            setTextColor(Color.rgb(205, 200, 220))
            textSize = 12f
            maxWidth = dp(250)
            maxLines = 4
            setPadding(0, 0, 0, dp(4))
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

        fun refreshBubble() {
            val state = when {
                recorder.active || recCounting -> "REC" to red
                AutoRunner.running || autoCounting -> "AUTO" to green
                MacroRunner.running || counting -> "PLAY" to blue
                else -> "M" to purple
            }
            bubble.text = state.first
            bubble.background = bg(
                state.second,
                0,
                oval = true,
                strokeColor = Color.argb(170, 255, 255, 255),
                strokeWidth = dp(2)
            )
        }

        fun clamp() {
            container.post {
                val w = container.width
                val h = container.height
                val maxX = maxOf(0, resources.displayMetrics.widthPixels - w)
                val maxY = maxOf(0, resources.displayMetrics.heightPixels - h)
                params.x = params.x.coerceIn(0, maxX)
                params.y = params.y.coerceIn(0, maxY)
                try {
                    wm.updateViewLayout(container, params)
                } catch (e: Exception) {
                }
            }
        }

        fun collapse() {
            panelView.visibility = View.GONE
            bubble.visibility = View.VISIBLE
            refreshBubble()
            clamp()
        }

        fun expand() {
            bubble.visibility = View.GONE
            panelView.visibility = View.VISIBLE
            clamp()
        }

        fun attachDrag(handle: View, onTap: (() -> Unit)?) {
            var startX = 0
            var startY = 0
            var touchX = 0f
            var touchY = 0f
            var moved = false
            handle.setOnTouchListener { _, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchX = e.rawX
                        touchY = e.rawY
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - touchX
                        val dy = e.rawY - touchY
                        if (!moved && hypot(dx, dy) > dp(8)) moved = true
                        if (moved) {
                            params.x = startX + dx.toInt()
                            params.y = startY + dy.toInt()
                            wm.updateViewLayout(container, params)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) onTap?.invoke()
                        true
                    }
                    else -> true
                }
            }
        }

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
                        "Rec on. Do your taps, then tap the bubble and press Save."
                    } else if (recorder.spotMode) {
                        "Auto Rec (spot). Tap what to watch for (not pressed), then the spot to press. Tap the bubble and press Save when done."
                    } else {
                        "Auto Rec on. Tap things you want it to find. Tap the bubble and press Save when done."
                    }
                    if (auto) autoRecButton?.text = "Save" else recButton?.text = "Save"
                    collapse()
                    try {
                        wm.removeView(container)
                        wm.addView(container, params)
                    } catch (e: Exception) {
                    }
                    return
                }
                statusView.text = "Recording starts in $n..."
                mainHandler.postDelayed({ tick(n - 1) }, 1000)
            }
            tick(3)
        }

        val play = makeButton("Play", green) {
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
                        collapse()
                        return
                    }
                    statusView.text = "Starting in $n..."
                    mainHandler.postDelayed({ tick(n - 1) }, 1000)
                }
                tick(3)
            }
        }

        val stop = makeButton("Stop", red) {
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
            refreshBubble()
        }

        val rec = makeButton("Rec", purple) {
            if (recorder.active) {
                if (recorder.pictureMode) {
                    statusView.text = "Finish Auto Rec first (press its Save)"
                } else {
                    statusView.text = recorder.finish()
                    recButton?.text = "Rec"
                    refreshBubble()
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

        val autoRec = makeButton("Auto Rec", purple) {
            if (recorder.active) {
                if (!recorder.pictureMode) {
                    statusView.text = "Finish Rec first (press its Save)"
                } else {
                    val message = recorder.finish()
                    statusView.text = message
                    if (!message.startsWith("Still reading")) {
                        autoRecButton?.text = "Auto Rec"
                        refreshOrderLabel()
                        refreshBubble()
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

        val auto = makeButton("Auto", green) {
            if (AutoRunner.running || autoCounting) {
                autoToken += 1
                autoCounting = false
                AutoRunner.stop()
                autoButton?.text = "Auto"
                statusView.text = "Auto stopped"
                refreshBubble()
            } else if (busy()) {
                statusView.text = "Press Stop first"
            } else {
                val set = AutoStore.active(me)
                if (set == null || set.rules.isEmpty()) {
                    statusView.text = "No Auto set yet. Use Auto Rec first."
                } else if (ScreenCaptureService.instance == null &&
                    set.rules.any { it.kind != "button" }
                ) {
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
                            collapse()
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

        val order = makeButton("Any order", neutral) {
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

        val spot = makeButton(if (recorder.spotMode) "Tap: a spot" else "Tap: on it", neutral) {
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

        fun row(vararg views: View): LinearLayout {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(6), 0, 0)
            }
            views.forEachIndexed { i, v ->
                val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                if (i < views
