package com.team.learning

import com.team.learning.core.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class AgendaTest {
    @Test fun rejectsEchoAndMissingQuestion() {
        val source = "Memory is a resource for storing information."
        assertNull(validQuestion("$source？", source))
        assertNull(validQuestion("这是一个答案", source))
        assertNull(validQuestion("有限自动机是数学模型？", "有限自动机是数学模型"))
        assertEquals("Memory 是什么资源？", validQuestion("Memory 是什么资源?", source))
    }

    private val monday = LocalDateTime.of(2026, 12, 14, 9, 55)
    private val now = monday.timestamp()
    private val day = monday.toLocalDate().toEpochDay()
    private val lecture = ClassTime("slot", "os", 1, 600, 700)
    private val work = Homework("hw", "a", 8, "第三章", monday.plusDays(1).timestamp(), now)
    private val docs = listOf(Material("a", "os", "chap3", "one"), Material("b", "os", "chap4", "two"))
    private val library = Library(docs = docs, work = listOf(work), classes = listOf(lecture))

    @Test fun noticeDoesNotGuessOrSilentlyChooseDeadline() {
        val text = "发布于2026-12-14 09:55，2026年12月18日 18：00截止。重复 2026/12/18 18:00"
        assertEquals(listOf(now, LocalDateTime.of(2026, 12, 18, 18, 0).timestamp()), notificationTimes(text))
        assertTrue(notificationTimes("明天 18:00 或 12月18日 17:00，2026-02-29 13:50").isEmpty())
        assertTrue(notificationTimes("2026-02-12 25:10").isEmpty())
    }
    private fun attempt(doc: String, n: Long, clear: Boolean = true) =
        Reflection(n.toString(), doc, 8, day - n, day, clear, 1, "term$n", "", false, "x",
            "x", true, seq = n)

    @Test fun classBoundaries() {
        assertNull(library.classes.conflict(monday.minusMinutes(10), 15))
        assertEquals(lecture, library.classes.conflict(monday, 15))
        assertNull(library.classes.conflict(monday.plusMinutes(105), 15))
        assertNull(library.classes.conflict(monday.plusDays(1), 15))
    }

    @Test fun scheduleProtectsClassesOtherWorkAndDeadline() {
        val first = monday.plusMinutes(105)
        val busy = library.copy(work = listOf(work.copy(planned = first.timestamp())))
        assertEquals(first.plusMinutes(15).timestamp(), busy.freeTime(monday, work.deadline))
        assertEquals(first.timestamp(), busy.freeTime(monday, work.deadline, "hw"))
        assertNull(busy.freeTime(monday, first.plusMinutes(14).timestamp(), "hw"))
        assertEquals(first.timestamp(), busy.copy(work = listOf(work.copy(submitted = true))).freeTime(monday, work.deadline))
    }

    @Test fun priorityAndMode() {
        val l = library.copy(history = listOf(attempt("b", 1, false)))
        fun choices(minutes: Int, paper: Boolean, drafts: Map<String, Int> = emptyMap()) =
            l.picks(now, minutes, paper, drafts, "b", emptyMap())
        assertEquals(listOf("a", "b"), choices(5, false).take(2).map { it.doc })
        assertEquals(Action.READ, choices(3, false).first().action)
        assertEquals(Action.RECALL, choices(15, false).first().action)
        assertEquals(Action.EXPLAIN, choices(15, true).first().action)
        val resumed = choices(5, false, mapOf("a" to 2))
        assertEquals(2, resumed.first().page)
        assertEquals(1, resumed.count { it.doc == "a" })
        assertEquals(Action.RESUME, resumed.first().action)
        assertEquals("b", l.copy(work = listOf(work.copy(submitted = true)))
            .picks(now, 5, false, emptyMap(), "a", emptyMap()).first().doc)
    }

    @Test fun latestPlanPerDocumentAndPage() {
        val state = library.copy(history = listOf(attempt("b", 3), attempt("a", 2), attempt("a", 1)))
        assertEquals(2, state.reviews.size)
        assertEquals(2L, state.reviews.first { it.doc == "a" }.seq)
        assertEquals(1, nextDays(false, state.history, day))
        assertEquals(3, nextDays(true, emptyList(), day))
        assertEquals(7, nextDays(true, listOf(attempt("a", 1)), day))
        assertEquals(3, nextDays(true, listOf(attempt("a", 1).copy(completed = day)), day))
        assertEquals(3, nextDays(true, listOf(attempt("a", 1, false)), day))
    }

    @Test fun masteryRequiresIndependentFirstAttempt() {
        val first = attempt("a", 1)
        val again = first.copy(seq = 2, correct = false)
        assertEquals(.775, listOf(again, first).estimate()!!, .00001)
        assertNull(listOf(first.copy(hinted = true), again).estimate())
        assertNull(listOf(first.copy(correct = null)).estimate())
        assertTrue(listOf(first, attempt("a", 2).copy(correct = false)).estimate()!! < .775)
    }

    @Test fun objectiveTermMustComeFromSource() {
        val original = "有限自动机是具有有限状态的数学模型"
        val term = termExercise(original)!!
        assertEquals("有限自动机", term.expected)
        assertEquals(original, term.reference)
        assertFalse(term.question.contains(term.expected!!))
        assertNull(termExercise("这个段落没有可以直接提取的定义词"))
        assertNull(termExercise("状态是一个状态的具体描述"))
    }
}
