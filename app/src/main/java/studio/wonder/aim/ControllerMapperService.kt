package studio.wonder.aim

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Gravity
import android.view.WindowManager
import android.view.View
import android.widget.TextView
import android.view.accessibility.AccessibilityEvent
import kotlin.math.abs

class ControllerMapperService : AccessibilityService() {
    private var previous = FloatArray(4)
    private var lastDispatch = LongArray(2)
    private var hudOverlay: TextView? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        showHudOverlay()
    }

    private fun showHudOverlay() {
        if (hudOverlay != null) return
        val panel = TextView(this).apply {
            text = "WONDER AIM  ·  FREE FIRE\nL1  →  AIM       R2  →  FIRE\n✕ JUMP  ·  ○ CROUCH  ·  □ RELOAD\nL STICK  →  MOVE   ·   R STICK  →  LOOK"
            setTextColor(AndroidColor.WHITE)
            textSize = 11f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(18, 12, 18, 12)
            background = GradientDrawable().apply {
                setColor(AndroidColor.argb(218, 12, 20, 34))
                cornerRadius = 18f
                setStroke(2, AndroidColor.rgb(105, 227, 255))
            }
            alpha = 0.92f
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 12
            y = 56
        }
        try {
            getSystemService(WindowManager::class.java).addView(panel, params)
            hudOverlay = panel
        } catch (_: Exception) {
            hudOverlay = null
        }
    }

    override fun onDestroy() {
        hudOverlay?.let { view ->
            try { getSystemService(WindowManager::class.java).removeView(view) } catch (_: Exception) { }
        }
        hudOverlay = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return false
        val action = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> "jump"          // Cross
            KeyEvent.KEYCODE_BUTTON_B -> "crouch"        // Circle
            KeyEvent.KEYCODE_BUTTON_X -> "reload"        // Square
            KeyEvent.KEYCODE_BUTTON_Y -> "pickaxe"       // Triangle
            KeyEvent.KEYCODE_BUTTON_L1 -> "aim"           // Aim
            KeyEvent.KEYCODE_BUTTON_R1 -> "weapon"        // Next weapon
            KeyEvent.KEYCODE_BUTTON_L2 -> "previous"      // Previous weapon
            KeyEvent.KEYCODE_BUTTON_R2 -> "fire"          // ONLY fire input
            else -> return false
        }
        performProfileTap(action)
        if (action == "fire") vibrateController(event.deviceId)
        return true
    }

    // Accessibility motion-event delivery is supported from Android 14 (API 34).
    override fun onMotionEvent(event: MotionEvent) {
        if (Build.VERSION.SDK_INT < 34 || event.action != MotionEvent.ACTION_MOVE) return
        val device = InputDevice.getDevice(event.deviceId) ?: return
        if (!device.supportsSource(InputDevice.SOURCE_JOYSTICK) &&
            !device.supportsSource(InputDevice.SOURCE_GAMEPAD)) return

        val axes = floatArrayOf(
            event.getAxisValue(MotionEvent.AXIS_X).coerceIn(-1f, 1f),
            event.getAxisValue(MotionEvent.AXIS_Y).coerceIn(-1f, 1f),
            axisWithFallback(event, MotionEvent.AXIS_RX, MotionEvent.AXIS_Z),
            axisWithFallback(event, MotionEvent.AXIS_RY, MotionEvent.AXIS_RZ)
        )
        dispatchStick("move", axes[0], axes[1], 0, 1)
        dispatchStick("camera", axes[2], axes[3], 2, 3)
    }

    private fun axisWithFallback(event: MotionEvent, primary: Int, fallback: Int): Float {
        val value = event.getAxisValue(primary)
        return (if (abs(value) > 0.001f) value else event.getAxisValue(fallback)).coerceIn(-1f, 1f)
    }

    private fun dispatchStick(profile: String, x: Float, y: Float, ix: Int, iy: Int) {
        if (abs(x) < DEAD_ZONE && abs(y) < DEAD_ZONE) {
            previous[ix] = x; previous[iy] = y
            return
        }
        if (abs(x - previous[ix]) < 0.07f && abs(y - previous[iy]) < 0.07f) return
        previous[ix] = x; previous[iy] = y
        val slot = if (ix == 0) 0 else 1
        val now = SystemClock.uptimeMillis()
        if (now - lastDispatch[slot] < DISPATCH_INTERVAL) return
        lastDispatch[slot] = now
        performAnalogSwipe(profile, x, y)
    }

    private fun performAnalogSwipe(profile: String, x: Float, y: Float) {
        val prefs = getSharedPreferences("profile_free_fire", MODE_PRIVATE)
        val defaultX = if (profile == "move") 18 else 72
        val defaultY = if (profile == "move") 78 else 50
        val centerX = prefs.getInt("${profile}_x", defaultX).coerceIn(0, 100) / 100f
        val centerY = prefs.getInt("${profile}_y", defaultY).coerceIn(0, 100) / 100f
        val strength = prefs.getInt("${profile}_strength", if (profile == "move") 9 else 16)
            .coerceIn(3, 30) / 100f
        val width = resources.displayMetrics.widthPixels.toFloat()
        val height = resources.displayMetrics.heightPixels.toFloat()
        val startX = width * centerX
        val startY = height * centerY
        val endX = (startX + x * width * strength).coerceIn(1f, width - 1f)
        val endY = (startY + y * height * strength).coerceIn(1f, height - 1f)
        val path = Path().apply { moveTo(startX, startY); lineTo(endX, endY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 120))
            .build()
        dispatchGesture(gesture, null, null)
    }

    @Suppress("DEPRECATION")
    private fun vibrateController(deviceId: Int) {
        val device = InputDevice.getDevice(deviceId) ?: return
        val vibrator = if (Build.VERSION.SDK_INT >= 31) device.vibrator else device.vibrator
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(VibrationEffect.createOneShot(35L, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun performProfileTap(action: String) {
        val prefs = getSharedPreferences("profile_free_fire", MODE_PRIVATE)
        val defaults = mapOf(
            "jump" to PointF(95f, 92f), "crouch" to PointF(95f, 92f),
            "reload" to PointF(83f, 75f), "weapon" to PointF(87f, 16f),
            "pickaxe" to PointF(87f, 16f), "aim" to PointF(95f, 58f),
            "previous" to PointF(87f, 16f), "fire" to PointF(83f, 75f)
        )
        val point = defaults[action] ?: return
        val xPct = prefs.getInt("${action}_x", point.x.toInt()).coerceIn(0, 100) / 100f
        val yPct = prefs.getInt("${action}_y", point.y.toInt()).coerceIn(0, 100) / 100f
        val metrics = resources.displayMetrics
        val path = Path().apply { moveTo(metrics.widthPixels * xPct, metrics.heightPixels * yPct) }
        dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 70)).build(), null, null)
    }

    companion object {
        private const val DEAD_ZONE = 0.18f
        private const val DISPATCH_INTERVAL = 90L
    }
}
