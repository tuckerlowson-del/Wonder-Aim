package studio.wonder.aim

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Gravity
import android.view.WindowManager
import android.view.View
import android.view.accessibility.AccessibilityEvent
import kotlin.math.abs

class ControllerMapperService : AccessibilityService() {
    private var previous = FloatArray(4)
    private var lastDispatch = LongArray(2)
    private var hudOverlay: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private var fireHeld = false
    private var fireDeviceId = -1

    private val repeatFire = object : Runnable {
        override fun run() {
            if (!fireHeld) return
            performProfileTap("fire")
            handler.postDelayed(this, FIRE_REPEAT_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        showHudOverlay()
    }

    // Transparent markers are drawn at the saved Free Fire touch points, not in a separate panel.
    private fun showHudOverlay() {
        if (hudOverlay != null) return
        val markerView = object : View(this) {
            private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(105, 227, 255)
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.argb(65, 105, 227, 255)
                style = Paint.Style.FILL
            }
            private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.WHITE
                textSize = 27f
                typeface = Typeface.create("sans-serif-bold", Typeface.BOLD)
            }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val prefs = getSharedPreferences("profile_free_fire", MODE_PRIVATE)
                val points = listOf(
                    Triple("JUMP", "jump", PointF(95f, 92f)),
                    Triple("CROUCH", "crouch", PointF(95f, 86f)),
                    Triple("RELOAD", "reload", PointF(83f, 75f)),
                    Triple("NEXT", "weapon", PointF(87f, 16f)),
                    Triple("PREV", "previous", PointF(80f, 16f)),
                    Triple("AIM", "aim", PointF(95f, 58f)),
                    Triple("FIRE", "fire", PointF(83f, 65f)),
                    Triple("TOOL", "pickaxe", PointF(73f, 16f))
                )
                val w = width.toFloat()
                val h = height.toFloat()
                val radius = 31f
                points.forEach { (name, key, fallback) ->
                    val x = w * prefs.getInt("${key}_x", fallback.x.toInt()).coerceIn(0, 100) / 100f
                    val y = h * prefs.getInt("${key}_y", fallback.y.toInt()).coerceIn(0, 100) / 100f
                    canvas.drawCircle(x, y, radius, fill)
                    canvas.drawCircle(x, y, radius, ring)
                    canvas.drawText(name, x + radius + 7f, y + 9f, label)
                }
                val moveX = w * prefs.getInt("move_x", 15).coerceIn(0, 100) / 100f
                val moveY = h * prefs.getInt("move_y", 71).coerceIn(0, 100) / 100f
                val camX = w * prefs.getInt("camera_x", 72).coerceIn(0, 100) / 100f
                val camY = h * prefs.getInt("camera_y", 50).coerceIn(0, 100) / 100f
                canvas.drawCircle(moveX, moveY, 48f, ring)
                canvas.drawText("MOVE", moveX + 50f, moveY, label)
                canvas.drawCircle(camX, camY, 48f, ring)
                canvas.drawText("LOOK", camX + 50f, camY, label)
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        )
        try {
            getSystemService(WindowManager::class.java).addView(markerView, params)
            hudOverlay = markerView
        } catch (_: Exception) {
            hudOverlay = null
        }
    }

