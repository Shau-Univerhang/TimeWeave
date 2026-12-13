package com.team.learning.feature.coach

import com.team.learning.core.contract.*
import java.util.UUID

fun activity(env: ContextInput, hasItem: Boolean): Mode? = when {
    env.minutes < 2 -> null
    env.minutes < 5 || !hasItem -> Mode.READ
    env.minutes >= 15 && env.paper == true -> Mode.EXPLAIN
    else -> Mode.SELECT
}

class LocalCoach(private val store: StudyStore, private val lesson: Lesson) : Coach {
    override suspend fun suggest(taskId: Id?, env: ContextInput, exclude: Set<Id>): Reply<Offer> {
        val s = store.read() ?: return Reply.Fail(Code.NO_SOURCE)
        if (taskId != null && s.taskId != taskId) return Reply.Fail(Code.NOT_FOUND)
        if (lesson.text.isBlank()) return Reply.Fail(Code.NO_SOURCE)
        val item = lesson.questions.firstOrNull { q -> s.records.none { it.attempt.itemId == q.id } }
        val mode = activity(env, item != null) ?: return Reply.Fail(Code.NO_SLOT)
        val id = UUID.nameUUIDFromBytes("${s.taskId}:${s.round}:$mode".toByteArray()).toString()
        if (id in exclude) return Reply.Fail(Code.NO_SOURCE)
        val minutes = when (mode) { Mode.READ -> 2; Mode.SELECT -> 5; else -> 15 }
        val why = when (mode) {
            Mode.READ -> if (item == null) "暂无新题，回看原页" else "时间较短，先看原页"
            Mode.SELECT -> "点选练习，无需纸笔"
            else -> "时间充足，试着解释解题步骤"
        }
        return Reply.Ok(Offer(id, s.taskId, lesson.skillId, Ref(lesson.materialId, lesson.page, null, null),
            mode, item?.id?.takeUnless { mode == Mode.READ }, minutes, listOf(why)))
    }

    override suspend fun feedback(offerId: Id, value: Feedback) = Reply.Fail(Code.UNAVAILABLE)
}
