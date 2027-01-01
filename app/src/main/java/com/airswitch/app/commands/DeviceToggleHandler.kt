package com.airswitch.app.commands

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import java.util.Locale
import kotlin.math.roundToInt

object DeviceToggleHandler {

    @Volatile
    private var isFlashlightOn: Boolean = false

    fun setFlashlight(context: Context, enabled: Boolean): Boolean {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: return false
            val cameraId = findFlashCameraId(cameraManager) ?: return false
            cameraManager.setTorchMode(cameraId, enabled)
            isFlashlightOn = enabled
            true
        } catch (_: Exception) {
            false
        }
    }

    fun toggleFlashlight(context: Context): Boolean {
        return setFlashlight(context, !isFlashlightOn)
    }

    fun muteMedia(context: Context) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
        } catch (_: Exception) {
            // Ignore audio policy or security errors.
        }
    }

    fun unmuteMedia(context: Context) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
        } catch (_: Exception) {
            // Ignore audio policy or security errors.
        }
    }

    fun setVolumePercent(context: Context, percent: Int) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return
            val clamped = percent.coerceIn(0, 100)
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val targetVolume = ((maxVolume * clamped) / 100f).roundToInt().coerceIn(0, maxVolume)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, 0)
        } catch (_: Exception) {
            // Ignore audio policy or security errors.
        }
    }

    fun openAppByName(context: Context, spokenName: String): Boolean {
        val query = spokenName.trim().lowercase(Locale.ROOT)
        if (query.isEmpty()) return false

        return try {
            val packageManager = context.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val apps = packageManager.queryIntentActivities(launcherIntent, 0)

            var exactMatchPackage: String? = null
            var substringMatchPackage: String? = null
            var shortestMatchLength = Int.MAX_VALUE

            for (resolveInfo in apps) {
                val label = resolveInfo.loadLabel(packageManager)
                    .toString()
                    .trim()
                    .lowercase(Locale.ROOT)
                val packageName = resolveInfo.activityInfo?.packageName ?: continue

                if (label == query) {
                    exactMatchPackage = packageName
                    break
                }
                if (label.contains(query) && label.length < shortestMatchLength) {
                    substringMatchPackage = packageName
                    shortestMatchLength = label.length
                }
            }

            val targetPackage = exactMatchPackage ?: substringMatchPackage ?: return false
            val launchIntent = packageManager.getLaunchIntentForPackage(targetPackage)
                ?: return false
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun findFlashCameraId(cameraManager: CameraManager): String? {
        var fallbackId: String? = null
        for (id in cameraManager.cameraIdList) {
            val characteristics = cameraManager.getCameraCharacteristics(id)
            val hasFlash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            if (!hasFlash) continue

            val lensFacing = characteristics.get(CameraCharacteristics.LENS_FACING)
            if (lensFacing == CameraCharacteristics.LENS_FACING_BACK) {
                return id
            }
            if (fallbackId == null) {
                fallbackId = id
            }
        }
        return fallbackId
    }
}
