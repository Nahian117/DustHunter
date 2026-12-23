package com.nahian117.dusthunter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val backgroundColor = Color(0xFF101511)
private val panelColor = Color(0xFF202923)
private val accentColor = Color(0xFFC5F04D)
private val mutedColor = Color(0xFFA8B2AA)
private val dangerColor = Color(0xFFE75143)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = accentColor,
                onPrimary = backgroundColor,
                background = backgroundColor,
                surface = panelColor,
                onSurface = Color.White
            )) {
                Surface(modifier = Modifier.fillMaxSize(), color = backgroundColor) {
                    DustHunterApp()
                }
            }
        }
    }
}

@Composable
private fun DustHunterApp() {
    var api by remember { mutableStateOf<RobotApi?>(null) }
    var status by remember { mutableStateOf<RobotStatus?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var connecting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(api) {
        val activeApi = api ?: return@LaunchedEffect
        while (true) {
            runCatching { activeApi.status() }
                .onSuccess {
                    status = it
                    error = null
                }
                .onFailure { error = it.message ?: "Dashboard is not reachable." }
            delay(1500)
        }
    }

    if (api == null) {
        ConnectionScreen(
            connecting = connecting,
            error = error,
            onConnect = { serverUrl, username, password ->
                scope.launch {
                    connecting = true
                    error = null
                    runCatching {
                        val candidate = RobotApi(serverUrl.trim(), username.trim(), password)
                        candidate.status() to candidate
                    }.onSuccess { (initialStatus, candidate) ->
                        status = initialStatus
                        api = candidate
                    }.onFailure {
                        error = it.message ?: "Could not connect to the dashboard."
                    }
                    connecting = false
                }
            }
        )
    } else {
        val activeApi = api ?: return
        DashboardScreen(
            status = status,
            error = error,
            message = message,
            onSignOut = {
                api = null
                status = null
                message = null
            },
            onCommand = { name ->
                scope.launch {
                    runCatching { activeApi.command(name) }
                        .onSuccess { message = "$name sent" }
                        .onFailure { message = it.message ?: "Command failed." }
                }
            },
            onAutoMode = { enabled ->
                scope.launch {
                    runCatching { activeApi.setAutoMode(enabled) }
                        .onFailure { error = it.message ?: "Could not update auto mode." }
                }
            },
            onThreshold = { value ->
                scope.launch {
                    runCatching { activeApi.setThreshold(value) }
                        .onFailure { error = it.message ?: "Could not update threshold." }
                }
            },
            onDismissAlert = {
                scope.launch {
                    runCatching { activeApi.dismissAlert() }
                        .onFailure { error = it.message ?: "Could not dismiss alert." }
                }
            }
        )
    }
}

@Composable
private fun ConnectionScreen(
    connecting: Boolean,
    error: String?,
    onConnect: (String, String, String) -> Unit
) {
    var serverUrl by rememberSaveable { mutableStateOf("http://192.168.137.1:8000") }
    var username by rememberSaveable { mutableStateOf("dusthunter") }
    var password by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("DUST HUNTER", color = accentColor, fontWeight = FontWeight.Bold)
        Text("Robot dashboard", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Connect to the server running your robot.", color = mutedColor)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = serverUrl,
            onValueChange = { serverUrl = it },
            label = { Text("Server URL") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("Dashboard username") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Dashboard password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Text(error, color = dangerColor)
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = { onConnect(serverUrl, username, password) },
            enabled = !connecting && serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (connecting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text("Connect")
        }
        Spacer(Modifier.height(12.dp))
        Text("For local control, use the computer or Raspberry Pi address on the same Wi-Fi.", color = mutedColor)
    }
}

@Composable
private fun DashboardScreen(
    status: RobotStatus?,
    error: String?,
    message: String?,
    onSignOut: () -> Unit,
    onCommand: (String) -> Unit,
    onAutoMode: (Boolean) -> Unit,
    onThreshold: (Int) -> Unit,
    onDismissAlert: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(backgroundColor),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("DUST HUNTER", color = accentColor, fontWeight = FontWeight.Bold)
                    Text("Robot dashboard", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                Button(onClick = onSignOut, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                    Text("Disconnect")
                }
            }
        }
        item { StatusCard(status) }
        if (status?.alert?.isNotBlank() == true) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF3A2824))) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(status.alert, modifier = Modifier.weight(1f), color = Color.White)
                        Button(onClick = onDismissAlert) { Text("Dismiss") }
                    }
                }
            }
        }
        item { AirCard(status?.lastReading) }
        item { ControlsCard(status, onCommand) }
        item { SettingsCard(status, onAutoMode, onThreshold) }
        item { HistoryCard(status?.readings.orEmpty()) }
        if (!message.isNullOrBlank()) item { Text(message, color = mutedColor) }
        if (!error.isNullOrBlank()) item { Text(error, color = dangerColor) }
    }
}

