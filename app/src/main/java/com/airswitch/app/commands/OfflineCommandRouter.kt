package com.airswitch.app.commands

import android.content.Context
import com.airswitch.app.ai.AiAccessibilityService
import com.airswitch.app.ai.AiHandoffManager
import com.airswitch.app.ai.AiTarget
import java.util.Locale

data class CommandResult(
    val handled: Boolean,
    val spokenReply: String
)

object OfflineCommandRouter {

    private val STOP_ALARM_PHRASES = listOf(
        "stop alarm",
        "stop ringing",
        "dismiss alarm",
        "turn off alarm"
    )

    private val SET_ALARM_PHRASES = listOf(
        "set alarm",
        "wake me up"
    )

    private val VOLUME_REGEX = Regex("""\bvolume\s+(?:to\s+)?(\d{1,3})\s*%?\b""")
    private val OPEN_APP_REGEX = Regex("""\b(?:open|launch)\s+(.+)$""")

    fun route(context: Context, spoken: String): CommandResult {
        val normalized = spoken.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) {
            return fallback()
        }

        // 1. Stop / dismiss alarm
        if (STOP_ALARM_PHRASES.any { normalized.contains(it) }) {
            val dismissed = AlarmHandler.dismissAlarm(context)
            AiAccessibilityService.armDismissAlarm(AiHandoffManager.HANDOFF_WINDOW_MS)
            return if (dismissed) {
                CommandResult(true, "Stopping alarm")
            } else {
                CommandResult(true, "Trying to dismiss alarm")
            }
        }

        // 2. Set alarm
        if (SET_ALARM_PHRASES.any { normalized.contains(it) }) {
            val time = AlarmHandler.parseAlarmTime(normalized)
            return if (time != null) {
                val (hour, minute) = time
                val success = AlarmHandler.setAlarm(context, hour, minute)
                if (success) {
                    CommandResult(true, "Alarm set for ${formatTime(hour, minute)}")
                } else {
                    CommandResult(false, "Could not set alarm")
                }
            } else {
                CommandResult(false, "Please specify a time for the alarm")
            }
        }

        // 3. AI voice handoff
        val aiTarget = when {
            normalized.contains("gemini") -> AiTarget.GEMINI
            normalized.contains("chatgpt") || normalized.contains("chat gpt") -> AiTarget.CHATGPT
            normalized.contains("claude") -> AiTarget.CLAUDE
            else -> null
        }
        if (aiTarget != null) {
            val opened = AiHandoffManager.openTarget(context, aiTarget)
            val displayName = when (aiTarget) {
                AiTarget.GEMINI -> "Gemini"
                AiTarget.CHATGPT -> "ChatGPT"
                AiTarget.CLAUDE -> "Claude"
            }
            return if (opened) {
                CommandResult(true, "Opening $displayName")
            } else {
                CommandResult(false, "Could not open $displayName")
            }
        }

        // 4. Flashlight
        when {
            normalized.contains("flashlight on") ||
                normalized.contains("torch on") ||
                normalized.contains("turn on flashlight") ||
                normalized.contains("turn on torch") -> {
                val ok = DeviceToggleHandler.setFlashlight(context, true)
                return CommandResult(ok, if (ok) "Flashlight on" else "Could not turn on flashlight")
            }
            normalized.contains("flashlight off") ||
                normalized.contains("torch off") ||
                normalized.contains("turn off flashlight") ||
                normalized.contains("turn off torch") -> {
                val ok = DeviceToggleHandler.setFlashlight(context, false)
                return CommandResult(ok, if (ok) "Flashlight off" else "Could not turn off flashlight")
            }
            normalized.contains("toggle flashlight") || normalized.contains("toggle torch") -> {
                val ok = DeviceToggleHandler.toggleFlashlight(context)
                return CommandResult(ok, if (ok) "Toggled flashlight" else "Could not toggle flashlight")
            }
        }

        // 5. Volume / mute (check "unmute" before "mute")
        when {
            normalized.contains("unmute") -> {
                DeviceToggleHandler.unmuteMedia(context)
                return CommandResult(true, "Media unmuted")
            }
            normalized.contains("mute") -> {
                DeviceToggleHandler.muteMedia(context)
                return CommandResult(true, "Media muted")
            }
        }
        VOLUME_REGEX.find(normalized)?.let { match ->
            val percent = match.groupValues[1].toIntOrNull()?.coerceIn(0, 100)
            if (percent != null) {
                DeviceToggleHandler.setVolumePercent(context, percent)
                return CommandResult(true, "Volume set to $percent percent")
            }
        }

        // 6. Open app
        OPEN_APP_REGEX.find(normalized)?.let { match ->
            val appName = match.groupValues[1].trim().trimEnd('.', '?', '!')
            if (appName.isNotEmpty()) {
                val opened = DeviceToggleHandler.openAppByName(context, appName)
                return if (opened) {
                    CommandResult(true, "Opening $appName")
                } else {
                    CommandResult(false, "Could not find app $appName")
                }
            }
        }

        // 7. Math calculation
        val mathResult = MathEvaluator.evaluate(spoken)
        if (mathResult != null) {
            return CommandResult(true, mathResult)
        }

        // 8. Fallback
        return fallback()
    }

    private fun fallback(): CommandResult {
        return CommandResult(false, "I didn't understand. Try Gemini, ChatGPT, or Claude.")
    }

    private fun formatTime(hour24: Int, minute: Int): String {
        val period = if (hour24 < 12) "AM" else "PM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val minuteFormatted = minute.toString().padStart(2, '0')
        return "$hour12:$minuteFormatted $period"
    }
}
