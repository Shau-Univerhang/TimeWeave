package com.team.learning

import com.team.learning.core.contract.*
import com.team.learning.feature.assessment.PageAssessment
import com.team.learning.feature.bucket.DocumentPages
import com.team.learning.feature.coach.PageCoach
import com.team.learning.feature.planner.PagePlanner
import com.team.learning.feature.session.PageSessions
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PageRecallTest {
    private val source: PageSource = DocumentPages
    private val coach: RecallCoach = PageCoach
    private val sessions: RecallSessions = PageSessions
    private val assessment: SelfAssessment = PageAssessment
    private val planner: RecallPlanner = PagePlanner
    private fun <T> Reply<T>.ok(): T = (this as Reply.Ok).value
    private val page = source.locate("course", "doc", 3, 30).ok()
    private val draft = sessions.start(coach.prompt(page))

    @Test fun reviewKeepsSourceAcrossRounds() {
        val checked = sessions.check(draft.copy(answer = "  first idea  ")).ok()
        assertEquals("first idea", checked.answer)
        val day = LocalDate.of(2026, 12, 31)
        val plan = planner.plan(assessment.rate(checked, SelfRating.AGAIN).ok(), day)
        assertEquals(LocalDate.of(2027, 1, 1), plan.due)
        val next = sessions.start(coach.prompt(plan.result.page))
        assertEquals(Ref("doc", 3, null, null), next.prompt.page.source)
        assertEquals("course", next.prompt.page.courseId)
        assertEquals("", next.answer)
        val second = sessions.check(next.copy(answer = "new answer")).ok()
        val clear = planner.plan(assessment.rate(second, SelfRating.CLEAR).ok(), plan.due)
        assertEquals(LocalDate.of(2027, 1, 4), clear.due)
    }

    @Test fun rejectUnverifiedInput() {
        assertEquals(Reply.Fail(Code.NO_SOURCE), source.locate("c", "m", 0, 30))
        assertEquals(Reply.Fail(Code.NO_SOURCE), source.locate("c", "m", 31, 30))
        assertEquals(Reply.Fail(Code.INVALID), source.locate("", "m", 1, 1))
        assertEquals(Reply.Fail(Code.INVALID), sessions.check(draft.copy(answer = " ")))
        assertEquals(Reply.Fail(Code.CONFLICT), assessment.rate(draft, SelfRating.CLEAR))
        val checked = sessions.check(draft.copy(answer = "x")).ok()
        assertEquals(Reply.Fail(Code.CONFLICT), sessions.check(checked))
    }
}
