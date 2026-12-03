package studio.wonder.aim

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.InputDevice
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.Modifier.modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val Bg = Color(0xFF080B14)
private val Panel = Color(0xFF121A2A)
private val Accent = Color(0xFF69E3FF)
private val Purple = Color(0xFF9B8CFF)
private val Muted = Color(0xFF9AA8BE)
private val Good = Color(0xFF70E3B1)
private val Warn = Color(0xFFFFC36B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WonderAimApp(this) }
    }
}

@Composable
private fun WonderAimApp(context: Context) {
    var tab by remember { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }

    val controllers = remember(refresh) {
        InputDevice.getDeviceIds().mapNotNull { id ->
            val d = InputDevice.getDevice(id) ?: return@mapNotNull null
            if (d.supportsSource(InputDevice.SOURCE_GAMEPAD) ||
                d.supportsSource(InputDevice.SOURCE_JOYSTICK)) {
                ControllerInfo(id, d.name, d.vendorId, d.productId,
                    d.vibrator.hasVibrator())
            } else null
        }.distinctBy { it.name }
    }

    val enabled = remember(refresh) {
        val component = ComponentName(context, ControllerMapperService::class.java)
            .flattenToString()
        Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )?.split(':')?.any { it.equals(component, true) } == true
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            secondary = Purple,
            background = Bg,
            surface = Panel
        )
    ) {
        Scaffold(
            containerColor = Bg,
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Icon(Icons.Rounded.Home, null) },
                        label = { Text("Home") }
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Icon(Icons.Rounded.SportsEsports, null) },
                        label = { Text("Pad") }
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        icon = { Icon(Icons.Rounded.Tune, null) },
                        label = { Text("HUD") }
                    )
                    NavigationBarItem(
                        selected = tab == 3,
                        onClick = { tab = 3 },
                        icon = { Icon(Icons.Rounded.Settings, null) },
                        label = { Text("Setup") }
                    )
                    NavigationBarItem(
                        selected = tab == 4,
                        onClick = { tab = 4 },
                        icon = { Icon(Icons.Rounded.Info, null) },
                        label = { Text("Diag") }
                    )
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Bg)
                    .padding(padding),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item { Header() }

                when (tab) {
                    0 -> {
                        item { ProfileCard() }
                        item { ControllerStatusCard(controllers, refresh) { refresh++ } }
                        item { MapperStatusCard(context, enabled, refresh) { refresh++ } }
                        item { QuickActions(context) }
                    }
                    1 -> {
                        item { ControllerTester(controllers) }
                        item { VibrationTestCard() }
                    }
                    2 -> {
                        item { ProfileEditor(context) }
                    }
                    3 -> {
                        item { SettingsScreen(context) }
                        item { SetupGuide() }
                    }
                    4 -> {
                        item { DiagnosticsScreen(context, controllers, enabled) }
                    }
                }
            }
        }
    }
}

private data class ControllerInfo(
    val id: Int,
    val name: String,
    val vendor: Int,
    val product: Int,
    val hasVibe: Boolean
)

@Composable
private fun Header() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                "WONDER STUDIOS",
                color = Accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Text(
                "Wonder Aim",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text("PS4 DualShock 4 · Free Fire (regular)", color = Muted, fontSize = 13.sp)
        }
        Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFF172B3A)) {
            Icon(
                Icons.Rounded.SportsEsports,
                null,
                tint = Accent,
                modifier = Modifier.padding(14.dp).size(28.dp)
            )
        }
    }
}

@Composable
private fun ProfileCard() {
    Surface(color = Panel, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "ACTIVE PROFILE",
                color = Muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
            Text("Free Fire · Regular", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("R2 = Fire (hold) · L1 = Aim · Sticks = Move / Look", color = Muted, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("NO ROOT")
                Chip("NO PAYMENT")
                Chip("ACCESSIBILITY")
            }
        }
    }
}

@Composable
private fun ControllerStatusCard(
    controllers: List<ControllerInfo>,
    refresh: Int,
    onRefresh: () -> Unit
) {
    Heading("CONTROLLER")
    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (controllers.isEmpty()) Icons.Rounded.BluetoothDisabled
                    else Icons.Rounded.BluetoothConnected,
                    null,
                    tint = if (controllers.isEmpty()) Warn else Good
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    if (controllers.isEmpty()) "No controller detected"
                    else "${controllers.size} controller(s) connected",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (controllers.isEmpty()) {
                Text(
                    "Pair DualShock 4 in Android Bluetooth settings, then refresh.",
                    color = Muted,
                    fontSize = 13.sp
                )
            } else {
                controllers.forEach {
                    Text(
                        "• ${it.name}  (vid=${it.vendor} pid=${it.product})${if (it.hasVibe) " · vibe" else ""}",
                        color = Accent,
                        fontSize = 12.sp
                    )
                }
            }
            OutlinedButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
                Text("Refresh")
            }
        }
    }
}

