package com.telaview.capture.model

enum class AspectRatioMode(val label: String, val ratioWidth: Int, val ratioHeight: Int) {
    RATIO_16_9("16:9", 16, 9),
    RATIO_4_3("4:3", 4, 3),
    RATIO_FIT("Ajustar", 0, 0),
    RATIO_STRETCH("Expandir", -1, -1);

    fun next(): AspectRatioMode {
        val values = entries
        val nextIndex = (ordinal + 1) % values.size
        return values[nextIndex]
    }
}
