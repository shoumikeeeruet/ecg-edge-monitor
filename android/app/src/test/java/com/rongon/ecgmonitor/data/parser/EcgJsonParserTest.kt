package com.rongon.ecgmonitor.data.parser

import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EcgJsonParserTest {

    private val valid = """{"v":1,"seq":42,"t":210000,"lead_off":false,""" +
        """"quality":{"label":"Good","conf":0.97},"rhythm":{"label":"Normal","conf":0.91},""" +
        """"beats":{"N":6,"S":0,"V":1},"hr":72}"""

    @Test
    fun validLine_parsesAllFields() {
        val r = EcgJsonParser.parse(valid, now = 1000L).getOrThrow()
        assertEquals(1000L, r.phoneTimestamp)
        assertEquals(1, r.version)
        assertEquals(42L, r.seq)
        assertEquals(210000L, r.deviceUptimeMs)
        assertFalse(r.leadOff)
        assertEquals(QualityLabel.GOOD, r.quality)
        assertEquals(0.97f, r.qualityConf!!, 0.001f)
        assertEquals(RhythmLabel.NORMAL, r.rhythm)
        assertEquals(6, r.nCount)
        assertEquals(0, r.sCount)
        assertEquals(1, r.vCount)
        assertEquals(72, r.hr)
        assertTrue(r.isValid)
    }

    @Test
    fun missingOptionalFields_areNull() {
        val r = EcgJsonParser.parse(
            """{"lead_off":true,"quality":{"label":"bad"},"rhythm":{"label":"AF"}}""",
        ).getOrThrow()
        assertTrue(r.leadOff)
        assertEquals(1, r.version)
        assertNull(r.seq)
        assertNull(r.hr)
        assertNull(r.nCount)
        assertNull(r.qualityConf)
        assertEquals(QualityLabel.BAD, r.quality)
        assertEquals(RhythmLabel.AF, r.rhythm)
        assertFalse(r.isValid)
    }

    @Test
    fun unknownLabelsAndExtraFields_areTolerated() {
        val r = EcgJsonParser.parse(
            """{"lead_off":false,"quality":{"label":"Excellent"},"rhythm":{"label":"VT"},"extra":[1,2]}""",
        ).getOrThrow()
        assertEquals(QualityLabel.UNKNOWN, r.quality)
        assertEquals(RhythmLabel.UNKNOWN, r.rhythm)
    }

    @Test
    fun labelsAreCaseInsensitive() {
        val r = EcgJsonParser.parse(
            """{"lead_off":false,"quality":{"label":"USABLE"},"rhythm":{"label":"other"}}""",
        ).getOrThrow()
        assertEquals(QualityLabel.USABLE, r.quality)
        assertEquals(RhythmLabel.OTHER, r.rhythm)
    }

    @Test
    fun malformedJson_returnsFailure() {
        assertTrue(EcgJsonParser.parse("{\"lead_off\":false,\"quality\":").isFailure)
        assertTrue(EcgJsonParser.parse("hello").isFailure)
        assertTrue(EcgJsonParser.parse("").isFailure)
        assertTrue(EcgJsonParser.parse("[1,2,3]").isFailure)
    }

    @Test
    fun missingRequiredField_returnsFailure() {
        assertTrue(EcgJsonParser.parse("""{"quality":{"label":"Good"},"rhythm":{"label":"AF"}}""").isFailure)
        assertTrue(EcgJsonParser.parse("""{"lead_off":false,"rhythm":{"label":"AF"}}""").isFailure)
    }

    @Test
    fun leadOffAsNumber_isAccepted() {
        val r = EcgJsonParser.parse(
            """{"lead_off":1,"quality":{"label":"Bad"},"rhythm":{"label":"Other"}}""",
        ).getOrThrow()
        assertTrue(r.leadOff)
    }

    @Test
    fun outOfRangeValues_areClamped() {
        val r = EcgJsonParser.parse(
            """{"lead_off":false,"quality":{"label":"Good","conf":1.7},"rhythm":{"label":"AF","conf":-2},""" +
                """"beats":{"N":-3},"hr":900}""",
        ).getOrThrow()
        assertEquals(1f, r.qualityConf!!, 0f)
        assertEquals(0f, r.rhythmConf!!, 0f)
        assertEquals(0, r.nCount)
        assertNull(r.hr)
    }
}