@Composable
private fun MapperStatusCard(
    context: Context,
    enabled: Boolean,
    refresh: Int,
    onRefresh: () -> Unit
) {
    Heading("MAPPER")
    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (enabled) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                    null,
                    tint = if (enabled) Good else Warn
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    if (enabled) "Service enabled" else "Accessibility permission required",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                "Android forces manual enable of Accessibility services. No paid unlock.",
                color = Muted,
                fontSize = 13.sp
            )
            Button(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (enabled) "Review accessibility" else "Enable mapper")
            }
            TextButton(onClick = onRefresh) { Text("Refresh status") }
        }
    }
}

@Composable
private fun QuickActions(context: Context) {
    Heading("QUICK")
    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "1. Enable the service above.\n2. Open Free Fire → Training.\n3. Calibrate HUD markers on the HUD tab.\n4. Test sticks + R2 hold on the Pad tab.",
                color = Muted,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun ControllerTester(controllers: List<ControllerInfo>) {
    Heading("LIVE CONTROLLER TEST")
    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (controllers.isEmpty()) {
                Text("Connect a DualShock 4 first.", color = Muted)
            } else {
                Text(
                    "Buttons and axes are consumed by the Accessibility service when it is enabled. " +
                            "Use Free Fire Training or a simple input tester app to verify mapping while the service is on.",
                    color = Muted,
                    fontSize = 13.sp
                )
                controllers.forEach {
                    Text("${it.name}", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("ID ${it.id} · Vendor ${it.vendor} · Product ${it.product}", color = Muted, fontSize = 12.sp)
                    Text(
                        if (it.hasVibe) "Vibration motor present" else "No vibration motor reported",
                        color = if (it.hasVibe) Good else Muted,
                        fontSize = 12.sp
                    )
                }
                Text(
                    "Mapping:\nR2 → Fire (hold)\nL1 → Aim\nLeft stick → Move\nRight stick → Camera\nR1 → Next weapon\nL2 → Previous weapon\n✕ → Jump\n○ → Crouch\n□ → Reload\n△ → Mode",
                    color = Accent,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun VibrationTestCard() {
    Heading("VIBRATION")
    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "R2 press triggers ~1.8 s vibration when the controller reports a motor. Intensity is adjustable in Setup.",
                color = Muted,
                fontSize = 13.sp
            )
            Button(
                onClick = { ControllerMapperService.instance?.testVibration() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Test vibration")
            }
        }
    }
}

private data class Mapping(
    val title: String,
    val key: String,
    val button: String,
    val x0: Int,
    val y0: Int
)

@Composable
private fun ProfileEditor(context: Context) {
    val prefs = remember {
        context.getSharedPreferences(ControllerMapperService.PREFS, Context.MODE_PRIVATE)
    }
    val mappings = listOf(
        Mapping("Jump", "jump", "Cross (✕)", 96, 87),
        Mapping("Crouch", "crouch", "Circle (○)", 96, 84),
        Mapping("Reload / interact", "reload", "Square (□)", 90, 8),
        Mapping("Next weapon", "weapon", "R1", 84, 18),
        Mapping("Previous weapon", "previous", "L2", 96, 18),
        Mapping("Aim", "aim", "L1", 95, 56),
        Mapping("Fire · hold only", "fire", "R2 ONLY", 84, 72),
        Mapping("Weapon / tool mode", "pickaxe", "Triangle (△)", 75, 18)
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Heading("FREE FIRE · DUALSHOCK 4")
        Text(
            "R2 is the only fire button and stays held while the trigger is down. Drag markers or use the sliders. Positions are percentages of screen width/height so they scale across resolutions.",
            color = Muted,
            fontSize = 12.sp
        )
        HudLayoutEditor(prefs, mappings)
        mappings.forEach { m ->
            var x by remember { mutableFloatStateOf(prefs.getInt("${m.key}_x", m.x0).toFloat()) }
            var y by remember { mutableFloatStateOf(prefs.getInt("${m.key}_y", m.y0).toFloat()) }
            Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(m.title, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(m.button, color = Accent, fontSize = 12.sp)
                    }
                    Text("X ${x.toInt()}%", color = Muted, fontSize = 11.sp)
                    Slider(
                        value = x,
                        onValueChange = { x = it },
                        valueRange = 0f..100f,
                        onValueChangeFinished = {
                            prefs.edit().putInt("${m.key}_x", x.toInt()).apply()
                        }
                    )
                    Text("Y ${y.toInt()}%", color = Muted, fontSize = 11.sp)
                    Slider(
                        value = y,
                        onValueChange = { y = it },
                        valueRange = 0f..100f,
                        onValueChangeFinished = {
                            prefs.edit().putInt("${m.key}_y", y.toInt()).apply()
                        }
                    )
                }
            }
        }
        AnalogEditor(prefs)
        Button(
            onClick = {
                prefs.edit().clear().apply()
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A1A1A))
        ) {
            Text("Reset profile to defaults")
        }
    }
}

