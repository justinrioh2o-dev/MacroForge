package com.macroforge.app

import android.os.Handler
import android.os.Looper

val mainHandler = Handler(Looper.getMainLooper())

object MacroRunner {
    @Volatile
    var running = false
    private var token = 0

    fun run(
        service: MacroAccessibilityService,
        steps: List<Step>,
        onStatus: (String) -> Unit,
        onFinish: () -> Unit
    ) {
        running = true
        token += 1
        val myToken = token

        fun next(i: Int) {
            if (myToken != token) return
            if (!running) {
                onStatus("Stopped")
                onFinish()
                return
            }
            if (i >= steps.size) {
                running = false
                onStatus("Done: ${steps.size} steps")
                onFinish()
                return
            }
            val step = steps[i]
            onStatus("Step ${i + 1} of ${steps.size}: ${step.label()}")
            when (step.type) {
                "tap" -> service.tap(step.x.toFloat(), step.y.toFloat()) {
                    mainHandler.postDelayed({ next(i + 1) }, 300)
                }
                "hold" -> service.tap(step.x.toFloat(), step.y.toFloat(), step.ms) {
                    mainHandler.postDelayed({ next(i + 1) }, 300)
                }
                "swipe" -> service.swipe(
                    step.x.toFloat(),
                    step.y.toFloat(),
                    step.x2.toFloat(),
                    step.y2.toFloat(),
                    step.ms
                ) {
                    mainHandler.postDelayed({ next(i + 1) }, 300)
                }
                else -> mainHandler.postDelayed({ next(i + 1) }, step.ms)
            }
        }
        next(0)
    }

    fun stop() {
        running = false
    }
}

fun runTapSequence(
    service: MacroAccessibilityService,
    x: Float,
    y: Float,
    times: Int,
    intervalMs: Long,
    onStatus: (String) -> Unit
) {
    fun step(i: Int) {
        if (i > times) {
            onStatus("Done: $times taps sent")
            return
        }
        service.tap(x, y) { ok ->
            onStatus(if (ok) "Tap $i of $times" else "Tap $i cancelled")
            mainHandler.postDelayed({ step(i + 1) }, intervalMs)
        }
    }
    step(1)
}
