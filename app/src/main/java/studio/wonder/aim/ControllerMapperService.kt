package studio.wonder.aim

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PointF
import android.hardware.input.InputManager
import android.graphics.PixelFormat
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.view.View
import android.view.accessibility.AccessibilityEvent
import kotlin.math.abs

/**
 * Wonder Aim Controller Mapper Service
 *
 * Free Fire (regular) DualShock 4 mapper.
 * Continuous contacts (left stick, right stick, held R2) are composed into
 * a single GestureDescription with multiple strokes so they do not cancel
 * each other. This is the practical limit of the public Accessibility API.
 * True low-latency multi-pointer injection requires privileged paths
 * (Shizuku + InputManager / evdev) and is left as an optional future path.
 */
class ControllerMapperService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var overlay: View? = null

    // Active continuous strokes
    private var moveStroke: GestureDescription.StrokeDescription? = null
    private var lookStroke: GestureDescription.StrokeDescription? = null
    private var fireStroke: GestureDescription.StrokeDescription? = null
    private var movePoint: PointF? = null
    private var lookPoint: PointF? = null
    private var firePoint: PointF? = null

    // Stick / trigger state
    private var leftX = 0f
    private var leftY = 0f
    private var rightX = 0f
    private var rightY = 0f
    private var fireKeyDown = false
    private var fireAxisDown = false
    private var inFlight = false
    private var pending = false
    private val queuedTaps = ArrayDeque<String>()
    private var activeDeviceId = -1
    private var previousAxisDown = false
    private val legacyDpad = mutableSetOf<Int>()

    private val inputListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = Unit
        override fun onInputDeviceChanged(deviceId: Int) = Unit
        override fun onInputDeviceRemoved(deviceId: Int) {
            if (deviceId == activeDeviceId) releaseAllContacts()
        }
    }

    private val frame = object : Runnable {
        override fun run() {
            if (hasContinuousContact()) {
                dispatchFrame()
                handler.postDelayed(this, FRAME_MS)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        showHudMarkers()
        // FLAG_SEND_MOTION_EVENTS is Android 14+ (API 34).
        // On older versions we still receive KeyEvents for buttons and
        // use legacy D-pad synthesis for movement.
        if (Build.VERSION.SDK_INT >= 34) {
            serviceInfo = serviceInfo.apply {
                flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_SEND_MOTION_EVENTS
            }
        }
        (getSystemService(INPUT_SERVICE) as? InputManager)
            ?.registerInputDeviceListener(inputListener, handler)
    }

    private fun showHudMarkers() {
        if (overlay != null) return
        val marker = object : View(this) {
            private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(105, 227, 255)
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.argb(55, 105, 227, 255)
                style = Paint.Style.FILL
            }
            private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.WHITE
                textSize = 22f
                typeface = Typeface.create("sans-serif-bold", Typeface.BOLD)
            }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val p = getSharedPreferences(PREFS, MODE_PRIVATE)
                val w = width.toFloat()
                val h = height.toFloat()
                val controls = listOf(
                    Triple("JUMP", "jump", 96 to 87),
                    Triple("CROUCH", "crouch", 96 to 84),
                    Triple("RELOAD", "reload", 90 to 8),
                    Triple("NEXT", "weapon", 84 to 18),
                    Triple("PREV", "previous", 96 to 18),
                    Triple("AIM", "aim", 95 to 56),
                    Triple("FIRE", "fire", 84 to 72),
                    Triple("MODE", "pickaxe", 75 to 18)
                )
                controls.forEach { (labelText, key, default) ->
                    val x = w * p.getInt("${key}_x", default.first).coerceIn(0, 100) / 100f
                    val y = h * p.getInt("${key}_y", default.second).coerceIn(0, 100) / 100f
                    canvas.drawCircle(x, y, 26f, fill)
                    canvas.drawCircle(x, y, 26f, ring)
                    canvas.drawText(labelText, x + 30f, y + 6f, label)
                }
                val mx = w * p.getInt("move_x", 15).coerceIn(0, 100) / 100f
                val my = h * p.getInt("move_y", 78).coerceIn(0, 100) / 100f
                val rx = w * p.getInt("camera_x", 72).coerceIn(0, 100) / 100f
                val ry = h * p.getInt("camera_y", 48).coerceIn(0, 100) / 100f
                canvas.drawCircle(mx, my, 40f, ring)
                canvas.drawText("MOVE", mx + 42f, my, label)
                canvas.drawCircle(rx, ry, 40f, ring)
                canvas.drawText("LOOK", rx + 42f, ry, label)
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        try {
            getSystemService(WindowManager::class.java).addView(marker, params)
            overlay = marker
            handler.post(object : Runnable {
                override fun run() {
                    if (overlay !== marker) return
                    marker.invalidate()
                    handler.postDelayed(this, 400L)
                }
            })
        } catch (_: Exception) {
            overlay = null
        }
    }

    override fun onDestroy() {
        releaseAllContacts()
        (getSystemService(INPUT_SERVICE) as? InputManager)
            ?.unregisterInputDeviceListener(inputListener)
        overlay?.let {
            try {
                getSystemService(WindowManager::class.java).removeView(it)
            } catch (_: Exception) {}
        }
        overlay = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() {
        releaseAllContacts()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // Legacy D-pad synthesis for pre-API-34 devices (no motion events)
        if (Build.VERSION.SDK_INT < 34 && event.keyCode in LEGACY_DPAD_KEYS) {
            activeDeviceId = event.deviceId
            if (event.action == KeyEvent.ACTION_DOWN) legacyDpad.add(event.keyCode)
            else if (event.action == KeyEvent.ACTION_UP) legacyDpad.remove(event.keyCode)
            leftX = ((if (KeyEvent.KEYCODE_DPAD_RIGHT in legacyDpad) 1 else 0) -
                    (if (KeyEvent.KEYCODE_DPAD_LEFT in legacyDpad) 1 else 0)).toFloat()
            leftY = ((if (KeyEvent.KEYCODE_DPAD_DOWN in legacyDpad) 1 else 0) -
                    (if (KeyEvent.KEYCODE_DPAD_UP in legacyDpad) 1 else 0)).toFloat()
            if (hasContinuousContact()) startFrameLoop() else handler.removeCallbacks(frame)
            dispatchFrame()
            return true
        }

        // R2 = fire (hold). Never map fire to any other button.
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_R2) {
            activeDeviceId = event.deviceId
            if (event.action == KeyEvent.ACTION_DOWN) {
                fireKeyDown = true
                startFrameLoop()
                vibrateController(event.deviceId)
            } else if (event.action == KeyEvent.ACTION_UP) {
                fireKeyDown = false
                dispatchFrame()
            }
            return true
        }

        if (event.action == KeyEvent.ACTION_UP) return false
        if (event.repeatCount > 0) return true

        activeDeviceId = event.deviceId
        val action = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> "jump"       // Cross / X
            KeyEvent.KEYCODE_BUTTON_B -> "crouch"     // Circle / O
            KeyEvent.KEYCODE_BUTTON_X -> "reload"     // Square
            KeyEvent.KEYCODE_BUTTON_Y -> "pickaxe"    // Triangle
            KeyEvent.KEYCODE_BUTTON_L1 -> "aim"       // L1
            KeyEvent.KEYCODE_BUTTON_R1 -> "weapon"    // R1 next weapon
            KeyEvent.KEYCODE_BUTTON_L2 -> "previous"  // L2 previous weapon
            KeyEvent.KEYCODE_DPAD_UP -> "dpad_up"
            KeyEvent.KEYCODE_DPAD_DOWN -> "dpad_down"
            KeyEvent.KEYCODE_DPAD_LEFT -> "dpad_left"
            KeyEvent.KEYCODE_DPAD_RIGHT -> "dpad_right"
            else -> return false
        }
        queuedTaps.addLast(action)
        dispatchFrame()
        return true
    }

    override fun onMotionEvent(event: MotionEvent) {
        if (Build.VERSION.SDK_INT < 34) return
        val device = InputDevice.getDevice(event.deviceId) ?: return
        if (!device.supportsSource(InputDevice.SOURCE_JOYSTICK) &&
            !device.supportsSource(InputDevice.SOURCE_GAMEPAD)) return

        activeDeviceId = event.deviceId
        if (event.actionMasked != MotionEvent.ACTION_MOVE &&
            event.actionMasked != MotionEvent.ACTION_HOVER_MOVE) return

        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val dead = prefs.getFloat("deadzone", DEAD_ZONE)

        // R2 analogue trigger (preferred over digital key when present)
        val trigger = maxOf(
            event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_GAS)
        )
        fireAxisDown = trigger > TRIGGER_THRESHOLD

        // L2 previous weapon edge
        val previousTrigger = maxOf(
            event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_BRAKE)
        )
        val previousNow = previousTrigger > TRIGGER_THRESHOLD
        if (previousNow && !previousAxisDown) {
            queuedTaps.addLast("previous")
            dispatchFrame()
        }
        previousAxisDown = previousNow

        leftX = normalized(event.getAxisValue(MotionEvent.AXIS_X), dead)
        leftY = normalized(event.getAxisValue(MotionEvent.AXIS_Y), dead)
        rightX = normalized(axis(event, MotionEvent.AXIS_RX, MotionEvent.AXIS_Z), dead)
        rightY = normalized(axis(event, MotionEvent.AXIS_RY, MotionEvent.AXIS_RZ), dead)

        if (hasContinuousContact()) startFrameLoop() else handler.removeCallbacks(frame)
        dispatchFrame()
    }

    private fun axis(event: MotionEvent, primary: Int, fallback: Int): Float {
        val p = event.getAxisValue(primary)
        return if (abs(p) > 0.001f) p else event.getAxisValue(fallback)
    }

    private fun normalized(value: Float, dead: Float): Float {
        if (abs(value) < dead) return 0f
        val scaled = (value - Math.signum(value) * dead) / (1f - dead)
        return scaled.coerceIn(-1f, 1f)
    }

    private fun hasContinuousContact(): Boolean =
        fireKeyDown || fireAxisDown ||
            leftX != 0f || leftY != 0f ||
            rightX != 0f || rightY != 0f

    private fun startFrameLoop() {
        handler.removeCallbacks(frame)
        handler.post(frame)
    }

    private fun dispatchFrame() {
        if (inFlight) {
            pending = true
            return
        }

        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val height = metrics.heightPixels.toFloat()
        val builder = GestureDescription.Builder()

        var nextMove: GestureDescription.StrokeDescription? = moveStroke
        var nextLook: GestureDescription.StrokeDescription? = lookStroke
        var nextFire: GestureDescription.StrokeDescription? = fireStroke
        var nextMovePoint = movePoint
        var nextLookPoint = lookPoint
        var nextFirePoint = firePoint
        var added = false

        fun addContinuous(
            key: String,
            active: Boolean,
            xAxis: Float,
            yAxis: Float,
            current: GestureDescription.StrokeDescription?,
            previousPoint: PointF?,
            defaultX: Int,
            defaultY: Int,
            strengthKey: String,
            defaultStrength: Int,
            assign: (GestureDescription.StrokeDescription?, PointF?) -> Unit
        ) {
            if (!active && current == null) {
                assign(null, null)
                return
            }
            val cx = width * prefs.getInt("${key}_x", defaultX).coerceIn(0, 100) / 100f
            val cy = height * prefs.getInt("${key}_y", defaultY).coerceIn(0, 100) / 100f
            val strength = prefs.getInt(strengthKey, defaultStrength).coerceIn(2, 50) / 100f
            val target = if (active) {
                PointF(
                    (cx + xAxis * width * strength).coerceIn(1f, width - 1f),
                    (cy + yAxis * height * strength).coerceIn(1f, height - 1f)
                )
            } else {
                PointF(cx, cy)
            }
            val path = Path()
            val stroke: GestureDescription.StrokeDescription
            if (current == null) {
                path.moveTo(cx, cy)
                path.lineTo(target.x, target.y)
                stroke = GestureDescription.StrokeDescription(path, 0, FRAME_MS, active)
            } else {
                val from = previousPoint ?: target
                path.moveTo(from.x, from.y)
                path.lineTo(target.x, target.y)
                stroke = current.continueStroke(path, 0, FRAME_MS, active)
            }
            builder.addStroke(stroke)
            assign(if (active) stroke else null, if (active) target else null)
            added = true
        }

        val moveActive = abs(leftX) > 0f || abs(leftY) > 0f
        val lookActive = abs(rightX) > 0f || abs(rightY) > 0f

        addContinuous(
            "move", moveActive, leftX, leftY,
            moveStroke, movePoint, 15, 78, "move_strength", 14
        ) { s, p -> nextMove = s; nextMovePoint = p }

        addContinuous(
            "camera", lookActive, rightX, rightY,
            lookStroke, lookPoint, 72, 48, "camera_strength", 24
        ) { s, p -> nextLook = s; nextLookPoint = p }

        // Fire (R2 only) – held contact, not rapid taps
        val fireActive = fireKeyDown || fireAxisDown
        if (fireActive || fireStroke != null) {
            val cx = width * prefs.getInt("fire_x", 84).coerceIn(0, 100) / 100f
            val cy = height * prefs.getInt("fire_y", 72).coerceIn(0, 100) / 100f
            val path = Path().apply {
                val from = firePoint ?: PointF(cx, cy)
                moveTo(from.x, from.y)
                lineTo(cx, cy)
            }
            val stroke = if (fireStroke == null) {
                GestureDescription.StrokeDescription(path, 0, FRAME_MS, fireActive)
            } else {
                fireStroke!!.continueStroke(path, 0, FRAME_MS, fireActive)
            }
            builder.addStroke(stroke)
            nextFire = if (fireActive) stroke else null
            nextFirePoint = if (fireActive) PointF(cx, cy) else null
            added = true
        }

        // Discrete taps (buttons)
        val tapNames = mutableListOf<String>()
        while (queuedTaps.isNotEmpty()) tapNames.add(queuedTaps.removeFirst())
        tapNames.forEach { key ->
            val point = actionPoint(key, prefs) ?: return@forEach
            val path = Path().apply {
                moveTo(width * point.x, height * point.y)
            }
            builder.addStroke(GestureDescription.StrokeDescription(path, 0, TAP_MS))
            added = true
        }

        if (!added) {
            handler.removeCallbacks(frame)
            return
        }

        inFlight = true
        val accepted = dispatchGesture(builder.build(), object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                moveStroke = nextMove
                lookStroke = nextLook
                fireStroke = nextFire
                movePoint = nextMovePoint
                lookPoint = nextLookPoint
                firePoint = nextFirePoint
                inFlight = false
                if (pending || hasContinuousContact() || queuedTaps.isNotEmpty()) {
                    pending = false
                    dispatchFrame()
                } else {
                    handler.removeCallbacks(frame)
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                // Hard reset on cancellation so we never leave stuck pointers
                moveStroke = null
                lookStroke = null
                fireStroke = null
                movePoint = null
                lookPoint = null
                firePoint = null
                inFlight = false
                if (hasContinuousContact() || queuedTaps.isNotEmpty()) {
                    handler.postDelayed({ dispatchFrame() }, 16)
                }
            }
        }, null)

        if (!accepted) {
            inFlight = false
            moveStroke = null
            lookStroke = null
            fireStroke = null
            movePoint = null
            lookPoint = null
            firePoint = null
            if (hasContinuousContact()) handler.postDelayed(frame, FRAME_MS)
        }
    }

    private fun actionPoint(key: String, prefs: android.content.SharedPreferences): PointF? {
        val defaults = mapOf(
            "jump" to (96 to 87),
            "crouch" to (96 to 84),
            "reload" to (90 to 8),
            "weapon" to (84 to 18),
            "previous" to (96 to 18),
            "aim" to (95 to 56),
            "pickaxe" to (75 to 18),
            "dpad_up" to (50 to 40),
            "dpad_down" to (50 to 60),
            "dpad_left" to (40 to 50),
            "dpad_right" to (60 to 50)
        )
        val pair = defaults[key] ?: return null
        val x = prefs.getInt("${key}_x", pair.first).coerceIn(0, 100) / 100f
        val y = prefs.getInt("${key}_y", pair.second).coerceIn(0, 100) / 100f
        return PointF(x, y)
    }

    private fun vibrateController(deviceId: Int) {
        val device = InputDevice.getDevice(deviceId) ?: return
        val vibrator = device.vibrator
        if (!vibrator.hasVibrator()) return
        try {
            val intensity = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getInt("vibe_intensity", 180).coerceIn(1, 255)
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(1800L, intensity)
                )
            }
        } catch (_: Exception) {
        }
    }

    /** Public so the UI can trigger a test vibration. */
    fun testVibration() {
        if (activeDeviceId >= 0) vibrateController(activeDeviceId)
        else {
            // Try first available gamepad
            InputDevice.getDeviceIds().forEach { id ->
                val d = InputDevice.getDevice(id) ?: return@forEach
                if (d.supportsSource(InputDevice.SOURCE_GAMEPAD) ||
                    d.supportsSource(InputDevice.SOURCE_JOYSTICK)) {
                    vibrateController(id)
                    return
                }
            }
        }
    }

    private fun releaseAllContacts() {
        fireKeyDown = false
        fireAxisDown = false
        leftX = 0f
        leftY = 0f
        rightX = 0f
        rightY = 0f
        legacyDpad.clear()
        handler.removeCallbacks(frame)
        // Force a final frame that ends every stroke
        dispatchFrame()
    }

    companion object {
        const val PREFS = "profile_free_fire"
        private const val DEAD_ZONE = 0.12f
        private const val TRIGGER_THRESHOLD = 0.32f
        private const val FRAME_MS = 40L
        private const val TAP_MS = 50L
        private val LEGACY_DPAD_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
        )

        // Simple static access for vibration test from UI (best-effort)
        @Volatile
        var instance: ControllerMapperService? = null
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }
}
