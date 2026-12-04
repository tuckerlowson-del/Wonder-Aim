package studio.wonder.aim

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PointF
import android.graphics.Typeface
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import kotlin.math.abs

/**
 * Wonder Aim 0.3.0 – Free Fire (regular) DualShock 4 mapper.
 *
 * Mapping (confirmed by user testing):
 *   Left stick  = Move
 *   L3          = Sprint
 *   Right stick = Camera
 *   L2          = Aim (held)
 *   R2          = Fire (held) – MUST release cleanly
 *   R1          = Next weapon
 *   ✕           = Jump
 *   ○           = Crouch
 *   □           = Reload
 *   △           = Mode
 */
class ControllerMapperService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var overlay: View? = null

    private var moveStroke: GestureDescription.StrokeDescription? = null
    private var lookStroke: GestureDescription.StrokeDescription? = null
    private var fireStroke: GestureDescription.StrokeDescription? = null
    private var aimStroke: GestureDescription.StrokeDescription? = null
    private var movePoint: PointF? = null
    private var lookPoint: PointF? = null
    private var firePoint: PointF? = null
    private var aimPoint: PointF? = null

    @Volatile private var leftX = 0f
    @Volatile private var leftY = 0f
    @Volatile private var rightX = 0f
    @Volatile private var rightY = 0f
    @Volatile private var fireKeyDown = false
    @Volatile private var fireAxisDown = false
    @Volatile private var aimKeyDown = false
    @Volatile private var aimAxisDown = false
    @Volatile private var sprintDown = false
    @Volatile private var mapperEnabled = true

    private var inFlight = false
    private var pending = false
    private val queuedTaps = ArrayDeque<String>()
    private var activeDeviceId = -1
    private val legacyDpad = mutableSetOf<Int>()

    // Safety watchdog – forces release of stuck fire/aim if state says released
    private val watchdog = object : Runnable {
        override fun run() {
            if (!mapperEnabled) return
            // If R2 is not held but we still have a fire stroke → force release
            if (!fireKeyDown && !fireAxisDown && fireStroke != null) {
                fireStroke = null
                firePoint = null
                dispatchFrame()
            }
            if (!aimKeyDown && !aimAxisDown && aimStroke != null) {
                aimStroke = null
                aimPoint = null
                dispatchFrame()
            }
            handler.postDelayed(this, 180L)
        }
    }

    private var vibeRunning = false
    private val vibeRunnable = object : Runnable {
        override fun run() {
            if (!fireKeyDown && !fireAxisDown) {
                vibeRunning = false
                return
            }
            val device = InputDevice.getDevice(activeDeviceId) ?: return
            val vibrator = device.vibrator
            if (!vibrator.hasVibrator()) {
                vibeRunning = false
                return
            }
            try {
                val intensity = getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getInt("vibe_intensity", 160).coerceIn(1, 255)
                if (Build.VERSION.SDK_INT >= 26) {
                    vibrator.vibrate(VibrationEffect.createOneShot(110L, intensity))
                }
            } catch (_: Exception) {}
            if (fireKeyDown || fireAxisDown) handler.postDelayed(this, 130L)
            else vibeRunning = false
        }
    }

    private val inputListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = Unit
        override fun onInputDeviceChanged(deviceId: Int) = Unit
        override fun onInputDeviceRemoved(deviceId: Int) {
            if (deviceId == activeDeviceId) releaseAllContacts()
        }
    }

    private val frame = object : Runnable {
        override fun run() {
            if (mapperEnabled && hasContinuousContact()) {
                dispatchFrame()
                handler.postDelayed(this, FRAME_MS)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        mapperEnabled = true
        showHudMarkers()
        if (Build.VERSION.SDK_INT >= 34) {
            serviceInfo = serviceInfo.apply {
                flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_SEND_MOTION_EVENTS
            }
        }
        (getSystemService(INPUT_SERVICE) as? InputManager)
            ?.registerInputDeviceListener(inputListener, handler)
        handler.post(watchdog)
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
                textSize = 18f
                typeface = Typeface.create("sans-serif-bold", Typeface.BOLD)
            }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val p = getSharedPreferences(PREFS, MODE_PRIVATE)
                val w = width.toFloat()
                val h = height.toFloat()
                val controls = listOf(
                    Triple("JUMP", "jump", 92 to 88),
                    Triple("CROUCH", "crouch", 92 to 78),
                    Triple("RELOAD", "reload", 88 to 12),
                    Triple("NEXT", "weapon", 82 to 22),
                    Triple("AIM", "aim", 90 to 55),
                    Triple("FIRE", "fire", 86 to 75),
                    Triple("MODE", "pickaxe", 72 to 22),
                    Triple("SPRINT", "sprint", 14 to 68)
                )
                controls.forEach { (labelText, key, default) ->
                    val x = w * p.getInt("${key}_x", default.first).coerceIn(0, 100) / 100f
                    val y = h * p.getInt("${key}_y", default.second).coerceIn(0, 100) / 100f
                    canvas.drawCircle(x, y, 22f, fill)
                    canvas.drawCircle(x, y, 22f, ring)
                    canvas.drawText(labelText, x + 26f, y + 5f, label)
                }
                val mx = w * p.getInt("move_x", 14).coerceIn(0, 100) / 100f
                val my = h * p.getInt("move_y", 80).coerceIn(0, 100) / 100f
                val rx = w * p.getInt("camera_x", 70).coerceIn(0, 100) / 100f
                val ry = h * p.getInt("camera_y", 48).coerceIn(0, 100) / 100f
                canvas.drawCircle(mx, my, 36f, ring)
                canvas.drawText("MOVE", mx + 38f, my, label)
                canvas.drawCircle(rx, ry, 36f, ring)
                canvas.drawText("LOOK", rx + 38f, ry, label)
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
                    handler.postDelayed(this, 450L)
                }
            })
        } catch (_: Exception) {
            overlay = null
        }
    }

    override fun onDestroy() {
        stopMapperInternal()
        (getSystemService(INPUT_SERVICE) as? InputManager)
            ?.unregisterInputDeviceListener(inputListener)
        overlay?.let {
            try { getSystemService(WindowManager::class.java).removeView(it) } catch (_: Exception) {}
        }
        overlay = null
        handler.removeCallbacksAndMessages(null)
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() { releaseAllContacts() }

    // ── STOP / RESTART ──────────────────────────────────────────────

    fun stopMapper() {
        mapperEnabled = false
        releaseAllContacts()
        stopContinuousVibe()
        handler.removeCallbacks(frame)
        handler.removeCallbacks(watchdog)
        handler.removeCallbacks(vibeRunnable)
        // Force clear every stroke so nothing stays pressed
        moveStroke = null; lookStroke = null; fireStroke = null; aimStroke = null
        movePoint = null; lookPoint = null; firePoint = null; aimPoint = null
        queuedTaps.clear()
        inFlight = false
        pending = false
    }

    fun restartMapper() {
        stopMapper()
        // Brief pause then re-enable
        handler.postDelayed({
            mapperEnabled = true
            fireKeyDown = false; fireAxisDown = false
            aimKeyDown = false; aimAxisDown = false
            sprintDown = false
            leftX = 0f; leftY = 0f; rightX = 0f; rightY = 0f
            handler.post(watchdog)
        }, 120L)
    }

    private fun stopMapperInternal() {
        mapperEnabled = false
        releaseAllContacts()
        stopContinuousVibe()
    }

    // ── KEY EVENTS ──────────────────────────────────────────────────

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!mapperEnabled) return false

        // L3 = left stick press = Sprint
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_THUMBL) {
            activeDeviceId = event.deviceId
            if (event.action == KeyEvent.ACTION_DOWN) {
                sprintDown = true
                queuedTaps.addLast("sprint")
                dispatchFrame()
            } else if (event.action == KeyEvent.ACTION_UP) {
                sprintDown = false
                // release is handled by not keeping a continuous stroke for sprint
            }
            return true
        }

        // Legacy D-pad movement fallback (pre-API 34)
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

        // R2 = Fire (held)
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_R2) {
            activeDeviceId = event.deviceId
            if (event.action == KeyEvent.ACTION_DOWN) {
                fireKeyDown = true
                startFrameLoop()
                startContinuousVibe()
            } else if (event.action == KeyEvent.ACTION_UP) {
                fireKeyDown = false
                stopContinuousVibe()
                // Force an immediate release frame so the fire stroke ends
                dispatchFrame()
            }
            return true
        }

        // L2 = Aim (held)  – corrected mapping
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_L2) {
            activeDeviceId = event.deviceId
            if (event.action == KeyEvent.ACTION_DOWN) {
                aimKeyDown = true
                startFrameLoop()
            } else if (event.action == KeyEvent.ACTION_UP) {
                aimKeyDown = false
                dispatchFrame()
            }
            return true
        }

        if (event.action == KeyEvent.ACTION_UP) return false
        if (event.repeatCount > 0) return true

        activeDeviceId = event.deviceId
        val action = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> "jump"
            KeyEvent.KEYCODE_BUTTON_B -> "crouch"
            KeyEvent.KEYCODE_BUTTON_X -> "reload"
            KeyEvent.KEYCODE_BUTTON_Y -> "pickaxe"
            KeyEvent.KEYCODE_BUTTON_R1 -> "weapon"          // Next weapon
            // L1 is intentionally unused for the main mapping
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

    // ── MOTION EVENTS (analogue sticks + triggers) ──────────────────

    override fun onMotionEvent(event: MotionEvent) {
        if (!mapperEnabled) return
        if (Build.VERSION.SDK_INT < 34) return
        val device = InputDevice.getDevice(event.deviceId) ?: return
        if (!device.supportsSource(InputDevice.SOURCE_JOYSTICK) &&
            !device.supportsSource(InputDevice.SOURCE_GAMEPAD)) return

        activeDeviceId = event.deviceId
        if (event.actionMasked != MotionEvent.ACTION_MOVE &&
            event.actionMasked != MotionEvent.ACTION_HOVER_MOVE) return

        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val dead = prefs.getFloat("deadzone", DEAD_ZONE)

        // R2 axis
        val rTrigger = maxOf(
            event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_GAS)
        )
        val wasFire = fireAxisDown
        fireAxisDown = rTrigger > TRIGGER_THRESHOLD
        if (fireAxisDown && !wasFire) startContinuousVibe()
        if (!fireAxisDown && wasFire) {
            stopContinuousVibe()
            dispatchFrame() // force release
        }

        // L2 axis = Aim
        val lTrigger = maxOf(
            event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_BRAKE)
        )
        val wasAim = aimAxisDown
        aimAxisDown = lTrigger > TRIGGER_THRESHOLD
        if (!aimAxisDown && wasAim) dispatchFrame() // force release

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
        fireKeyDown || fireAxisDown || aimKeyDown || aimAxisDown ||
        leftX != 0f || leftY != 0f || rightX != 0f || rightY != 0f

    private fun startFrameLoop() {
        handler.removeCallbacks(frame)
        handler.post(frame)
    }

    private fun startContinuousVibe() {
        if (vibeRunning) return
        vibeRunning = true
        handler.post(vibeRunnable)
    }

    private fun stopContinuousVibe() {
        vibeRunning = false
        handler.removeCallbacks(vibeRunnable)
        try {
            val device = InputDevice.getDevice(activeDeviceId) ?: return
            device.vibrator.cancel()
        } catch (_: Exception) {}
    }

    // ── GESTURE COMPOSITION ─────────────────────────────────────────

    private fun dispatchFrame() {
        if (!mapperEnabled) return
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
        var nextAim: GestureDescription.StrokeDescription? = aimStroke
        var nextMovePoint = movePoint
        var nextLookPoint = lookPoint
        var nextFirePoint = firePoint
        var nextAimPoint = aimPoint
        var added = false

        fun addContinuous(
            key: String, active: Boolean, xAxis: Float, yAxis: Float,
            current: GestureDescription.StrokeDescription?, previousPoint: PointF?,
            defaultX: Int, defaultY: Int, strengthKey: String, defaultStrength: Int,
            assign: (GestureDescription.StrokeDescription?, PointF?) -> Unit
        ) {
            if (!active && current == null) {
                assign(null, null)
                return
            }
            val cx = width * prefs.getInt("${key}_x", defaultX).coerceIn(0, 100) / 100f
            val cy = height * prefs.getInt("${key}_y", defaultY).coerceIn(0, 100) / 100f
            val strength = prefs.getInt(strengthKey, defaultStrength).coerceIn(2, 50) / 100f
            val target = if (active) PointF(
                (cx + xAxis * width * strength).coerceIn(1f, width - 1f),
                (cy + yAxis * height * strength).coerceIn(1f, height - 1f)
            ) else PointF(cx, cy)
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

        // Order: move first, then look, then held buttons
        val moveActive = abs(leftX) > 0f || abs(leftY) > 0f
        val lookActive = abs(rightX) > 0f || abs(rightY) > 0f

        addContinuous("move", moveActive, leftX, leftY, moveStroke, movePoint, 14, 80, "move_strength", 16) { s, p -> nextMove = s; nextMovePoint = p }
        addContinuous("camera", lookActive, rightX, rightY, lookStroke, lookPoint, 70, 48, "camera_strength", 26) { s, p -> nextLook = s; nextLookPoint = p }

        // Fire (R2) – held contact, must end cleanly
        val fireActive = fireKeyDown || fireAxisDown
        if (fireActive || fireStroke != null) {
            val cx = width * prefs.getInt("fire_x", 86).coerceIn(0, 100) / 100f
            val cy = height * prefs.getInt("fire_y", 75).coerceIn(0, 100) / 100f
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

        // Aim (L2) – held contact
        val aimActive = aimKeyDown || aimAxisDown
        if (aimActive || aimStroke != null) {
            val cx = width * prefs.getInt("aim_x", 90).coerceIn(0, 100) / 100f
            val cy = height * prefs.getInt("aim_y", 55).coerceIn(0, 100) / 100f
            val path = Path().apply {
                val from = aimPoint ?: PointF(cx, cy)
                moveTo(from.x, from.y)
                lineTo(cx, cy)
            }
            val stroke = if (aimStroke == null) {
                GestureDescription.StrokeDescription(path, 0, FRAME_MS, aimActive)
            } else {
                aimStroke!!.continueStroke(path, 0, FRAME_MS, aimActive)
            }
            builder.addStroke(stroke)
            nextAim = if (aimActive) stroke else null
            nextAimPoint = if (aimActive) PointF(cx, cy) else null
            added = true
        }

        // Discrete taps (Jump, Crouch, Reload, Next, Sprint, etc.)
        val tapNames = mutableListOf<String>()
        while (queuedTaps.isNotEmpty()) tapNames.add(queuedTaps.removeFirst())
        tapNames.forEach { key ->
            val point = actionPoint(key, prefs) ?: return@forEach
            val path = Path().apply { moveTo(width * point.x, height * point.y) }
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
                aimStroke = nextAim
                movePoint = nextMovePoint
                lookPoint = nextLookPoint
                firePoint = nextFirePoint
                aimPoint = nextAimPoint
                inFlight = false
                if (pending || hasContinuousContact() || queuedTaps.isNotEmpty()) {
                    pending = false
                    dispatchFrame()
                } else {
                    handler.removeCallbacks(frame)
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                moveStroke = null; lookStroke = null; fireStroke = null; aimStroke = null
                movePoint = null; lookPoint = null; firePoint = null; aimPoint = null
                inFlight = false
                if (mapperEnabled && (hasContinuousContact() || queuedTaps.isNotEmpty())) {
                    handler.postDelayed({ dispatchFrame() }, 6)
                }
            }
        }, null)

        if (!accepted) {
            inFlight = false
            moveStroke = null; lookStroke = null; fireStroke = null; aimStroke = null
            movePoint = null; lookPoint = null; firePoint = null; aimPoint = null
            if (mapperEnabled && hasContinuousContact()) handler.postDelayed(frame, FRAME_MS)
        }
    }

    private fun actionPoint(key: String, prefs: android.content.SharedPreferences): PointF? {
        val defaults = mapOf(
            "jump" to (92 to 88), "crouch" to (92 to 78), "reload" to (88 to 12),
            "weapon" to (82 to 22), "aim" to (90 to 55), "pickaxe" to (72 to 22),
            "sprint" to (14 to 68),
            "dpad_up" to (50 to 40), "dpad_down" to (50 to 60),
            "dpad_left" to (40 to 50), "dpad_right" to (60 to 50)
        )
        val pair = defaults[key] ?: return null
        val x = prefs.getInt("${key}_x", pair.first).coerceIn(0, 100) / 100f
        val y = prefs.getInt("${key}_y", pair.second).coerceIn(0, 100) / 100f
        return PointF(x, y)
    }

    fun testVibration() {
        if (activeDeviceId >= 0) {
            startContinuousVibe()
            handler.postDelayed({ stopContinuousVibe() }, 500L)
            return
        }
        InputDevice.getDeviceIds().forEach { id ->
            val d = InputDevice.getDevice(id) ?: return@forEach
            if (d.supportsSource(InputDevice.SOURCE_GAMEPAD) || d.supportsSource(InputDevice.SOURCE_JOYSTICK)) {
                activeDeviceId = id
                startContinuousVibe()
                handler.postDelayed({ stopContinuousVibe() }, 500L)
                return
            }
        }
    }

    private fun releaseAllContacts() {
        fireKeyDown = false
        fireAxisDown = false
        aimKeyDown = false
        aimAxisDown = false
        sprintDown = false
        leftX = 0f; leftY = 0f; rightX = 0f; rightY = 0f
        legacyDpad.clear()
        stopContinuousVibe()
        handler.removeCallbacks(frame)
        // Force one last frame that ends every continuous stroke
        dispatchFrame()
    }

    // Diagnostics
    fun diagLeftX() = leftX
    fun diagLeftY() = leftY
    fun diagRightX() = rightX
    fun diagRightY() = rightY
    fun diagFire() = fireKeyDown || fireAxisDown
    fun diagAim() = aimKeyDown || aimAxisDown
    fun diagSprint() = sprintDown
    fun diagEnabled() = mapperEnabled
    fun diagDeviceId() = activeDeviceId

    companion object {
        const val PREFS = "profile_free_fire"
        private const val DEAD_ZONE = 0.12f
        private const val TRIGGER_THRESHOLD = 0.28f
        private const val FRAME_MS = 34L
        private const val TAP_MS = 45L
        private val LEGACY_DPAD_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
        )

        @Volatile
        var instance: ControllerMapperService? = null
    }
}
