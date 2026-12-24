package com.lifebalance.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lifebalance.app.alarm.ExactAlarmScheduler
import com.lifebalance.app.alarm.NotificationHelper
import com.lifebalance.app.data.PlanRepository
import com.lifebalance.app.widget.LifeBalanceWidgetUpdater

class WeeklySyncWorker(
    private val appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = PlanRepository(appContext)
        if (!repo.isAutoSyncEnabled()) {
            return Result.success()
        }

        val remoteUrl = repo.getRemoteUrl()
        if (remoteUrl.isBlank()) {
            return Result.success()
        }

        val previousWeek = repo.loadPlan().meta.updatedWeek
        val syncResult = repo.syncFromRemoteUrl(remoteUrl)

        return syncResult.fold(
            onSuccess = { updatedPlan ->
                if (repo.isExactAlarmsEnabled()) {
                    ExactAlarmScheduler.syncAllDailyAlarms(appContext)
                }
                LifeBalanceWidgetUpdater.enqueueUpdate(appContext)

                if (updatedPlan.meta.updatedWeek.isNotBlank() &&
                    updatedPlan.meta.updatedWeek != previousWeek
                ) {
                    NotificationHelper.showCustomNotification(
                        context = appContext,
                        channelId = NotificationHelper.CHANNEL_WEEKLY_SYNC,
                        notificationId = SYNC_NOTIFICATION_ID,
                        badgeLabel = "อัปเดตรายสัปดาห์",
                        title = "อัปเดตร้าน & อีเวนต์สัปดาห์ใหม่แล้ว",
                        message = "ข้อมูลสัปดาห์ ${updatedPlan.meta.updatedWeek} (${updatedPlan.discoverPlaces.size} สถานที่) พร้อมใช้งานในแท็บเที่ยว & อีเวนต์"
                    )
                }
                Result.success()
            },
            onFailure = {
                Result.retry()
            }
        )
    }

    companion object {
        private const val SYNC_NOTIFICATION_ID = 4100
    }
}
