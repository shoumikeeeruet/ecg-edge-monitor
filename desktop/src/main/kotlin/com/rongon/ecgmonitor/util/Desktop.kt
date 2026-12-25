package com.rongon.ecgmonitor.util

import com.rongon.ecgmonitor.STRING_TABLE
import com.sun.jna.Native
import com.sun.jna.win32.StdCallLibrary
import java.io.File
import java.util.concurrent.Executors

/** Stand-in for Android's `Context`. */
object DesktopContext

val isWindows: Boolean = System.getProperty("os.name").startsWith("Windows")

/** Text lookup for code outside Compose. */
object Strings {
    fun get(id: Int, vararg args: Any): String {
        val text = STRING_TABLE[id]
        return if (args.isEmpty()) text else String.format(text, *args)
    }
}

/** Folder for the database and the settings, e.g. `C:\Users\me\AppData\Local\ECG Edge Monitor Data`. */
fun appDataDir(): File {
    System.getProperty("ecg.dataDir")?.let { return File(it) }
    val base = System.getenv("LOCALAPPDATA")?.takeIf { isWindows } ?: "${System.getProperty("user.home")}/.local/share"
    return File(base, "ECG Edge Monitor Data")
}

/** Opens a Windows settings page such as `ms-settings:bluetooth`. */
internal fun openWindowsSettings(uri: String) {
    if (!isWindows) return
    try {
        ProcessBuilder("explorer.exe", uri).start()
    } catch (_: java.io.IOException) {
        // Nothing useful to do: the user can still open Settings by hand.
    }
}

/** Stops Windows from going to sleep by itself while monitoring runs. */
object KeepAwake {
    @Suppress("FunctionName")
    private interface Kernel32 : StdCallLibrary {
        fun SetThreadExecutionState(flags: Int): Int
    }

    private const val ES_CONTINUOUS = 0x80000000.toInt()
    private const val ES_SYSTEM_REQUIRED = 0x00000001

    // Windows ties the request to the calling thread, so one thread is kept for it.
    private val thread by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "keep-awake").apply { isDaemon = true } }
    }
    private val kernel32 by lazy { Native.load("kernel32", Kernel32::class.java) }

    fun set(on: Boolean) {
        if (!isWindows) return
        thread.execute {
            kernel32.SetThreadExecutionState(if (on) ES_CONTINUOUS or ES_SYSTEM_REQUIRED else ES_CONTINUOUS)
        }
    }
}
