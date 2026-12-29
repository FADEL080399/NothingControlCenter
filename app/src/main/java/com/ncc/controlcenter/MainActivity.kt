package com.ncc.controlcenter

import android.content.Context
import android.content.pm.PackageManager
import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.provider.Settings.Secure
import android.text.TextUtils
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ncc.controlcenter.data.DefaultTiles
import com.ncc.controlcenter.data.Tile
import com.ncc.controlcenter.data.TileStore
import com.ncc.controlcenter.notifications.NCCNotificationListener
import com.ncc.controlcenter.gestures.NCCGestureService
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

private val Black = Color(0xFF080808)
private val SurfaceDark = Color(0xFF1D1D1D)
private val TileOff = Color(0xFF343434)
private val Red = Color(0xFFD71920)
private val Mint = Color(0xFF35C4AF)

class MainActivity : ComponentActivity() {
    private lateinit var requestedPanel: androidx.compose.runtime.MutableState<String>
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = TileStore(applicationContext)
        requestedPanel = mutableStateOf(intent.getStringExtra("ncc_panel") ?: "control")
        setContent { NCCApp(store, requestedPanel.value) }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedPanel.value = intent.getStringExtra("ncc_panel") ?: "control"
    }
}

@Composable
private fun NCCApp(store: TileStore, initialPanel: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeIds by store.activeIds.collectAsState(initial = TileStore.DEFAULT_ACTIVE)
    val hiddenIds by store.hiddenIds.collectAsState(initial = DefaultTiles.all.map { it.id }.filterNot { it in TileStore.DEFAULT_ACTIVE })
    val dark by store.darkMode.collectAsState(initial = true)
    val accentValue by store.accent.collectAsState(initial = 0xFFD71920.toLong())
    val columns by store.columns.collectAsState(initial = 2)
    val tileRadius by store.tileRadius.collectAsState(initial = 23)
    val iconSize by store.iconSize.collectAsState(initial = 25)
    val activeTileColor by store.activeTileColor.collectAsState(initial = 0xFFF1F1F1L)
    val inactiveTileColor by store.inactiveTileColor.collectAsState(initial = 0xFF343434L)
    val widths by store.tileWidths.collectAsState(initial = emptyMap())
    val labels by store.tileLabels.collectAsState(initial = emptyMap())
    val active = activeIds.mapNotNull { id -> DefaultTiles.all.find { it.id == id }?.let { it.copy(width = widths[id] ?: it.width, showLabel = labels[id] ?: it.showLabel) } }
    val hidden = hiddenIds.mapNotNull { id -> DefaultTiles.all.find { it.id == id }?.let { it.copy(width = widths[id] ?: it.width, showLabel = labels[id] ?: it.showLabel) } }
    var tab by remember(initialPanel) { mutableStateOf(when (initialPanel) { "notifications" -> "Notifications"; "setup" -> "Setup"; "editor" -> "Editor"; else -> if (!isNccSetupComplete(context)) "Setup" else "Control Center" }) }
    var editTile by remember { mutableStateOf<Tile?>(null) }
    val accent = Color(accentValue.toInt())

    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = accent, background = Black, surface = SurfaceDark) else lightColorScheme(primary = accent)) {
        Scaffold(
            containerColor = if (dark) Black else Color(0xFFF1F1F1),
            bottomBar = {
                NavigationBar(containerColor = if (dark) SurfaceDark else Color.White) {
                    listOf("Setup", "Control Center", "Notifications", "Editor", "Settings").forEach { label ->
                        NavigationBarItem(selected = tab == label, onClick = { tab = label }, icon = {
                            Icon(when (label) { "Setup" -> Icons.Default.Checklist; "Control Center" -> Icons.Default.Dashboard; "Notifications" -> Icons.Default.Notifications; "Editor" -> Icons.Default.Tune; else -> Icons.Default.Settings }, null)
                        }, label = { Text(label, fontSize = 10.sp) })
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("NOTHING  /  NCC", fontSize = 10.sp, letterSpacing = 2.4.sp, color = if (dark) Color.Gray else Color.DarkGray)
                        Text(tab, fontSize = 27.sp, fontWeight = FontWeight.Bold, color = if (dark) Color.White else Color(0xFF111111))
                    }
                    IconButton(onClick = { scope.launch { store.setDark(!dark) } }) { Icon(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Toggle theme") }
                }
                Spacer(Modifier.height(14.dp))
                when (tab) {
                    "Setup" -> SetupPage(dark)
                    "Control Center" -> ControlPage(active, dark, columns, accent, tileRadius, iconSize, activeTileColor, inactiveTileColor, onEdit = { tab = "Editor" })
                    "Notifications" -> NotificationPage(dark)
                    "Editor" -> EditorPage(active, hidden, columns, dark, accent,
                        onAdd = { tile -> scope.launch { store.save(activeIds + tile.id, hiddenIds - tile.id) } },
                        onRemove = { tile -> scope.launch { store.save(activeIds - tile.id, hiddenIds + tile.id) } },
                        onMove = { from, to ->
                            val list = activeIds.toMutableList()
                            if (from in list.indices && to in list.indices) { val item = list.removeAt(from); list.add(to, item); scope.launch { store.save(list, hiddenIds) } }
                        }, onReset = { scope.launch { store.save(TileStore.DEFAULT_ACTIVE, DefaultTiles.all.map { it.id }.filterNot { it in TileStore.DEFAULT_ACTIVE }) } },
                        onColumns = { scope.launch { store.setColumns(it) } }, onTileSettings = { editTile = it })
                    else -> SettingsPage(dark, accentValue, tileRadius, iconSize, activeTileColor, inactiveTileColor, onTheme = { scope.launch { store.setDark(it) } }, onAccent = { scope.launch { store.setAccent(it) } }, onRadius = { scope.launch { store.setTileRadius(it) } }, onIconSize = { scope.launch { store.setIconSize(it) } }, onTileColors = { a, i -> scope.launch { store.setTileColors(a, i) } })
                }
            }
        }
    }
    editTile?.let { tile ->
        TileSettingsDialog(tile, dark, onDismiss = { editTile = null }, onSave = { updated -> scope.launch { store.updateTile(updated); editTile = null } })
    }
}

@Composable
private fun ControlPage(tiles: List<Tile>, dark: Boolean, columns: Int, accent: Color, tileRadius: Int, iconSize: Int, activeTileColor: Long, inactiveTileColor: Long, onEdit: () -> Unit) {
    val context = LocalContext.current
    val time = rememberClock()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column { Text(time, fontSize = 48.sp, fontWeight = FontWeight.Light, color = if (dark) Color.White else Color.Black); Text(java.text.SimpleDateFormat("EEEE  ·  dd MMMM", java.util.Locale.getDefault()).format(java.util.Date()).uppercase(), fontSize = 10.sp, letterSpacing = 1.5.sp, color = Color.Gray) }
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit tiles", tint = accent) }
            }
        }
        item {
            val rows = tiles.chunked(columns.coerceIn(2, 4))
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        row.forEach { tile -> TileCard(tile, Modifier.weight(tile.width.coerceIn(1, 2).toFloat()).height(if (tile.width > 1) 112.dp else 102.dp), dark, tileRadius, iconSize, Color(activeTileColor.toInt()), Color(inactiveTileColor.toInt()), onClick = { performTileAction(context, tile.id) }) }
                        repeat((columns - row.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item { SystemSliderCard("Brightness", Icons.Default.Brightness6, true, dark) }
        item { SystemSliderCard("Volume", Icons.Default.VolumeUp, false, dark) }
        item {
            Surface(color = if (dark) SurfaceDark else Color.White, shape = RoundedCornerShape(23.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(if (dark) Color(0xFF303030) else Color(0xFFE7E7E7)), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null) }
                    Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text("Media settings", fontWeight = FontWeight.SemiBold); Text("Open Android sound settings", color = Color.Gray, fontSize = 11.sp) }
                    IconButton(onClick = { openMediaSettings(context) }) { Icon(Icons.Default.PlayArrow, "Media settings") }
                }
            }
        }
        item { Text("Tap a supported tile to open or control its Android feature. Some radios are restricted by Android.", color = Color.Gray, fontSize = 10.sp) }
    }
}

