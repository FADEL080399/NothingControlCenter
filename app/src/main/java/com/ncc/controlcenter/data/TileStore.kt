package com.ncc.controlcenter.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "ncc_settings")

class TileStore(private val context: Context) {
    private val activeKey = stringPreferencesKey("active_tiles")
    private val hiddenKey = stringPreferencesKey("hidden_tiles")
    private val darkKey = booleanPreferencesKey("dark_mode")
    private val accentKey = longPreferencesKey("accent_color")
    private val columnsKey = intPreferencesKey("grid_columns")
    private val tileWidthsKey = stringPreferencesKey("tile_widths")
    private val tileLabelsKey = stringPreferencesKey("tile_labels")
    private val tileRadiusKey = intPreferencesKey("tile_radius")
    private val iconSizeKey = intPreferencesKey("icon_size")
    private val activeColorKey = longPreferencesKey("tile_active_color")
    private val inactiveColorKey = longPreferencesKey("tile_inactive_color")

    val activeIds = context.dataStore.data.map { it[activeKey]?.split(",")?.filter(String::isNotBlank) ?: DEFAULT_ACTIVE }
    val hiddenIds = context.dataStore.data.map { it[hiddenKey]?.split(",")?.filter(String::isNotBlank) ?: DefaultTiles.all.map { tile -> tile.id }.filterNot { it in DEFAULT_ACTIVE } }
    val darkMode = context.dataStore.data.map { it[darkKey] ?: true }
    val accent = context.dataStore.data.map { it[accentKey] ?: 0xFFD71920L }
    val columns = context.dataStore.data.map { it[columnsKey] ?: 2 }
    val tileRadius = context.dataStore.data.map { it[tileRadiusKey] ?: 23 }
    val iconSize = context.dataStore.data.map { it[iconSizeKey] ?: 25 }
    val activeTileColor = context.dataStore.data.map { it[activeColorKey] ?: 0xFFF1F1F1L }
    val inactiveTileColor = context.dataStore.data.map { it[inactiveColorKey] ?: 0xFF343434L }
    val tileWidths = context.dataStore.data.map { prefs -> prefs[tileWidthsKey].orEmpty().split(",").filter { it.contains(":") }.associate { it.substringBefore(":") to (it.substringAfter(":").toIntOrNull() ?: 1) } }
    val tileLabels = context.dataStore.data.map { prefs -> prefs[tileLabelsKey].orEmpty().split(",").filter { it.contains(":") }.associate { it.substringBefore(":") to (it.substringAfter(":").toBooleanStrictOrNull() ?: true) } }

    suspend fun save(active: List<String>, hidden: List<String>) { context.dataStore.edit { p -> p[activeKey] = active.distinct().joinToString(","); p[hiddenKey] = hidden.distinct().filterNot { it in active }.joinToString(",") } }
    suspend fun setDark(value: Boolean) { context.dataStore.edit { it[darkKey] = value } }
    suspend fun setAccent(value: Long) { context.dataStore.edit { it[accentKey] = value } }
    suspend fun setColumns(value: Int) { context.dataStore.edit { it[columnsKey] = value.coerceIn(2, 4) } }
    suspend fun setTileRadius(value: Int) { context.dataStore.edit { it[tileRadiusKey] = value.coerceIn(12, 36) } }
    suspend fun setIconSize(value: Int) { context.dataStore.edit { it[iconSizeKey] = value.coerceIn(18, 34) } }
    suspend fun setTileColors(active: Long, inactive: Long) { context.dataStore.edit { it[activeColorKey] = active; it[inactiveColorKey] = inactive } }
    suspend fun updateTile(tile: Tile) { context.dataStore.edit { p ->
        val widths = p[tileWidthsKey].orEmpty().split(",").filter { it.contains(":") }.associate { it.substringBefore(":") to it.substringAfter(":") }.toMutableMap()
        val labels = p[tileLabelsKey].orEmpty().split(",").filter { it.contains(":") }.associate { it.substringBefore(":") to it.substringAfter(":") }.toMutableMap()
        widths[tile.id] = tile.width.toString(); labels[tile.id] = tile.showLabel.toString()
        p[tileWidthsKey] = widths.entries.joinToString(",") { "${it.key}:${it.value}" }; p[tileLabelsKey] = labels.entries.joinToString(",") { "${it.key}:${it.value}" }
    } }

    companion object { val DEFAULT_ACTIVE = listOf("wifi", "bluetooth", "flashlight", "dnd", "airplane", "rotation") }
}
