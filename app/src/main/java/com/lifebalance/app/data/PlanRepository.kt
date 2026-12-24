package com.lifebalance.app.data

import android.content.Context
import com.lifebalance.app.BuildConfig
import com.lifebalance.app.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class PlanRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("life_balance_prefs", Context.MODE_PRIVATE)
    private val localPlanFile: File
        get() = File(context.filesDir, LOCAL_PLAN_FILENAME)

    fun loadPlan(): LifePlanData {
        val assetPlan = parseJson(readAssetJson())
        if (!localPlanFile.exists() && prefs.getString(KEY_CACHED_JSON, null).isNullOrBlank()) {
            return assetPlan
        }
        val localPlan = runCatching { parseJson(loadRawJson()) }.getOrElse { return assetPlan }
        // Auto-upgrade bundled discoverPlaces when app asset schema version advances
        if (localPlan.meta.version != assetPlan.meta.version && getLastSyncEpochMillis() == 0L) {
            val upgraded = if (hasCustomSchedule()) {
                assetPlan.copy(
                    dailySchedule = localPlan.dailySchedule,
                    rules = localPlan.rules
                )
            } else {
                assetPlan
            }
            savePlan(upgraded, markCustomSchedule = hasCustomSchedule())
            return upgraded
        }
        return localPlan
    }

    private fun loadRawJson(): String {
        if (localPlanFile.exists()) {
            val text = runCatching { localPlanFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!text.isNullOrBlank()) {
                return text
            }
        }
        val legacyCached = prefs.getString(KEY_CACHED_JSON, null)
        if (!legacyCached.isNullOrBlank()) {
            runCatching { localPlanFile.writeText(legacyCached, Charsets.UTF_8) }
            return legacyCached
        }
        return readAssetJson()
    }

    fun savePlan(plan: LifePlanData, markCustomSchedule: Boolean = false) {
        val sortedPlan = plan.copy(
            dailySchedule = plan.dailySchedule.sortedBy { ScheduleClock.sortMinutesForDay(it.start) }
        )
        val raw = serializePlan(sortedPlan)
        localPlanFile.writeText(raw, Charsets.UTF_8)
        val editor = prefs.edit().remove(KEY_CACHED_JSON)
        if (markCustomSchedule) {
            editor.putBoolean(KEY_HAS_CUSTOM_SCHEDULE, true)
        }
        editor.apply()
    }

    fun upsertScheduleItem(item: ScheduleItem): LifePlanData {
        val current = loadPlan()
        val normalized = item.copy(
            start = ScheduleClock.normalizeTime(item.start),
            end = ScheduleClock.normalizeTime(item.end),
            title = item.title.trim(),
            detail = item.detail.trim()
        )
        val existingIndex = current.dailySchedule.indexOfFirst { it.id == normalized.id }
        val updatedList = current.dailySchedule.toMutableList().apply {
            if (existingIndex >= 0) {
                set(existingIndex, normalized)
            } else {
                add(normalized)
            }
        }.sortedBy { ScheduleClock.sortMinutesForDay(it.start) }

        val updatedPlan = current.copy(dailySchedule = updatedList)
        savePlan(updatedPlan, markCustomSchedule = true)
        return updatedPlan
    }

    fun deleteScheduleItem(itemId: String): LifePlanData {
        val current = loadPlan()
        val updatedPlan = current.copy(
            dailySchedule = current.dailySchedule.filterNot { it.id == itemId }
        )
        savePlan(updatedPlan, markCustomSchedule = true)
        return updatedPlan
    }

    fun resetToDefaultPlan(): LifePlanData {
        if (localPlanFile.exists()) {
            localPlanFile.delete()
        }
        prefs.edit()
            .remove(KEY_CACHED_JSON)
            .putBoolean(KEY_HAS_CUSTOM_SCHEDULE, false)
            .apply()
        return parseJson(readAssetJson())
    }

    fun exportPlanJson(): String = serializePlan(loadPlan())

    fun importPlanJson(rawJson: String): Result<LifePlanData> = runCatching {
        val parsed = parseJson(rawJson)
        if (parsed.dailySchedule.isEmpty()) {
            throw IllegalArgumentException("ไม่พบรายการ daily_schedule ในไฟล์ JSON")
        }
        savePlan(parsed, markCustomSchedule = true)
        parsed
    }

    fun hasCustomSchedule(): Boolean = prefs.getBoolean(KEY_HAS_CUSTOM_SCHEDULE, false)

    fun isKeepCustomScheduleOnSync(): Boolean = prefs.getBoolean(KEY_KEEP_CUSTOM_ON_SYNC, true)

    fun setKeepCustomScheduleOnSync(keep: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_CUSTOM_ON_SYNC, keep).apply()
    }

    fun getRemoteUrl(): String {
        val saved = prefs.getString(KEY_REMOTE_URL, null)
        return if (!saved.isNullOrBlank()) {
            saved
        } else {
            BuildConfig.DEFAULT_REMOTE_JSON_URL
        }
    }

    fun saveRemoteUrl(url: String) {
        prefs.edit().putString(KEY_REMOTE_URL, url.trim()).apply()
    }

    fun isAutoSyncEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_SYNC_ENABLED, true)

    fun setAutoSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC_ENABLED, enabled).apply()
    }

    fun getLastSyncEpochMillis(): Long = prefs.getLong(KEY_LAST_SYNC_EPOCH, 0L)

    fun getLastSyncDisplay(): String {
        val epoch = getLastSyncEpochMillis()
        if (epoch <= 0L) return "ยังไม่เคยซิงก์ออนไลน์"
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        return Instant.ofEpochMilli(epoch)
            .atZone(ZoneId.systemDefault())
            .format(formatter)
    }

    fun getThemeMode(): String = prefs.getString(KEY_THEME_MODE, THEME_SYSTEM) ?: THEME_SYSTEM

    fun saveThemeMode(mode: String) {
        prefs.edit().putString(KEY_THEME_MODE, mode).apply()
    }

    fun getEveningMode(): String = prefs.getString(KEY_EVENING_MODE, "workout") ?: "workout"

    fun saveEveningMode(mode: String) {
        prefs.edit().putString(KEY_EVENING_MODE, mode).apply()
    }

    fun isReminderEnabled(): Boolean = prefs.getBoolean(KEY_REMINDER_ENABLED, false)

    fun setReminderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMINDER_ENABLED, enabled).apply()
    }

    fun getPostureTargetEpochMillis(): Long = prefs.getLong(KEY_POSTURE_TARGET_EPOCH, 0L)

    fun startPostureCountdown(minutes: Int = loadPlan().rules.postureBreakMinutes): Long {
        val safeMinutes = minutes.coerceAtLeast(1)
        val target = System.currentTimeMillis() + safeMinutes * 60_000L
        prefs.edit().putLong(KEY_POSTURE_TARGET_EPOCH, target).apply()
        return target
    }

    fun clearPostureCountdown() {
        prefs.edit().putLong(KEY_POSTURE_TARGET_EPOCH, 0L).apply()
    }

    fun isExactAlarmsEnabled(): Boolean = prefs.getBoolean(KEY_EXACT_ALARMS_ENABLED, false)

    fun setExactAlarmsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EXACT_ALARMS_ENABLED, enabled).apply()
    }

    fun isEmailAlarmsEnabled(): Boolean = prefs.getBoolean(KEY_ALARM_EMAIL_ENABLED, true)

    fun setEmailAlarmsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ALARM_EMAIL_ENABLED, enabled).apply()
    }

    fun isCutoffAlarmEnabled(): Boolean = prefs.getBoolean(KEY_ALARM_CUTOFF_ENABLED, true)

    fun setCutoffAlarmEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ALARM_CUTOFF_ENABLED, enabled).apply()
    }

    fun isWindDownAlarmEnabled(): Boolean = prefs.getBoolean(KEY_ALARM_WINDDOWN_ENABLED, true)

    fun setWindDownAlarmEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ALARM_WINDDOWN_ENABLED, enabled).apply()
    }

    fun getCompletedToday(): Set<String> {
        val key = "done_${LocalDate.now()}"
        return prefs.getStringSet(key, emptySet())?.toSet() ?: emptySet()
    }

    fun toggleCompletedToday(itemId: String): Set<String> {
        val key = "done_${LocalDate.now()}"
        val current = getCompletedToday().toMutableSet()
        if (current.contains(itemId)) current.remove(itemId) else current.add(itemId)
        prefs.edit().putStringSet(key, current).apply()
        return current
    }

    suspend fun syncFromRemoteUrl(
        urlStr: String,
        preserveLocalSchedule: Boolean = isKeepCustomScheduleOnSync() && hasCustomSchedule()
    ): Result<LifePlanData> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = urlStr.trim()
            require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                "กรุณาระบุ URL ที่ขึ้นต้นด้วย https:// หรือ http://"
            }
            val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 10000
                requestMethod = "GET"
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(body)
            val isFullPlan = root.has("daily_schedule") && root.has("rules")

            val finalPlan = if (isFullPlan) {
                val remotePlan = parseJson(body)
                if (preserveLocalSchedule) {
                    val localPlan = loadPlan()
                    remotePlan.copy(
                        dailySchedule = localPlan.dailySchedule,
                        rules = localPlan.rules
                    )
                } else {
                    remotePlan
                }
            } else if (root.has("discover_places")) {
                val localPlan = loadPlan()
                val newPlaces = parseDiscoverPlaces(root.getJSONArray("discover_places"))
                val remoteWeek = root.optJSONObject("meta")?.optString("updated_week", "") ?: ""
                localPlan.copy(
                    meta = if (remoteWeek.isNotBlank()) {
                        localPlan.meta.copy(updatedWeek = remoteWeek)
                    } else {
                        localPlan.meta
                    },
                    discoverPlaces = newPlaces
                )
            } else {
                throw IllegalArgumentException("รูปแบบ JSON ไม่ถูกต้อง (ไม่พบ daily_schedule หรือ discover_places)")
            }

            savePlan(finalPlan, markCustomSchedule = preserveLocalSchedule || !isFullPlan)
            prefs.edit()
                .putString(KEY_REMOTE_URL, cleanUrl)
                .putLong(KEY_LAST_SYNC_EPOCH, System.currentTimeMillis())
                .apply()
            finalPlan
        }
    }

    private fun readAssetJson(): String {
        return context.assets.open("life_plan_data.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun parseJson(raw: String): LifePlanData {
        val root = JSONObject(raw)
        val metaObj = root.getJSONObject("meta")
        val meta = PlanMeta(
            appName = metaObj.optString("app_name", "LifeBalance Planner"),
            version = metaObj.optString("version", "1.1.0"),
            updatedWeek = metaObj.optString("updated_week", ""),
            timezone = metaObj.optString("timezone", "Asia/Bangkok"),
            areaFocus = metaObj.optString("area_focus", "")
        )

        val rulesObj = root.getJSONObject("rules")
        val emailArr = rulesObj.optJSONArray("email_rounds") ?: JSONArray()
        val emailRounds = if (emailArr.length() > 0) {
            List(emailArr.length()) { emailArr.getString(it) }
        } else {
            listOf("10:00", "14:30", "18:30")
        }
        val rules = PlanRules(
            workHours = rulesObj.optString("work_hours", "10:00 - 20:00"),
            emailCutoff = rulesObj.optString("email_cutoff", "20:30"),
            emailRounds = emailRounds,
            windDownTime = rulesObj.optString("wind_down_time", "23:30"),
            postureBreakMinutes = rulesObj.optInt("posture_break_minutes", 50),
            postureBreakDuration = rulesObj.optString("posture_break_duration", "3-5 นาที"),
            sleepWindow = rulesObj.optString("sleep_window", "00:30 - 01:00 ถึง 08:30"),
            eveningWorkoutWindow = rulesObj.optString("evening_workout_window", "20:00 - 22:30")
        )

        val schedArr = root.getJSONArray("daily_schedule")
        val schedule = List(schedArr.length()) { i ->
            val o = schedArr.getJSONObject(i)
            ScheduleItem(
                id = o.getString("id"),
                start = o.getString("start"),
                end = o.getString("end"),
                title = o.getString("title"),
                detail = o.optString("detail", ""),
                tag = o.optString("tag", "work"),
                mode = o.optString("mode", "all")
            )
        }

        val weekArr = root.optJSONArray("weekly_rhythm") ?: JSONArray()
        val weekly = List(weekArr.length()) { i ->
            val o = weekArr.getJSONObject(i)
            WeeklyDay(
                day = o.getString("day"),
                mode = o.optString("mode", "all"),
                plan = o.getString("plan")
            )
        }

        val placeArr = root.optJSONArray("discover_places") ?: JSONArray()
        val places = parseDiscoverPlaces(placeArr)

        return LifePlanData(meta, rules, schedule, weekly, places)
    }

    private fun parseDiscoverPlaces(placeArr: JSONArray): List<DiscoverPlace> {
        return List(placeArr.length()) { i ->
            val o = placeArr.getJSONObject(i)
            DiscoverPlace(
                name = o.getString("name"),
                category = o.optString("category", "event"),
                area = o.optString("area", ""),
                hours = o.optString("hours", ""),
                highlight = o.optString("highlight", ""),
                mapQuery = o.optString("map_query", o.getString("name")),
                venue = o.optString("venue", ""),
                trending = o.optBoolean("trending", true),
                trendTag = o.optString("trend_tag", "")
            )
        }
    }

    fun serializePlan(plan: LifePlanData): String {
        val root = JSONObject()

        val metaObj = JSONObject().apply {
            put("app_name", plan.meta.appName)
            put("version", plan.meta.version)
            put("updated_week", plan.meta.updatedWeek)
            put("timezone", plan.meta.timezone)
            put("area_focus", plan.meta.areaFocus)
        }
        root.put("meta", metaObj)

        val rulesObj = JSONObject().apply {
            put("work_hours", plan.rules.workHours)
            put("email_cutoff", plan.rules.emailCutoff)
            put("email_rounds", JSONArray(plan.rules.emailRounds))
            put("wind_down_time", plan.rules.windDownTime)
            put("posture_break_minutes", plan.rules.postureBreakMinutes)
            put("posture_break_duration", plan.rules.postureBreakDuration)
            put("sleep_window", plan.rules.sleepWindow)
            put("evening_workout_window", plan.rules.eveningWorkoutWindow)
        }
        root.put("rules", rulesObj)

        val schedArr = JSONArray()
        plan.dailySchedule.forEach { item ->
            schedArr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("start", item.start)
                    put("end", item.end)
                    put("title", item.title)
                    put("detail", item.detail)
                    put("tag", item.tag)
                    put("mode", item.mode)
                }
            )
        }
        root.put("daily_schedule", schedArr)

        val weekArr = JSONArray()
        plan.weeklyRhythm.forEach { day ->
            weekArr.put(
                JSONObject().apply {
                    put("day", day.day)
                    put("mode", day.mode)
                    put("plan", day.plan)
                }
            )
        }
        root.put("weekly_rhythm", weekArr)

        val placeArr = JSONArray()
        plan.discoverPlaces.forEach { place ->
            placeArr.put(
                JSONObject().apply {
                    put("name", place.name)
                    put("category", place.category)
                    put("area", place.area)
                    put("hours", place.hours)
                    put("highlight", place.highlight)
                    put("map_query", place.mapQuery)
                    if (place.venue.isNotBlank()) put("venue", place.venue)
                    put("trending", place.trending)
                    if (place.trendTag.isNotBlank()) put("trend_tag", place.trendTag)
                }
            )
        }
        root.put("discover_places", placeArr)

        return root.toString(2)
    }

    companion object {
        private const val LOCAL_PLAN_FILENAME = "local_life_plan_data.json"
        private const val KEY_CACHED_JSON = "cached_json"
        private const val KEY_HAS_CUSTOM_SCHEDULE = "has_custom_schedule"
        private const val KEY_KEEP_CUSTOM_ON_SYNC = "keep_custom_on_sync"
        private const val KEY_REMOTE_URL = "remote_url"
        private const val KEY_AUTO_SYNC_ENABLED = "auto_sync_enabled"
        private const val KEY_LAST_SYNC_EPOCH = "last_sync_epoch"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_EVENING_MODE = "evening_mode"
        private const val KEY_REMINDER_ENABLED = "reminder_enabled"
        private const val KEY_POSTURE_TARGET_EPOCH = "posture_target_epoch"
        private const val KEY_EXACT_ALARMS_ENABLED = "exact_alarms_enabled"
        private const val KEY_ALARM_EMAIL_ENABLED = "alarm_email_enabled"
        private const val KEY_ALARM_CUTOFF_ENABLED = "alarm_cutoff_enabled"
        private const val KEY_ALARM_WINDDOWN_ENABLED = "alarm_winddown_enabled"

        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
    }
}
