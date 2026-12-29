package com.studyguard.app

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formats {

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "0초"
        val totalSeconds = ms / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0L -> "${hours}시간 ${minutes}분"
            minutes > 0L -> "${minutes}분 ${seconds}초"
            else -> "${seconds}초"
        }
    }

    fun formatMinutesShort(ms: Long): String {
        val minutes = ms / 60_000L
        return if (minutes <= 0L) "1분 미만" else "${minutes}분"
    }

    fun formatDateTime(ms: Long): String =
        SimpleDateFormat("M/d HH:mm", Locale.KOREA).format(Date(ms))
}
