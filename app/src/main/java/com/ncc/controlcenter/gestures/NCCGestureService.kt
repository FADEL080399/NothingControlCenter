package com.ncc.controlcenter.gestures

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.ncc.controlcenter.overlay.NCCOverlayPanel

/** Best-effort split-edge gesture service. It fails closed when foreground state is unknown. */
class NCCGestureService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var leftView: View? = null
    private var rightView: View? = null
    private lateinit var windowManager: WindowManager
    private var gestureWindowsShowing = false
    private var panelView: ComposeView? = null

    private val monitor = object : Runnable {
        override fun run() {
            if (isProtectedForeground()) { dismissPanelOverlay(); removeGestureWindows() } else showGestureWindows()
            handler.postDelayed(this, 650L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        handler.post(monitor)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    private fun hasUsageAccess(): Boolean {
        val appOps = getSystemService(APP_OPS_SERVICE) as android.app.AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) appOps.unsafeCheckOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), packageName)
            else @Suppress("DEPRECATION") appOps.checkOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), packageName)
        return mode == android.app.AppOpsManager.MODE_ALLOWED
    }

    private fun isProtectedForeground(): Boolean {
        if (!Settings.canDrawOverlays(this) || !hasUsageAccess()) return true
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_MANUAL_PAUSE, false)) return true
        val protectedPackages = prefs.getString(KEY_SAFE_PACKAGES, "").orEmpty()
            .split(',', '\n', ';').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        // An empty protected-app list means no app is excluded; it must not disable
        // the entire edge overlay. Unknown foreground state still fails closed below.

        // Prefer a fresh package signal from NCC Accessibility; otherwise fall back to Usage Access.
        val accessibilityPackage = prefs.getString(
            com.ncc.controlcenter.accessibility.NCCAccessibilityService.KEY_LAST_FOREGROUND_PACKAGE, null)
        val accessibilityTime = prefs.getLong(
            com.ncc.controlcenter.accessibility.NCCAccessibilityService.KEY_LAST_FOREGROUND_TIME, 0L)
        if (!accessibilityPackage.isNullOrBlank() && nowIsFresh(accessibilityTime)) {
            if (accessibilityPackage == packageName) return true
            return accessibilityPackage in protectedPackages
        }

        val usage = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val events = try { usage.queryEvents(now - 15_000L, now) } catch (_: Exception) { null } ?: return true
        val event = UsageEvents.Event()
        var latestTime = 0L
        var latestPackage: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val resumed = if (Build.VERSION.SDK_INT >= 29) event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
                else @Suppress("DEPRECATION") event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            if (resumed && event.timeStamp >= latestTime) { latestTime = event.timeStamp; latestPackage = event.packageName }
        }
        if (latestPackage.isNullOrBlank() || now - latestTime > 10_000L) return true
        if (latestPackage == packageName) return true
        return latestPackage in protectedPackages
    }

    private fun nowIsFresh(eventTime: Long): Boolean {
        val age = System.currentTimeMillis() - eventTime
        return eventTime > 0L && age in 0L..5_000L
    }

    private fun showGestureWindows() {
        if (gestureWindowsShowing || !Settings.canDrawOverlays(this)) return
        val density = resources.displayMetrics.density
        val width = (24 * density).toInt()
        // Full-height edge handles let the user start the downward gesture at any Y position.
        val height = WindowManager.LayoutParams.MATCH_PARENT
        leftView = createGestureView(isRight = false, density = density)
        rightView = createGestureView(isRight = true, density = density)
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val yOffset = 0
        try {
            windowManager.addView(leftView, WindowManager.LayoutParams(width, height, type, flags, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.LEFT; y = yOffset })
            windowManager.addView(rightView, WindowManager.LayoutParams(width, height, type, flags, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.RIGHT; y = yOffset })
            gestureWindowsShowing = true
        } catch (_: Exception) { removeGestureWindows() }
    }

    private fun createGestureView(isRight: Boolean, density: Float): View {
        val view = FrameLayout(this)
        view.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        var downX = 0f; var downY = 0f
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = event.rawX; downY = event.rawY; true }
                MotionEvent.ACTION_UP -> {
                    val dx = event.rawX - downX; val dy = event.rawY - downY
                    val downward = dy > 48f * density && kotlin.math.abs(dy) > kotlin.math.abs(dx) * 1.05f
                    if (downward && !isProtectedForeground()) {
                        showPanelOverlay(if (isRight) "control" else "notifications")
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> true
            }
        }
        return view
    }

    private fun removeGestureWindows() {
        try { leftView?.let(windowManager::removeView) } catch (_: Exception) { }
        try { rightView?.let(windowManager::removeView) } catch (_: Exception) { }
        leftView = null; rightView = null; gestureWindowsShowing = false
    }

    private fun showPanelOverlay(panel: String) {
        if (panelView != null || !Settings.canDrawOverlays(this)) return
        val view = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { NCCOverlayPanel(context = this@NCCGestureService, panel = panel, onDismiss = { dismissPanelOverlay() }, onOpenEditor = { openEditor() }) }
        }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        try {
            windowManager.addView(view, params)
            panelView = view
        } catch (_: Exception) {
            try { view.disposeComposition() } catch (_: Exception) { }
        }
    }

    private fun dismissPanelOverlay() {
        val view = panelView ?: return
        try { windowManager.removeView(view) } catch (_: Exception) { }
        try { view.disposeComposition() } catch (_: Exception) { }
        panelView = null
    }

    private fun openEditor() {
        dismissPanelOverlay()
        val intent = Intent(this, com.ncc.controlcenter.MainActivity::class.java).apply {
            putExtra("ncc_panel", "editor")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        try { startActivity(intent) } catch (_: Exception) { }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL_ID, "NCC gesture service", NotificationManager.IMPORTANCE_LOW))
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("NCC gesture service active")
            .setContentText("Gestures are hidden whenever foreground safety cannot be confirmed.")
            .setOngoing(true).build()
    }

    override fun onDestroy() { handler.removeCallbacks(monitor); dismissPanelOverlay(); removeGestureWindows(); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.ncc.controlcenter.gestures.STOP"
        const val PREFS = "ncc_safety"
        const val KEY_MANUAL_PAUSE = "manual_pause"
        const val KEY_SAFE_PACKAGES = "sensitive_packages"
        private const val CHANNEL_ID = "ncc_gestures"
        private const val NOTIFICATION_ID = 5201
    }
}
