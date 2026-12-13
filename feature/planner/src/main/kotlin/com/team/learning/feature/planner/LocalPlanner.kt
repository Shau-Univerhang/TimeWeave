package com.team.learning.feature.planner

import com.team.learning.core.contract.*
import java.time.Instant
import java.time.ZoneId

fun nextStage(stage: Int, initial: Boolean, grade: Grade?): Int = when {
    initial -> 0
    grade?.eligible != true -> stage
    grade.correct == true -> (stage + 1).coerceAtMost(3)
    grade.correct == false -> 0 // D01 两道题均为关键知识点
    else -> stage
}

class LocalPlanner(private val store: StudyStore, private val lesson: Lesson) : Planner {
    private fun task(s: Study) = Task(s.taskId, lesson.courseId, listOf(lesson.skillId),
        s.plannedAt, s.dueAt, s.version)

    override suspend fun timeline(from: Long, until: Long): Reply<List<Task>> {
        if (from >= until) return Reply.Fail(Code.INVALID)
        val s = store.read() ?: return Reply.Ok(emptyList())
        return Reply.Ok(listOfNotNull(if (s.plannedAt in from until until) task(s) else null))
    }

    override suspend fun move(taskId: Id, version: Long, at: Long): Reply<Task> = store.edit { s ->
        when {
            s == null || taskId != s.taskId -> s to Reply.Fail(Code.NOT_FOUND)
            version != s.version -> s to Reply.Fail(Code.CONFLICT)
            s.round == 0 && s.dueAt?.let { at >= it } == true -> s to Reply.Fail(Code.NO_SLOT)
            else -> s.copy(plannedAt = at, version = version + 1).let { it to Reply.Ok(task(it)) }
        }
    }

    override suspend fun complete(taskId: Id, version: Long): Reply<Unit> = store.edit { s ->
        when {
            s == null || taskId != s.assignmentId -> s to Reply.Fail(Code.NOT_FOUND)
            s.submitted -> s to Reply.Ok(Unit)
            version != s.version -> s to Reply.Fail(Code.CONFLICT)
            else -> s.copy(submitted = true, version = version + 1) to Reply.Ok(Unit)
        }
    }

    fun afterSession(s: Study, at: Long): Study {
        val grade = s.lastGrade
        if (grade?.correct == null) return s
        val stage = nextStage(s.stage, s.round == 0, grade)
        val next = Instant.ofEpochMilli(at).atZone(ZoneId.of(lesson.zone))
            .plusDays(listOf(1L, 2L, 4L, 7L)[stage])
        return s.copy(stage = stage, round = s.round + 1, version = s.version + 1,
            plannedAt = next.toInstant().toEpochMilli())
    }
}