@Composable
private fun HudLayoutEditor(
    prefs: android.content.SharedPreferences,
    mappings: List<Mapping>
) {
    val positions = remember {
        androidx.compose.runtime.mutableStateMapOf<String, Offset>().apply {
            mappings.forEach { item ->
                put(
                    item.key,
                    Offset(
                        prefs.getInt("${item.key}_x", item.x0).toFloat(),
                        prefs.getInt("${item.key}_y", item.y0).toFloat()
                    )
                )
            }
            put("move", Offset(prefs.getInt("move_x", 15).toFloat(), prefs.getInt("move_y", 78).toFloat()))
            put("camera", Offset(prefs.getInt("camera_x", 72).toFloat(), prefs.getInt("camera_y", 48).toFloat()))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading("DRAG HUD MARKERS")
        Text("Landscape preview · drag to calibrate · auto-saves", color = Muted, fontSize = 11.sp)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .background(Color(0xFF202B39), RoundedCornerShape(16.dp))
        ) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            Box(Modifier.fillMaxWidth().align(Alignment.Center).height(1.dp).background(Color(0x334DD8F0)))
            Box(Modifier.fillMaxHeight().align(Alignment.Center).width(1.dp).background(Color(0x334DD8F0)))
            val entries = mappings.map {
                Triple(it.key, it.title.uppercase().take(6), Offset(it.x0.toFloat(), it.y0.toFloat()))
            } + listOf(
                Triple("move", "MOVE", Offset(15f, 78f)),
                Triple("camera", "LOOK", Offset(72f, 48f))
            )
            entries.forEach { (key, label, fallback) ->
                val pos = positions[key] ?: fallback
                Box(
                    Modifier
                        .offset {
                            IntOffset(
                                (w * pos.x / 100f - 28.dp.toPx()).roundToInt(),
                                (h * pos.y / 100f - 14.dp.toPx()).roundToInt()
                            )
                        }
                        .size(width = 56.dp, height = 28.dp)
                        .background(
                            if (key == "fire") Color(0xFF9A4650) else Color(0xDD14536A),
                            RoundedCornerShape(8.dp)
                        )
                        .pointerInput(key, w, h) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                val old = positions[key] ?: fallback
                                val next = Offset(
                                    (old.x + drag.x / w * 100f).coerceIn(0f, 100f),
                                    (old.y + drag.y / h * 100f).coerceIn(0f, 100f)
                                )
                                positions[key] = next
                                prefs.edit()
                                    .putInt("${key}_x", next.x.roundToInt())
                                    .putInt("${key}_y", next.y.roundToInt())
                                    .apply()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AnalogEditor(prefs: android.content.SharedPreferences) {
    Heading("ANALOG STICKS")
    Text(
        "Left = movement, Right = camera drag. Tune start points and sensitivity against your Free Fire HUD. Both sticks + R2 can be active together via multi-stroke gestures.",
        color = Muted,
        fontSize = 12.sp
    )
    listOf(
        Triple("Left stick · movement", "move", 15),
        Triple("Right stick · camera", "camera", 72)
    ).forEach { (label, key, defaultX) ->
        var x by remember { mutableFloatStateOf(prefs.getInt("${key}_x", defaultX).toFloat()) }
        var y by remember {
            mutableFloatStateOf(
                prefs.getInt("${key}_y", if (key == "move") 78 else 48).toFloat()
            )
        }
        var strength by remember {
            mutableFloatStateOf(
                prefs.getInt("${key}_strength", if (key == "move") 14 else 24).toFloat()
            )
        }
        Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("Start X ${x.toInt()}%  Y ${y.toInt()}%", color = Muted, fontSize = 11.sp)
                Slider(
                    value = x, onValueChange = { x = it }, valueRange = 0f..100f,
                    onValueChangeFinished = { prefs.edit().putInt("${key}_x", x.toInt()).apply() }
                )
                Slider(
                    value = y, onValueChange = { y = it }, valueRange = 0f..100f,
                    onValueChangeFinished = { prefs.edit().putInt("${key}_y", y.toInt()).apply() }
                )
                Text("Sensitivity ${strength.toInt()}", color = Muted, fontSize = 11.sp)
                Slider(
                    value = strength, onValueChange = { strength = it }, valueRange = 3f..40f,
                    onValueChangeFinished = {
                        prefs.edit().putInt("${key}_strength", strength.toInt()).apply()
                    }
                )
            }
        }
    }
    var dead by remember {
        mutableFloatStateOf(prefs.getFloat("deadzone", 0.12f))
    }
    Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Global dead zone", color = Color.White, fontWeight = FontWeight.SemiBold)
            Text("${(dead * 100).toInt()}%", color = Muted, fontSize = 11.sp)
            Slider(
                value = dead, onValueChange = { dead = it }, valueRange = 0.05f..0.35f,
                onValueChangeFinished = {
                    prefs.edit().putFloat("deadzone", dead).apply()
                }
            )
        }
    }
}

