package com.example.core.automation

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.AlarmClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.core.database.CountdownTimerEntity
import com.example.core.database.MaxxenDatabase
import com.example.core.database.MemoryRepository
import com.example.core.database.RoutineEntity
import com.example.core.voice.MaxxenAudioFeedback
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class RoutineStepSpec(
    val label: String,
    val toolName: String,
    val argumentsJson: String = "{}",
)

object RoutineStepCodec {
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val listType = Types.newParameterizedType(List::class.java, RoutineStepSpec::class.java)
    private val adapter = moshi.adapter<List<RoutineStepSpec>>(listType)

    fun encode(steps: List<RoutineStepSpec>): String = adapter.toJson(steps)

    fun decode(json: String): List<RoutineStepSpec> {
        if (json.isBlank()) return emptyList()
        return runCatching { adapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }
}

object RoutineNotificationHelper {
    const val CHANNEL_ID = "maxxen_routines_timers"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.routine_channel_name),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.routine_channel_desc)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun postNotification(context: Context, notificationId: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)
        val openIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notificationId, notif)
    }
}

private fun ensureWorkManager(context: Context): WorkManager? {
    return runCatching { WorkManager.getInstance(context) }
        .recoverCatching {
            runCatching {
                WorkManager.initialize(
                    context.applicationContext,
                    Configuration.Builder().build(),
                )
            }
            WorkManager.getInstance(context)
        }
        .getOrNull()
}

class AlarmTimerManager(
    private val context: Context,
    private val memoryRepository: MemoryRepository,
) {
    fun setSystemAlarm(hour: Int, minute: Int, label: String?): Result<String> {
        val safeHour = hour.coerceIn(0, 23)
        val safeMin = minute.coerceIn(0, 59)
        val cleanLabel = label?.trim().orEmpty().ifBlank { "MAXXENVOICE Alarm" }

        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, safeHour)
            putExtra(AlarmClock.EXTRA_MINUTES, safeMin)
            putExtra(AlarmClock.EXTRA_MESSAGE, cleanLabel)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            val timeFormatted = "%02d:%02d".format(safeHour, safeMin)
            "Alarm set for $timeFormatted ($cleanLabel)."
        }.recoverCatching {
            val fallback = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, safeHour)
                putExtra(AlarmClock.EXTRA_MINUTES, safeMin)
                putExtra(AlarmClock.EXTRA_MESSAGE, cleanLabel)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
            val timeFormatted = "%02d:%02d".format(safeHour, safeMin)
            "Opened Clock app to confirm alarm for $timeFormatted."
        }
    }

    fun showSystemAlarms(): Result<String> {
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "Opened device Alarms."
        }
    }

    suspend fun startTimer(
        durationSeconds: Int,
        label: String?,
        alsoLaunchSystemClock: Boolean = false,
    ): Result<CountdownTimerEntity> {
        val safeSeconds = durationSeconds.coerceIn(5, 86400)
        val cleanLabel = label?.trim().orEmpty().ifBlank { formatDurationShort(safeSeconds) + " Timer" }
        val durationMs = safeSeconds * 1000L
        val now = System.currentTimeMillis()
        val id = "timer_${UUID.randomUUID().toString().take(8)}"

        val entity = CountdownTimerEntity(
            id = id,
            label = cleanLabel,
            durationMillis = durationMs,
            remainingMillis = durationMs,
            targetEndEpochMs = now + durationMs,
            isRunning = true,
            createdAt = now,
        )
        memoryRepository.upsertTimer(entity)
        scheduleTimerCompletionWork(id, cleanLabel, durationMs)

        if (alsoLaunchSystemClock) {
            runCatching {
                val clockIntent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, cleanLabel)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(clockIntent)
            }
        }
        return Result.success(entity)
    }

    suspend fun pauseOrResumeTimer(timer: CountdownTimerEntity) {
        val now = System.currentTimeMillis()
        if (timer.isRunning) {
            val remaining = (timer.targetEndEpochMs - now).coerceAtLeast(0L)
            ensureWorkManager(context)?.cancelUniqueWork("timer_work_${timer.id}")
            memoryRepository.upsertTimer(
                timer.copy(
                    isRunning = false,
                    remainingMillis = remaining,
                ),
            )
        } else {
            val remaining = timer.remainingMillis.coerceAtLeast(1000L)
            memoryRepository.upsertTimer(
                timer.copy(
                    isRunning = true,
                    targetEndEpochMs = now + remaining,
                ),
            )
            scheduleTimerCompletionWork(timer.id, timer.label, remaining)
        }
    }

    suspend fun cancelTimer(timerId: String) {
        ensureWorkManager(context)?.cancelUniqueWork("timer_work_$timerId")
        memoryRepository.deleteTimer(timerId)
    }

    private fun scheduleTimerCompletionWork(timerId: String, label: String, delayMs: Long) {
        val data = Data.Builder()
            .putString("timer_id", timerId)
            .putString("timer_label", label)
            .build()
        val req = OneTimeWorkRequestBuilder<TimerCompletionWorker>()
            .setInitialDelay(delayMs.coerceAtLeast(1000L), TimeUnit.MILLISECONDS)
            .setInputData(data)
            .build()
        ensureWorkManager(context)?.enqueueUniqueWork(
            "timer_work_$timerId",
            ExistingWorkPolicy.REPLACE,
            req,
        )
    }

    companion object {
        fun formatDurationShort(totalSeconds: Int): String {
            val s = totalSeconds.coerceAtLeast(0)
            val hrs = s / 3600
            val mins = (s % 3600) / 60
            val secs = s % 60
            return when {
                hrs > 0 -> "${hrs}h ${mins}m"
                mins > 0 && secs > 0 -> "${mins}m ${secs}s"
                mins > 0 -> "${mins}m"
                else -> "${secs}s"
            }
        }
    }
}

class TimerCompletionWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val timerId = inputData.getString("timer_id").orEmpty()
        val label = inputData.getString("timer_label").orEmpty().ifBlank { "Countdown Timer" }
        MaxxenAudioFeedback.playConfirmChime()
        RoutineNotificationHelper.postNotification(
            context = applicationContext,
            notificationId = (timerId.hashCode() and 0x7FFFFFFF).coerceAtLeast(2000),
            title = "Timer Complete",
            body = "$label finished.",
        )
        if (timerId.isNotBlank()) {
            MaxxenDatabase.getInstance(applicationContext).maxxenDao().deleteTimer(timerId)
        }
        return Result.success()
    }
}

class RoutineScheduler(
    private val context: Context,
) {
    fun syncSchedule(routine: RoutineEntity) {
        val uniqueName = "routine_sched_${routine.id}"
        val wm = ensureWorkManager(context) ?: return
        if (!routine.enabled || routine.triggerType != "SCHEDULED" || routine.scheduleHour !in 0..23) {
            wm.cancelUniqueWork(uniqueName)
            return
        }

        val nowCal = Calendar.getInstance()
        val targetCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, routine.scheduleHour)
            set(Calendar.MINUTE, routine.scheduleMinute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowCal.timeInMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val initialDelayMinutes = TimeUnit.MILLISECONDS
            .toMinutes((targetCal.timeInMillis - nowCal.timeInMillis).coerceAtLeast(60_000L))
            .coerceAtLeast(1L)

        val input = Data.Builder().putString("routine_id", routine.id).build()
        val req = PeriodicWorkRequestBuilder<RoutineWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .setInputData(input)
            .build()

        wm.enqueueUniquePeriodicWork(
            uniqueName,
            ExistingPeriodicWorkPolicy.UPDATE,
            req,
        )
    }

    fun cancelSchedule(routineId: String) {
        ensureWorkManager(context)?.cancelUniqueWork("routine_sched_$routineId")
    }
}

class RoutineWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val routineId = inputData.getString("routine_id") ?: return Result.success()
        val dao = MaxxenDatabase.getInstance(applicationContext).maxxenDao()
        val routine = dao.getRoutineById(routineId) ?: return Result.success()
        if (!routine.enabled) return Result.success()

        val steps = RoutineStepCodec.decode(routine.stepsJson)
        val stepList = steps.joinToString(", ") { it.label }.ifBlank { "Scheduled routine" }
        RoutineNotificationHelper.postNotification(
            context = applicationContext,
            notificationId = (routineId.hashCode() and 0x7FFFFFFF).coerceAtLeast(3000),
            title = "Routine Ready: ${routine.name}",
            body = "Tap MAXXENVOICE to execute: $stepList",
        )
        dao.upsertRoutine(routine.copy(lastRunAt = System.currentTimeMillis()))
        return Result.success()
    }
}
