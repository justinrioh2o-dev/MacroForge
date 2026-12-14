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
            if (it.kind == "image") TargetStore.load(service, it.target) else null
        }
        val groupIds = set.rules.map { groupOf(it, set.ordered) }
        val members: Map<Int, List<Int>> = set.rules.indices.groupBy { groupIds[it] }
        val needsCapture = set.rules.any { it.kind != "button" }

        Thread {
            var actions = 0
            var scans = 0
            var message = ""
            val pointer = HashMap<Int, Int>()
            val lastFired = LongArray(set.rules.size)

            while (running && myToken == token) {
                val capture = ScreenCaptureService.instance
                if (capture == null && needsCapture) {
                    message = "Auto stopped: screen capture is off"
                    break
                }
                val frame = capture?.capture()

                // Any-order rules are always active. A sequence group only has its next rule active.
                val candidates = mutableListOf<Int>()
                for ((g, list) in members) {
                    if (g == 0) {
                        candidates.addAll(list)
                    } else {
                        candidates.add(list[(pointer[g] ?: 0) % list.size])
                    }
                }
                candidates.sortWith(
                    compareByDescending<Int> { set.rules[it].priority }.thenBy { it }
                )

                var full: OcrResult? = null
                for (i in candidates) {
                    if (!running || myToken != token) break
                    val rule = set.rules[i]
                    if (System.currentTimeMillis() - lastFired[i] < set.cooldownMs) continue

                    var fx = -1
                    var fy = -1
                    try {
                        when (rule.kind) {
                            "button" -> {
                                fx = rule.pressX()
                                fy = rule.pressY()
                            }
                            "text" -> {
                                if (frame != null && rule.text.isNotBlank()) {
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
                            }
                            else -> {
                                val t = targets[i]
                                if (frame != null && t != null) {
                                    val m = Vision.find(frame, t, 0.5)
                                    if (m != null && m.score >= rule.threshold / 100.0) {
                                        fx = m.x
                                        fy = m.y
                                    }
                                }
                            }
                        }
                    } catch (e: Throwable) {
                        fx = -1
                    }

                    if (fx >= 0 && fy >= 0) {
                        val useSpot = rule.kind != "button"
                        val px = if (useSpot && rule.tapX >= 0) rule.tapX else fx
                        val py = if (useSpot && rule.tapY >= 0) rule.tapY else fy
                        perform(service, rule, px, py)
                        lastFired[i] = System.currentTimeMillis()
                        actions += 1
                        val g = groupIds[i]
                        if (g != 0) {
                            val size = members[g]?.size ?: 1
                            pointer[g] = ((pointer[g] ?: 0) + 1) % size
                        }
                        break
                    }
                }

                scans += 1
                val seqParts = members.filterKeys { it != 0 }.map { (g, list) ->
                    val name = if (g >= 100000) "all" else g.toString()
                    "seq $name: next ${(pointer[g] ?: 0) % list.size + 1}/${list.size}"
                }
                val line = "Auto: $actions actions, $scans scans" +
                    if (seqParts.isEmpty()) "" else " | " + seqParts.joinToString(", ")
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
