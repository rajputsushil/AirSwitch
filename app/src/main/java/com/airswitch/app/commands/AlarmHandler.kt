package com.airswitch.app.commands

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import java.util.Locale

object AlarmHandler {

    private val TIME_REGEX = Regex(
        """\b(\d{1,2})(?:(?::|\s+)(\d{2}))?(?:\s*(am|pm|a\.m\.|p\.m\.|morning|afternoon|evening|night))?\b"""
    )

    fun setAlarm(
        context: Context,
        hour: Int,
        minute: Int,
        message: String? = null
    ): Boolean {
        if (hour !in 0..23 || minute !in 0..59) return false

        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                if (!message.isNullOrBlank()) {
                    putExtra(AlarmClock.EXTRA_MESSAGE, message.trim())
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun dismissAlarm(context: Context): Boolean {
        return try {
            val intent = Intent(AlarmClock.ACTION_DISMISS_ALARM).apply {
                putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun parseAlarmTime(spoken: String): Pair<Int, Int>? {
        val normalized = spoken.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return null

        val match = TIME_REGEX.find(normalized) ?: return null
        val rawHour = match.groupValues[1].toIntOrNull() ?: return null
        val minuteStr = match.groupValues[2]
        val minute = if (minuteStr.isEmpty()) 0 else minuteStr.toIntOrNull() ?: return null
        val period = match.groupValues[3]

        if (minute !in 0..59) return null

        val hour = when {
            period.isEmpty() -> {
                if (rawHour !in 0..23) return null
                // Require either explicit minute or period to avoid matching arbitrary numbers
                if (minuteStr.isEmpty() && !normalized.contains("o'clock") && !normalized.contains("oclock")) {
                    return null
                }
                rawHour
            }
            period == "am" || period == "a.m." || period == "morning" -> {
                if (rawHour !in 1..12) return null
                if (rawHour == 12) 0 else rawHour
            }
            period == "pm" || period == "p.m." || period == "afternoon" || period == "evening" || period == "night" -> {
                if (rawHour !in 1..12) return null
                if (rawHour == 12) 12 else rawHour + 12
            }
            else -> return null
        }

        return Pair(hour, minute)
    }
}
