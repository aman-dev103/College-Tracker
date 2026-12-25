package com.collegemanager.app.ui.theme

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.collegemanager.app.settings.AppSettings

/**
 * Global haptic feedback routed through DataStore settings.
 * Provided via LocalHapticFeedback so every existing
 * `LocalHapticFeedback.current.performHapticFeedback(...)` call
 * automatically respects the master toggle and intensity.
 */
class AppHaptics(private val context: Context) : HapticFeedback {

    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        try {
            if (!AppSettings.hapticsEnabled.value) return
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            } ?: return
            if (!vibrator.hasVibrator()) return

            val effect = when (AppSettings.hapticsIntensity.value) {
                0 -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                2 -> {
                    // Strong custom buzz — predefined HEAVY_CLICK is too weak on
                    // several OEM skins (OnePlus etc.). 80ms at max amplitude.
                    // createOneShot amplitude accepts -1 (default) or 1..255;
                    // minSdk is 26 so the O+ path always applies.
                    VibrationEffect.createOneShot(80, 255)
                }
                else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
            }
            vibrator.vibrate(effect)
        } catch (e: Exception) {
            // No vibrator / permission edge cases — haptics are best-effort.
        }
    }
}
