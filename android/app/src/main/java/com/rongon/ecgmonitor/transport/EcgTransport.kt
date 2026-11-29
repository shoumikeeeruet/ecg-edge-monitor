package com.rongon.ecgmonitor.transport

import com.rongon.ecgmonitor.data.parser.EcgJsonParser
import com.rongon.ecgmonitor.data.parser.LineAssembler
import com.rongon.ecgmonitor.data.parser.WaveformParser
import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.DeviceTarget
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.LinkStats
import com.rongon.ecgmonitor.domain.model.WaveformBatch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Common contract for every way of receiving readings (BLE, Demo, later Wi-Fi). */
interface EcgTransport {
    val connectionState: StateFlow<ConnectionState>

    /** Parsed, validated readings. Hot flow: only readings that arrive while collecting are seen. */
    val readings: Flow<EcgReading>

    /** Live ECG sample batches (`W,...` lines). Hot flow, may be empty if the device does not stream. */
    val waveform: Flow<WaveformBatch>

    /** Frame / error counters and link details for the Device screen. */
    val linkStats: StateFlow<LinkStats>

    suspend fun connect(target: DeviceTarget)
    suspend fun disconnect()
}

/**
 * Shared NDJSON handling: byte re-assembly, parsing, counters and sequence-gap detection.
 * Subclasses call [onBytes] with raw data and update [state].
 */
abstract class LineBasedTransport : EcgTransport {

    protected val state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = state.asStateFlow()

    private val readingFlow = MutableSharedFlow<EcgReading>(extraBufferCapacity = 64)
    override val readings: SharedFlow<EcgReading> = readingFlow.asSharedFlow()

    private val waveformFlow = MutableSharedFlow<WaveformBatch>(extraBufferCapacity = 128)
    override val waveform: SharedFlow<WaveformBatch> = waveformFlow.asSharedFlow()

    protected val stats = MutableStateFlow(LinkStats())
    override val linkStats: StateFlow<LinkStats> = stats.asStateFlow()

    private val assembler = LineAssembler()
    private var lastSeq: Long? = null
    private val lock = Any()

    /** Feeds raw bytes from the link. Safe to call from any thread. */
    protected fun onBytes(bytes: ByteArray) {
        val lines = synchronized(lock) { assembler.feed(bytes) }
        for (line in lines) {
            val now = System.currentTimeMillis()
            if (WaveformParser.isWaveform(line)) {
                // Live samples: never counted as result frames or parse errors.
                WaveformParser.parse(line, now)?.let { waveformFlow.tryEmit(it) }
                continue
            }
            EcgJsonParser.parse(line, now)
                .onSuccess { reading ->
                    val gap = synchronized(lock) {
                        val prev = lastSeq
                        lastSeq = reading.seq
                        prev != null && reading.seq != null && reading.seq > prev + 1
                    }
                    stats.update {
                        it.copy(
                            frames = it.frames + 1,
                            seqGaps = it.seqGaps + if (gap) 1 else 0,
                            firmwareVersion = reading.version,
                            lastSeen = now,
                        )
                    }
                    readingFlow.tryEmit(reading)
                }
                .onFailure {
                    stats.update { s -> s.copy(parseErrors = s.parseErrors + 1, lastSeen = now) }
                }
        }
    }

    /** Clears partial data after a (re)connect. */
    protected fun resetStream() {
        synchronized(lock) {
            assembler.reset()
            lastSeq = null
        }
    }
}
