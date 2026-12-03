package studio.wonder.aim

import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
import androidx.compose.ui.Modifier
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
    val controllers: List<String> = remember(refresh) {
        val deviceIds: IntArray = InputDevice.getDeviceIds()
        deviceIds.asSequence().mapNotNull { id: Int ->
            val device: InputDevice? = InputDevice.getDevice(id)
            if (device != null && (device.supportsSource(InputDevice.SOURCE_GAMEPAD) || device.supportsSource(InputDevice.SOURCE_JOYSTICK))) device.name else null
        }.distinct().toList()
    }
    val enabled = remember(refresh) {
        val component = ComponentName(context, ControllerMapperService::class.java).flattenToString()
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')?.any { it.equals(component, true) } == true
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Accent, secondary = Purple, background = Bg, surface = Panel)) {
        Scaffold(containerColor = Bg, bottomBar = {
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Rounded.SportsEsports, null) }, label = { Text("Home") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Rounded.Tune, null) }, label = { Text("Profile") })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Icon(Icons.Rounded.Settings, null) }, label = { Text("Setup") })
            }
        }) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().background(Bg).padding(padding),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("WONDER STUDIOS", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                            Text("Wonder Aim", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Controller companion", color = Muted, fontSize = 13.sp)
                        }
                        Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFF172B3A)) {
                            Icon(Icons.Rounded.SportsEsports, null, tint = Accent, modifier = Modifier.padding(14.dp).size(30.dp))
                        }
                    }
                }
                item {
                    Surface(color = Panel, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("ACTIVE PROFILE  ·  STARTER", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                            Text("Free Fire", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            Text("PlayStation DualShock 4 · 8 button actions", color = Muted, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Chip("NO ROOT"); Chip("NO PAYMENT"); Chip("ON DEVICE")
                            }
                        }
                    }
                }
                item {
                    Heading("CONTROLLER")
                    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.BluetoothConnected, null, tint = Accent)
                                Spacer(Modifier.width(10.dp))
                                Text(if (controllers.isEmpty()) "No controller detected" else "Controller detected", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                            if (controllers.isEmpty()) Text("Pair your PS4 controller in Android Bluetooth settings, then refresh.", color = Muted, fontSize = 13.sp)
                            else controllers.forEach { Text("• $it", color = Accent, fontSize = 13.sp) }
                            OutlinedButton(onClick = { refresh++ }, modifier = Modifier.fillMaxWidth()) { Text("Refresh controller status") }
                        }
                    }
                }
                item {
                    Heading("MAPPER STATUS")
                    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (enabled) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber, null,
                                    tint = if (enabled) Color(0xFF70E3B1) else Color(0xFFFFC36B))
                                Spacer(Modifier.width(10.dp))
                                Text(if (enabled) "Mapper enabled" else "Mapper needs permission", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                            Text("Android requires you to enable the service yourself. There is no paid activation.", color = Muted, fontSize = 13.sp)
                            Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (enabled) "Review accessibility settings" else "Enable mapper")
                            }
                            TextButton(onClick = { refresh++ }) { Text("Refresh status") }
                        }
                    }
                }
                item {
                    Heading("CURRENT LIMITATIONS")
                    Text("Button presses map to screen taps. Left and right analog axes now generate movement and camera-drag gestures on Android 14+ when the accessibility service receives controller motion events. This is experimental gesture mapping, not guaranteed continuous joystick emulation; tune its touch points and test in Training mode.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                }
                if (tab == 1) item { ProfileEditor(context) }
                if (tab == 2) item { SetupGuide() }
            }
        }
    }
}

