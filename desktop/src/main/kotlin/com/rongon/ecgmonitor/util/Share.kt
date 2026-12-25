package com.rongon.ecgmonitor.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.swing.JOptionPane
import javax.swing.filechooser.FileSystemView

/** Saves text with the Windows "Save as" dialog (Android opens the share sheet here). */
object Share {

    suspend fun shareCsv(@Suppress("UNUSED_PARAMETER") context: DesktopContext, baseName: String, csv: String, chooserTitle: String) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val dialog = FileDialog(null as Frame?, chooserTitle, FileDialog.SAVE).apply {
            // Start in Documents. Without this, Windows opens the program folder.
            directory = FileSystemView.getFileSystemView().defaultDirectory.path
            file = "${baseName}_$stamp.csv"
            isVisible = true // blocks until the user has chosen
        }
        val name = dialog.file ?: return // cancelled
        val target = File(dialog.directory, if (name.endsWith(".csv", ignoreCase = true)) name else "$name.csv")
        val error = withContext(Dispatchers.IO) {
            try {
                target.writeText(csv)
                if (isWindows) ProcessBuilder("explorer.exe", "/select,", target.absolutePath).start()
                null
            } catch (e: java.io.IOException) {
                e.message ?: "Unknown error"
            }
        }
        if (error != null) {
            JOptionPane.showMessageDialog(null, "Could not save the file.\n$error", chooserTitle, JOptionPane.ERROR_MESSAGE)
        }
    }
}

/** Small formatting helpers shared by screens (same output as on Android). */
object Formats {
    fun dateTime(millis: Long): String =
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

    fun time(millis: Long): String = DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(millis))

    /** e.g. "1 h 05 min", "4 min 10 s". */
    fun duration(ms: Long): String {
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return when {
            h > 0 -> String.format(Locale.US, "%d h %02d min", h, m)
            m > 0 -> String.format(Locale.US, "%d min %02d s", m, s)
            else -> "$s s"
        }
    }

    fun percent(value: Float): String = String.format(Locale.US, "%.0f%%", value)
}
