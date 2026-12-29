package com.ncc.controlcenter.overlay

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ncc.controlcenter.data.DefaultTiles
import com.ncc.controlcenter.data.Tile
import com.ncc.controlcenter.data.TileStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/* Nothing-inspired visual language: near-black canvas, hard white active surfaces,
 * charcoal inactive surfaces, restrained red accent and compact technical typography. */
private val CanvasBlack = Color(0xFF050505)
private val PanelBlack = Color(0xFF101010)
private val TileOff = Color(0xFF292929)
private val TileOn = Color(0xFFF2F2F2)
private val TextMain = Color(0xFFF5F5F5)
private val TextMuted = Color(0xFF929292)
private val SignalRed = Color(0xFFE11B22)

@Composable
fun NCCOverlayPanel(context: Context, panel: String, onDismiss: () -> Unit, onOpenEditor: () -> Unit) {
    val store = remember { TileStore(context.applicationContext) }
    val activeIds by store.activeIds.collectAsState(initial = TileStore.DEFAULT_ACTIVE)
    val columns by store.columns.collectAsState(initial = 2)
    val dark by store.darkMode.collectAsState(initial = true)
    val accentValue by store.accent.collectAsState(initial = 0xFFD71920L)
    val accent = Color(accentValue.toInt())
    val activeTiles = activeIds.mapNotNull { id -> DefaultTiles.all.find { it.id == id } }
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var clock by remember { mutableStateOf(now("HH:mm")) }
    var date by remember { mutableStateOf(now("EEE, d MMMM")) }
    var brightness by remember { mutableFloatStateOf(readBrightness(context)) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)) }
    var dragDistance by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val dismissProgress by animateFloatAsState((dragDistance / with(density) { 180.dp.toPx() }).coerceIn(0f, 1f), label = "dismiss")

    LaunchedEffect(Unit) {
        while (true) {
            clock = now("HH:mm")
            date = now("EEE, d MMMM")
            delay(15_000)
        }
    }

    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = accent, background = CanvasBlack, surface = PanelBlack) else lightColorScheme(primary = accent)) {
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = .56f - dismissProgress * .22f))
                .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { onDismiss() },
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .fillMaxHeight(.94f)
                    .offset(y = (-dismissProgress * 120).dp)
                    .clip(RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp))
                    .background(if (dark) CanvasBlack else Color(0xFFF4F4F4))
                    .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { /* consume taps inside panel */ }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { _, amount -> if (amount > 0) dragDistance += amount },
                            onDragEnd = { if (dragDistance > with(density) { 88.dp.toPx() }) onDismiss() else dragDistance = 0f },
                            onDragCancel = { dragDistance = 0f }
                        )
                    }
                    .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                // Status row and large Nothing-style clock.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("NOTHING", color = if (dark) TextMuted else Color.DarkGray, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text(clock, color = if (dark) TextMain else Color(0xFF111111), fontSize = 48.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp, fontFamily = FontFamily.Monospace)
                        Text(date.uppercase(Locale.getDefault()), color = if (dark) TextMuted else Color.Gray, fontSize = 10.sp, letterSpacing = 1.1.sp)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(SignalRed), contentAlignment = Alignment.Center) {
                            Text("N", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                        }
                        TextButton(onClick = onOpenEditor, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)) {
                            Text("EDIT", color = if (dark) TextMain else Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        }
                    }
                }

                if (panel == "notifications") {
                    SectionLabel("NOTIFICATIONS", dark)
                    NotificationPlaceholder(context, dark)
                } else {
                    SectionLabel("CONNECTIVITY", dark)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LargeConnectivityTile("Internet", Icons.Default.Wifi, true, Modifier.weight(1f), dark) {
                            openSettings(context, Settings.ACTION_WIFI_SETTINGS)
                        }
                        LargeConnectivityTile("Bluetooth", Icons.Default.Bluetooth, false, Modifier.weight(1f), dark) {
                            openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS)
                        }
                    }

                    SectionLabel("QUICK SETTINGS", dark)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns.coerceIn(2, 4)),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 198.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        items(activeTiles.filterNot { it.id == "wifi" || it.id == "bluetooth" }, key = { it.id }) { tile ->
                            SmallToggleTile(tile, dark) { runTileAction(context, tile) }
                        }
                    }

                    SectionLabel("LEVELS", dark)
                    LevelSlider("Brightness", Icons.Default.Brightness6, brightness, dark, onValueChange = { brightness = it }) {
                        if (Settings.System.canWrite(context)) {
                            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (brightness * 255).toInt().coerceIn(1, 255))
                        } else {
                            openSettings(context, Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:${context.packageName}")
                        }
                    }
                    LevelSlider("Volume", Icons.Default.VolumeUp, volume, dark, onValueChange = { volume = it }) {
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (volume * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).toInt(), 0)
                    }

                    MediaStrip(dark) { openSettings(context, Settings.ACTION_SOUND_SETTINGS) }
                }

                Spacer(Modifier.weight(1f, fill = false))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.width(38.dp).height(4.dp).clip(CircleShape).background(if (dark) Color.White.copy(alpha = .62f) else Color.Black.copy(alpha = .35f)))
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, dark: Boolean) {
    Text(text, color = if (dark) TextMuted else Color(0xFF777777), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
}

@Composable
private fun LargeConnectivityTile(title: String, icon: ImageVector, active: Boolean, modifier: Modifier, dark: Boolean, onClick: () -> Unit) {
    val background = if (active) TileOn else TileOff
    val foreground = if (active) Color(0xFF101010) else Color.White
    Column(
        modifier.height(86.dp).clip(RoundedCornerShape(22.dp)).background(background).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(icon, null, tint = foreground, modifier = Modifier.size(22.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Default.ChevronRight, null, tint = foreground.copy(alpha = .7f), modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun SmallToggleTile(tile: Tile, dark: Boolean, onClick: () -> Unit) {
    // Tiles open the relevant Android settings; they are not presented as privileged SystemUI toggles.
    val background = if (tile.enabled) TileOn else TileOff
    val foreground = if (tile.enabled) Color(0xFF101010) else Color.White
    Row(
        Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(18.dp)).background(background)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Icon(tileIcon(tile.icon), null, tint = foreground, modifier = Modifier.size(19.dp))
        Text(tile.title, color = foreground, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun LevelSlider(title: String, icon: ImageVector, value: Float, dark: Boolean, onValueChange: (Float) -> Unit, onFinished: () -> Unit) {
    val bg = if (dark) PanelBlack else Color.White
    val fg = if (dark) TextMain else Color(0xFF171717)
    val track = if (dark) TileOff else Color(0xFFE0E0E0)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg).padding(horizontal = 13.dp, vertical = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
            Text(title, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text("${(value * 100).toInt()}%", color = if (dark) TextMuted else Color.Gray, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        }
        Slider(value = value.coerceIn(0f, 1f), onValueChange = onValueChange, onValueChangeFinished = onFinished,
            colors = SliderDefaults.colors(thumbColor = fg, activeTrackColor = fg, inactiveTrackColor = track))
    }
}

@Composable
private fun MediaStrip(dark: Boolean, onClick: () -> Unit) {
    val fg = if (dark) TextMain else Color(0xFF171717)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (dark) PanelBlack else Color.White)
            .clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(if (dark) TileOff else Color(0xFFE8E8E8)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.MusicNote, null, tint = fg, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Media", color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text("Open media controls", color = if (dark) TextMuted else Color.Gray, fontSize = 9.sp)
        }
        Icon(Icons.Default.ChevronRight, null, tint = if (dark) TextMuted else Color.Gray)
    }
}

@Composable
private fun NotificationPlaceholder(context: Context, dark: Boolean) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (dark) PanelBlack else Color.White).padding(18.dp)) {
        Icon(Icons.Default.NotificationsNone, null, tint = if (dark) TextMain else Color.DarkGray, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(8.dp))
        Text("No notifications", color = if (dark) TextMain else Color.DarkGray, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text("Notification access is needed to show notifications in this panel.", color = TextMuted, fontSize = 10.sp)
        TextButton(onClick = { openSettings(context, "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS") }) { Text("Notification access", color = if (dark) TextMain else Color.DarkGray) }
    }
}

private fun readBrightness(context: Context): Float = try {
    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS).coerceIn(1, 255) / 255f
} catch (_: Exception) { .5f }

private fun now(pattern: String): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())

private fun openSettings(context: Context, action: String, data: String? = null) {
    try {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (data != null) intent.data = Uri.parse(data)
        context.startActivity(intent)
    } catch (_: Exception) {
        try { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
    }
}

private fun runTileAction(context: Context, tile: Tile) {
    val action = when (tile.id) {
        "flashlight" -> Settings.ACTION_SETTINGS
        "dnd" -> Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
        "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
        "rotation", "night" -> Settings.ACTION_DISPLAY_SETTINGS
        "battery", "saver" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
        "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
        "hotspot" -> Settings.ACTION_WIRELESS_SETTINGS
        "cast" -> Settings.ACTION_CAST_SETTINGS
        "alarm" -> "android.intent.action.SHOW_ALARMS"
        "nfc" -> Settings.ACTION_NFC_SETTINGS
        else -> Settings.ACTION_SETTINGS
    }
    if (tile.id == "flashlight") {
        try {
            val camera = context.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
            val id = camera.cameraIdList.firstOrNull { camera.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            if (id != null) camera.setTorchMode(id, true)
        } catch (_: Exception) { }
        return
    }
    openSettings(context, action)
}

private fun tileIcon(name: String): ImageVector = when (name) {
    "wifi" -> Icons.Default.Wifi
    "bluetooth" -> Icons.Default.Bluetooth
    "flashlight" -> Icons.Default.FlashlightOn
    "moon" -> Icons.Default.DarkMode
    "plane" -> Icons.Default.Flight
    "rotate" -> Icons.Default.ScreenRotation
    "battery" -> Icons.Default.BatterySaver
    "location" -> Icons.Default.LocationOn
    "hotspot" -> Icons.Default.WifiTethering
    "night" -> Icons.Default.Nightlight
    "cast" -> Icons.Default.Cast
    "mic" -> Icons.Default.Mic
    "camera" -> Icons.Default.CameraAlt
    "data" -> Icons.Default.DataUsage
    "alarm" -> Icons.Default.Alarm
    "nfc" -> Icons.Default.Nfc
    "qr" -> Icons.Default.QrCode
    else -> Icons.Default.Settings
}
