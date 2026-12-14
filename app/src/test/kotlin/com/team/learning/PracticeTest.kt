package com.team.learning

import com.team.learning.core.contract.SelfRating.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PracticeTest {
    @Test fun quotePreservesSource() {
        val original = "有限自动机是具有有限状态的数学模型"
        val task = localExercise("标题\n$original。")!!
        assertEquals(original, task.reference)
        assertFalse(task.question.contains("数学模型"))
        assertNull(localExercise("3 / 30"))
    }

    @Test fun slideLineBreaksKeepWholeDefinition() {
        val sample = "p 抽象就是忽略无关的方面，以便更充分地\n关注相关的信息\np 另一条"
        assertEquals("抽象就是忽略无关的方面，以便更充分地关注相关的信息", keyPassage(sample))
        assertEquals("Critical thinking is a process", keyPassage("ØCritical thinking is a\nprocess"))
    }

    @Test fun nextReviewOnlyReplacesOnePage() {
        val date = LocalDate.of(2026, 12, 14)
        val first = decodeReviews(setOf("3|2026-12-15|AGAIN|1", "invalid"))
        val two = decodeReviews(first.updatePage(5, date, CLEAR))
        assertEquals(listOf(5, 3), two.map { it.page })
        val next = decodeReviews(two.updatePage(5, date.plusDays(3), AGAIN))
        assertEquals(listOf(3, 5), next.map { it.page })
        assertEquals(2, next.last().rounds)
    }
}
