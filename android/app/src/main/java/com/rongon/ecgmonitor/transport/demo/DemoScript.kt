package com.rongon.ecgmonitor.transport.demo

import com.rongon.ecgmonitor.domain.model.DemoScenario
import kotlin.random.Random

/**
 * Generates realistic NDJSON lines (same format as the ESP32) for Demo mode.
 * Pure Kotlin and deterministic for a given [seed], so it can be unit-tested.
 */
class DemoScript(private val scenario: DemoScenario, seed: Int = 42) {

    private val random = Random(seed)
    private var tick = 0L
    private var uptimeMs = 0L

    /** Returns the next line (without newline). Each call represents one 5 s window. */
    fun next(): String {
        val frame = frameFor(tick)
        val line = frame.toJson(seq = tick, uptimeMs = uptimeMs)
        tick++
        uptimeMs += 5_000
        return line
    }

    private data class Frame(
        val leadOff: Boolean,
        val quality: String,
        val rhythm: String,
        val hr: Int,
        val s: Int,
        val v: Int,
    )

    private fun frameFor(t: Long): Frame = when (scenario) {
        DemoScenario.FULL_TOUR -> tourFrame((t % 48).toInt())
        DemoScenario.NORMAL -> {
            val q = if (t % 9 == 8L) "Usable" else "Good"
            normal(q, v = if (t % 7 == 3L) 1 else 0)
        }
        DemoScenario.AF_EPISODE -> if ((t % 16) < 4) normal("Good") else af()
        DemoScenario.NOISY -> if (t % 3 == 0L) normal("Usable") else bad()
        DemoScenario.LEAD_OFF -> if ((t % 7) < 3) normal("Good") else leadOff()
    }

    /** 4-minute loop that shows every state once. */
    private fun tourFrame(i: Int): Frame = when (i) {
        in 0..11 -> normal("Good", v = if (i % 4 == 2) 1 else 0)
        in 12..15 -> normal("Usable")
        in 16..19 -> bad()
        in 20..23 -> leadOff()
        in 24..33 -> af()
        in 34..39 -> Frame(false, "Good", "Other", 64 + random.nextInt(0, 30), s = random.nextInt(0, 2), v = 0)
        else -> normal("Good", v = 2)
    }

    private fun normal(quality: String, v: Int = 0) =
        Frame(false, quality, "Normal", 68 + random.nextInt(0, 12), s = 0, v = v)

    private fun af() = Frame(false, "Good", "AF", 95 + random.nextInt(0, 35), s = random.nextInt(0, 2), v = 0)

    private fun bad() = Frame(false, "Bad", "Other", 60 + random.nextInt(0, 60), s = 0, v = 0)

    private fun leadOff() = Frame(true, "Bad", "Other", 0, s = 0, v = 0)

    private fun Frame.toJson(seq: Long, uptimeMs: Long): String {
        val total = if (leadOff) 0 else hr * 5 / 60
        val n = (total - s - v).coerceAtLeast(0)
        val qConf = 0.80 + random.nextDouble() * 0.19
        val rConf = 0.65 + random.nextDouble() * 0.33
        val hrPart = if (leadOff) "" else ",\"hr\":$hr"
        return "{\"v\":1,\"seq\":$seq,\"t\":$uptimeMs,\"lead_off\":$leadOff," +
            "\"quality\":{\"label\":\"$quality\",\"conf\":${"%.2f".format(java.util.Locale.US, qConf)}}," +
            "\"rhythm\":{\"label\":\"$rhythm\",\"conf\":${"%.2f".format(java.util.Locale.US, rConf)}}," +
            "\"beats\":{\"N\":$n,\"S\":${if (leadOff) 0 else s},\"V\":${if (leadOff) 0 else v}}$hrPart}"
    }
}
