package com.rongon.ecgmonitor.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileLock

/**
 * Allows only one running copy, because two copies would write to the same database.
 * A second start leaves a small file that asks the first copy to show its window.
 */
class SingleInstance(dir: File) {
    private val lockFile = File(dir.apply { mkdirs() }, "app.lock")
    private val showRequest = File(dir, "show.request")
    private var lock: FileLock? = null

    /** True for the first copy. The lock is held until the process ends. */
    fun acquire(): Boolean {
        lock = RandomAccessFile(lockFile, "rw").channel.tryLock()
        if (lock == null) showRequest.writeText("") else showRequest.delete()
        return lock != null
    }

    /** Emits when the user started the app again. */
    val showRequests: Flow<Unit> = flow {
        while (true) {
            if (showRequest.delete()) emit(Unit)
            delay(500)
        }
    }.flowOn(Dispatchers.IO)
}
