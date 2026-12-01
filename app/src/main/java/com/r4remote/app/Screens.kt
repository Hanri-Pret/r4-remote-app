package com.r4remote.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

// =====================================================================
// Root
// =====================================================================

@Composable
fun App(vm: RemoteViewModel, actions: Actions) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val cfg = ui.config
        when {
            cfg == null -> SetupScreen(onApply = vm::applySetupCode, scan = actions.scan)
            ui.locked -> LockedScreen(onUnlock = actions.unlock)
            else -> MainScreen(vm, ui, cfg, actions)
        }
    }
}

// =====================================================================
// First run: scan the setup QR code
// =====================================================================

@Composable
private fun SetupScreen(onApply: (String) -> String?, scan: ((String) -> Unit) -> Unit) {
    var error by remember { mutableStateOf<String?>(null) }
    var showPaste by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("R4 Remote", fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Connect this phone to your board in one step.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        AppCard {
            NumberedStep(1, "On your computer, open make-qr.html and fill in your broker details.")
            Spacer(Modifier.height(12.dp))
            NumberedStep(2, "Tap Scan setup QR below and point the camera at the code.")
        }

        Button(
            onClick = { error = null; scan { error = it } },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("Scan setup QR", fontSize = 17.sp) }

        TextButton(onClick = { showPaste = !showPaste }, modifier = Modifier.fillMaxWidth()) {
            Text(if (showPaste) "Hide" else "No camera? Paste the setup code instead")
        }

        if (showPaste) {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("Setup code (starts with r4remote:)") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { error = onApply(code) },
                enabled = code.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Connect") }
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Text(
            "Your login is stored encrypted on this phone only, and the app talks only to your own broker.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NumberedStep(n: Int, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(26.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("$n", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 3.dp))
    }
}

// =====================================================================
// App lock
// =====================================================================

@Composable
private fun LockedScreen(onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🔒", fontSize = 56.sp)
        Spacer(Modifier.height(16.dp))
        Text("R4 Remote is locked", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUnlock, modifier = Modifier.height(52.dp)) { Text("Unlock") }
    }
}

// =====================================================================
// Main screen with three tabs
// =====================================================================

@Composable
private fun MainScreen(vm: RemoteViewModel, ui: UiState, cfg: Config, actions: Actions) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("⏻" to "Control", "📈" to "History", "⚙" to "Settings")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { Header(ui, cfg) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                tabs.forEachIndexed { i, (glyph, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(glyph, fontSize = 20.sp) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> ControlTab(vm, ui)
                1 -> HistoryTab(vm, cfg)
                else -> SettingsTab(vm, ui, cfg, actions)
            }
        }
    }
}

@Composable
private fun Header(ui: UiState, cfg: Config) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            cfg.name,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        val (bText, bColor) = when (ui.broker) {
            BrokerState.Connected -> "Broker" to OnGreen
            BrokerState.Connecting -> "Connecting…" to WarnAmber
            BrokerState.Failed -> "Login failed" to BadRed
            BrokerState.Idle -> "Offline" to MaterialTheme.colorScheme.onSurfaceVariant
        }
        Pill(bText, bColor)
        Spacer(Modifier.width(6.dp))
        val connected = ui.broker == BrokerState.Connected
        val (dText, dColor) = when {
            connected && ui.deviceOnline == true -> "Board online" to OnGreen
            ui.deviceOnline == false -> "Board offline" to BadRed
            else -> "Board ?" to WarnAmber
        }
        Pill(dText, dColor)
    }
}

