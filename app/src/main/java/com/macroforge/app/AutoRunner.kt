package com.macroforge.app

import android.graphics.Bitmap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object AutoRunner {
    @Volatile
    var running = false
    private var token = 0

    fun start(
        service: MacroAccessibilityService,
        set: AutoSet,
        status: (String) -> Unit,
        finish: () -> Unit
    ) {
        token += 1
        val myToken = token
        running = true
        val targets: List<Bitmap?> = set.rules.map {
            if (it.kind == "text") null else TargetStore.load(service, it.target)
        }

        Thread {
            var next = 0
            var actions = 0
            var scans = 0
            var message = ""
            val lastFired = LongArray(set.rules.size)

            while (running && myToken == token) {
                val capture = ScreenCaptureService.instance
                if (capture == null) {
                    message = "Auto stopped: screen capture is off"
                    break
                }
                val frame = capture.capture()
                if (frame != null && set.rules.isNotEmpty()) {
                    var full: OcrResult? = null
                    val order = if (set.ordered) listOf(next) else set.rules.indices.toList()
                    for (i in order) {
                        if (!running || myToken != token) break
                        val rule = set.rules[i]
                        if (System.currentTimeMillis() - lastFired[i] < set.cooldownMs) continue

                        var fx = -1
                        var fy = -1
                        try {
                            if (rule.kind == "text") {
                                if (rule.text.isNotBlank()) {
                                    if (rule.local && rule.rw >= 8 && rule.rh >= 8) {
                                        val l = rule.rx.coerceIn(0, frame.width - 8)
                                        val t = rule.ry.coerceIn(0, frame.height - 8)
                                        val w = rule.rw.coerceAtMost(frame.width - l)
                                        val h = rule.rh.coerceAtMost(frame.height - t)
                                        val crop = Bitmap.createBitmap(frame, l, t, w, h)
                                        val hit = Ocr.find(Ocr.read(crop), rule.text, rule.exact)
                                        if (hit != null) {
                                            fx = l + hit.box.centerX()
                                            fy = t + hit.box.centerY()
                                        }
                                    } else {
                                        val res = full ?: Ocr.read(frame).also { full = it }
                                        val hit = Ocr.find(res, rule.text, rule.exact)
                                        if (hit != null) {
                                            fx = hit.box.centerX()
                                            fy = hit.box.centerY()
                                        }
                                    }
                                }
                            } else {
                                val t = targets[i]
                                if (t != null) {
                                    val m = Vision.find(frame, t, 0.5)
                                    if (m != null && m.score >= rule.threshold / 100.0) {
                                        fx = m.x
                                        fy = m.y
                                    }
                                }
                            }
                        } catch (e: Throwable) {
                            fx = -1
                        }

                        if (fx >= 0) {
                            val px = if (rule.tapX >= 0) rule.tapX else fx
                            val py = if (rule.tapY >= 0) rule.tapY else fy
                            perform(service, rule, px, py)
                            lastFired[i] = System.currentTimeMillis()
                            actions += 1
                            if (set.ordered) next = (next + 1) % set.rules.size
                            break
                        }
                    }
                }
                scans += 1
                val line = if (set.ordered) {
                    "Auto (in order): waiting for ${next + 1}/${set.rules.size}, $actions actions"
                } else {
                    "Auto (any order): $actions actions, $scans scans"
                }
                mainHandler.post { if (myToken == token) status(line) }
                try {
                    Thread.sleep(set.scanMs.coerceIn(100L, 5000L))
                } catch (e: InterruptedException) {
                    break
                }
            }

            if (myToken == token) {
                running = false
                mainHandler.post {
                    if (message.isNotEmpty()) status(message)
                    finish()
                }
            }
        }.start()
    }

    fun stop() {
        running = false
        token += 1
    }

    private fun perform(service: MacroAccessibilityService, rule: AutoRule, px: Int, py: Int) {
        val latch = CountDownLatch(1)
        val done: (Boolean) -> Unit = { latch.countDown() }
        val cap = ScreenCaptureService.instance
        val metrics = service.resources.displayMetrics
        val maxX = ((cap?.width ?: metrics.widthPixels) - 1).toFloat()
        val maxY = ((cap?.height ?: metrics.heightPixels) - 1).toFloat()
        mainHandler.post {
            val x = px.toFloat().coerceIn(0f, maxX)
            val y = py.toFloat().coerceIn(0f, maxY)
            when (rule.action) {
                "hold" -> service.tap(x, y, rule.holdMs.coerceIn(100L, 10000L), done)
                "swipe" -> service.swipe(
                    x,
                    y,
                    (px + rule.dx).toFloat().coerceIn(0f, maxX),
                    (py + rule.dy).toFloat().coerceIn(0f, maxY),
                    rule.holdMs.coerceIn(100L, 5000L),
                    done
                )
                else -> service.tap(x, y, 50, done)
            }
        }
        try {
            latch.await(3, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
        }
    }
}
