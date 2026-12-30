package com.telaview.capture.model

import android.hardware.usb.UsbDevice
import java.util.Locale

data class CaptureDeviceInfo(
    val device: UsbDevice,
    val name: String,
    val manufacturer: String,
    val vendorId: Int,
    val productId: Int,
    val isSelected: Boolean = false
) {
    val displayName: String
        get() = when {
            name.isNotBlank() && name != "null" -> name
            manufacturer.isNotBlank() && manufacturer != "null" -> "$manufacturer Capture Card"
            else -> "USB Video Capture (${String.format(Locale.US, "%04X:%04X", vendorId, productId)})"
        }

    val idString: String
        get() = String.format(Locale.US, "VID:0x%04X PID:0x%04X", vendorId, productId)
}