@Composable
private fun StatusCard(status: RobotStatus?) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                SectionLabel("ROBOT STATUS")
                Text(status?.state?.replace('_', ' ')?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Connecting")
            }
            val online = status?.online == true
            Text(if (online) "● ONLINE" else "● OFFLINE", color = if (online) accentColor else dangerColor, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AirCard(reading: DustReading?) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                SectionLabel("AIR QUALITY")
                Text(reading?.level ?: "No reading", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (reading != null) Text("Measured ${formatTime(reading.time)}", color = mutedColor)
            }
            Text(
                text = reading?.dust?.toString() ?: "--",
                style = MaterialTheme.typography.displaySmall,
                color = accentColor,
                fontWeight = FontWeight.Bold
            )
            Text(" / 100", color = mutedColor)
        }
    }
}

@Composable
private fun ControlsCard(status: RobotStatus?, onCommand: (String) -> Unit) {
    AppCard {
        SectionLabel("ROBOT CONTROLS")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CommandButton("SCAN", enabled = status?.online == true && status?.busy == false, modifier = Modifier.weight(1f)) { onCommand("SCAN") }
            CommandButton("CLEAN", enabled = status?.online == true && status?.busy == false, modifier = Modifier.weight(1f)) { onCommand("CLEAN") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CommandButton("HOME", enabled = status?.online == true && status?.busy == false, modifier = Modifier.weight(1f)) { onCommand("HOME") }
            CommandButton("STOP", destructive = true, modifier = Modifier.weight(1f)) { onCommand("STOP") }
        }
    }
}

@Composable
private fun CommandButton(
    title: String,
    enabled: Boolean = true,
    destructive: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (destructive) dangerColor else Color(0xFF354238),
            contentColor = Color.White
        )
    ) { Text(title, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun SettingsCard(
    status: RobotStatus?,
    onAutoMode: (Boolean) -> Unit,
    onThreshold: (Int) -> Unit
) {
    var threshold by remember(status?.threshold) { mutableFloatStateOf((status?.threshold ?: 50).toFloat()) }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Auto mode", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Switch(checked = status?.autoMode == true, onCheckedChange = onAutoMode)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("ALERT THRESHOLD")
            Spacer(Modifier.weight(1f))
            Text(threshold.toInt().toString(), color = accentColor, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = threshold,
            onValueChange = { threshold = it },
            onValueChangeFinished = { onThreshold(threshold.toInt()) },
            valueRange = 10f..90f,
            steps = 79
        )
        Text("Cleaning starts after 3 high readings.", color = mutedColor, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun HistoryCard(readings: List<DustReading>) {
    AppCard {
        SectionLabel("DUST HISTORY · 2 HOURS")
        Spacer(Modifier.height(14.dp))
        if (readings.isEmpty()) {
            Text("No readings yet", color = mutedColor, modifier = Modifier.padding(vertical = 24.dp))
        } else {
            DustChart(readings)
        }
    }
}

@Composable
private fun DustChart(readings: List<DustReading>) {
    val points = readings.takeLast(40)
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val chartHeight = size.height
        val gridColor = Color(0xFF3C4940)
        for (division in 0..4) {
            val y = chartHeight * division / 4f
            drawLine(gridColor, start = androidx.compose.ui.geometry.Offset(0f, y), end = androidx.compose.ui.geometry.Offset(size.width, y))
        }
        if (points.size > 1) {
            val path = Path()
            points.forEachIndexed { index, reading ->
                val x = size.width * index / (points.size - 1).toFloat()
                val y = chartHeight * (1f - reading.dust.coerceIn(0, 100) / 100f)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = accentColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun AppCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = panelColor)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = mutedColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
}

private fun formatTime(epochSeconds: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochSeconds * 1000))