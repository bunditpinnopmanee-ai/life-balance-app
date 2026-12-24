package com.lifebalance.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lifebalance.app.alarm.ExactAlarmScheduler
import com.lifebalance.app.alarm.NotificationHelper
import com.lifebalance.app.data.PlanRepository
import com.lifebalance.app.model.ScheduleClock
import com.lifebalance.app.widget.LifeBalanceWidgetUpdater
import java.time.LocalTime

class PostureReminderWorker(
    private val appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val forceTest = inputData.getBoolean(KEY_FORCE_TEST, false)
        val repo = PlanRepository(appContext)
        val plan = repo.loadPlan()
        val now = LocalTime.now()

        if (!forceTest && !isWithinWorkWindow(plan.rules.workHours, now)) {
            LifeBalanceWidgetUpdater.enqueueUpdate(appContext)
            return Result.success()
        }

        // Avoid duplicate posture notifications if the exact countdown timer already fired recently
        if (!forceTest && wasNotifiedRecently(appContext)) {
            LifeBalanceWidgetUpdater.enqueueUpdate(appContext)
            return Result.success()
        }

        val minutes = plan.rules.postureBreakMinutes
        val title = if (forceTest) {
            "ทดสอบแจ้งเตือนสลับอิริยาบถ ($minutes นาที)"
        } else {
            "พักสลับอิริยาบถ (ครบ $minutes นาที)"
        }
        val body = "${plan.rules.postureBreakDuration} • ลุกเดิน เติมน้ำ หรือยืดเส้นคลายกล้ามเนื้อ"

        recordPostureNotificationSent(appContext)
        NotificationHelper.showCustomNotification(
            context = appContext,
            channelId = NotificationHelper.CHANNEL_POSTURE,
            notificationId = POSTURE_NOTIFICATION_ID,
            badgeLabel = "สลับอิริยาบถ $minutes นาที",
            title = title,
            message = body,
            includeRestartPostureAction = true
        )

        if (!forceTest && repo.isReminderEnabled()) {
            val nextTarget = repo.startPostureCountdown(minutes)
            ExactAlarmScheduler.schedulePostureCountdownAlarm(appContext, nextTarget)
        }
        LifeBalanceWidgetUpdater.enqueueUpdate(appContext)
        return Result.success()
    }

    companion object {
        const val KEY_FORCE_TEST = "force_test"
        private const val POSTURE_NOTIFICATION_ID = 2050
        private const val PREF_LAST_POSTURE_NOTIFY = "last_posture_notify_epoch"

        fun isWithinWorkWindow(workHoursRaw: String, now: LocalTime): Boolean {
            val parts = workHoursRaw.split("-").map { it.trim() }
            if (parts.size == 2) {
                val start = ScheduleClock.parseTimeOrNull(parts[0])
                val end = ScheduleClock.parseTimeOrNull(parts[1])
                if (start != null && end != null) {
                    return ScheduleClock.isTimeInBlock(now, parts[0], parts[1])
                }
            }
            return now.hour in 10..19
        }

        fun recordPostureNotificationSent(context: Context) {
            context.getSharedPreferences("life_balance_prefs", Context.MODE_PRIVATE)
                .edit()
                .putLong(PREF_LAST_POSTURE_NOTIFY, System.currentTimeMillis())
                .apply()
        }

        private fun wasNotifiedRecently(context: Context): Boolean {
            val last = context.getSharedPreferences("life_balance_prefs", Context.MODE_PRIVATE)
                .getLong(PREF_LAST_POSTURE_NOTIFY, 0L)
            return (System.currentTimeMillis() - last) in 0..120_000L
        }
    }
}
