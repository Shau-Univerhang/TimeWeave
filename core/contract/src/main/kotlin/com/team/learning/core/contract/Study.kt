package com.team.learning.core.contract

import kotlinx.coroutines.flow.Flow

// M0 单课程联调夹具。题目答案只通过 AnswerKey 交给评估，不放入 UI 状态。
data class Question(val id: Id, val prompt: String, val options: List<String>, val hint: String)
data class Lesson(
    val courseId: Id, val course: String, val fileId: Id, val notice: String,
    val materialId: Id, val page: Int, val text: String, val skillId: Id,
    val zone: String, val start: Long, val due: Long, val questions: List<Question>
)
fun interface AnswerKey { fun verifiedAnswer(itemId: Id): String? }
fun interface StudyClock { fun now(): Long }

enum class Step { VIEW, ANSWER, EXPLAIN, REVIEW }
enum class SessionState { CREATED, ACTIVE, PAUSED, FINISHED }
data class Session(
    val id: Id, val offerId: Id, val itemId: Id?, val mode: Mode,
    val state: SessionState = SessionState.ACTIVE, val step: Step = Step.VIEW,
    val hinted: Boolean = false, val revealed: Boolean = false,
    val draftAnswer: String? = null, val explanation: String = ""
)

data class Record(val attempt: Attempt, val grade: Grade, val revoked: Boolean = false)

// M0 仅在 dev 的独立数据库使用。正式多课程数据模型按设计书 §4 逐表演进。
data class Study(
    val title: String, val dueAt: Long?, val plannedAt: Long, val assignmentId: Id?,
    val taskId: Id, val version: Long = 1, val submitted: Boolean = false,
    val stage: Int = 0, val round: Int = 0, val session: Session? = null,
    val records: List<Record> = emptyList()
) {
    val mastery get() = records.lastOrNull { !it.revoked && it.grade.eligible }?.grade?.mastery
    val lastGrade get() = records.lastOrNull { !it.revoked && it.attempt.sessionId == session?.id }?.grade
}

interface StudyStore {
    val changes: Flow<Study?>
    suspend fun read(): Study?
    // 在一个事务内读、运算、写回。Fail 不修改数据。
    suspend fun <T> edit(change: (Study?) -> Pair<Study?, Reply<T>>): Reply<T>
    suspend fun reset()
}

interface Sessions {
    suspend fun start(offer: Offer): Reply<Session>
    suspend fun pause(sessionId: Id): Reply<Session>
    suspend fun resume(sessionId: Id): Reply<Session>
    suspend fun hint(sessionId: Id): Reply<Session>
    suspend fun explain(sessionId: Id, text: String): Reply<Session>
    suspend fun finish(sessionId: Id): Reply<Unit>
}

sealed interface Event {
    data class MaterialConfirmed(val materialId: Id, val version: Long) : Event
    data class TaskChanged(val taskId: Id, val version: Long) : Event
    data class AttemptRecorded(val attemptId: Id, val seq: Long) : Event
    data class SessionFinished(val sessionId: Id, val version: Long) : Event
    data class FeedbackChanged(val offerId: Id, val version: Long) : Event
    data class SkillRebuilt(val skillId: Id, val version: Long) : Event
}
