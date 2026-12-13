package com.macroforge.app

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper

val mainHandler = Handler(Looper.getMainLooper())

object MacroRunner {
    @Volatile
    var running = false
    private var token = 0
    private var appContext: Context? = null
    private var service: MacroAccessibilityService? = null
    private var steps: List<Step> = emptyList()
    private var onStatus: (String) -> Unit = {}
    private var onFinish: () -> Unit = {}
    private var repeatCount = 1
    private var gapMs = 500L
    private var loopsDone = 0

    fun run(
        context: Context,
        accessibility: MacroAccessibilityService,
        stepList: List<Step>,
        status: (String) -> Unit,
        finish: () -> Unit,
        repeat: Int = 1,
        gap: Long = 500L
    ) {
        appContext = context.applicationContext
        service = accessibility
        steps = stepList
        onStatus = status
        onFinish = finish
        repeatCount = repeat
        gapMs = gap
        loopsDone = 0
        running = true
        token += 1
        next(0, token)
    }

    fun stop() {
        running = false
    }

    private fun end(message: String) {
        running = false
        onStatus(message)
        onFinish()
    }

    private fun next(i: Int, t: Int) {
        if (t != token) return
        if (!running) {
            end("Stopped")
            return
        }
        if (i >= steps.size) {
            loopsDone += 1
            if (repeatCount == 0 || loopsDone < repeatCount) {
                mainHandler.postDelayed({ next(0, t) }, gapMs)
            } else if (repeatCount == 1) {
                end("Done: ${steps.size} steps")
            } else {
                end("Done: $loopsDone loops")
            }
            return
        }
        val s = service
        if (s == null) {
            end("Accessibility service is off")
            return
        }
        val step = steps[i]
        val prefix = if (repeatCount == 1) {
            ""
        } else if (repeatCount == 0) {
            "Loop ${loopsDone + 1} - "
        } else {
            "Loop ${loopsDone + 1}/$repeatCount - "
        }
        onStatus("${prefix}Step ${i + 1} of ${steps.size}: ${step.label()}")
        when (step.type) {
            "tap" -> s.tap(step.x.toFloat(), step.y.toFloat()) {
                mainHandler.postDelayed({ next(i + 1, t) }, 300)
            }
            "hold" -> s.tap(step.x.toFloat(), step.y.toFloat(), step.ms) {
                mainHandler.postDelayed({ next(i + 1, t) }, 300)
            }
            "swipe" -> s.swipe(
                step.x.toFloat(),
                step.y.toFloat(),
                step.x2.toFloat(),
                step.y2.toFloat(),
                step.ms
            ) {
                mainHandler.postDelayed({ next(i + 1, t) }, 300)
            }
            "findtap", "waitimg" -> {
                val c = appContext
                val target = if (c == null) null else TargetStore.load(c, step.target)
                if (target == null) {
                    end("Target '${step.target}' is missing")
                } else {
                    find(i, t, step, target, System.currentTimeMillis() + step.ms)
                }
            }
            else -> mainHandler.postDelayed({ next(i + 1, t) }, step.ms)
        }
    }

    private fun find(i: Int, t: Int, step: Step, target: Bitmap, deadline: Long) {
        if (t != token) return
        if (!running) {
            end("Stopped")
            return
        }
        val capture = ScreenCaptureService.instance
        if (capture == null) {
            end("Screen capture is not running. Start it first.")
            return
        }
        val bmp = capture.capture()
        Thread {
            val m = try {
                if (bmp == null) null else Vision.find(bmp, target)
            } catch (e: Throwable) {
                null
            }
            mainHandler.post {
                if (t != token) return@post
                if (!running) {
                    end("Stopped")
                    return@post
                }
                val found = m != null && m.score >= step.threshold / 100.0
                if (found && m != null) {
                    if (step.type == "findtap") {
                        val s = service
                        if (s == null) {
                            end("Accessibility service is off")
                        } else {
                            onStatus("Found '${step.target}' (${"%.2f".format(m.score)}). Tapping.")
                            s.tap(m.x.toFloat(), m.y.toFloat()) {
                                mainHandler.postDelayed({ next(i + 1, t) }, 300)
                            }
                        }
                    } else {
                        next(i + 1, t)
                    }
                } else if (System.currentTimeMillis() >= deadline) {
                    end("Timed out: '${step.target}' not found")
                } else {
                    mainHandler.postDelayed({ find(i, t, step, target, deadline) }, 500)
                }
            }
        }.start()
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
