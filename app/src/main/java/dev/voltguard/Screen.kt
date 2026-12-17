package dev.voltguard

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

private val ink = Color(0xff090d10)
private val card = Color(0xff161c20)
private val mint = Color(0xff60f6be)
private val quiet = Color(0xffa6b3bb)
private val amber = Color(0xffffc16b)
private val red = Color(0xffff525e)
private val rounded = RoundedCornerShape(20.dp)

@Composable
fun VoltGuard(g: Guard, o: Options, issue: String?, testing: Boolean, save: (Options)->Unit,
              test: ()->Unit, action: ()->Unit, systemSettings: ()->Unit) {
    var settings by rememberSaveable { mutableStateOf(false) }
    val editing = settings && !g.running
    fun back() {
        if (testing) test()
        settings = false
    }
    BackHandler(editing) { back() }
    MaterialTheme(colorScheme = darkColorScheme(primary = mint, onPrimary = ink, surface = card,
        background = ink, onSurface = Color.White, onBackground = Color.White)) {
        val alarming = g.phase == Phase.Alarm
        val bg by animateColorAsState(if (alarming) Color(0xff390c13) else ink)
        Surface(color = bg, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().widthIn(max = 560.dp).fillMaxWidth()
                .padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (editing) {
                        IconButton(onClick = { back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                        Text("Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(painterResource(R.drawable.mark), null, Modifier.size(32.dp), if (alarming) red else mint)
                        Text(" VoltGuard", fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
                        Spacer(Modifier.weight(1f))
                        if (g.connection.percent >= 0) Text("${g.connection.percent}%", fontWeight = FontWeight.Medium)
                        if (!g.running) IconButton(onClick = { settings = true }) { Icon(Icons.Default.Settings, "Settings") }
                    }
                }
                if (editing) Preferences(o, issue, testing, save, test, systemSettings)
                else Home(g, issue, action, systemSettings)
            }
        }
    }
}

@Composable
private fun Home(g: Guard, issue: String?, action: ()->Unit, systemSettings: ()->Unit) {
    val active = g.phase == Phase.Protected
    val alarm = g.phase == Phase.Alarm
    val unavailable = g.phase == Phase.Unavailable
    val enabled = g.phase != Phase.Disconnected
    val tone by animateColorAsState(when {
        alarm -> red
        unavailable || g.phase == Phase.Arming -> amber
        !enabled -> quiet
        else -> mint
    })
    val (title, button) = when (g.phase) {
        Phase.Disconnected -> "Connect a charger" to "Arm Protection"
        Phase.Ready -> "Ready to protect" to "Arm Protection"
        Phase.Arming -> "Arming in ${g.seconds}s" to "Cancel Arming"
        Phase.Protected -> "Protection Active" to "Disarm Protection"
        Phase.Alarm -> "Charger Disconnected" to "Authenticate to Stop Alarm"
        Phase.Unavailable -> "Protection unavailable" to "Check Again"
    }
    val haptic = LocalHapticFeedback.current
    val tap = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); action() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val diameter = (maxHeight * 0.43f).coerceIn(170.dp, 310.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val powerColor = if (g.connection.powered) mint else if (alarm) red else quiet
            Row(Modifier.background(powerColor.copy(.09f), CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(powerColor, CircleShape))
                Text(if (g.connection.powered) "  External power connected" else "  On battery power", color = powerColor, fontSize = 14.sp)
            }
            Spacer(Modifier.weight(1f))
            Shield(diameter, tone, active, alarm, unavailable, enabled, button, tap)
            Text(title, fontSize = 30.sp, lineHeight = 36.sp, textAlign = TextAlign.Center,
                letterSpacing = (-0.8).sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            when {
                active -> {
                    var elapsed by remember { mutableLongStateOf(0) }
                    LaunchedEffect(g.since) {
                        while (true) { elapsed = (SystemClock.elapsedRealtime()-g.since)/1000; delay(1000) }
                    }
                    Text("Monitoring  •  %02d:%02d:%02d".format(elapsed/3600, elapsed/60%60, elapsed%60), color = mint)
                }
                alarm -> Note("Security alarm triggered. Reconnecting the charger won’t stop it.", Color.White)
                unavailable -> Unit
                g.phase == Phase.Arming -> Note("Keep your charger connected.")
                enabled -> Note("Arming raises all phone alarms to maximum and reverses volume reductions where Android allows. Remove headphones first.", amber)
                else -> Note("Protection is off. Plug in to get started.")
            }
            if (g.message.isNotEmpty()) Note(g.message, amber)
            if (g.running && g.volumeLimited) Note("Android limited the alarm volume. Check Sound settings.", amber)
            Spacer(Modifier.weight(1f))
            if (!g.running && issue != null && enabled) {
                if (issue != g.message) Note(issue, amber)
                TextButton(onClick = systemSettings) { Text("Open Android settings") }
            }
            Button(onClick = tap, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp),
                shape = rounded, colors = ButtonDefaults.buttonColors(containerColor = if (alarm) Color.White else tone, contentColor = ink)) {
                Text(button, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            if (!g.running) Note("Power cuts trigger the alarm. Android still allows shutdown, which ends protection.")
            else if (active) Note("Disarm to restore alarm volume. Shutdown, restart or force stop ends protection.")
        }
    }
}

@Composable
private fun Shield(diameter: Dp, color: Color, active: Boolean, alarm: Boolean, warning: Boolean,
                   enabled: Boolean, label: String, action: ()->Unit) {
    val pulse = if (active) rememberInfiniteTransition().animateFloat(0f,1f,
        infiniteRepeatable(tween(2500, easing = LinearEasing))) else null
    Canvas(Modifier.size(diameter).clip(CircleShape).clickable(enabled, label, Role.Button, action)) {
        val d = size.width
        drawCircle(Brush.radialGradient(listOf(color.copy(.22f),color.copy(0f)),radius=d/2))
        for (i in 0..2) drawCircle(color.copy(.23f-.065f*i),d*(.34f+.07f*i),style=Stroke(1.dp.toPx()))
        pulse?.value?.let { drawCircle(color.copy((1-it)*.45f),d*(.34f+.16f*it),style=Stroke(2.dp.toPx())) }
        val path = Path().apply {
            moveTo(d*.5f,d*.24f)
            lineTo(d*.71f,d*.32f)
            cubicTo(d*.72f,d*.56f,d*.68f,d*.66f,d*.5f,d*.76f)
            cubicTo(d*.32f,d*.66f,d*.28f,d*.56f,d*.29f,d*.32f)
            close()
        }
        drawPath(path,color.copy(.14f))
        drawPath(path,color,style=Stroke(d*.017f,join=StrokeJoin.Round))
        fun line(x:Float,y:Float,a:Float,b:Float) = drawLine(color,Offset(d*x,d*y),Offset(d*a,d*b),d*.029f,StrokeCap.Round)
        when {
            alarm || warning -> { line(.5f,.4f,.5f,.51f); drawCircle(color,d*.018f,Offset(d*.5f,d*.59f)) }
            active -> { line(.4f,.5f,.47f,.565f); line(.47f,.565f,.6f,.425f) }
            else -> drawPath(Path().apply {
                moveTo(d*.54f,d*.35f); lineTo(d*.4f,d*.52f); lineTo(d*.49f,d*.52f)
                lineTo(d*.46f,d*.64f); lineTo(d*.6f,d*.46f); lineTo(d*.51f,d*.46f); close()
            },color)
        }
    }
}

@Composable
private fun Note(text: String, color: Color = quiet) {
    Text(text, color = color, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
}

@Composable
private fun Preferences(o: Options, issue: String?, testing: Boolean, save: (Options)->Unit,
                        test: ()->Unit, systemSettings: ()->Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Group("Alarm") {
            Choices(listOf("Sweep","Two-tone"), if (o.pulse) 1 else 0) { save(o.copy(pulse = it == 1)) }
            Text("Test volume  ·  ${(o.volume*100).toInt()}% of current alarm level")
            Slider(o.volume, { save(o.copy(volume = it)) }, valueRange = .1f..1f)
            Toggle("Vibration",o.vibrate) { save(o.copy(vibrate = it)) }
            Toggle("Flashlight",o.flash) { save(o.copy(flash = it)) }
            Button(test, Modifier.fillMaxWidth().heightIn(min=50.dp)) { Text(if (testing) "Stop test" else "Test alarm  ·  3 seconds") }
            Note("Only the test uses this slider. Protection sets the system alarm volume to maximum until disarmed. Calls and audio routing can affect playback.")
        }
        Group("Arming delay") {
            val times = listOf(0,3,5,10)
            Choices(listOf("Off","3 s","5 s","10 s"),times.indexOf(o.delay)) { save(o.copy(delay = times[it])) }
        }
        Group("Authentication") {
            Toggle("Device credential only",o.credentialsOnly) { save(o.copy(credentialsOnly = it)) }
            Text(if (o.credentialsOnly) "Use your screen lock PIN, password or pattern." else
                "Strong fingerprint or face unlock where supported, with screen lock fallback.", color = quiet)
        }
        Group("Permissions & reliability") {
            Text("VoltGuard cannot prevent shutdown. If your phone offers a setting to require unlocking before power off, enable it in Android security settings.", color = quiet)
            Text(issue ?: "Notifications, screen lock and alarm checks passed.", color = if (issue == null) mint else amber)
            Text("Power detection only. A grid outage looks like an unplug. Full or paused charging is fine while Android reports power.", color = quiet)
            Text("If monitoring stops, open App info → Battery and allow unrestricted background use where available. Reopen and arm again after a restart, force stop or permission change.", color = quiet)
            OutlinedButton(systemSettings, Modifier.fillMaxWidth()) { Text("Open Android settings") }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().background(card,rounded).padding(16.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title,fontSize = 19.sp,fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun Toggle(title: String, value: Boolean, change: (Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f))
        Switch(value,change)
    }
}

@Composable
private fun Choices(labels: List<String>, selected: Int, change: (Int)->Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        labels.forEachIndexed { i, label ->
            val on = selected == i
            Box(Modifier.weight(1f).heightIn(min=48.dp).clip(RoundedCornerShape(12.dp))
                .background(if (on) mint else ink).clickable { change(i) }.semantics { this.selected = on },
                contentAlignment = Alignment.Center) { Text(label,color = if (on) ink else Color.White) }
        }
    }
}
