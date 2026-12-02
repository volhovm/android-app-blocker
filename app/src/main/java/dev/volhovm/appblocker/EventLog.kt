package dev.volhovm.appblocker

import android.content.Context
import android.hardware.usb.UsbDevice
import android.util.Log
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Writes each line to logcat and to a file. Logcat drops old lines after a few hours, so a failed switch is often
 * gone from logcat when you look. The file keeps about 1 MB in two parts:
 *   adb shell run-as dev.volhovm.appblocker cat files/events.log.1 files/events.log
 */
object EventLog {
    private const val TAG = "AppBlocker"
    private const val FILE = "events.log"
    private const val MAX_BYTES = 512 * 1024L
    private val time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

    @Synchronized
    fun log(context: Context, message: String, error: Throwable? = null) {
        if (error == null) Log.i(TAG, message) else Log.e(TAG, message, error)
        val file = File(context.filesDir, FILE)
        // The rename replaces the old part.
        if (file.length() > MAX_BYTES) file.renameTo(File(context.filesDir, "$FILE.1"))
        val trace = error?.let { "\n" + Log.getStackTraceString(it).trimEnd() }.orEmpty()
        file.appendText("${time.format(Instant.now())} $message$trace\n")
    }

    fun describe(device: UsbDevice): String =
        "%04x:%04x %s %s".format(device.vendorId, device.productId, device.manufacturerName, device.productName)

    fun describe(devices: Collection<UsbDevice>): String =
        if (devices.isEmpty()) "no USB devices" else devices.joinToString(prefix = "[", postfix = "]") { describe(it) }
}