@Composable
private fun rememberClock(): String {
    var value by remember { mutableStateOf(java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())) }
    LaunchedEffect(Unit) { while (true) { value = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date()); kotlinx.coroutines.delay(15_000) } }
    return value
}

@Composable
private fun TileCard(tile: Tile, modifier: Modifier, dark: Boolean, tileRadius: Int, iconSize: Int, activeTileColor: Color, inactiveTileColor: Color, onClick: () -> Unit) {
    val active = tile.enabled
    val bg = if (active) activeTileColor else if (dark) inactiveTileColor else Color(0xFFE1E1E1)
    val fg = if (active) Color(0xFF101010) else if (dark) Color.White else Color.DarkGray
    Surface(color = bg, shape = RoundedCornerShape(tileRadius.dp), modifier = modifier.clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(tileIcon(tile.icon), null, tint = fg, modifier = Modifier.size(iconSize.dp))
            if (tile.showLabel) Column { Text(tile.title, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp); if (tile.description.isNotBlank()) Text(tile.description, color = fg.copy(alpha = .62f), fontSize = 9.sp, maxLines = 1) }
        }
    }
}

@Composable
private fun SystemSliderCard(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, brightness: Boolean, dark: Boolean) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val initial = remember { if (brightness) (Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 166) / 255f).coerceIn(0f, 1f) else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var value by remember { mutableFloatStateOf(initial) }
    Surface(color = if (dark) SurfaceDark else Color.White, shape = RoundedCornerShape(21.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 15.dp, vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, null); Spacer(Modifier.width(9.dp)); Text(title, fontWeight = FontWeight.Medium) }
            Slider(value = value, onValueChange = { value = it; if (!brightness) audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).toInt(), 0) }, onValueChangeFinished = { if (brightness) { if (Settings.System.canWrite(context)) Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (value * 255).toInt()) else context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))) } }, colors = SliderDefaults.colors(thumbColor = if (dark) Color.White else Color.Black, activeTrackColor = if (dark) Color.White else Color.Black))
        }
    }
}

