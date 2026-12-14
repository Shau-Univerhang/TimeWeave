package com.team.learning.core.contract

import java.time.LocalDate

/** One-based page in the current course's single document. */
data class RecallPage(val courseId: Id, val source: Ref)
data class RecallPrompt(val page: RecallPage, val instruction: String)
enum class RecallPhase { WRITING, CHECKING }
data class RecallSession(val prompt: RecallPrompt, val answer: String = "",
                         val phase: RecallPhase = RecallPhase.WRITING)
enum class SelfRating { AGAIN, CLEAR }
data class RecallResult(val page: RecallPage, val rating: SelfRating)
data class RecallPlan(val result: RecallResult, val completed: LocalDate, val due: LocalDate)

fun interface PageSource {
    fun locate(courseId: Id, materialId: Id, page: Int, pageCount: Int): Reply<RecallPage>
}
fun interface RecallCoach {
    fun prompt(page: RecallPage): RecallPrompt
}
interface RecallSessions {
    fun start(prompt: RecallPrompt): RecallSession
    fun check(session: RecallSession): Reply<RecallSession>
}
fun interface SelfAssessment {
    fun rate(session: RecallSession, rating: SelfRating): Reply<RecallResult>
}
fun interface RecallPlanner {
    fun plan(result: RecallResult, today: LocalDate): RecallPlan
}
