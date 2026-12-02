package studio.wonder.aim

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Point
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class ControllerMapperService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return false
        val action = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> "jump"
            KeyEvent.KEYCODE_BUTTON_B -> "crouch"
            KeyEvent.KEYCODE_BUTTON_X -> "reload"
            KeyEvent.KEYCODE_BUTTON_Y -> "weapon"
            KeyEvent.KEYCODE_BUTTON_L1 -> "utility"
            KeyEvent.KEYCODE_BUTTON_R1 -> "alternate"
            KeyEvent.KEYCODE_BUTTON_L2 -> "scope"
            KeyEvent.KEYCODE_BUTTON_R2 -> "fire"
            else -> return false
        }
        performProfileTap(action)
        return true
    }

    private fun performProfileTap(action: String) {
        val prefs = getSharedPreferences("profile_free_fire", MODE_PRIVATE)
        val defaults = mapOf(
            "jump" to Point(88, 64), "crouch" to Point(88, 78),
            "reload" to Point(94, 48), "weapon" to Point(94, 35),
            "utility" to Point(72, 82), "alternate" to Point(78, 82),
            "scope" to Point(72, 38), "fire" to Point(91, 64)
        )
        val point = defaults[action] ?: return
        val xPct = prefs.getInt("${action}_x", point.x).coerceIn(0, 100) / 100f
        val yPct = prefs.getInt("${action}_y", point.y).coerceIn(0, 100) / 100f
        val metrics = resources.displayMetrics
        val path = Path().apply { moveTo(metrics.widthPixels * xPct, metrics.heightPixels * yPct) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 70))
            .build()
        dispatchGesture(gesture, null, null)
    }
}