@Composable
private fun EditorPage(active: List<Tile>, hidden: List<Tile>, columns: Int, dark: Boolean, accent: Color, onAdd: (Tile) -> Unit, onRemove: (Tile) -> Unit, onMove: (Int, Int) -> Unit, onReset: () -> Unit, onColumns: (Int) -> Unit, onTileSettings: (Tile) -> Unit) {
    var dragging by remember { mutableIntStateOf(-1) }
    var dragDistance by remember { mutableFloatStateOf(0f) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Surface(color = if (dark) SurfaceDark else Color.White, shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text("Layout", fontWeight = FontWeight.Bold); TextButton(onClick = onReset) { Text("Reset") } }
                    Text("Grid columns", color = Color.Gray, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (2..4).forEach { n -> FilterChip(selected = columns == n, onClick = { onColumns(n) }, label = { Text("$n") }) } }
                }
            }
        }
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text("ACTIVE TILES  ·  ${active.size}", fontSize = 12.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold); Text("Hold to reorder", color = Color.Gray, fontSize = 10.sp) } }
        items(active, key = { it.id }) { tile ->
            val index = active.indexOfFirst { it.id == tile.id }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(if (dark) SurfaceDark else Color.White)
                .pointerInput(active) { detectDragGesturesAfterLongPress(onDragStart = { dragging = index; dragDistance = 0f }, onDrag = { change, amount -> change.consume(); dragDistance += amount.y; val from = dragging; if (from >= 0 && kotlin.math.abs(dragDistance) > 42f) { val to = (from + if (dragDistance > 0) 1 else -1).coerceIn(0, active.lastIndex); if (to != from) { onMove(from, to); dragging = to }; dragDistance = 0f } }, onDragEnd = { dragging = -1; dragDistance = 0f }, onDragCancel = { dragging = -1; dragDistance = 0f }) }
                .padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DragIndicator, null, tint = Color.Gray); Spacer(Modifier.width(9.dp)); Box(Modifier.size(39.dp).clip(RoundedCornerShape(12.dp)).background(TileOff), contentAlignment = Alignment.Center) { Icon(tileIcon(tile.icon), null, tint = Color.White) }; Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text(tile.title, fontWeight = FontWeight.SemiBold); Text(if (tile.width > 1) "Wide tile" else "Compact tile", color = Color.Gray, fontSize = 10.sp) }; IconButton(onClick = { onTileSettings(tile) }) { Icon(Icons.Default.Tune, "Tile settings", tint = accent) }; IconButton(onClick = { onRemove(tile) }) { Icon(Icons.Default.RemoveCircle, "Remove", tint = Red) }
            }
        }
        item { Spacer(Modifier.height(8.dp)); Text("AVAILABLE TILES  ·  ${hidden.size}", fontSize = 12.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold); Text("Tap + to add a tile to your panel.", color = Color.Gray, fontSize = 11.sp) }
        items(hidden, key = { "hidden_${it.id}" }) { tile ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (dark) SurfaceDark else Color.White).clickable { onAdd(tile) }
                .pointerInput(tile.id) { detectDragGesturesAfterLongPress(onDragStart = { onAdd(tile) }, onDrag = { change, _ -> change.consume() }) }
                .padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(TileOff), contentAlignment = Alignment.Center) { Icon(tileIcon(tile.icon), null, tint = Color.White) }; Spacer(Modifier.width(11.dp)); Text(tile.title, Modifier.weight(1f), fontWeight = FontWeight.Medium); Icon(Icons.Default.AddCircle, null, tint = accent)
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun TileSettingsDialog(tile: Tile, dark: Boolean, onDismiss: () -> Unit, onSave: (Tile) -> Unit) {
    var wide by remember { mutableStateOf(tile.width > 1) }
    var label by remember { mutableStateOf(tile.showLabel) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(tile.title) }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Wide tile"); Switch(wide, { wide = it }) }; Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Show label"); Switch(label, { label = it }) } } }, confirmButton = { TextButton(onClick = { onSave(tile.copy(width = if (wide) 2 else 1, showLabel = label)) }) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun NotificationPage(dark: Boolean) {
    val context = LocalContext.current
    val notifications by NCCNotificationListener.items.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text("Recent", color = Color.Gray, fontSize = 12.sp); TextButton(onClick = { context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }) { Text("Enable access") } }
        if (notifications.isEmpty()) Surface(color = if (dark) SurfaceDark else Color.White, shape = RoundedCornerShape(22.dp)) { Column(Modifier.padding(18.dp)) { Icon(Icons.Default.NotificationsNone, null, tint = Color.Gray); Spacer(Modifier.height(8.dp)); Text("No notifications available", fontWeight = FontWeight.SemiBold); Text("Grant Notification Access to show notifications here.", color = Color.Gray, fontSize = 12.sp) } }
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(notifications, key = { it.key }) { n -> Surface(color = if (dark) SurfaceDark else Color.White, shape = RoundedCornerShape(18.dp)) { Column(Modifier.padding(14.dp)) { Text(n.app, fontSize = 10.sp, color = Color.Gray); Text(n.title, fontWeight = FontWeight.SemiBold); if (n.text.isNotBlank()) Text(n.text, fontSize = 12.sp, color = Color.Gray) } } } }
    }
}


