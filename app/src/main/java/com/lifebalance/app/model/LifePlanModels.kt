package com.lifebalance.app.model

import java.time.LocalTime

data class PlanMeta(
    val appName: String,
    val version: String = "1.1.0",
    val updatedWeek: String,
    val timezone: String = "Asia/Bangkok",
    val areaFocus: String
)

data class PlanRules(
    val workHours: String,
    val emailCutoff: String,
    val emailRounds: List<String>,
    val windDownTime: String = "23:30",
    val postureBreakMinutes: Int,
    val postureBreakDuration: String,
    val sleepWindow: String,
    val eveningWorkoutWindow: String
)

data class ScheduleItem(
    val id: String,
    val start: String,
    val end: String,
    val title: String,
    val detail: String,
    val tag: String,
    val mode: String
)

data class WeeklyDay(
    val day: String,
    val mode: String,
    val plan: String
)

data class DiscoverPlace(
    val name: String,
    val category: String,
    val area: String,
    val hours: String,
    val highlight: String,
    val mapQuery: String,
    val venue: String = "",
    val trending: Boolean = true,
    val trendTag: String = ""
)

object DiscoverTaxonomy {
    val FOOD_CATEGORIES = listOf(
        "buffet" to "บุฟเฟต์",
        "hotel_buffet" to "บุฟเฟต์โรงแรม",
        "rooftop" to "รูฟท็อป",
        "cafe" to "คาเฟ่",
        "dinner" to "ดินเนอร์"
    )

    val ACTIVITY_CATEGORIES = listOf(
        "event" to "อีเวนต์",
        "workshop" to "เวิร์กช็อป",
        "volunteer" to "จิตอาสา",
        "cruise" to "ล่องเรือ"
    )

    val ALL_CATEGORIES = FOOD_CATEGORIES + ACTIVITY_CATEGORIES

    val VENUES = listOf(
        "true_digital_cloud11" to "ทรูดิจิทัล / Cloud 11",
        "bitec" to "BITEC",
        "qsncc" to "ศูนย์ฯ สิริกิติ์",
        "ctw" to "CTW",
        "paragon" to "Paragon",
        "seacon" to "ซีคอน",
        "lumpini" to "สวนลุม",
        "impact" to "อิมแพ็ค",
        "other_venue" to "อื่น ๆ"
    )

    private val FOOD_KEYS = FOOD_CATEGORIES.map { it.first }.toSet()
    private val ACTIVITY_KEYS = ACTIVITY_CATEGORIES.map { it.first }.toSet()
    private val MAJOR_VENUE_KEYS = VENUES.map { it.first }.filter { it != "other_venue" }.toSet()

    fun isFoodCategory(category: String): Boolean = category in FOOD_KEYS

    fun isActivityCategory(category: String): Boolean = category in ACTIVITY_KEYS

    fun categoryLabel(category: String): String =
        ALL_CATEGORIES.firstOrNull { it.first == category }?.second ?: category

    fun venueLabel(venueKey: String): String =
        VENUES.firstOrNull { it.first == venueKey }?.second ?: ""

    fun resolveVenueKey(place: DiscoverPlace): String {
        val explicit = place.venue.trim().lowercase()
        if (explicit in MAJOR_VENUE_KEYS || explicit == "other_venue") {
            return explicit
        }
        val haystack = "${place.name} ${place.area} ${place.highlight} ${place.mapQuery}".lowercase()
        return when {
            haystack.contains("true digital") ||
                haystack.contains("ทรู ดิจิทัล") ||
                haystack.contains("ทรูดิจิตอล") ||
                haystack.contains("ทรูดิจิทัล") ||
                haystack.contains("cloud 11") ||
                haystack.contains("cloud11") -> "true_digital_cloud11"
            haystack.contains("bitec") || haystack.contains("ไบเทค") -> "bitec"
            haystack.contains("qsncc") ||
                haystack.contains("สิริกิติ์") ||
                haystack.contains("สิริกิต") -> "qsncc"
            haystack.contains("centralworld") ||
                haystack.contains("เซ็นทรัลเวิลด์") ||
                Regex("\\bctw\\b").containsMatchIn(haystack) -> "ctw"
            haystack.contains("paragon") || haystack.contains("พารากอน") -> "paragon"
            haystack.contains("seacon") ||
                haystack.contains("ซีคอน") ||
                haystack.contains("munx2") -> "seacon"
            haystack.contains("สวนลุม") || haystack.contains("lumpini") -> "lumpini"
            haystack.contains("impact") ||
                haystack.contains("อิมแพ็ค") ||
                haystack.contains("อิมแพค") ||
                haystack.contains("เมืองทอง") -> "impact"
            else -> "other_venue"
        }
    }
}

data class LifePlanData(
    val meta: PlanMeta,
    val rules: PlanRules,
    val dailySchedule: List<ScheduleItem>,
    val weeklyRhythm: List<WeeklyDay>,
    val discoverPlaces: List<DiscoverPlace>
)

data class ActiveBlockStatus(
    val currentBlock: ScheduleItem?,
    val nextBlock: ScheduleItem?,
    val eveningMode: String
)

object ScheduleClock {

    fun parseTimeOrNull(raw: String): LocalTime? {
        val trimmed = raw.trim()
        val parts = trimmed.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return LocalTime.of(h, m)
    }

    fun isValidTime(raw: String): Boolean = parseTimeOrNull(raw) != null

    fun normalizeTime(raw: String): String {
        val parsed = parseTimeOrNull(raw) ?: return raw.trim()
        return "%02d:%02d".format(parsed.hour, parsed.minute)
    }

    /**
     * Sorts schedule blocks along a human waking day (05:00 -> 23:59 -> 00:00 -> 04:59)
     * so late-night blocks like 23:30 - 00:45 stay at the bottom of the daily schedule.
     */
    fun sortMinutesForDay(hhmm: String): Int {
        val time = parseTimeOrNull(hhmm) ?: return Int.MAX_VALUE
        val total = time.hour * 60 + time.minute
        return if (time.hour < 5) total + 24 * 60 else total
    }

    fun isTimeInBlock(now: LocalTime, startStr: String, endStr: String): Boolean {
        val start = parseTimeOrNull(startStr) ?: return false
        val end = parseTimeOrNull(endStr) ?: return false
        if (start == end) return false
        return if (start.isBefore(end)) {
            !now.isBefore(start) && now.isBefore(end)
        } else {
            // Cross-midnight block such as 23:30 - 00:45
            !now.isBefore(start) || now.isBefore(end)
        }
    }

    fun resolveActiveBlock(
        plan: LifePlanData,
        eveningMode: String,
        now: LocalTime = LocalTime.now()
    ): ActiveBlockStatus {
        val visible = plan.dailySchedule
            .filter { it.mode == "all" || it.mode == eveningMode }
            .sortedBy { sortMinutesForDay(it.start) }

        val current = visible.firstOrNull { isTimeInBlock(now, it.start, it.end) }

        val nowMinutes = now.hour * 60 + now.minute
        val next = visible
            .mapNotNull { item ->
                val start = parseTimeOrNull(item.start) ?: return@mapNotNull null
                val startMin = start.hour * 60 + start.minute
                val delta = if (startMin > nowMinutes) {
                    startMin - nowMinutes
                } else {
                    startMin + 24 * 60 - nowMinutes
                }
                item to delta
            }
            .filter { it.first.id != current?.id }
            .minByOrNull { it.second }
            ?.first

        return ActiveBlockStatus(
            currentBlock = current,
            nextBlock = next,
            eveningMode = eveningMode
        )
    }
}
