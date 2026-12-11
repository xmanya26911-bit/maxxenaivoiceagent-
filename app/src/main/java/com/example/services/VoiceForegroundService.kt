package com.example.services

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.wakeword.WakeMatchResult
import com.example.core.wakeword.WakeWordEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Typed microphone ForegroundService keeping local wake-word monitoring visible
 * and policy-compliant with Android 14+ foregroundServiceType="microphone".
 */
class VoiceForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "maxxen_wake_mic_channel"
        private const val NOTIFICATION_ID = 1042

        const val ACTION_START = "com.example.action.START_WAKE"
        const val ACTION_STOP = "com.example.action.STOP_WAKE"
        const val ACTION_PAUSE_TOGGLE = "com.example.action.PAUSE_TOGGLE"
        const val EXTRA_SENSITIVITY = "extra_sensitivity"
        const val EXTRA_THRESHOLD = "extra_threshold"

        private val _serviceActive = MutableStateFlow(false)
        val serviceActive: StateFlow<Boolean> = _serviceActive.asStateFlow()

        private val _isPaused = MutableStateFlow(false)
        val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

        private val _wakeTriggers = MutableSharedFlow<WakeMatchResult>(extraBufferCapacity = 4)
        val wakeTriggers: SharedFlow<WakeMatchResult> = _wakeTriggers.asSharedFlow()

        @Volatile
        var sharedWakeEngine: WakeWordEngine? = null

        fun startService(context: Context, sensitivity: Float, threshold: Float) {
            val intent = Intent(context, VoiceForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SENSITIVITY, sensitivity)
                putExtra(EXTRA_THRESHOLD, threshold)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            runCatching {
                val intent = Intent(context, VoiceForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            }.onFailure {
                sharedWakeEngine?.stop()
                _serviceActive.value = false
                _isPaused.value = false
            }
        }
    }

    private var audioManager: AudioManager? = null
    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            -> {
                sharedWakeEngine?.pausedForActiveCommand = true
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (!_isPaused.value) {
                    sharedWakeEngine?.pausedForActiveCommand = false
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        ensureChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                sharedWakeEngine?.stop()
                _serviceActive.value = false
                _isPaused.value = false
                @Suppress("DEPRECATION")
                audioManager?.abandonAudioFocus(audioFocusListener)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_TOGGLE -> {
                val nextPaused = !_isPaused.value
                _isPaused.value = nextPaused
                sharedWakeEngine?.pausedForActiveCommand = nextPaused
                updateNotification(nextPaused)
                return START_STICKY
            }
            else -> {
                val hasMicPerm = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasMicPerm) {
                    _serviceActive.value = false
                    _isPaused.value = false
                    stopSelf()
                    return START_NOT_STICKY
                }

                val sensitivity = intent?.getFloatExtra(EXTRA_SENSITIVITY, 0.62f) ?: 0.62f
                val threshold = intent?.getFloatExtra(EXTRA_THRESHOLD, 0.045f) ?: 0.045f
                val notification = buildNotification(paused = false)
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                }.onFailure {
                    _serviceActive.value = false
                    stopSelf()
                    return START_NOT_STICKY
                }
                _serviceActive.value = true
                _isPaused.value = false

                @Suppress("DEPRECATION")
                audioManager?.requestAudioFocus(
                    audioFocusListener,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                )

                sharedWakeEngine?.start(sensitivity, threshold) { match ->
                    _wakeTriggers.tryEmit(match)
                }
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        sharedWakeEngine?.stop()
        _serviceActive.value = false
        _isPaused.value = false
        @Suppress("DEPRECATION")
        audioManager?.abandonAudioFocus(audioFocusListener)
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wake_service_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.wake_service_channel_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(paused: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(paused))
    }

    private fun buildNotification(paused: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val pauseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, VoiceForegroundService::class.java).setAction(ACTION_PAUSE_TOGGLE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, VoiceForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val title = if (paused) "MAXXENVOICE Mic Paused" else "MAXXENVOICE Wake-Word Active"
        val text = if (paused) {
            "Local microphone monitoring paused. Tap Resume to listen for MAXXEN / HELLO AI."
        } else {
            "Listening locally for \"MAXXEN\" or \"HELLO AI\". No background audio is uploaded."
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, if (paused) "Resume" else "Pause", pauseIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }
}