private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val expected = ComponentName(context, com.ncc.controlcenter.accessibility.NCCAccessibilityService::class.java)
    val enabled = Secure.getString(context.contentResolver, Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
    val splitter = TextUtils.SimpleStringSplitter(':')
    splitter.setString(enabled)
    while (splitter.hasNext()) {
        if (ComponentName.unflattenFromString(splitter.next()) == expected) return true
    }
    return false
}

private fun hasUsageAccess(context: Context): Boolean {
    val ops = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
    return if (Build.VERSION.SDK_INT >= 29)
        ops.unsafeCheckOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), context.packageName) == android.app.AppOpsManager.MODE_ALLOWED
    else @Suppress("DEPRECATION") ops.checkOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), context.packageName) == android.app.AppOpsManager.MODE_ALLOWED
}

private fun hasNotificationAccess(context: Context): Boolean {
    val component = ComponentName(context, NCCNotificationListener::class.java)
    val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == component }
}

private fun isNccSetupComplete(context: Context): Boolean =
    Settings.canDrawOverlays(context) && hasUsageAccess(context) && isAccessibilityServiceEnabled(context)

@Composable
private fun SetupPage(dark: Boolean) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val overlay = remember(refresh) { Settings.canDrawOverlays(context) }
    val usage = remember(refresh) { hasUsageAccess(context) }
    val accessibility = remember(refresh) { isAccessibilityServiceEnabled(context) }
    val notifications = remember(refresh) { hasNotificationAccess(context) }
    val writeSettings = remember(refresh) { Settings.System.canWrite(context) }
    val dnd = remember(refresh) { (context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).isNotificationPolicyAccessGranted }
    LaunchedEffect(Unit) { while (true) { refresh++; delay(900L) } }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SettingCard(dark) {
                Text("WELCOME TO NCC", fontSize = 10.sp, letterSpacing = 2.sp, color = Color.Gray)
                Text("Set up your Control Center", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Aktifkan akses yang diperlukan. NCC memeriksa status secara otomatis dan menampilkan tanda centang setelah akses berhasil diaktifkan.", color = Color.Gray, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${listOf(overlay, usage, accessibility).count { it }} / 3 akses utama aktif", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text(if (overlay && usage && accessibility) "READY" else "SETUP", color = if (overlay && usage && accessibility) Color(0xFF35C4AF) else Color.Gray, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
                LinearProgressIndicator(progress = { listOf(overlay, usage, accessibility).count { it } / 3f }, modifier = Modifier.fillMaxWidth(), color = Color(0xFF35C4AF))
            }
        }
        item { PermissionStep(dark, 1, "Display over other apps", "Diperlukan agar panel NCC dapat muncul di atas aplikasi lain.", overlay, "Aktif", "Aktifkan") { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) } }
        item { PermissionStep(dark, 2, "Usage Access", "Membantu NCC mengenali aplikasi di depan untuk fitur Safe Mode. Pemeriksaan tetap best-effort.", usage, "Aktif", "Aktifkan") { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }
        item { PermissionStep(dark, 3, "Accessibility Service", "Menerima event perubahan jendela aplikasi. NCC tidak mengambil teks layar atau isi kolom.", accessibility, "Aktif", "Aktifkan") { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
        item {
            SettingCard(dark) {
                Text("Additional integrations", fontWeight = FontWeight.SemiBold)
                Text("Opsional — aktifkan hanya jika kamu memakai fitur terkait.", color = Color.Gray, fontSize = 11.sp)
                PermissionStepInline("Notification access", "Menampilkan notifikasi Android di NCC.", notifications, "Buka") { context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }
                PermissionStepInline("Modify system settings", "Diperlukan untuk mengubah brightness langsung.", writeSettings, "Buka") { context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))) }
                PermissionStepInline("Do Not Disturb access", "Diperlukan untuk mengubah mode DND jika didukung.", dnd, "Buka") { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
            }
        }
        item {
            SettingCard(dark) {
                Text("Setelah semua akses utama aktif", fontWeight = FontWeight.SemiBold)
                Text("Kembali ke NCC. Status akan berubah menjadi aktif otomatis. Lalu buka Settings → Split edge gestures untuk mengatur daftar aplikasi sensitif dan menyalakan gesture.", color = Color.Gray, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { refresh++ }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF35C4AF), contentColor = Color.Black)) { Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Periksa ulang") }
                    OutlinedButton(onClick = { (context as? Activity)?.finish() }) { Text("Selesai") }
                }
            }
        }
        item { Text("Privasi: Accessibility NCC hanya menerima event perubahan jendela dan nama paket aplikasi. Service tidak meminta akses isi layar, tidak melakukan input otomatis, dan tidak membaca notifikasi.", color = Color.Gray, fontSize = 10.sp) }
    }
}