    override fun onDestroy() {
        stopFire()
        hudOverlay?.let { view ->
            try { getSystemService(WindowManager::class.java).removeView(view) } catch (_: Exception) { }
        }
        hudOverlay = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_R2) {
            if (event.action == KeyEvent.ACTION_DOWN) startFire(event.deviceId)
            else if (event.action == KeyEvent.ACTION_UP) stopFire()
            return true
        }
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return false
        val action = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> "jump"          // Cross
            KeyEvent.KEYCODE_BUTTON_B -> "crouch"        // Circle
            KeyEvent.KEYCODE_BUTTON_X -> "reload"        // Square
            KeyEvent.KEYCODE_BUTTON_Y -> "pickaxe"       // Triangle
            KeyEvent.KEYCODE_BUTTON_L1 -> "aim"           // L1 aim
            KeyEvent.KEYCODE_BUTTON_R1 -> "weapon"        // R1 next weapon
            KeyEvent.KEYCODE_BUTTON_L2 -> "previous"      // L2 previous weapon
            else -> return false
        }
        performProfileTap(action)
        return true
    }

    private fun startFire(deviceId: Int) {
        if (fireHeld) return
        fireHeld = true
        fireDeviceId = deviceId
        vibrateController(deviceId)
        performProfileTap("fire")
        handler.removeCallbacks(repeatFire)
        handler.postDelayed(repeatFire, FIRE_REPEAT_MS)
    }

    private fun stopFire() {
        fireHeld = false
        handler.removeCallbacks(repeatFire)
        fireDeviceId = -1
    }

    // DS4 trigger may be reported as an analog axis instead of a key event.
    override fun onMotionEvent(event: MotionEvent) {
        if (Build.VERSION.SDK_INT < 34) return
        val trigger = event.getAxisValue(MotionEvent.AXIS_RTRIGGER)
        if (trigger > TRIGGER_THRESHOLD) startFire(event.deviceId) else if (fireHeld && trigger <= TRIGGER_THRESHOLD) stopFire()
        if (event.action != MotionEvent.ACTION_MOVE) return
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
        if (abs(x - previous[ix]) < 0.035f && abs(y - previous[iy]) < 0.035f) return
        previous[ix] = x; previous[iy] = y
        val slot = if (ix == 0) 0 else 1
        val now = SystemClock.uptimeMillis()
        if (now - lastDispatch[slot] < DISPATCH_INTERVAL) return
        lastDispatch[slot] = now
        performAnalogSwipe(profile, x, y)
    }

    private fun performAnalogSwipe(profile: String, x: Float, y: Float) {
        val prefs = getSharedPreferences("profile_free_fire", MODE_PRIVATE)
        val defaultX = if (profile == "move") 15 else 72
        val defaultY = if (profile == "move") 71 else 50
        val centerX = prefs.getInt("${profile}_x", defaultX).coerceIn(0, 100) / 100f
        val centerY = prefs.getInt("${profile}_y", defaultY).coerceIn(0, 100) / 100f
        val strength = prefs.getInt("${profile}_strength", if (profile == "move") 12 else 22)
            .coerceIn(3, 35) / 100f
        val width = resources.displayMetrics.widthPixels.toFloat()
        val height = resources.displayMetrics.heightPixels.toFloat()
        val startX = width * centerX
        val startY = height * centerY
        val endX = (startX + x * width * strength).coerceIn(1f, width - 1f)
        val endY = (startY + y * height * strength).coerceIn(1f, height - 1f)
        val path = Path().apply { moveTo(startX, startY); lineTo(endX, endY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 260))
            .build()
        dispatchGesture(gesture, null, null)
    }

    @Suppress("DEPRECATION")
    private fun vibrateController(deviceId: Int) {
        val device = InputDevice.getDevice(deviceId) ?: return
        val vibrator = device.vibrator
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(VibrationEffect.createOneShot(VIBRATION_MS, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun performProfileTap(action: String) {
        val prefs = getSharedPreferences("profile_free_fire", MODE_PRIVATE)
        val defaults = mapOf(
            "jump" to PointF(95f, 92f), "crouch" to PointF(95f, 86f),
            "reload" to PointF(83f, 75f), "weapon" to PointF(87f, 16f),
            "pickaxe" to PointF(73f, 16f), "aim" to PointF(95f, 58f),
            "previous" to PointF(80f, 16f), "fire" to PointF(83f, 65f)
        )
        val point = defaults[action] ?: return
        val xPct = prefs.getInt("${action}_x", point.x.toInt()).coerceIn(0, 100) / 100f
        val yPct = prefs.getInt("${action}_y", point.y.toInt()).coerceIn(0, 100) / 100f
        val metrics = resources.displayMetrics
        val path = Path().apply { moveTo(metrics.widthPixels * xPct, metrics.heightPixels * yPct) }
        dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 55)).build(), null, null)
    }

    companion object {
        private const val DEAD_ZONE = 0.14f
        private const val DISPATCH_INTERVAL = 75L
        private const val FIRE_REPEAT_MS = 115L
        private const val VIBRATION_MS = 2000L
        private const val TRIGGER_THRESHOLD = 0.35f
    }
}
