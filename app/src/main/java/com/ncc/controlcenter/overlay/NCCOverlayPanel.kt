package com.ncc.controlcenter.overlay

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ncc.controlcenter.data.DefaultTiles
import com.ncc.controlcenter.data.Tile
import com.ncc.controlcenter.data.TileStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Ink = Color(0xFF080808)
private val Card = Color(0xFF202020)
private val Off = Color(0xFF353535)
private val Paper = Color(0xFFF3F3F3)
private val Red = Color(0xFFD71920)

@Composable
fun NCCOverlayPanel(context: Context, panel: String, onDismiss: () -> Unit, onOpenEditor: () -> Unit) {
    val store = remember { TileStore(context.applicationContext) }
    val activeIds by store.activeIds.collectAsState(initial = TileStore.DEFAULT_ACTIVE)
    val columns by store.columns.collectAsState(initial = 2)
    val radius by store.tileRadius.collectAsState(initial = 23)
    val iconSize by store.iconSize.collectAsState(initial = 25)
    val activeColor by store.activeTileColor.collectAsState(initial = 0xFFF1F1F1L)
    val inactiveColor by store.inactiveTileColor.collectAsState(initial = 0xFF343434L)
    val dark by store.darkMode.collectAsState(initial = true)
    val accentValue by store.accent.collectAsState(initial = 0xFFD71920L)
    val accent = Color(accentValue.toInt())
    val tiles = activeIds.mapNotNull { id -> DefaultTiles.all.find { it.id == id } }
    var time by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    LaunchedEffect(Unit) { while (true) { time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()); kotlinx.coroutines.delay(15000) } }

    MaterialTheme(colorScheme = darkColorScheme(primary = accent, background = Ink, surface = Card)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .46f)).clickable { onDismiss() }, contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 30.dp, bottom = 18.dp)
                    .clip(RoundedCornerShape(34.dp)).background(Ink).clickable(enabled = false) { }
                    .padding(horizontal = 18.dp, vertical = 17.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("NOTHING", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text("$time", color = Color.White, fontSize = 43.sp, fontWeight = FontWeight.Light, letterSpacing = (-1).sp)
                        Text(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()).uppercase(), color = Color.Gray, fontSize = 9.sp, letterSpacing = 1.4.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(Red), contentAlignment = Alignment.Center) { Text("N", color = Color.White, fontWeight = FontWeight.Black, fontSize = 19.sp) }
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = onOpenEditor, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("EDIT  ↗", color = Color.White, fontSize = 10.sp, letterSpacing = 1.sp) }
                    }
                }
                if (panel == "notifications") {
                    Text("NOTIFICATIONS", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, fontSize = 12.sp)
                    Surface(color = Card, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp)) {
                            Icon(Icons.Default.NotificationsNone, null, tint = Color.White, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.height(8.dp)); Text("Notification Center", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Enable Notification Access in NCC settings to display notifications here.", color = Color.Gray, fontSize = 11.sp)
                            TextButton(onClick = { context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Text("Manage notifications") }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("QUICK SETTINGS", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, fontSize = 11.sp)
                        Text("${tiles.size} TILES", color = Color.Gray, fontSize = 9.sp)
                    }
                    LazyVerticalGrid(columns = GridCells.Fixed(columns.coerceIn(2, 4)), modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(tiles, key = { it.id }) { tile ->
                            OverlayTile(tile, radius, iconSize, Color(activeColor.toInt()), Color(inactiveColor.toInt())) { runTileAction(context, tile) }
                        }
                    }
                    OverlaySlider(context, "Brightness", Icons.Default.Brightness6, true)
                    OverlaySlider(context, "Volume", Icons.Default.VolumeUp, false)
                    Surface(color = Card, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Off), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = Color.White) }
                            Spacer(Modifier.width(11.dp)); Column(Modifier.weight(1f)) { Text("Media player", color = Color.White, fontWeight = FontWeight.SemiBold); Text("No active media session", color = Color.Gray, fontSize = 10.sp) }
                            IconButton(onClick = { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Icon(Icons.Default.OpenInNew, null, tint = Color.White) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.width(42.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = .65f)))
                }
            }
        }
    }
}

@Composable
private fun OverlayTile(tile: Tile, radius: Int, iconSize: Int, activeColor: Color, inactiveColor: Color, onClick: () -> Unit) {
    val active = tile.enabled
    val bg = if (active) activeColor else inactiveColor
    val fg = if (active) Color(0xFF111111) else Color.White
    Surface(color = bg, shape = RoundedCornerShape(radius.dp), modifier = Modifier.height(if (tile.width > 1) 92.dp else 88.dp).clickable(onClick = onClick)) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(tileIcon(tile.icon), null, tint = fg, modifier = Modifier.size(iconSize.dp))
            if (tile.showLabel) Text(tile.title, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun OverlaySlider(context: Context, title: String, icon: ImageVector, brightness: Boolean) {
    var value by remember { mutableFloatStateOf(if (brightness) 0.65f else 0.45f) }
    Surface(color = Card, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(8.dp)); Text(title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
            Slider(value = value, onValueChange = { value = it }, onValueChangeFinished = {
                if (brightness) {
                    if (Settings.System.canWrite(context)) Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (value * 255).toInt())
                    else context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (value * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).toInt(), 0)
                }
            }, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Off))
        }
    }
}

private fun runTileAction(context: Context, tile: Tile) {
    val action = when (tile.id) {
        "wifi" -> Settings.ACTION_WIFI_SETTINGS
        "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
        "flashlight" -> null
        "dnd" -> Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
        "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
        "rotation" -> Settings.ACTION_DISPLAY_SETTINGS
        "battery", "saver" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
        "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
        "hotspot" -> Settings.ACTION_WIRELESS_SETTINGS
        "night" -> Settings.ACTION_DISPLAY_SETTINGS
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
    try { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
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
