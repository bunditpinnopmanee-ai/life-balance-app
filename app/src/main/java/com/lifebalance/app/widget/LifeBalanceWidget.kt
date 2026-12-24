package com.lifebalance.app.widget

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.lifebalance.app.MainActivity
import com.lifebalance.app.R
import com.lifebalance.app.data.PlanRepository
import com.lifebalance.app.model.ActiveBlockStatus
import com.lifebalance.app.model.ScheduleClock
import com.lifebalance.app.ui.LifeBalanceDarkColors
import com.lifebalance.app.ui.LifeBalanceLightColors
import com.lifebalance.app.worker.ReminderScheduler
import java.time.LocalTime

object WidgetColorScheme {
    val providers = ColorProviders(
        light = LifeBalanceLightColors,
        dark = LifeBalanceDarkColors
    )
}

class LifeBalanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = PlanRepository(context)
        val plan = repo.loadPlan()
        val eveningMode = repo.getEveningMode()
        val activeStatus = ScheduleClock.resolveActiveBlock(plan, eveningMode, LocalTime.now())
        val breakMinutes = plan.rules.postureBreakMinutes
        val targetEpoch = repo.getPostureTargetEpochMillis()
        val remainingMillis = (targetEpoch - System.currentTimeMillis()).coerceAtLeast(0L)

        provideContent {
            val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                GlanceTheme.colors
            } else {
                WidgetColorScheme.providers
            }
            GlanceTheme(colors = colors) {
                WidgetBody(
                    packageName = context.packageName,
                    status = activeStatus,
                    breakMinutes = breakMinutes,
                    remainingMillis = remainingMillis,
                    hasActiveTimer = targetEpoch > 0L
                )
            }
        }
    }

    @Composable
    private fun WidgetBody(
        packageName: String,
        status: ActiveBlockStatus,
        breakMinutes: Int,
        remainingMillis: Long,
        hasActiveTimer: Boolean
    ) {
        val modeBadge = if (status.eveningMode == "social") "โหมดสังคม/เดต" else "โหมดออกกำลังกาย"
        val current = status.currentBlock
        val next = status.nextBlock

        val headerText = when {
            current != null -> "ตอนนี้ (${current.start} - ${current.end} น.) • $modeBadge"
            next != null -> "ถัดไป (${next.start} น.) • $modeBadge"
            else -> "LifeBalance • $modeBadge"
        }
        val titleText = when {
            current != null -> current.title
            next != null -> next.title
            else -> "แตะเพื่อเปิดตารางวันนี้"
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(16.dp)
                .padding(12.dp)
        ) {
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .clickable(actionStartActivity<MainActivity>())
            ) {
                Text(
                    text = headerText,
                    style = TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = titleText,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(GlanceTheme.colors.surfaceVariant)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "พักสลับอิริยาบถ ($breakMinutes นาที)",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                    if (remainingMillis > 0L) {
                        val futureElapsed = SystemClock.elapsedRealtime() + remainingMillis
                        val rv = RemoteViews(packageName, R.layout.widget_posture_chronometer).apply {
                            setChronometer(R.id.widget_chronometer, futureElapsed, "%s", true)
                            setChronometerCountDown(R.id.widget_chronometer, true)
                        }
                        AndroidRemoteViews(remoteViews = rv)
                    } else {
                        Text(
                            text = if (hasActiveTimer) "00:00 • ได้เวลาพักยืดเส้น!" else "พร้อมเริ่มรอบ $breakMinutes นาที",
                            style = TextStyle(
                                color = GlanceTheme.colors.primary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.width(6.dp))

                Button(
                    text = if (remainingMillis > 0L) "รีเซ็ต ${breakMinutes}น." else "เริ่ม ${breakMinutes}น.",
                    onClick = actionRunCallback<StartOrResetPostureTimerCallback>(),
                    maxLines = 1
                )
            }
        }
    }

    companion object {
        suspend fun refreshAll(context: Context) {
            LifeBalanceWidget().updateAll(context)
        }
    }
}

class StartOrResetPostureTimerCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        ReminderScheduler.resetPostureCountdownNow(context)
        LifeBalanceWidget.refreshAll(context)
    }
}
