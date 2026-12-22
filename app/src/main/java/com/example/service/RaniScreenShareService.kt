package com.example.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "RaniScreenShareService"
private const val CHANNEL_ID = "rani_screen_share_channel"
private const val NOTIFICATION_ID = 4202
private const val ACTION_START = "com.example.action.START_SCREEN_SHARE"
private const val ACTION_STOP = "com.example.action.STOP_SCREEN_SHARE"
private const val EXTRA_RESULT_CODE = "extra_result_code"
private const val EXTRA_RESULT_DATA = "extra_result_data"

class RaniScreenShareService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var lastFrameCaptureMs: Long = 0L
    private var captureWidth: Int = 720
    private var captureHeight: Int = 1280
    private var captureDensity: Int = DisplayMetrics.DENSITY_HIGH

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.d(TAG, "MediaProjection stopped by system/user")
            stopProjectionAndSelf()
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width <= 0 || height <= 0) return
            val scale = (720f / width.toFloat()).coerceAtMost(1f)
            val newW = (width * scale).toInt().coerceAtLeast(320)
            val newH = (height * scale).toInt().coerceAtLeast(320)
            if (newW != captureWidth || newH != captureHeight) {
                captureWidth = newW
                captureHeight = newH
                recreateImageReaderAndSurface()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopProjectionAndSelf()
            return START_NOT_STICKY
        }

        if (intent?.action != ACTION_START) {
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            _lastError.value = "Screen share permission was not granted."
            stopProjectionAndSelf()
            return START_NOT_STICKY
        }

        // CRITICAL for Android 10–16: call startForeground with mediaProjection type BEFORE getMediaProjection()
        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enter foreground for MediaProjection", e)
            _lastError.value = e.localizedMessage ?: "Screen share foreground service blocked."
            stopProjectionAndSelf()
            return START_NOT_STICKY
        }

        try {
            stopCaptureResourcesOnly()
            computeCaptureSize()

            val mgr = getSystemService(MediaProjectionManager::class.java)
            val projection = mgr?.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                _lastError.value = "Could not obtain MediaProjection."
                stopProjectionAndSelf()
                return START_NOT_STICKY
            }

            mediaProjection = projection
            projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

            val thread = HandlerThread("RaniScreenCapture").apply { start() }
            captureThread = thread
            captureHandler = Handler(thread.looper)

            setupVirtualDisplay(projection)
            _lastError.value = null
            _isSharing.value = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaProjection", e)
            _lastError.value = e.localizedMessage ?: "Screen capture failed."
            stopProjectionAndSelf()
        }

        return START_NOT_STICKY
    }

    private fun computeCaptureSize() {
        val wm = getSystemService(WindowManager::class.java)
        val rawW: Int
        val rawH: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.maximumWindowMetrics.bounds
            rawW = bounds.width().coerceAtLeast(360)
            rawH = bounds.height().coerceAtLeast(640)
            captureDensity = resources.displayMetrics.densityDpi
        } else {
            val dm = resources.displayMetrics
            rawW = dm.widthPixels.coerceAtLeast(360)
            rawH = dm.heightPixels.coerceAtLeast(640)
            captureDensity = dm.densityDpi
        }
        val scale = (720f / rawW.toFloat()).coerceAtMost(1f)
        captureWidth = (rawW * scale).toInt().coerceAtLeast(320)
        captureHeight = (rawH * scale).toInt().coerceAtLeast(320)
    }

    private fun setupVirtualDisplay(projection: MediaProjection) {
        val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ ir ->
            processLatestImage(ir)
        }, captureHandler)
        imageReader = reader

        virtualDisplay = projection.createVirtualDisplay(
            "RaniAIScreenShare",
            captureWidth,
            captureHeight,
            captureDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            captureHandler
        )
    }

    private fun recreateImageReaderAndSurface() {
        val projection = mediaProjection ?: return
        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
            val newReader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
            newReader.setOnImageAvailableListener({ ir ->
                processLatestImage(ir)
            }, captureHandler)
            imageReader = newReader
            val vd = virtualDisplay
            if (vd != null) {
                vd.resize(captureWidth, captureHeight, captureDensity)
                vd.surface = newReader.surface
            } else {
                setupVirtualDisplay(projection)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to resize virtual display", e)
        }
    }

    private fun processLatestImage(reader: ImageReader) {
        val image = try {
            reader.acquireLatestImage()
        } catch (_: Exception) {
            null
        } ?: return

        try {
            val now = System.currentTimeMillis()
            if (now - lastFrameCaptureMs < 750L) {
                return
            }
            lastFrameCaptureMs = now

            val planes = image.planes
            if (planes.isEmpty()) return
            val plane = planes[0]
            val buffer = plane.buffer ?: return
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = (rowStride - pixelStride * image.width).coerceAtLeast(0)
            val paddedWidth = image.width + rowPadding / pixelStride

            val rawBitmap = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
            rawBitmap.copyPixelsFromBuffer(buffer)
            val cropped = if (paddedWidth > image.width) {
                Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height).also {
                    rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }
            _latestScreenFrame.value = cropped
        } catch (e: Exception) {
            Log.w(TAG, "Error capturing screen frame", e)
        } finally {
            image.close()
        }
    }

    private fun stopCaptureResourcesOnly() {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {}
        virtualDisplay = null

        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Exception) {}
        imageReader = null

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {}
        mediaProjection = null

        try {
            captureThread?.quitSafely()
        } catch (_: Exception) {}
        captureThread = null
        captureHandler = null
    }

    private fun stopProjectionAndSelf() {
        _isSharing.value = false
        stopCaptureResourcesOnly()
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
        stopSelf()
    }

    override fun onDestroy() {
        _isSharing.value = false
        _latestScreenFrame.value = null
        stopCaptureResourcesOnly()
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        _latestScreenFrame.value = null
        stopProjectionAndSelf()
        super.onTaskRemoved(rootIntent)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.screen_share_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.screen_share_channel_desc)
            }
            mgr?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, RaniScreenShareService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            11,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_rani_notification)
            .setContentTitle("Rani AI • Screen Share Active")
            .setContentText("Rani AI can see your shared screen during Live Call.")
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    companion object {
        private val _isSharing = MutableStateFlow(false)
        val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

        private val _latestScreenFrame = MutableStateFlow<Bitmap?>(null)
        val latestScreenFrame: StateFlow<Bitmap?> = _latestScreenFrame.asStateFlow()

        private val _lastError = MutableStateFlow<String?>(null)
        val lastError: StateFlow<String?> = _lastError.asStateFlow()

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, RaniScreenShareService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            _isSharing.value = false
            _latestScreenFrame.value = null
            try {
                context.stopService(Intent(context, RaniScreenShareService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Failed to stop RaniScreenShareService", e)
            }
        }
    }
}
