package com.lifebalance.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.lifebalance.app.data.PlanRepository
import com.lifebalance.app.model.LifePlanData
import com.lifebalance.app.model.ScheduleClock
import java.time.LocalDateTime
import java.time.ZoneId

enum class AlarmCategory {
    EMAIL,
    WORK_CUTOFF,
    WIND_DOWN
}

data class DailyAlarmSpec(
    val id: Int,
    val timeHhMm: String,
    val category: AlarmCategory,
    val badgeLabel: String,
    val title: String,
    val message: String,
    val channelId: String
)

object ExactAlarmScheduler {

    const val ALARM_ID_EMAIL_BASE = 3100
    const val ALARM_ID_CUTOFF = 3200
    const val ALARM_ID_WIND_DOWN = 3300
    const val ALARM_ID_POSTURE_COUNTDOWN = 3500
    private const val MAX_EMAIL_ROUNDS = 8

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun createExactAlarmPermissionIntent(context: Context): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            null
        }
    }

    fun buildDailyAlarmSpecs(plan: LifePlanData): List<DailyAlarmSpec> {
        val specs = mutableListOf<DailyAlarmSpec>()
        val rounds = plan.rules.emailRounds.take(MAX_EMAIL_ROUNDS)

        rounds.forEachIndexed { index, hhmm ->
            val roundNumber = index + 1
            val isLast = index == rounds.lastIndex
            val title = if (isLast && rounds.size > 1) {
                "รอบเช็กอีเมลสุดท้าย ($hhmm น.)"
            } else {
                "รอบเช็กอีเมลที่ $roundNumber ($hhmm น.)"
            }
            val detail = when {
                index == 0 -> "คัดกรองงานด่วน ตอบลูกค้าให้จบใน 30 นาที แล้วปิดแจ้งเตือนเข้าสู่โหมด Deep Work"
                isLast -> "สรุปงานค้างและปิดรอบข้อความประจำวัน เตรียมสลับเข้าสู่โหมดพักผ่อนหรือออกกำลังกาย"
                else -> "อัปเดตสถานะงาน ประสานงาน และเคลียร์ข้อความค้างให้จบในรอบเดียว"
            }
            specs.add(
                DailyAlarmSpec(
                    id = ALARM_ID_EMAIL_BASE + index,
                    timeHhMm = hhmm,
                    category = AlarmCategory.EMAIL,
                    badgeLabel = "รอบอีเมล $roundNumber/${rounds.size}",
                    title = title,
                    message = detail,
                    channelId = NotificationHelper.CHANNEL_EMAIL_WORK
                )
            )
        }

        val cutoff = plan.rules.emailCutoff.ifBlank { "20:30" }
        specs.add(
            DailyAlarmSpec(
                id = ALARM_ID_CUTOFF,
                timeHhMm = cutoff,
                category = AlarmCategory.WORK_CUTOFF,
                badgeLabel = "หยุดเช็กงาน",
                title = "ถึงเวลาหยุดเช็กงาน ($cutoff น.)",
                message = "วางมือจากอีเมลและแชตงานหลัง $cutoff น. พักสมองเข้าสู่เวลาออกกำลังกาย งานอดิเรก หรือคนใกล้ชิด",
                channelId = NotificationHelper.CHANNEL_EMAIL_WORK
            )
        )

        val windDown = plan.rules.windDownTime.ifBlank { "23:30" }
        specs.add(
            DailyAlarmSpec(
                id = ALARM_ID_WIND_DOWN,
                timeHhMm = windDown,
                category = AlarmCategory.WIND_DOWN,
                badgeLabel = "หรี่ไฟเข้านอน",
                title = "เตือนหรี่ไฟและเตรียมเข้านอน ($windDown น.)",
                message = "ลดแสงหน้าจอ วางมือถือ งดดูกราฟและเรื่องงาน เพื่อหลับสนิทตามเป้าหมาย (${plan.rules.sleepWindow})",
                channelId = NotificationHelper.CHANNEL_SLEEP
            )
        )

        return specs
    }

    fun syncAllDailyAlarms(context: Context) {
        val repo = PlanRepository(context)
        if (!repo.isExactAlarmsEnabled()) {
            cancelAllDailyAlarms(context)
            return
        }

        val plan = repo.loadPlan()
        val emailOn = repo.isEmailAlarmsEnabled()
        val cutoffOn = repo.isCutoffAlarmEnabled()
        val windDownOn = repo.isWindDownAlarmEnabled()

        // Cancel all possible IDs first so removed/edited rounds never linger
        cancelAllDailyAlarms(context)

        val specs = buildDailyAlarmSpecs(plan)
        specs.forEach { spec ->
            val shouldEnable = when (spec.category) {
                AlarmCategory.EMAIL -> emailOn
                AlarmCategory.WORK_CUTOFF -> cutoffOn
                AlarmCategory.WIND_DOWN -> windDownOn
            }
            if (shouldEnable) {
                scheduleNextOccurrence(context, spec)
            }
        }
    }

    fun scheduleNextOccurrence(context: Context, spec: DailyAlarmSpec) {
        val localTime = ScheduleClock.parseTimeOrNull(spec.timeHhMm) ?: return
        val now = LocalDateTime.now()
        var nextTrigger = now.toLocalDate().atTime(localTime)
        if (!nextTrigger.isAfter(now)) {
            nextTrigger = nextTrigger.plusDays(1)
        }
        val triggerAtMillis = nextTrigger
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val intent = Intent(context, DailyAlarmReceiver::class.java).apply {
            action = DailyAlarmReceiver.ACTION_DAILY_ALARM
            putExtra(DailyAlarmReceiver.EXTRA_ALARM_ID, spec.id)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            spec.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleExactOrAllowWhileIdle(context, triggerAtMillis, pendingIntent)
    }

    fun schedulePostureCountdownAlarm(context: Context, targetEpochMillis: Long) {
        if (targetEpochMillis <= System.currentTimeMillis()) return
        val intent = Intent(context, DailyAlarmReceiver::class.java).apply {
            action = DailyAlarmReceiver.ACTION_POSTURE_COUNTDOWN_DONE
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_ID_POSTURE_COUNTDOWN,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrAllowWhileIdle(context, targetEpochMillis, pendingIntent)
    }

    fun cancelPostureCountdownAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, DailyAlarmReceiver::class.java).apply {
            action = DailyAlarmReceiver.ACTION_POSTURE_COUNTDOWN_DONE
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_ID_POSTURE_COUNTDOWN,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun cancelAllDailyAlarms(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val allPossibleIds = (0 until MAX_EMAIL_ROUNDS).map { ALARM_ID_EMAIL_BASE + it } +
            listOf(ALARM_ID_CUTOFF, ALARM_ID_WIND_DOWN)

        allPossibleIds.forEach { id ->
            val intent = Intent(context, DailyAlarmReceiver::class.java).apply {
                action = DailyAlarmReceiver.ACTION_DAILY_ALARM
                putExtra(DailyAlarmReceiver.EXTRA_ALARM_ID, id)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                id,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
    }

    fun triggerSampleNotification(context: Context, category: AlarmCategory) {
        val plan = PlanRepository(context).loadPlan()
        val spec = buildDailyAlarmSpecs(plan).firstOrNull { it.category == category } ?: return
        NotificationHelper.showCustomNotification(
            context = context,
            channelId = spec.channelId,
            notificationId = spec.id + 500,
            badgeLabel = "ทดสอบ • ${spec.badgeLabel}",
            title = spec.title,
            message = spec.message
        )
    }

    private fun scheduleExactOrAllowWhileIdle(
        context: Context,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (canScheduleExactAlarms(context)) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }
}
