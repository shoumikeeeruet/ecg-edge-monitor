package com.rongon.ecgmonitor.transport.demo

import com.rongon.ecgmonitor.data.parser.EcgJsonParser
import com.rongon.ecgmonitor.domain.model.DemoScenario
import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoScriptTest {

    @Test
    fun everyScenarioProducesParsableLines() {
        for (scenario in DemoScenario.entries) {
            val script = DemoScript(scenario)
            repeat(60) {
                val line = script.next()
                assertTrue("$scenario: $line", EcgJsonParser.parse(line).isSuccess)
            }
        }
    }

    @Test
    fun fullTourShowsEveryState() {
        val script = DemoScript(DemoScenario.FULL_TOUR)
        val readings = (1..48).map { EcgJsonParser.parse(script.next()).getOrThrow() }
        assertTrue(readings.any { it.quality == QualityLabel.GOOD })
        assertTrue(readings.any { it.quality == QualityLabel.USABLE })
        assertTrue(readings.any { it.quality == QualityLabel.BAD && !it.leadOff })
        assertTrue(readings.any { it.leadOff })
        assertTrue(readings.any { it.rhythm == RhythmLabel.NORMAL })
        assertTrue(readings.any { it.rhythm == RhythmLabel.AF && it.isValid })
        assertTrue(readings.any { it.rhythm == RhythmLabel.OTHER && it.isValid })
        assertTrue(readings.any { (it.vCount ?: 0) > 0 })
    }
}
