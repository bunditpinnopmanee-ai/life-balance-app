package com.lifebalance.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lifebalance.app.data.PlanRepository
import com.lifebalance.app.widget.LifeBalanceWidgetUpdater
import com.lifebalance.app.worker.ReminderScheduler

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == ACTION_EXACT_ALARM_PERMISSION_CHANGED
        ) {
            val repo = PlanRepository(context)
            val plan = repo.loadPlan()

            if (repo.isExactAlarmsEnabled()) {
                ExactAlarmScheduler.syncAllDailyAlarms(context)
            }

            if (repo.isReminderEnabled()) {
                ReminderScheduler.enable(context, plan.rules.postureBreakMinutes.toLong())
            }

            val targetEpoch = repo.getPostureTargetEpochMillis()
            if (targetEpoch > System.currentTimeMillis()) {
                ExactAlarmScheduler.schedulePostureCountdownAlarm(context, targetEpoch)
            }

            if (repo.isAutoSyncEnabled() && repo.getRemoteUrl().isNotBlank()) {
                ReminderScheduler.scheduleWeeklyAutoSync(context)
            }

            LifeBalanceWidgetUpdater.enqueueUpdate(context)
        }
    }

    companion object {
        private const val ACTION_EXACT_ALARM_PERMISSION_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
    }
}