@Composable
private fun Pill(text: String, dot: Color) {
    Row(
        Modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).background(dot, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// =====================================================================
// Control tab
// =====================================================================

@Composable
private fun ControlTab(vm: RemoteViewModel, ui: UiState) {
    val haptic = LocalHapticFeedback.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }

    val connected = ui.broker == BrokerState.Connected
    val boardUp = connected && ui.deviceOnline == true
    val state = ui.device
    val on = state?.on == true

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (ui.broker != BrokerState.Connected) {
            ui.brokerError?.let { NoticeCard(it, BadRed) }
        }

        val subtitle = when {
            !connected -> "Not connected"
            state == null -> "Waiting for the board"
            ui.pending -> "Sending…"
            ui.noReply -> "No reply from the board"
            !boardUp -> "Board offline · last known state"
            else -> "Tap to switch"
        }
        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                vm.send("TOGGLE")
            },
            enabled = boardUp,
            shape = RoundedCornerShape(22.dp),
            color = if (boardUp && on) OnGreen else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth().aspectRatio(1.6f).alpha(if (boardUp) 1f else 0.55f),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    when {
                        state == null -> "—"
                        on -> "ON"
                        else -> "OFF"
                    },
                    fontSize = 44.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (boardUp && on) Color.White else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    subtitle,
                    fontSize = 14.sp,
                    color = if (boardUp && on) Color.White.copy(alpha = 0.85f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("On" to "ON", "Off" to "OFF", "Refresh" to "STATE").forEach { (label, cmd) ->
                OutlinedButton(
                    onClick = { vm.send(cmd) },
                    enabled = boardUp,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text(label) }
            }
        }

        AppCard {
            Row {
                Stat("Sensor (A0)", state?.sensor?.toString() ?: "—", Modifier.weight(1f)) {
                    Bar(fraction = (state?.sensor ?: 0) / 1023f)
                }
                Stat("WiFi signal", state?.let { "${it.rssi} dBm" } ?: "—", Modifier.weight(1f)) {
                    state?.let { Text(rssiQuality(it.rssi), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row {
                Stat("Uptime", state?.let { fmtUptime(it.uptime) } ?: "—", Modifier.weight(1f))
                Stat("Last update", if (ui.lastSeen == 0L) "—" else fmtAgo(now - ui.lastSeen), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier, extra: @Composable () -> Unit = {}) {
    Column(modifier) {
        Text(
            label.uppercase(),
            fontSize = 11.sp,
            letterSpacing = 0.6.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, fontSize = 22.sp, modifier = Modifier.padding(top = 2.dp))
        extra()
    }
}

@Composable
private fun Bar(fraction: Float) {
    Box(
        Modifier
            .padding(top = 6.dp, end = 16.dp)
            .fillMaxWidth()
            .height(6.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(3.dp))
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp))
        )
    }
}

// =====================================================================
// History tab
// =====================================================================

private val RANGES = listOf(24 to "24 h", 168 to "7 days", 720 to "30 days")

@Composable
private fun HistoryTab(vm: RemoteViewModel, cfg: Config) {
    val h by vm.history.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (cfg.hasHistory) {
            HistoryContent(vm, cfg, h)
        } else {
            NoticeCard(
                "History isn't set up yet. Add your Supabase URL and publishable key in make-qr.html, " +
                    "then scan the new code under Settings → Scan a new setup QR.",
                Accent,
            )
        }
    }
}

@Composable
private fun HistoryContent(vm: RemoteViewModel, cfg: Config, h: HistoryState) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        LaunchedEffect(cfg) {
            if (h.points.isEmpty() && !h.loading && h.error == null) vm.loadHistory()
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RANGES.forEach { (hours, label) ->
                val selected = h.hours == hours
                val mod = Modifier.weight(1f)
                if (selected) {
                    Button(onClick = { vm.loadHistory(hours) }, modifier = mod) { Text(label) }
                } else {
                    OutlinedButton(onClick = { vm.loadHistory(hours) }, modifier = mod) { Text(label) }
                }
            }
        }

        val error = h.error
        when {
            h.loading && h.points.isEmpty() -> Box(
                Modifier.fillMaxWidth().height(220.dp),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            error != null -> NoticeCard(error, BadRed)

            h.points.isEmpty() -> NoticeCard(
                "No readings in this period yet. The board logs one reading a minute; if this stays " +
                    "empty, check the EMQX rule in the setup guide.",
                Accent,
            )

            else -> {
                AppCard { SensorChart(h.points, h.hours) }
                AppCard { OnStrip(h.points) }
                AppCard { Summary(h.points) }
            }
        }

        TextButton(onClick = { vm.loadHistory() }, enabled = !h.loading, modifier = Modifier.fillMaxWidth()) {
            Text(if (h.loading) "Loading…" else "Refresh")
        }
    }
}

private fun bucketSeconds(hours: Int) = maxOf(60, hours * 3600 / 240)

@Composable
private fun SensorChart(points: List<HistoryPoint>, hours: Int) {
    val lo = points.minOf { it.sensorMin }.toFloat()
    val hi = points.maxOf { it.sensorMax }.toFloat()
    val pad = maxOf(hi - lo, 20f) * 0.1f
    val yMin = maxOf(0f, lo - pad)
    val yMax = hi + pad
    val t0 = points.first().time.epochSecond
    val t1 = maxOf(points.last().time.epochSecond, t0 + 1)
    val gap = bucketSeconds(hours) * 3L
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.surfaceVariant

    Text("Sensor (A0)", style = MaterialTheme.typography.titleSmall)
    Text(
        "Average line, with the min–max range shaded",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    Row {
        Column(
            Modifier.height(200.dp).width(40.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            AxisLabel(yMax.roundToInt().toString())
            AxisLabel(((yMax + yMin) / 2).roundToInt().toString())
            AxisLabel(yMin.roundToInt().toString())
        }
        Canvas(Modifier.weight(1f).height(200.dp)) {
            fun x(p: HistoryPoint) = (p.time.epochSecond - t0).toFloat() / (t1 - t0) * size.width
            fun y(v: Float) = size.height - (v - yMin) / (yMax - yMin) * size.height

            for (i in 0..4) {
                val gy = size.height * i / 4f
                drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
            }

            val band = Path().apply {
                moveTo(x(points.first()), y(points.first().sensorMax.toFloat()))
                points.forEach { lineTo(x(it), y(it.sensorMax.toFloat())) }
                points.asReversed().forEach { lineTo(x(it), y(it.sensorMin.toFloat())) }
                close()
            }
            drawPath(band, lineColor.copy(alpha = 0.18f))

            val line = Path()
            points.forEachIndexed { i, p ->
                val newSegment = i == 0 || p.time.epochSecond - points[i - 1].time.epochSecond > gap
                if (newSegment) line.moveTo(x(p), y(p.sensorAvg)) else line.lineTo(x(p), y(p.sensorAvg))
            }
            drawPath(line, lineColor, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
            if (points.size == 1) drawCircle(lineColor, 4.dp.toPx(), Offset(x(points[0]), y(points[0].sensorAvg)))
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 40.dp, top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        AxisLabel(fmtTime(points.first(), hours))
        AxisLabel(fmtTime(points.last(), hours))
    }
}

@Composable
private fun OnStrip(points: List<HistoryPoint>) {
    val avgOn = points.map { it.onRatio }.average()
    val t0 = points.first().time.epochSecond
    val t1 = maxOf(points.last().time.epochSecond, t0 + 1)
    val track = MaterialTheme.colorScheme.surfaceVariant

    Text("Output", style = MaterialTheme.typography.titleSmall)
    Text(
        "On about ${(avgOn * 100).roundToInt()}% of the time (green = on)",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(10.dp))
    Canvas(Modifier.fillMaxWidth().height(26.dp)) {
        drawRect(track)
        val w = maxOf(size.width / points.size, 2f)
        points.forEach { p ->
            if (p.onRatio > 0f) {
                val x = (p.time.epochSecond - t0).toFloat() / (t1 - t0) * (size.width - w)
                drawRect(OnGreen.copy(alpha = 0.25f + 0.75f * p.onRatio), Offset(x, 0f), Size(w, size.height))
            }
        }
    }
}

@Composable
private fun Summary(points: List<HistoryPoint>) {
    Row {
        Stat("Average", points.map { it.sensorAvg }.average().roundToInt().toString(), Modifier.weight(1f))
        Stat("Lowest", points.minOf { it.sensorMin }.toString(), Modifier.weight(1f))
        Stat("Highest", points.maxOf { it.sensorMax }.toString(), Modifier.weight(1f))
    }
    Spacer(Modifier.height(14.dp))
    val rssi = points.map { it.rssiAvg }.average().roundToInt()
    Stat("Average WiFi signal", "$rssi dBm") {
        Text(rssiQuality(rssi), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AxisLabel(text: String) {
    Text(text, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// =====================================================================
// Settings tab
// =====================================================================

@Composable
private fun SettingsTab(vm: RemoteViewModel, ui: UiState, cfg: Config, actions: Actions) {
    var message by remember { mutableStateOf<String?>(null) }
    var confirmForget by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val version = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AppCard {
            SectionTitle("Connection")
            InfoRow("Board", cfg.name)
            InfoRow("Device ID", cfg.dev)
            InfoRow("Broker", "${cfg.host}:${cfg.port}")
            InfoRow("Login", cfg.user)
            InfoRow("Password", "••••••••  (encrypted on this phone)")
            InfoRow("History", if (cfg.hasHistory) "On" else "Off")
        }

        AppCard {
            SectionTitle("Security")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("App lock")
                    Text(
                        "Ask for your fingerprint, face or screen lock each time the app opens",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = ui.lockEnabled,
                    onCheckedChange = { enable ->
                        if (enable && !actions.canLock()) {
                            message = "Set up a fingerprint or screen lock in your phone's settings first."
                        } else {
                            message = null
                            vm.setLockEnabled(enable)
                        }
                    },
                )
            }
            message?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }

        AppCard {
            SectionTitle("Setup")
            OutlinedButton(
                onClick = { message = null; actions.scan { message = it } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Scan a new setup QR") }
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = { confirmForget = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Remove this setup from the phone") }
        }

        AppCard {
            SectionTitle("Connection log")
            if (ui.log.isEmpty()) {
                Text("Nothing yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
            ui.log.take(30).forEach {
                Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Text(
            "R4 Remote $version",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text("Remove setup?") },
            text = { Text("The broker login will be deleted from this phone. You can scan the setup QR again at any time.") },
            confirmButton = {
                TextButton(onClick = { confirmForget = false; vm.forget() }) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmForget = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 10.dp))
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(96.dp), fontSize = 14.sp)
        Text(value, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
}

// =====================================================================
// Shared bits
// =====================================================================

@Composable
private fun AppCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) { content() }
    }
}

@Composable
private fun NoticeCard(text: String, accent: Color) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.14f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

private fun rssiQuality(r: Int) = when {
    r >= -55 -> "great"
    r >= -67 -> "good"
    r >= -75 -> "fair"
    else -> "weak"
}

private fun fmtUptime(s: Long): String {
    val d = s / 86400
    val h = s % 86400 / 3600
    val m = s % 3600 / 60
    return when {
        d > 0 -> "${d}d ${h}h"
        h > 0 -> "${h}h ${m}m"
        else -> "${m}m ${s % 60}s"
    }
}

private fun fmtAgo(ms: Long): String {
    val s = ms / 1000
    return when {
        s < 5 -> "now"
        s < 60 -> "${s}s ago"
        s < 3600 -> "${s / 60}m ago"
        else -> "${s / 3600}h ago"
    }
}

private val HOUR_FMT = DateTimeFormatter.ofPattern("HH:mm")
private val DAY_FMT = DateTimeFormatter.ofPattern("d MMM")

private fun fmtTime(p: HistoryPoint, hours: Int): String {
    val local = p.time.atZone(ZoneId.systemDefault())
    return if (hours <= 24) local.format(HOUR_FMT) else local.format(DAY_FMT)
}
