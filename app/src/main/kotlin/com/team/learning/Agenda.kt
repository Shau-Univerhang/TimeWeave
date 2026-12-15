package com.team.learning

import com.team.learning.core.data.*
import com.team.learning.feature.assessment.updateMastery
import java.time.*
import java.time.format.DateTimeFormatter

internal fun Long.local(zone: ZoneId = ZoneId.systemDefault()): LocalDateTime =
    Instant.ofEpochMilli(this).atZone(zone).toLocalDateTime()
internal fun Long.pretty() = local().format(DateTimeFormatter.ofPattern("MM/dd HH:mm"))
internal fun LocalDateTime.timestamp(zone: ZoneId = ZoneId.systemDefault()) =
    atZone(zone).toInstant().toEpochMilli()

// Require a full calendar date and a 24-hour time. Never infer a missing year or "next Friday".
private val timestampPattern = Regex(
    """(?<!\d)(20\d{2})[-/.年](\d{1,2})[-/.月](\d{1,2})日?[ T]*(\d{1,2})[:：](\d{2})(?!\d)"""
)

internal fun notificationTimes(text: String, zone: ZoneId = ZoneId.systemDefault()): List<Long> =
    timestampPattern.findAll(text).mapNotNull { match ->
        val (year, month, day, hour, minute) = match.destructured
        runCatching {
            val at = LocalDateTime.of(year.toInt(), month.toInt(), day.toInt(), hour.toInt(), minute.toInt())
            require(zone.rules.getValidOffsets(at).size == 1)
            at.timestamp(zone)
        }.getOrNull()
    }.distinct().take(8).toList()

internal fun List<ClassTime>.conflict(start: LocalDateTime, minutes: Int): ClassTime? {
    val end = start.plusMinutes(minutes.toLong())
    return firstOrNull { slot ->
        listOf(start.toLocalDate(), end.toLocalDate()).any { date ->
            slot.weekday == date.dayOfWeek.value && start < date.atStartOfDay().plusMinutes(slot.end.toLong()) &&
                end > date.atStartOfDay().plusMinutes(slot.start.toLong())
        }
    }
}

// Find a short free interval during waking hours. Never change the deadline to fit.
internal fun Library.freeTime(from: LocalDateTime, until: Long, skip: String? = null): Long? {
    var t = from.withSecond(0).withNano(0)
    if (t < from) t = t.plusMinutes(1)
    repeat(8 * 24 * 12) {
        val start = t.timestamp()
        if (start + 900_000 > until) return null
        if (t.hour in 8..21 && t.plusMinutes(15).toLocalTime() <= LocalTime.of(22, 0) &&
            classes.conflict(t, 15) == null && work.none {
                !it.submitted && it.id != skip && it.planned < start + 900_000 && start < it.planned + 900_000
            }) return start
        t = t.plusMinutes(5)
    }
    return null
}

internal enum class Action(val title: String) {
    RESUME("继续上次练习"), READ("速览原页"), RECALL("合上课件回忆"), EXPLAIN("写下推导并举例")
}

internal data class Pick(val doc: String, val page: Int, val why: String, val action: Action, val rank: Int)

internal fun Library.picks(now: Long, minutes: Int, paper: Boolean, drafts: Map<String, Int>,
                           current: String?, positions: Map<String, Int>): List<Pick> {
    val day = now.local().toLocalDate().toEpochDay()
    val action = when {
        minutes < 5 -> Action.READ
        paper && minutes >= 15 -> Action.EXPLAIN
        else -> Action.RECALL
    }
    val candidates = mutableListOf<Pick>()
    for ((id, page) in drafts) candidates += Pick(id, page, "上次的回答已保存", Action.RESUME, 0)
    for (w in work.filterNot { it.submitted }.sortedBy { it.deadline }) {
        val rank = when {
            w.deadline <= now -> 1
            w.planned <= now || w.deadline - now <= 86_400_000 -> 2
            else -> 6
        }
        val reason = when (rank) {
            1 -> "已过截止时间，核对提交状态"
            2 -> "已到学习时间或不足一天截止"
            else -> "可以提前准备"
        }
        val studied = reviews.any { it.doc == w.doc && it.page == w.page && it.completed == day }
        if (!studied) candidates += Pick(w.doc, w.page, "${w.title} · $reason", action, rank)
    }
    for (r in reviews.filter { it.due <= day }) {
        val reason = if (!r.clear) "上次还需练习" else "按上次反馈安排复查"
        candidates += Pick(r.doc, r.page, if (r.due < day) "已逾期 · $reason" else reason,
            action, if (r.due < day) 3 else if (!r.clear) 4 else 5)
    }
    for (doc in docs.sortedBy { it.id != current }) {
        val page = positions[doc.id] ?: 1
        val recent = reviews.any { it.doc == doc.id && it.page == page && it.completed == day }
        candidates += if (recent) Pick(doc.id, page, "本页今天已练过，可以翻到下一页", Action.READ, 8)
        else Pick(doc.id, page, "从上次阅读的位置开始", action, 7)
    }
    return candidates.sortedBy { it.rank }.filter { it.action == Action.RESUME || it.doc !in drafts }
        .distinctBy { it.doc to it.page }
}

internal fun List<Reflection>.estimate(): Double? {
    var probability: Double? = null
    val seen = mutableSetOf<String>()
    for (row in sortedBy { it.seq }) {
        val correct = row.correct ?: continue
        if (seen.add(row.question.orEmpty()) && !row.hinted)
            probability = updateMastery(probability ?: .4, correct)
    }
    return probability
}

internal fun nextDays(clear: Boolean, previous: List<Reflection>, today: Long): Long {
    if (!clear) return 1
    val streak = previous.filter { it.completed != null }.distinctBy { it.completed }
        .dropWhile { it.completed == today }.takeWhile { it.clear }.size
    return listOf(3L, 7L, 14L, 30L)[streak.coerceAtMost(3)]
}