@Composable
private fun PermissionStep(dark: Boolean, number: Int, title: String, description: String, enabled: Boolean, activeLabel: String, actionLabel: String, onClick: () -> Unit) {
    SettingCard(dark) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(if (enabled) Color(0xFF35C4AF) else if (dark) TileOff else Color(0xFFE5E5E5)), contentAlignment = Alignment.Center) {
                if (enabled) Icon(Icons.Default.Check, null, tint = Color.Black) else Text("$number", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(description, color = Color.Gray, fontSize = 10.sp) }
            if (enabled) {
                Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF35C4AF))
                Spacer(Modifier.width(4.dp))
                Text(activeLabel, color = Color(0xFF35C4AF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            } else TextButton(onClick = onClick) { Text(actionLabel) }
        }
    }
}

@Composable
private fun PermissionStepInline(title: String, description: String, enabled: Boolean, actionLabel: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Medium); Text(description, color = Color.Gray, fontSize = 10.sp) }
        if (enabled) Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF35C4AF))
        else TextButton(onClick = onClick) { Text(actionLabel) }
    }
}

@Composable
private fun SettingsPage(dark: Boolean, accentValue: Long, tileRadius: Int, iconSize: Int, activeTileColor: Long, inactiveTileColor: Long, onTheme: (Boolean) -> Unit, onAccent: (Long) -> Unit, onRadius: (Int) -> Unit, onIconSize: (Int) -> Unit, onTileColors: (Long, Long) -> Unit) {
    val context = LocalContext.current
    val colors = listOf(0xFFD71920, 0xFF35C4AF, 0xFFFFFFFF, 0xFF9D8CFF, 0xFFFFB74D, 0xFF64B5F6)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { SettingCard(dark) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Column { Text("Dark appearance", fontWeight = FontWeight.SemiBold); Text("Use NCC dark theme", color = Color.Gray, fontSize = 11.sp) }; Switch(dark, onTheme) } } }
        item { SettingCard(dark) { Text("Accent color", fontWeight = FontWeight.SemiBold); Spacer(Modifier.height(10.dp)); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { colors.forEach { c -> Box(Modifier.size(34.dp).clip(CircleShape).background(Color(c.toInt())).clickable { onAccent(c) }, contentAlignment = Alignment.Center) { if (accentValue == c) Icon(Icons.Default.Check, null, tint = if (c == 0xFFFFFFFF) Color.Black else Color.White) } } } } }
        item { SettingCard(dark) {
            Text("Tile geometry", fontWeight = FontWeight.SemiBold)
            Text("Corner radius · $tileRadius dp", color = Color.Gray, fontSize = 11.sp)
            Slider(value = tileRadius.toFloat(), onValueChange = { onRadius(it.toInt()) }, valueRange = 12f..36f)
            Text("Icon size · $iconSize dp", color = Color.Gray, fontSize = 11.sp)
            Slider(value = iconSize.toFloat(), onValueChange = { onIconSize(it.toInt()) }, valueRange = 18f..34f)
        } }
        item { SettingCard(dark) {
            Text("Tile colors", fontWeight = FontWeight.SemiBold)
            Text("Active tile", color = Color.Gray, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(0xFFF1F1F1L, 0xFF35C4AFL, 0xFFD71920L, 0xFFFFFFFFL).forEach { c -> Box(Modifier.size(30.dp).clip(CircleShape).background(Color(c.toInt())).clickable { onTileColors(c, inactiveTileColor) }) } }
            Spacer(Modifier.height(8.dp)); Text("Inactive tile", color = Color.Gray, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(0xFF343434L, 0xFF555555L, 0xFF222222L, 0xFF777777L).forEach { c -> Box(Modifier.size(30.dp).clip(CircleShape).background(Color(c.toInt())).clickable { onTileColors(activeTileColor, c) }) } }
        } }
        item { SettingCard(dark) { Text("Permissions & integrations", fontWeight = FontWeight.SemiBold); Spacer(Modifier.height(8.dp)); SettingsAction("Setup checklist", "Review required access and activation status") { context.startActivity(Intent(context, MainActivity::class.java).putExtra("ncc_panel", "setup").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)) }; SettingsAction("Notification access", "Show Android notifications in NCC") { context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }; SettingsAction("Modify system settings", "Required for brightness control") { context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))) }; SettingsAction("Do Not Disturb access", "Android may require special access") { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) } } }
        item { BankingGestureSettings(dark) }
        item { Text("NCC 0.2 · Local-first · No ads · No analytics", color = Color.Gray, fontSize = 10.sp) }
    }
}

