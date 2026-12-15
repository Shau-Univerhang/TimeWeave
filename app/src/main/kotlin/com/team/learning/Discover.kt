package com.team.learning

import android.content.Context
import com.team.learning.core.data.Library
import java.time.LocalDateTime

internal data class Window(val minutes: Int, val clue: String, val inClass: Boolean)
internal data class Suggestion(val pick: Pick, val title: String, val text: String, val minutes: Int)

internal fun Library.window(now: LocalDateTime): Window {
    val minute = now.hour * 60 + now.minute
    val slots = classes.filter { it.weekday == now.dayOfWeek.value }
    val current = slots.firstOrNull { minute in it.start until it.end }
    if (current != null) return Window(3, "${courseName(current.course)}上课中，已暂停提醒", true)
    val until = slots.filter { it.start > minute }.minOfOrNull { it.start - minute }
    if (until != null && until <= 20) {
        return Window(when {
            until < 5 -> 3
            until < 15 -> 5
            else -> 15
        }, "距上课还有 $until 分钟", false)
    }
    return Window(5, "先留 5 分钟", false)
}

internal fun Library.suggestions(
    now: Long, minutes: Int, paper: Boolean, drafts: Map<String, Int>, current: String?,
    positions: Map<String, Int>, topics: Map<String, List<Topic>>, paused: Set<String>,
    read: Set<Pair<String, Int>> = emptySet()
): List<Suggestion> {
    val today = now.local().toLocalDate().toEpochDay()
    val files = docs.associateBy { it.id }
    val recent = history.filter { it.completed == today }.map { it.doc to it.page }.toSet()
    val known = reviews.map { it.doc to it.page }.toSet() + read
    val candidates = mutableListOf<Suggestion>()
    for (pick in picks(now, minutes, paper, drafts, current, positions)) {
        val doc = files[pick.doc] ?: continue
        if (doc.id in paused || pick.rank >= 7) continue
        val topic = topics[pick.doc]?.find { it.page == pick.page }
        if ((adminOnly(doc.name) || (doc.name == "原课件" && topic == null)) && pick.rank !in 1..2) continue
        // Unfinished work stays available even when it is not today's top recommendation.
        val rank = when {
            pick.action == Action.RESUME -> 3
            pick.rank in 3..5 -> 2
            else -> pick.rank
        }
        val title = topic?.heading ?: doc.name
        candidates += Suggestion(pick.copy(rank = rank), title, topic?.excerpt.orEmpty(), minutes)
    }
    for (doc in docs) {
        if (doc.id in paused || adminOnly(doc.name) || doc.id in drafts || doc.name == "原课件") continue
        val pages = topics[doc.id].orEmpty().filterNot { (doc.id to it.page) in known }
        val position = positions[doc.id] ?: 0
        val page = if (position > 0) pages.filter { it.page >= position }.minByOrNull { it.page }
            else pages.firstOrNull()
        if (page == null) continue
        val continued = page.page == position
        val reason = when {
            continued -> "上次读到这里，接着看"
            position > 0 -> "从第 $position 页往后，继续这一节"
            minutes < 5 -> "时间短，先看这一页的关键概念"
            paper && minutes >= 15 -> "可以动笔，试着写下关键步骤"
            else -> "先看原页，再试着用一句话复述"
        }
        val action = if (paper && minutes >= 15) Action.EXPLAIN else Action.READ
        candidates += Suggestion(Pick(doc.id, page.page, reason, action,
            if (continued) 4 else if (doc.id == current) 5 else 7),
            page.heading, page.excerpt, minutes)
    }
    return candidates.filter { (it.pick.doc to it.pick.page) !in recent || it.pick.action == Action.RESUME }
        .sortedWith(compareBy<Suggestion> { it.pick.rank }
            .thenByDescending { s -> topics[s.pick.doc]?.find { it.page == s.pick.page }?.score ?: 0 })
        .distinctBy { it.pick.doc to it.pick.page }
        .distinctBy { if (it.pick.rank >= 4 && it.text.isNotBlank()) it.title + it.text else it.pick.doc + ":" + it.pick.page }
}

internal fun Context.recommend(data: Library, now: Long, minutes: Int, paper: Boolean, current: String?,
                               topics: Map<String, List<Topic>>): List<Suggestion> {
    val prefs = store()
    val drafts = data.docs.associate { it.id to prefs.getInt("draftPage${it.id}", 0) }.filterValues { it > 0 }
    val positions = data.docs.associate { it.id to prefs.getInt("page${it.id}", -1) + 1 }
    val paused = data.docs.filter { prefs.getLong("later:${it.id}", 0) > now }.map { it.id }.toSet()
    val day = now.local().toLocalDate().toEpochDay()
    val read = data.docs.flatMap { file ->
        if (prefs.getLong("readDay:${file.id}", -1) != day) emptyList()
        else prefs.getStringSet("readPages:${file.id}", null).orEmpty().mapNotNull { value ->
            value.toIntOrNull()?.let { file.id to it }
        }
    }.toSet()
    return data.suggestions(now, minutes, paper, drafts, current, positions, topics, paused, read)
}
