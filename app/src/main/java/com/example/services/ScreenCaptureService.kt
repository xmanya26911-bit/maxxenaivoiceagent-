package com.example.services

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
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
import android.util.Base64
import androidx.core.app.NotificationCompat
import com.example.R
import kotlinx.coroutines.CompletableDeferred
import java.io.ByteArrayOutputStream
import kotlin.math.min

/**
 * Single-shot foreground MediaProjection service used strictly when the user
 * explicitly requests screen understanding. Captures one frame and stops immediately.
 */
class ScreenCaptureService : Service() {

    companion object {
        private const val CHANNEL_ID = "maxxen_screen_capture_channel"
        private const val NOTIFICATION_ID = 2042

        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "result_data"

        @Volatile
        var pendingCaptureDeferred: CompletableDeferred<Result<String>>? = null
    }

    private var handlerThread: HandlerThread? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        @Suppress("DEPRECATION")
        val data: Intent? = intent?.getParcelableExtra(EXTRA_DATA)

        if (resultCode != Activity.RESULT_OK || data == null) {
            pendingCaptureDeferred?.complete(
                Result.failure(IllegalStateException("Screen capture permission was not granted.")),
            )
            stopSelf()
            return START_NOT_STICKY
        }

        captureSingleFrame(resultCode, data)
        return START_NOT_STICKY
    }

    private fun captureSingleFrame(resultCode: Int, data: Intent) {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = manager.getMediaProjection(resultCode, data)
        if (projection == null) {
            pendingCaptureDeferred?.complete(Result.failure(IllegalStateException("Failed to initialize MediaProjection.")))
            stopSelf()
            return
        }
        mediaProjection = projection

        val metrics = resources.displayMetrics
        val width = (metrics.widthPixels / 2).coerceAtLeast(360)
        val height = (metrics.heightPixels / 2).coerceAtLeast(640)
        val density = metrics.densityDpi

        val thread = HandlerThread("MaxxenScreenCapture").apply { start() }
        handlerThread = thread
        val handler = Handler(thread.looper)

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                cleanupResources()
            }
        }, handler)

        var captured = false
        val timeoutRunnable = Runnable {
            if (!captured) {
                captured = true
                pendingCaptureDeferred?.complete(
                    Result.failure(IllegalStateException("Timed out waiting for screen snapshot.")),
                )
                cleanupResources()
                stopSelf()
            }
        }
        handler.postDelayed(timeoutRunnable, 4000L)

        reader.setOnImageAvailableListener({ r ->
            if (captured) return@setOnImageAvailableListener
            val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            captured = true
            handler.removeCallbacks(timeoutRunnable)
            try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * width
                val rawBitmap = Bitmap.createBitmap(
                    width + rowPadding / pixelStride,
                    height,
                    Bitmap.Config.ARGB_8888,
                )
                rawBitmap.copyPixelsFromBuffer(buffer)
                val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, width, height)
                rawBitmap.recycle()

                val maxEdge = 1024f
                val scale = min(1f, maxEdge / maxOf(cropped.width, cropped.height))
                val finalBitmap = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        cropped,
                        (cropped.width * scale).toInt(),
                        (cropped.height * scale).toInt(),
                        true,
                    ).also { cropped.recycle() }
                } else {
                    cropped
                }

                val out = ByteArrayOutputStream()
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                finalBitmap.recycle()
                val base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                pendingCaptureDeferred?.complete(Result.success(base64))
            } catch (t: Throwable) {
                pendingCaptureDeferred?.complete(Result.failure(t))
            } finally {
                image.close()
                cleanupResources()
                stopSelf()
            }
        }, handler)

        virtualDisplay = projection.createVirtualDisplay(
            "MaxxenSingleFrame",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler,
        )
    }

    private fun cleanupResources() {
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching { mediaProjection?.stop() }
        runCatching { handlerThread?.quitSafely() }
        virtualDisplay = null
        imageReader = null
        mediaProjection = null
        handlerThread = null
    }

    override fun onDestroy() {
        cleanupResources()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.screen_capture_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.screen_capture_channel_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("MAXXENVOICE Screen Understanding")
            .setContentText("Capturing single screen snapshot on user request...")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .build()
    }
}
