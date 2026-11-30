package dev.dotboard.feedback

import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Key-tap haptics through the View haptic API. KEYBOARD_TAP is the platform's own keyboard
 * effect: OEMs (Nothing included) tune it for their actuator, it honours the system
 * "touch feedback" setting, and it is a no-op on devices without a vibrator. No VIBRATE
 * permission is required.
 */
object HapticEngine {
    fun keyTap(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun longPress(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
}