@Composable
private fun SettingsScreen(context: Context) {
    val prefs = remember {
        context.getSharedPreferences(ControllerMapperService.PREFS, Context.MODE_PRIVATE)
    }
    var vibe by remember { mutableIntStateOf(prefs.getInt("vibe_intensity", 180)) }

    Heading("SETTINGS")
    Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Vibration intensity", color = Color.White, fontWeight = FontWeight.SemiBold)
            Text("$vibe / 255", color = Muted, fontSize = 11.sp)
            Slider(
                value = vibe.toFloat(),
                onValueChange = { vibe = it.toInt() },
                valueRange = 1f..255f,
                onValueChangeFinished = {
                    prefs.edit().putInt("vibe_intensity", vibe).apply()
                }
            )
        }
    }
    Text(
        "Overlay markers are drawn by the accessibility service and respect the saved percentages. " +
                "Orientation changes are handled by the activity configChanges flag.",
        color = Muted,
        fontSize = 12.sp
    )
}

@Composable
private fun SetupGuide() {
    Heading("SETUP")
    listOf(
        "1. Pair DualShock 4 in Android Bluetooth (or USB OTG).",
        "2. Open Home → Enable mapper → turn on Wonder Aim in Accessibility.",
        "3. Grant any overlay / accessibility prompts Android shows.",
        "4. Open Free Fire (regular, not MAX) in landscape → Training island.",
        "5. HUD tab → drag markers or sliders so they sit on the real on-screen controls.",
        "6. Test left stick (move), right stick (look), R2 hold (fire) together.",
        "7. Android 14+ gives the best stick experience via motion events; older versions fall back to D-pad style movement.",
        "8. Disable the service if anything feels stuck."
    ).forEach { step ->
        Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Text(step, color = Color.White, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(14.dp))
        }
    }
}

@Composable
private fun DiagnosticsScreen(
    context: Context,
    controllers: List<ControllerInfo>,
    enabled: Boolean
) {
    Heading("DIAGNOSTICS")
    Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DiagLine("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            DiagLine("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
            DiagLine("Service", if (enabled) "ENABLED" else "DISABLED")
            DiagLine("Controllers", "${controllers.size}")
            controllers.forEach {
                DiagLine("  ${it.name}", "id=${it.id} vibe=${it.hasVibe}")
            }
            DiagLine("minSdk", "26 (Android 8.0)")
            DiagLine("Motion events", if (Build.VERSION.SDK_INT >= 34) "AVAILABLE" else "FALLBACK")
            DiagLine("Shizuku", "Not integrated (pure Accessibility path)")
        }
    }
    Text(
        "This build uses only the public AccessibilityService gesture API. " +
                "Simultaneous move + look + fire is implemented by composing multiple strokes in one GestureDescription. " +
                "It is not equivalent to raw multi-pointer injection. For ultra-low latency on supported devices, " +
                "projects such as Android Open Mapper use Shizuku; that path is intentionally left optional here.",
        color = Muted,
        fontSize = 12.sp,
        lineHeight = 17.sp
    )
}

@Composable
private fun DiagLine(label: String, value: String) {
    Row {
        Text(label, color = Muted, fontSize = 12.sp, modifier = Modifier.width(110.dp))
        Text(value, color = Color.White, fontSize = 12.sp)
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        color = Accent,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp
    )
}

@Composable
private fun Chip(text: String) {
    Surface(color = Color(0xFF1B2638), shape = RoundedCornerShape(20.dp)) {
        Text(
            text,
            color = Accent,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
        )
    }
}