@Composable private fun Heading(text: String) {
    Text(text, color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
}

@Composable private fun Chip(text: String) {
    Surface(color = Color(0xFF1B2638), shape = RoundedCornerShape(20.dp)) {
        Text(text, color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
    }
}

private data class Mapping(val title: String, val key: String, val button: String, val x0: Int, val y0: Int)

@Composable
private fun ProfileEditor(context: Context) {
    val prefs = remember { context.getSharedPreferences("profile_free_fire", Context.MODE_PRIVATE) }
    val mappings = listOf(
        Mapping("Jump", "jump", "Cross (✕)", 96, 86),
        Mapping("Crouch", "crouch", "Circle (○)", 96, 86),
        Mapping("Reload / interact", "reload", "Square (□)", 90, 8),
        Mapping("Next weapon", "weapon", "R1", 91, 12),
        Mapping("Previous weapon", "previous", "L2", 91, 12),
        Mapping("Aim down sights", "aim", "L1", 96, 56),
        Mapping("Fire · hold", "fire", "R2 ONLY", 84, 72),
        Mapping("Weapon / tool mode", "pickaxe", "Triangle (△)", 82, 16)
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Heading("FREE FIRE · DUALSHOCK 4")
        HudLayoutEditor(prefs, mappings)
        Text("Exact profile: R2 fire (hold), L1 aim, left stick move, right stick camera, R1 next weapon, L2 previous weapon, Cross jump, Circle crouch, Square reload/interact, Triangle weapon/tool mode. Drag the markers below to calibrate against your HUD.", color = Muted, fontSize = 12.sp)
        mappings.forEach { m ->
            var x by remember { mutableFloatStateOf(prefs.getInt("${m.key}_x", m.x0).toFloat()) }
            var y by remember { mutableFloatStateOf(prefs.getInt("${m.key}_y", m.y0).toFloat()) }
            Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(m.title, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(m.button, color = Accent, fontSize = 12.sp)
                    }
                    Text("Horizontal · ${x.toInt()}%", color = Muted, fontSize = 11.sp)
                    Slider(value = x, onValueChange = { x = it }, valueRange = 0f..100f,
                        onValueChangeFinished = { prefs.edit().putInt("${m.key}_x", x.toInt()).apply() })
                    Text("Vertical · ${y.toInt()}%", color = Muted, fontSize = 11.sp)
                    Slider(value = y, onValueChange = { y = it }, valueRange = 0f..100f,
                        onValueChangeFinished = { prefs.edit().putInt("${m.key}_y", y.toInt()).apply() })
                }
            }
        }
        AnalogEditor(prefs)
    }
}


