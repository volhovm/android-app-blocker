package dev.volhovm.appblocker

import android.content.Context
import android.content.IntentFilter

/**
 * The key is any plug that makes the phone the USB host, for example a bare USB-C OTG adapter. A charger or a computer
 * does not do this: with them, the phone is the USB device. The adapter has no identity, so the check is not a security boundary.
 *
 * Android does not tell apps the USB role with a public API. The hidden sticky broadcast UsbManager.ACTION_USB_STATE
 * has the extra "host_connected". The port detects an adapter even when no USB device behind it starts.
 */
object UsbHost {
    const val ACTION_USB_STATE = "android.hardware.usb.action.USB_STATE"
    private const val EXTRA_HOST_CONNECTED = "host_connected"

    /** False if the broadcast or the extra is missing, so that a change in Android gives dumb mode. */
    fun isConnected(context: Context): Boolean =
        context.registerReceiver(null, IntentFilter(ACTION_USB_STATE), Context.RECEIVER_EXPORTED)
            ?.getBooleanExtra(EXTRA_HOST_CONNECTED, false) ?: false
}
