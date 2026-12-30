package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.engine.EngineTeamTalkBus
import com.example.engine.EngineTeamTalkState
import com.example.engine.NodeCategory
import com.example.engine.NodeRunState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Ultra-low-battery floating overlay bar rendered with a lightweight native Canvas View.
 * - No Compose window overhead, no wake lock, no polling timer.
 * - Event-driven purely by EngineTeamTalkBus StateFlow; pauses drawing on SCREEN_OFF.
 * - Shows glowing mini-lines to awake/working/failed engines, live count badge, and latest short team-talk line.
 * - Tapping opens Command Centre directly without cutting the live call or mic.
 */
class RaniFloatingBarService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var barView: MiniCommandBarView? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var isScreenInteractive = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!canDrawOverlays(this)) {
            stopSelf()
            return
        }
        startForegroundNotification()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        setupScreenReceiver()
        attachFloatingBar()
        _isRunning.value = true

        scope.launch {
            EngineTeamTalkBus.state.collect { state ->
                if (isScreenInteractive) {
                    barView?.updateState(state)
                }
            }
        }
    }

    private fun startForegroundNotification() {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Rani Floating Command Bar",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                setShowBadge(false)
                description = "Low-battery floating bar showing active engines"
            }
            mgr?.createNotificationChannel(ch)
        }
        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_COMMAND_CENTRE
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            901,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_rani_notification)
            .setContentTitle("Rani Command Bar Active")
            .setContentText("Tap to open Command Centre")
            .setContentIntent(pi)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIF_ID,
                notif,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun setupScreenReceiver() {
        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> isScreenInteractive = false
                    Intent.ACTION_SCREEN_ON -> {
                        isScreenInteractive = true
                        barView?.updateState(EngineTeamTalkBus.state.value)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
    }

    private fun attachFloatingBar() {
        val wm = windowManager ?: return
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val density = resources.displayMetrics.density
        val widthPx = (resources.displayMetrics.widthPixels - (24 * density)).toInt().coerceAtLeast((240 * density).toInt())
        val heightPx = (52 * density).toInt()
        val params = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (58 * density).toInt()
        }

        val view = MiniCommandBarView(this) {
            openCommandCentre()
        }.also { it.updateState(EngineTeamTalkBus.state.value) }

        var initialY = 0
        var touchY = 0f
        var moved = false
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialY = params.y
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - touchY
                    if (abs(dy) > 10f) moved = true
                    if (moved) {
                        params.y = (initialY + dy).toInt().coerceAtLeast(0)
                        try { wm.updateViewLayout(view, params) } catch (_: Exception) {}
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        view.performClick()
                    }
                    true
                }
                else -> false
            }
        }
        barView = view
        try {
            wm.addView(view, params)
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun openCommandCentre() {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_COMMAND_CENTRE
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        scope.cancel()
        screenReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Exception) {}
        }
        barView?.let {
            try { windowManager?.removeView(it) } catch (_: Exception) {}
        }
        barView = null
        super.onDestroy()
    }

    private class MiniCommandBarView(
        context: Context,
        private val onTapOpen: () -> Unit
    ) : View(context) {
        private var currentState: EngineTeamTalkState = EngineTeamTalkState()
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E60D0B28") }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8800E5FF")
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 3f; strokeCap = Paint.Cap.ROUND }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            isFakeBoldText = true
            textSize = 12f * context.resources.displayMetrics.scaledDensity
        }
        private val talkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C7D4FF")
            textSize = 10.5f * context.resources.displayMetrics.scaledDensity
        }
        private val rect = RectF()

        init {
            isClickable = true
            contentDescription = "Rani Floating Command Bar. Tap to open Command Centre."
            setOnClickListener { onTapOpen() }
        }

        fun updateState(state: EngineTeamTalkState) {
            currentState = state
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            rect.set(2f, 2f, width - 2f, height - 2f)
            canvas.drawRoundRect(rect, 24f * d, 24f * d, bgPaint)
            canvas.drawRoundRect(rect, 24f * d, 24f * d, borderPaint)

            // Mini glowing Rani hub + lines to active/failed nodes
            val hubX = 24f * d
            val hubY = height / 2f
            val nodes = currentState.nodes.filter { it.category != NodeCategory.HUB }.take(6)
            nodes.forEachIndexed { idx, node ->
                val endX = hubX + (26f + idx * 9f) * d
                val endY = hubY + (if (idx % 2 == 0) -10f else 10f) * d
                val col = when (node.state) {
                    NodeRunState.FAILED -> Color.parseColor("#FF6B8A")
                    NodeRunState.WORKING -> Color.parseColor("#00E5FF")
                    NodeRunState.AWAKE -> Color.parseColor("#2EE6A6")
                    NodeRunState.SLEEPING -> Color.parseColor("#33FFFFFF")
                }
                linePaint.color = col
                canvas.drawLine(hubX, hubY, endX, endY, linePaint)
                dotPaint.color = col
                canvas.drawCircle(endX, endY, if (node.state == NodeRunState.SLEEPING) 2.8f * d else 4f * d, dotPaint)
            }
            dotPaint.color = Color.parseColor("#00E5FF")
            canvas.drawCircle(hubX, hubY, 8.5f * d, dotPaint)

            val textX = 112f * d
            val topText = currentState.countBadgeText + if (currentState.failedCount > 0) " • ${currentState.failedCount} fail" else ""
            canvas.drawText(topText, textX, 20f * d, titlePaint)

            val lastMsg = currentState.messages.firstOrNull()?.let { "${it.fromLabel}: ${it.text}" }
                ?: currentState.activeDecision
            val maxChars = ((width - textX - 12f * d) / (6.2f * d)).toInt().coerceAtLeast(16)
            val clipped = if (lastMsg.length > maxChars) lastMsg.take(maxChars - 1) + "…" else lastMsg
            canvas.drawText(clipped, textX, 37f * d, talkPaint)
        }
    }

    companion object {
        const val ACTION_OPEN_COMMAND_CENTRE = "com.example.action.OPEN_COMMAND_CENTRE"
        private const val CHANNEL_ID = "rani_floating_bar_channel"
        private const val NOTIF_ID = 7710
        private const val PREF_NAME = "rani_overlay_prefs"
        private const val KEY_ASKED_ONCE = "overlay_permission_asked_once"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun canDrawOverlays(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

        fun hasAskedOverlayPermissionOnce(context: Context): Boolean =
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getBoolean(KEY_ASKED_ONCE, false)

        fun markOverlayPermissionAsked(context: Context) {
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_ASKED_ONCE, true).apply()
        }

        fun start(context: Context): Boolean {
            if (!canDrawOverlays(context)) return false
            val intent = Intent(context, RaniFloatingBarService::class.java)
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (_: Exception) {
                false
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, RaniFloatingBarService::class.java))
            } catch (_: Exception) {}
        }
    }
}
