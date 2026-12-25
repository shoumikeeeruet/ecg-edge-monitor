package com.rongon.ecgmonitor.util

/** Desktop apps on Windows need no runtime permission, so the lists are empty and always granted. */
@Suppress("UNUSED_PARAMETER")
object Permissions {
    val bluetooth: Array<String> = emptyArray()
    val notifications: Array<String> = emptyArray()

    fun openBluetoothSettings(context: DesktopContext) = openWindowsSettings("ms-settings:bluetooth")

    fun openBatterySettings(context: DesktopContext) = openWindowsSettings("ms-settings:powersleep")
}
