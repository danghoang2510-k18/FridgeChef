package com.example.ui.screens

internal fun stepDurationLabel(seconds: Int): String = when {
    seconds <= 0 -> "Không đặt hẹn giờ"
    seconds < 60 -> "$seconds giây"
    seconds % 60 == 0 -> "${seconds / 60} phút"
    else -> "${seconds / 60} phút ${seconds % 60} giây"
}
