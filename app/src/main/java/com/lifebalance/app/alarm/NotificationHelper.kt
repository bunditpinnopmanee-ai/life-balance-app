package com.lifebalance.app.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.lifebalance.app.MainActivity
import com.lifebalance.app.R

object NotificationHelper {

    const val CHANNEL_POSTURE = "life_balance_posture"
    const val CHANNEL_EMAIL_WORK = "life_balance_email_work"
    const val CHANNEL_SLEEP = "life_balance_sleep"
    const val CHANNEL_WEEKLY_SYNC = "life_balance_weekly_sync"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val postureChannel = NotificationChannel(
            CHANNEL_POSTURE,
            "สลับอิริยาบถทุก 50 นาที",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "แจ้งเตือนให้ลุกเดิน ยืดเส้น หรือเปลี่ยนท่าทางระหว่างช่วงเวลาทำงาน"
            enableVibration(true)
        }

        val emailWorkChannel = NotificationChannel(
            CHANNEL_EMAIL_WORK,
            "รอบเช็กอีเมลและเวลาหยุดเช็กงาน",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "แจ้งเตือนตรงเวลารอบอีเมล (10:00, 14:30, 18:30) และเตือนวางมือจากงาน (20:30)"
            enableVibration(true)
        }

        val sleepChannel = NotificationChannel(
            CHANNEL_SLEEP,
            "เตือนหรี่ไฟและเตรียมเข้านอน",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "แจ้งเตือนช่วง 23:30 น. เพื่อลดแสงหน้าจอและเตรียมตัวพักผ่อน"
            enableVibration(true)
        }

        val syncChannel = NotificationChannel(
            CHANNEL_WEEKLY_SYNC,
            "อัปเดตอีเวนต์และร้านประจำสัปดาห์",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "แจ้งเตือนเมื่อซิงก์รายการร้านอาหารและอีเวนต์สัปดาห์ใหม่สำเร็จ"
        }

        manager.createNotificationChannels(
            listOf(postureChannel, emailWorkChannel, sleepChannel, syncChannel)
        )
    }

    fun showCustomNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        badgeLabel: String,
        title: String,
        message: String,
        includeRestartPostureAction: Boolean = false
    ) {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val category = when (channelId) {
            CHANNEL_EMAIL_WORK, CHANNEL_SLEEP -> NotificationCompat.CATEGORY_ALARM
            CHANNEL_POSTURE -> NotificationCompat.CATEGORY_REMINDER
            else -> NotificationCompat.CATEGORY_STATUS
        }

        val priority = if (channelId == CHANNEL_WEEKLY_SYNC) {
            NotificationCompat.PRIORITY_DEFAULT
        } else {
            NotificationCompat.PRIORITY_HIGH
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setSubText(badgeLabel)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setCategory(category)
            .setPriority(priority)
            .setContentIntent(openPendingIntent)
            .setAutoCancel(true)
            .addAction(0, "เปิดตารางวันนี้", openPendingIntent)

        if (includeRestartPostureAction) {
            val restartIntent = Intent(context, DailyAlarmReceiver::class.java).apply {
                action = DailyAlarmReceiver.ACTION_RESTART_POSTURE_TIMER
            }
            val restartPendingIntent = PendingIntent.getBroadcast(
                context,
                ALARM_ACTION_RESTART_REQ_CODE,
                restartIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "เริ่มนับ 50 นาทีใหม่", restartPendingIntent)
        }

        manager.notify(notificationId, builder.build())
    }

    private const val ALARM_ACTION_RESTART_REQ_CODE = 9501
}
