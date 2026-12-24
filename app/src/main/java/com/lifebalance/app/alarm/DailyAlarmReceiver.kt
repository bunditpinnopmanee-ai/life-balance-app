package com.lifebalance.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lifebalance.app.data.PlanRepository
import com.lifebalance.app.widget.LifeBalanceWidgetUpdater
import com.lifebalance.app.worker.PostureReminderWorker
import java.time.LocalTime

class DailyAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val repo = PlanRepository(context)
        when (intent?.action) {
            ACTION_DAILY_ALARM -> {
                val alarmId = intent.getIntExtra(EXTRA_ALARM_ID, -1)
                if (alarmId == -1 || !repo.isExactAlarmsEnabled()) return

                val plan = repo.loadPlan()
                val spec = ExactAlarmScheduler.buildDailyAlarmSpecs(plan)
                    .firstOrNull { it.id == alarmId } ?: return

                val categoryEnabled = when (spec.category) {
                    AlarmCategory.EMAIL -> repo.isEmailAlarmsEnabled()
                    AlarmCategory.WORK_CUTOFF -> repo.isCutoffAlarmEnabled()
                    AlarmCategory.WIND_DOWN -> repo.isWindDownAlarmEnabled()
                }
                if (!categoryEnabled) return

                NotificationHelper.showCustomNotification(
                    context = context,
                    channelId = spec.channelId,
                    notificationId = spec.id,
                    badgeLabel = spec.badgeLabel,
                    title = spec.title,
                    message = spec.message
                )

                // Schedule tomorrow's exact occurrence immediately
                ExactAlarmScheduler.scheduleNextOccurrence(context, spec)
                LifeBalanceWidgetUpdater.enqueueUpdate(context)
            }

            ACTION_POSTURE_COUNTDOWN_DONE -> {
                val plan = repo.loadPlan()
                PostureReminderWorker.recordPostureNotificationSent(context)
                NotificationHelper.showCustomNotification(
                    context = context,
                    channelId = NotificationHelper.CHANNEL_POSTURE,
                    notificationId = ExactAlarmScheduler.ALARM_ID_POSTURE_COUNTDOWN,
                    badgeLabel = "สลับอิริยาบถ ${plan.rules.postureBreakMinutes} นาที",
                    title = "ครบ ${plan.rules.postureBreakMinutes} นาทีแล้ว! พักสลับอิริยาบถ",
                    message = plan.rules.postureBreakDuration,
                    includeRestartPostureAction = true
                )

                val now = LocalTime.now()
                if (repo.isReminderEnabled() && PostureReminderWorker.isWithinWorkWindow(plan.rules.workHours, now)) {
                    val nextTarget = repo.startPostureCountdown(plan.rules.postureBreakMinutes)
                    ExactAlarmScheduler.schedulePostureCountdownAlarm(context, nextTarget)
                } else {
                    repo.clearPostureCountdown()
                }
                LifeBalanceWidgetUpdater.enqueueUpdate(context)
            }

            ACTION_RESTART_POSTURE_TIMER -> {
                val plan = repo.loadPlan()
                val nextTarget = repo.startPostureCountdown(plan.rules.postureBreakMinutes)
                ExactAlarmScheduler.schedulePostureCountdownAlarm(context, nextTarget)
                LifeBalanceWidgetUpdater.enqueueUpdate(context)
            }
        }
    }

    companion object {
        const val ACTION_DAILY_ALARM = "com.lifebalance.app.ACTION_DAILY_ALARM"
        const val ACTION_POSTURE_COUNTDOWN_DONE = "com.lifebalance.app.ACTION_POSTURE_COUNTDOWN_DONE"
        const val ACTION_RESTART_POSTURE_TIMER = "com.lifebalance.app.ACTION_RESTART_POSTURE_TIMER"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
    }
}
