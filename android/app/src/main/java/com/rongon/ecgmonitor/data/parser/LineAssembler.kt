package com.rongon.ecgmonitor.data.parser

import java.io.ByteArrayOutputStream

/**
 * Re-assembles newline-delimited UTF-8 text from arbitrary byte chunks (BLE notifications).
 *
 * Works on bytes, so a multi-byte character split across two packets is decoded correctly.
 * Handles split packets, several lines in one chunk, `\r\n` endings and an incomplete last line.
 * If a line grows beyond [maxLineBytes] without a newline it is dropped (garbage protection).
 * Not thread-safe: call from one coroutine.
 */
class LineAssembler(private val maxLineBytes: Int = 4096) {

    private val buffer = ByteArrayOutputStream()
    private var overflow = false

    /** Number of over-long fragments that were discarded. */
    var droppedFragments: Long = 0
        private set

    /** Adds [chunk] and returns every complete line it finished (without the newline). */
    fun feed(chunk: ByteArray): List<String> {
        val lines = mutableListOf<String>()
        for (b in chunk) {
            if (b == NEWLINE) {
                if (!overflow) {
                    val line = buffer.toString(Charsets.UTF_8.name()).trimEnd('\r')
                    if (line.isNotBlank()) lines += line
                }
                buffer.reset()
                overflow = false
            } else if (!overflow) {
                buffer.write(b.toInt())
                if (buffer.size() > maxLineBytes) {
                    buffer.reset()
                    overflow = true
                    droppedFragments++
                }
            }
        }
        return lines
    }

    /** Text variant of [feed]. */
    fun feed(chunk: String): List<String> = feed(chunk.toByteArray(Charsets.UTF_8))

    /** Clears any partial line, e.g. after a reconnect. */
    fun reset() {
        buffer.reset()
        overflow = false
    }

    private companion object {
        const val NEWLINE: Byte = '\n'.code.toByte()
    }
}
