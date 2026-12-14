package com.example.notifications

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.UserProfile
import com.example.game.LifeRegenCalculator
import java.util.concurrent.TimeUnit
import java.util.Calendar

object NotificationScheduler {

    private const val FULL_LIVES_WORK_NAME = "full_lives_recharge_notification"
    private const val FULL_LIVES_NOTIFICATION_ID = 42

    // We schedule daily reminder slots plus a dynamic full-lives recharge alert.
    fun scheduleDailyNotifications(context: Context) {
        val workManager = WorkManager.getInstance(context)

        scheduleSlot(workManager, "morning_slot", 10, "Morning Bloom! 🌸", "Start your day with a sweet Bonbon Bloom!", 1)
        scheduleSlot(workManager, "noon_slot", 13, "Lunch Break? 🍬", "Your lives are full! Enjoy a quick match-3 break!", 2)
        scheduleSlot(workManager, "evening_slot", 18, "Evening Bloom! 🌟", "Unwind with explosive sweet bonbon combos!", 3)
    }

    /**
     * Schedules (or replaces) a one-time push notification for the exact moment
     * all 5 hearts finish recharging, or cancels it if hearts are already full / VIP.
     */
    fun syncFullLivesNotification(context: Context, profile: UserProfile) {
        val snapshot = LifeRegenCalculator.compute(
            currentLives = profile.lives,
            maxLives = profile.maxLives,
            lastLifeUpdateMs = profile.lastLifeUpdate,
            hasInfiniteLives = profile.hasInfiniteLives
        )
        if (snapshot.isFull || snapshot.hasInfiniteLives || snapshot.msUntilFullLives <= 0L) {
            cancelFullLivesNotification(context)
        } else {
            scheduleFullLivesNotification(context, snapshot.msUntilFullLives)
        }
    }

    fun scheduleFullLivesNotification(context: Context, delayMs: Long) {
        if (delayMs <= 0L) {
            cancelFullLivesNotification(context)
            return
        }
        try {
            val data = Data.Builder()
                .putString(NotificationWorker.KEY_TITLE, "❤️ Full 5/5 Lives Ready!")
                .putString(
                    NotificationWorker.KEY_MESSAGE,
                    "All 5 hearts are recharged! Jump back into Bonbon Bloom and keep your streak alive!"
                )
                .putInt(NotificationWorker.KEY_NOTIFICATION_ID, FULL_LIVES_NOTIFICATION_ID)
                .build()

            val request = OneTimeWorkRequestBuilder<NotificationWorker>()
                .setInitialDelay(delayMs.coerceAtLeast(1000L), TimeUnit.MILLISECONDS)
                .setInputData(data)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                FULL_LIVES_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        } catch (_: Exception) {
            // Safe no-op in unit tests where WorkManager is not initialized
        }
    }

    fun cancelFullLivesNotification(context: Context) {
        try {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(FULL_LIVES_WORK_NAME)
        } catch (_: Exception) {
            // Safe no-op in unit tests where WorkManager is not initialized
        }
    }

    private fun scheduleSlot(
        workManager: WorkManager,
        uniqueWorkName: String,
        targetHour: Int,
        title: String,
        message: String,
        notificationId: Int
    ) {
        val currentDate = Calendar.getInstance()
        val dueDate = Calendar.getInstance()

        dueDate.set(Calendar.HOUR_OF_DAY, targetHour)
        dueDate.set(Calendar.MINUTE, 0)
        dueDate.set(Calendar.SECOND, 0)
        dueDate.set(Calendar.MILLISECOND, 0)

        if (dueDate.before(currentDate)) {
            dueDate.add(Calendar.HOUR_OF_DAY, 24)
        }

        val timeDiff = dueDate.timeInMillis - currentDate.timeInMillis

        val data = Data.Builder()
            .putString(NotificationWorker.KEY_TITLE, title)
            .putString(NotificationWorker.KEY_MESSAGE, message)
            .putInt(NotificationWorker.KEY_NOTIFICATION_ID, notificationId)
            .build()

        val dailyWorkRequest = PeriodicWorkRequestBuilder<NotificationWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(timeDiff, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .build()

        workManager.enqueueUniquePeriodicWork(
            uniqueWorkName,
            ExistingPeriodicWorkPolicy.KEEP,
            dailyWorkRequest
        )
    }
}
