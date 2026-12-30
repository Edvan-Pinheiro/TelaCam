package com.telaview.capture.model

import com.serenegiant.usb.Size

data class ResolutionItem(
    val width: Int,
    val height: Int,
    val fps: Int = 60,
    val isSelected: Boolean = false,
    val rawSize: Size? = null
) {
    val title: String
        get() = when {
            width == 1920 && height == 1080 -> if (fps >= 60) "1080p 60FPS" else "1080p FHD"
            width == 1280 && height == 720 -> if (fps >= 60) "720p 60FPS" else "720p HD"
            width == 2560 && height == 1440 -> "2K QHD"
            width == 3840 && height == 2160 -> "4K UHD"
            width == 640 && height == 480 -> "480p SD"
            else -> "${width}x${height} ${fps}fps"
        }

    val dockTitle: String
        get() = when {
            width == 1920 && height == 1080 -> if (fps >= 60) "1080p 60" else "1080p"
            width == 1280 && height == 720 -> if (fps >= 60) "720p 60" else "720p"
            width == 2560 && height == 1440 -> "2K ${fps}"
            width == 3840 && height == 2160 -> "4K ${fps}"
            width == 640 && height == 480 -> "480p"
            else -> "${height}p ${fps}"
        }

    val subtitle: String
        get() = "${width} × ${height} • ${fps} FPS"

    val isFullHd: Boolean
        get() = width == 1920 && height == 1080
}
