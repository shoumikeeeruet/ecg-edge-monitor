package com.rongon.ecgmonitor.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineAssemblerTest {

    @Test
    fun splitPacket_isJoined() {
        val a = LineAssembler()
        assertTrue(a.feed("{\"lead_off\":fal").isEmpty())
        assertEquals(listOf("{\"lead_off\":false}"), a.feed("se}\n"))
    }

    @Test
    fun twoLinesInOneChunk_areBothReturned() {
        val a = LineAssembler()
        assertEquals(listOf("{\"a\":1}", "{\"b\":2}"), a.feed("{\"a\":1}\n{\"b\":2}\n"))
    }

    @Test
    fun incompleteLastLine_isKeptForLater() {
        val a = LineAssembler()
        assertEquals(listOf("one"), a.feed("one\ntw"))
        assertEquals(listOf("two"), a.feed("o\n"))
    }

    @Test
    fun crlfAndBlankLines_areHandled() {
        val a = LineAssembler()
        assertEquals(listOf("x", "y"), a.feed("x\r\n\r\n\ny\n"))
    }

    @Test
    fun overlongGarbage_isDroppedUntilNextNewline() {
        val a = LineAssembler(maxLineBytes = 10)
        assertTrue(a.feed("0123456789ABCDEF").isEmpty())
        assertEquals(listOf("ok"), a.feed("GHI\nok\n"))
        assertEquals(1L, a.droppedFragments)
    }

    @Test
    fun multiByteCharacterSplitAcrossPackets_isDecoded() {
        val bytes = "রং\n".toByteArray(Charsets.UTF_8)
        val a = LineAssembler()
        assertTrue(a.feed(bytes.copyOfRange(0, 2)).isEmpty())
        assertEquals(listOf("রং"), a.feed(bytes.copyOfRange(2, bytes.size)))
    }

    @Test
    fun parserAndAssembler_workTogether() {
        val a = LineAssembler()
        val chunks = listOf(
            "{\"lead_off\":false,\"quality\":{\"lab",
            "el\":\"Good\"},\"rhythm\":{\"label\":\"AF\"}}\n{garbage}\n{\"lead_off\":true,",
            "\"quality\":{\"label\":\"Bad\"},\"rhythm\":{\"label\":\"Other\"}}\n",
        )
        val results = chunks.flatMap { a.feed(it) }.map { EcgJsonParser.parse(it) }
        assertEquals(3, results.size)
        assertEquals(2, results.count { it.isSuccess })
        assertEquals(1, results.count { it.isFailure })
    }
}
