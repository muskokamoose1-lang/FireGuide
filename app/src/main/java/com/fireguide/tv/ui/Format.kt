package com.fireguide.tv.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun ago(ms: Long): String {
    if (ms <= 0) return "never"
    val minutes = (System.currentTimeMillis() - ms) / 60000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 48 * 60 -> "${minutes / 60} h ago"
        else -> "${minutes / 1440} days ago"
    }
}

fun timeLabel(ms: Long): String = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ms))

fun dayLabel(ms: Long): String = SimpleDateFormat("EEE MMM d", Locale.getDefault()).format(Date(ms))

fun dateLabel(ms: Long): String = if (ms <= 0) "unknown" else SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(ms))

fun everyLabel(hours: Int): String = when {
    hours < 0 -> "Every time the app opens"
    hours == 0 -> "Manual only"
    hours == 168 -> "Every week"
    hours % 24 == 0 && hours > 24 -> "Every ${hours / 24} days"
    hours == 24 -> "Every 24 hours"
    else -> "Every $hours hours"
}