@Composable
private fun BankingGestureSettings(dark: Boolean) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(NCCGestureService.PREFS, Context.MODE_PRIVATE) }
    var packageText by remember { mutableStateOf("") }
    var packages by remember { mutableStateOf(prefs.getString(NCCGestureService.KEY_SAFE_PACKAGES, "").orEmpty()) }
    var paused by remember { mutableStateOf(prefs.getBoolean(NCCGestureService.KEY_MANUAL_PAUSE, false)) }
    val usageGranted = remember { mutableStateOf(false) }
    val overlayGranted = remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val accessibilityGranted = remember { mutableStateOf(isAccessibilityServiceEnabled(context)) }
    fun refresh() {
        overlayGranted.value = Settings.canDrawOverlays(context)
        accessibilityGranted.value = isAccessibilityServiceEnabled(context)
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        usageGranted.value = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), context.packageName) == android.app.AppOpsManager.MODE_ALLOWED else @Suppress("DEPRECATION") ops.checkOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), context.packageName) == android.app.AppOpsManager.MODE_ALLOWED
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) { refresh(); delay(1000L) }
    }
    SettingCard(dark) {
        Text("Split edge gestures", fontWeight = FontWeight.SemiBold)
        Text("Right edge opens Control Center · Left edge opens Notification Center", color = Color.Gray, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Overlay permission", fontWeight = FontWeight.Medium); Text(if (overlayGranted.value) "Granted" else "Required to detect edge swipes", color = Color.Gray, fontSize = 11.sp) }
            TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }) { Text("Open") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Usage Access", fontWeight = FontWeight.Medium); Text(if (usageGranted.value) "Granted" else "Required for best-effort foreground checks", color = Color.Gray, fontSize = 11.sp) }
            TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text("Open") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Accessibility Service", fontWeight = FontWeight.Medium); Text(if (accessibilityGranted.value) "Active" else "Required for NCC setup", color = Color.Gray, fontSize = 11.sp) }
            TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text(if (accessibilityGranted.value) "Manage" else "Activate") }
        }
        Text("Sensitive app package names", fontWeight = FontWeight.SemiBold)
        Text("Add the package IDs of your banking apps, separated by commas. NCC does not automatically know every bank app.", color = Color.Gray, fontSize = 11.sp)
        OutlinedTextField(value = packageText, onValueChange = { packageText = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Example: com.example.bank") })
        TextButton(onClick = {
            val additions = packageText.split(',', ';', '\n').map { it.trim() }.filter { it.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")) }
            val merged = (packages.split(',', ';', '\n').map { it.trim() } + additions).filter { it.isNotEmpty() }.distinct()
            packages = merged.joinToString(",")
            prefs.edit().putString(NCCGestureService.KEY_SAFE_PACKAGES, packages).apply()
            packageText = ""
        }) { Icon(Icons.Default.Add, null); Text("Add package") }
        if (packages.isNotBlank()) {
            Text("Protected list: $packages", color = Color.Gray, fontSize = 10.sp)
            TextButton(onClick = { packages = ""; prefs.edit().putString(NCCGestureService.KEY_SAFE_PACKAGES, "").apply() }) { Text("Clear protected list") }
        }
        Text("Automatic Banking Safe Mode is always enabled while the gesture service runs.", color = Color(0xFF35C4AF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Manual pause", fontWeight = FontWeight.Medium); Text("Immediately suppress edge overlays", color = Color.Gray, fontSize = 11.sp) }
            Switch(paused, onCheckedChange = { paused = it; prefs.edit().putBoolean(NCCGestureService.KEY_MANUAL_PAUSE, it).apply() })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = overlayGranted.value && usageGranted.value && accessibilityGranted.value && packages.isNotBlank(), onClick = {
                prefs.edit().putBoolean(NCCGestureService.KEY_MANUAL_PAUSE, false).apply(); paused = false
                val intent = Intent(context, NCCGestureService::class.java)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
            }) { Text("Start gestures") }
            OutlinedButton(onClick = {
                context.stopService(Intent(context, NCCGestureService::class.java))
            }) { Text("Stop") }
        }
        Text("Safety limitation: Android does not expose a guaranteed real-time foreground-app API to ordinary apps. NCC checks Usage Access events every 650 ms and fails closed when the signal is missing or stale, but detection can still lag or be unavailable on some devices. This is not a guarantee of banking protection. For transactions, stop NCC gestures and use the phone's native system shade.", color = Color.Gray, fontSize = 11.sp)
    }
}

@Composable private fun SettingCard(dark: Boolean, content: @Composable ColumnScope.() -> Unit) { Surface(color = if (dark) SurfaceDark else Color.White, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(15.dp), content = content) } }
@Composable private fun SettingsAction(title: String, subtitle: String, action: () -> Unit) { TextButton(onClick = action, modifier = Modifier.fillMaxWidth()) { Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Medium); Text(subtitle, color = Color.Gray, fontSize = 10.sp) }; Icon(Icons.Default.ChevronRight, null) } }

