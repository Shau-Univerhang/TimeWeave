package com.team.learning

import com.team.learning.core.contract.*
import com.team.learning.feature.assessment.*
import com.team.learning.feature.bucket.SampleBucket
import com.team.learning.feature.coach.*
import com.team.learning.feature.planner.*
import com.team.learning.feature.session.LocalSessions
import com.team.learning.core.platform.canNotify
import com.team.learning.testing.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

private class MemoryStore : StudyStore {
    override val changes = MutableStateFlow<Study?>(null)
    override suspend fun read() = changes.value
    override suspend fun <T> edit(change: (Study?) -> Pair<Study?, Reply<T>>): Reply<T> {
        val (value, reply) = change(changes.value)
        if (reply is Reply.Ok) changes.value = value
        return reply
    }
    override suspend fun reset() { changes.value = null }
}

class WorkflowTest {
    private val store = MemoryStore()
    private val lesson = D01.lesson
    private val ai = FixtureAi(lesson)
    private val bucket = SampleBucket(store, lesson, ai)
    private val planner = LocalPlanner(store, lesson)
    private val coach = LocalCoach(store, lesson)
    private val assessment = LocalAssessment(store, D01)
    private val evening = D01.time("2026-12-14T20:10")
    private val sessions = LocalSessions(store, { evening }, planner::afterSession)
    private val env = ContextInput(5, false, false)
    private val input = Confirm(lesson.fileId, lesson.courseId, "第三章作业", lesson.due, lesson.zone, "课程平台", null)
    private fun <T> Reply<T>.ok() = (this as Reply.Ok).value
    private suspend fun start(): Session {
        bucket.confirm(input).ok()
        return sessions.start(coach.suggest(null, env, emptySet()).ok()).ok()
    }
    private fun attempt(s: Session, answer: String) =
        Attempt(s.id, s.id, s.itemId!!, answer, false, false, lesson.start)

    @Test fun importAndReschedule() = runBlocking {
        assertEquals(Reply.Fail(Code.UNAVAILABLE), bucket.inspect("unknown"))
        ai.fault = Code.NO_ACCESS
        assertEquals(Reply.Fail(Code.NO_ACCESS), bucket.inspect(lesson.fileId))
        ai.fault = null
        assertNull(bucket.inspect(lesson.fileId).ok().duplicateId)
        val saved = bucket.confirm(input).ok()
        assertEquals(saved, bucket.confirm(input).ok())
        assertNotNull(bucket.inspect(lesson.fileId).ok().duplicateId)
        assertEquals(8, bucket.search(lesson.courseId, "页框").ok().single().page)
        val t = planner.timeline(lesson.start, lesson.start + 1).ok().single()
        assertTrue(planner.timeline(lesson.start - 1, lesson.start).ok().isEmpty())
        val moved = planner.move(t.id, t.version, lesson.start + 1000).ok()
        assertEquals(t.dueAt, moved.dueAt)
        assertEquals(Reply.Fail(Code.CONFLICT), planner.move(t.id, t.version, lesson.start))
        assertFalse(canNotify(moved, t.version, evening, true, true, true, false, false))
        assertFalse(canNotify(moved, moved.version, evening, true, true, true, true, false))
    }

    @Test fun independentThenReview() = runBlocking {
        val first = start()
        val attempt = attempt(first, "5")
        val grade = assessment.submit(attempt).ok()
        assertEquals(.775, grade.mastery!!, 1e-8)
        assertEquals(grade, assessment.submit(attempt).ok())
        assertEquals(1, store.read()!!.records.size)
        sessions.pause(first.id).ok()
        assertEquals("5", sessions.resume(first.id).ok().draftAnswer)
        sessions.finish(first.id).ok()
        sessions.finish(first.id).ok()
        val s = store.read()!!
        assertEquals(D01.time("2026-12-15T20:10"), s.plannedAt)
        assertEquals(1, s.round)
        assertFalse(s.submitted)
        val second = start()
        assertNotEquals(first.itemId, second.itemId)
        assessment.submit(attempt(second, "7")).ok()
        sessions.finish(second.id).ok()
        assertEquals(1, store.read()!!.stage)
        assertFalse(store.read()!!.submitted)
    }

    @Test fun persistedHintOverridesInput() = runBlocking {
        val session = start()
        sessions.hint(session.id).ok()
        val grade = assessment.submit(attempt(session, "5")).ok()
        assertFalse(grade.eligible)
        assertNull(grade.mastery)
        assertTrue(grade.correct!!)
    }

    @Test fun wrongThenRetract() = runBlocking {
        val session = start()
        val r = assessment.submit(attempt(session, "2")).ok()
        assertEquals(.16923076923, r.mastery!!, 1e-8)
        assessment.retract(r.attemptId).ok()
        assertNull(store.read()!!.mastery)
    }

    @Test fun boundaries() {
        assertNull(activity(env.copy(minutes = 1), true))
        assertEquals(Mode.READ, activity(env.copy(minutes = 4), true))
        assertEquals(Mode.SELECT, activity(env, true))
        assertEquals(Mode.READ, activity(env, false))
        assertEquals(Mode.EXPLAIN, activity(ContextInput(15, true, false), true))
        assertNull(updateMastery(0.0, true, guess = 0.0))
        val grade = Grade("id", true, true, .775, "")
        for (i in 0..3) {
            assertEquals(minOf(i + 1, 3), nextStage(i, false, grade))
            assertEquals(i, nextStage(i, false, grade.copy(eligible = false)))
            assertEquals(0, nextStage(i, false, grade.copy(correct = false)))
        }
    }
}