@Composable
private fun HudLayoutEditor(prefs: android.content.SharedPreferences, mappings: List<Mapping>) {
    val positions = remember {
        androidx.compose.runtime.mutableStateMapOf<String, Offset>().apply {
            mappings.forEach { item ->
                put(item.key, Offset(prefs.getInt("${item.key}_x", item.x0).toFloat(), prefs.getInt("${item.key}_y", item.y0).toFloat()))
            }
            put("move", Offset(prefs.getInt("move_x", 15).toFloat(), prefs.getInt("move_y", 80).toFloat()))
            put("camera", Offset(prefs.getInt("camera_x", 73).toFloat(), prefs.getInt("camera_y", 52).toFloat()))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading("DRAG HUD MARKERS")
        Text("Landscape layout · markers are draggable and saved automatically", color = Muted, fontSize = 11.sp)
        BoxWithConstraints(Modifier.fillMaxWidth().height(220.dp).background(Color(0xFF202B39), RoundedCornerShape(16.dp))) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            Box(Modifier.fillMaxWidth().align(Alignment.Center).height(1.dp).background(Color(0x334DD8F0)))
            Box(Modifier.fillMaxHeight().align(Alignment.Center).width(1.dp).background(Color(0x334DD8F0)))
            val entries = mappings.map { Triple(it.key, it.title.uppercase(), Offset(it.x0.toFloat(), it.y0.toFloat())) } +
                listOf(Triple("move", "MOVE", Offset(15f,80f)), Triple("camera", "LOOK", Offset(73f,52f)))
            entries.forEach { (key, label, fallback) ->
                val pos = positions[key] ?: fallback
                Box(
                    Modifier.offset {
                        IntOffset((w * pos.x / 100f - 25.dp.toPx()).roundToInt(), (h * pos.y / 100f - 15.dp.toPx()).roundToInt())
                    }.size(width = 50.dp, height = 30.dp)
                    .background(if (key == "fire") Color(0xFF9A4650) else Color(0xDD14536A), RoundedCornerShape(8.dp))
                    .pointerInput(key, w, h) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            val old = positions[key] ?: fallback
                            val next = Offset((old.x + drag.x / w * 100f).coerceIn(0f,100f), (old.y + drag.y / h * 100f).coerceIn(0f,100f))
                            positions[key] = next
                            prefs.edit().putInt("${key}_x", next.x.roundToInt()).putInt("${key}_y", next.y.roundToInt()).apply()
                        }
                    },
                    contentAlignment = Alignment.Center
                ) { Text(label.take(7), color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun AnalogEditor(prefs: android.content.SharedPreferences) {
    Heading("ANALOG STICKS")
    Text("Left stick controls movement. Right stick sends camera-drag gestures. Tune the touch start points and sensitivity to your Free Fire HUD.", color = Muted, fontSize = 12.sp)
    listOf(
        Triple("Left stick · movement", "move", 15),
        Triple("Right stick · camera", "camera", 72)
    ).forEach { (label, key, defaultX) ->
        var x by remember { mutableFloatStateOf(prefs.getInt("${key}_x", defaultX).toFloat()) }
        var y by remember { mutableFloatStateOf(prefs.getInt("${key}_y", if (key == "move") 71 else 50).toFloat()) }
        var strength by remember { mutableFloatStateOf(prefs.getInt("${key}_strength", if (key == "move") 9 else 16).toFloat()) }
        Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("Touch start · X ${x.toInt()}%  Y ${y.toInt()}%", color = Muted, fontSize = 11.sp)
                Slider(value = x, onValueChange = { x = it }, valueRange = 0f..100f,
                    onValueChangeFinished = { prefs.edit().putInt("${key}_x", x.toInt()).apply() })
                Slider(value = y, onValueChange = { y = it }, valueRange = 0f..100f,
                    onValueChangeFinished = { prefs.edit().putInt("${key}_y", y.toInt()).apply() })
                Text("Sensitivity · ${strength.toInt()}", color = Muted, fontSize = 11.sp)
                Slider(value = strength, onValueChange = { strength = it }, valueRange = 3f..30f,
                    onValueChangeFinished = { prefs.edit().putInt("${key}_strength", strength.toInt()).apply() })
            }
        }
    }
}

@Composable
private fun SetupGuide() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("FIRST-TIME SETUP")
        listOf(
            "1. Pair the DualShock 4 in Android Bluetooth settings.",
            "2. Open Android Accessibility settings from Home.",
            "3. Enable Wonder Aim Controller Mapper. Android warns that accessibility services can perform gestures.",
            "4. Open Free Fire in landscape and enter Training mode.",
            "5. Adjust touch points in the Profile tab to match your HUD.",
            "6. In Profile → Analog Sticks, set the left movement and right camera touch points and sensitivity to match your HUD.",
            "7. Android 14+ is required for accessibility motion-event delivery. Test in Training mode first.",
            "8. Enable Free Fire's own aim-assist option in its control settings if available; Wonder Aim does not inject aim-lock or modify the game.\n9. Disable the service if input behaves unexpectedly."
        ).forEach { step ->
            Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Text(step, color = Color.White, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(14.dp))
            }
        }
        Text("No anti-cheat bypass or game modification is included. Game rules may restrict third-party input automation. Analog stick mapping uses Android 14+ accessibility motion events and experimental swipe gestures; it may not behave like a native held joystick in every game or Android build.", color = Muted, fontSize = 12.sp)
    }
}