private fun performTileAction(context: Context, id: String) {
    when (id) {
        "flashlight" -> {
            if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                (context as? Activity)?.requestPermissions(arrayOf(Manifest.permission.CAMERA), 4101)
            } else try {
                val camera = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val cameraId = camera.cameraIdList.firstOrNull { camera.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                if (cameraId != null) { val prefs = context.getSharedPreferences("ncc_runtime", Context.MODE_PRIVATE); val next = !prefs.getBoolean("torch", false); camera.setTorchMode(cameraId, next); prefs.edit().putBoolean("torch", next).apply() }
            } catch (_: Exception) { }
        }
        "dnd" -> context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        "wifi" -> context.startActivity(Intent(Settings.Panel.ACTION_WIFI))
        "bluetooth" -> context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        "airplane" -> context.startActivity(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
        "rotation" -> context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
        "location" -> context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        "hotspot" -> context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        "night" -> context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
        "battery" -> context.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
        "cast" -> context.startActivity(Intent(Settings.ACTION_SETTINGS))
        else -> context.startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

private fun openMediaSettings(context: Context) { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }

private fun tileIcon(name: String) = when (name) {
    "wifi" -> Icons.Default.Wifi; "bluetooth" -> Icons.Default.Bluetooth; "flashlight" -> Icons.Default.FlashlightOn
    "moon", "night", "dnd" -> Icons.Default.DarkMode; "plane", "airplane" -> Icons.Default.Flight
    "rotate", "rotation" -> Icons.Default.ScreenRotation; "battery" -> Icons.Default.BatterySaver
    "location" -> Icons.Default.LocationOn; "hotspot" -> Icons.Default.WifiTethering; "cast" -> Icons.Default.Cast
    "mic" -> Icons.Default.Mic; "camera" -> Icons.Default.CameraAlt; "data", "saver" -> Icons.Default.DataSaverOn
    "alarm" -> Icons.Default.Alarm; "nfc" -> Icons.Default.Nfc; "qr" -> Icons.Default.QrCodeScanner
    else -> Icons.Default.Settings
}
