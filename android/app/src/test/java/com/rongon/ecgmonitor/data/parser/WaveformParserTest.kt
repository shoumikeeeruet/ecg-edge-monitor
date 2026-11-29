package com.rongon.ecgmonitor.data.parser

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaveformParserTest {

    @Test
    fun parsesBatch() {
        val b = WaveformParser.parse("W,7,10,-20,300", 1L)!!
        assertEquals(7, b.seq)
        assertArrayEquals(intArrayOf(10, -20, 300), b.samples)
    }

    @Test
    fun rejectsGarbage() {
        assertNull(WaveformParser.parse("W,7", 1L))
        assertNull(WaveformParser.parse("W,7,1,x", 1L))
        assertNull(WaveformParser.parse("{\"seq\":1}", 1L))
    }
}
