package com.airswitch.app.ai

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import java.util.Locale

enum class AiTarget(val packageName: String) {
    GEMINI("com.google.android.apps.bard"),
    CHATGPT("com.openai.chatgpt"),
    CLAUDE("com.anthropic.claude")
}

object AiHandoffManager {

    private const val PREFS_NAME = "airswitch_ai_prefs"
    private const val KEY_DEFAULT_TARGET = "default_ai_target"
    private const val KEY_KEYWORDS_PREFIX = "keywords_"

    const val HANDOFF_WINDOW_MS = 5_000L

    private val DEFAULT_KEYWORDS = mapOf(
        AiTarget.GEMINI to listOf("live", "voice", "microphone", "talk"),
        AiTarget.CHATGPT to listOf("voice", "use voice mode", "start voice", "talk"),
        AiTarget.CLAUDE to listOf("voice", "start voice", "microphone", "speak")
    )

    fun getDefaultTarget(context: Context): AiTarget {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_DEFAULT_TARGET, AiTarget.GEMINI.name)
        return try {
            AiTarget.valueOf(stored ?: AiTarget.GEMINI.name)
        } catch (_: IllegalArgumentException) {
            AiTarget.GEMINI
        }
    }

    fun setDefaultTarget(context: Context, target: AiTarget) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_DEFAULT_TARGET, target.name).apply()
    }

    fun getKeywords(context: Context, target: AiTarget): List<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_KEYWORDS_PREFIX + target.name, null)
        val parsed = raw
            ?.split(",")
            ?.map { it.trim().lowercase(Locale.ROOT) }
            ?.filter { it.isNotEmpty() }
        return if (parsed.isNullOrEmpty()) {
            DEFAULT_KEYWORDS[target].orEmpty()
        } else {
            parsed
        }
    }

    fun setKeywords(context: Context, target: AiTarget, keywords: List<String>) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cleaned = keywords
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .joinToString(",")
        prefs.edit().putString(KEY_KEYWORDS_PREFIX + target.name, cleaned).apply()
    }

    fun openTarget(context: Context, target: AiTarget): Boolean {
        return when (target) {
            AiTarget.GEMINI -> openGeminiVoice(context)
            AiTarget.CHATGPT -> openChatGptVoice(context)
            AiTarget.CLAUDE -> openClaudeVoice(context)
        }
    }

    fun openGeminiVoice(context: Context): Boolean {
        val voiceIntent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(voiceIntent)
            return true
        } catch (_: Exception) {
            // Fall through to launching the Gemini app with accessibility fallback.
        }

        return launchPackageWithAutoTap(context, AiTarget.GEMINI)
    }

    fun openChatGptVoice(context: Context): Boolean {
        return launchPackageWithAutoTap(context, AiTarget.CHATGPT)
    }

    fun openClaudeVoice(context: Context): Boolean {
        return launchPackageWithAutoTap(context, AiTarget.CLAUDE)
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val resolver = context.contentResolver
        val accessibilityEnabled = try {
            Settings.Secure.getInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED)
        } catch (_: Settings.SettingNotFoundException) {
            0
        }
        if (accessibilityEnabled != 1) return false

        val expectedComponent = ComponentName(
            context.packageName,
            AiAccessibilityService::class.java.name
        ).flattenToString()

        val enabledServices = Settings.Secure.getString(
            resolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val service = splitter.next()
            if (service.equals(expectedComponent, ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    private fun launchPackageWithAutoTap(context: Context, target: AiTarget): Boolean {
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(target.packageName)
                ?: return false
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            AiAccessibilityService.armTarget(target, HANDOFF_WINDOW_MS)
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            AiAccessibilityService.clearPending()
            false
        }
    }
}
