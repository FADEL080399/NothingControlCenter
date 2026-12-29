package com.ncc.controlcenter.data

data class Tile(
    val id: String,
    val title: String,
    val icon: String,
    val description: String = "",
    val enabled: Boolean = false,
    val width: Int = 1,
    val height: Int = 1,
    val showLabel: Boolean = true
)

object DefaultTiles {
    val all = listOf(
        Tile("wifi", "Wi-Fi", "wifi", "Open Wi-Fi settings", true, 2),
        Tile("bluetooth", "Bluetooth", "bluetooth", "Connected devices", true, 2),
        Tile("flashlight", "Flashlight", "flashlight", "Device torch"),
        Tile("dnd", "Do Not Disturb", "moon", "Notification policy"),
        Tile("airplane", "Airplane mode", "plane", "Wireless settings"),
        Tile("rotation", "Auto-rotate", "rotate", "Display settings"),
        Tile("battery", "Battery Saver", "battery", "Power saving"),
        Tile("location", "Location", "location", "Location settings"),
        Tile("hotspot", "Hotspot", "hotspot", "Wireless settings"),
        Tile("night", "Night Light", "night", "Display settings"),
        Tile("cast", "Screen Cast", "cast", "Cast settings"),
        Tile("mic", "Microphone access", "mic", "Privacy controls"),
        Tile("camera", "Camera access", "camera", "Privacy controls"),
        Tile("saver", "Data Saver", "data", "Data usage"),
        Tile("alarm", "Alarm", "alarm", "Clock settings"),
        Tile("nfc", "NFC", "nfc", "Connected devices"),
        Tile("qr", "QR Scanner", "qr", "Open camera app")
    )
}
