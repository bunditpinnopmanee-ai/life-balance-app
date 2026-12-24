package com.lifebalance.app.worker

import android.content.Context
import androidx.work.*
import com.lifebalance.app.alarm.ExactAlarmScheduler
import com.lifebalance.app.data.PlanRepository
import com.lifebalance.app.widget.LifeBalanceWidgetUpdater
import java.util.concurrent.TimeUnit

object ReminderScheduler {
    private const val UNIQUE_POSTURE_WORK_NAME = "posture_break_periodic_reminder"
    private const val UNIQUE_WEEKLY_SYNC_WORK_NAME = "weekly_plan_auto_sync"

    fun enable(context: Context, intervalMinutes: Long = 50L) {
        val safeMinutes = intervalMinutes.coerceAtLeast(15L)
        val request = PeriodicWorkRequestBuilder<PostureReminderWorker>(
            safeMinutes,
            TimeUnit.MINUTES
        )
            .setInitialDelay(safeMinutes, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_POSTURE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )

        val repo = PlanRepository(context)
        val target = repo.startPostureCountdown(safeMinutes.toInt())
        ExactAlarmScheduler.schedulePostureCountdownAlarm(context, target)
        LifeBalanceWidgetUpdater.enqueueUpdate(context)
    }

    fun disable(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_POSTURE_WORK_NAME)
        PlanRepository(context).clearPostureCountdown()
        ExactAlarmScheduler.cancelPostureCountdownAlarm(context)
        LifeBalanceWidgetUpdater.enqueueUpdate(context)
    }

    fun resetPostureCountdownNow(context: Context) {
        val repo = PlanRepository(context)
        val minutes = repo.loadPlan().rules.postureBreakMinutes
        val target = repo.startPostureCountdown(minutes)
        ExactAlarmScheduler.schedulePostureCountdownAlarm(context, target)
        LifeBalanceWidgetUpdater.enqueueUpdate(context)
    }

    fun triggerTestNow(context: Context) {
        val data = workDataOf(PostureReminderWorker.KEY_FORCE_TEST to true)
        val request = OneTimeWorkRequestBuilder<PostureReminderWorker>()
            .setInputData(data)
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }

    fun scheduleWeeklyAutoSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<WeeklySyncWorker>(
            12L,
            TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WEEKLY_SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancelWeeklyAutoSync(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WEEKLY_SYNC_WORK_NAME)
    }
}
