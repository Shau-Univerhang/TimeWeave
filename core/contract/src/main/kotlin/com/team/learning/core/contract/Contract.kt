package com.team.learning.core.contract

typealias Id = String
sealed interface Reply<out T> {
    data class Ok<T>(val value: T) : Reply<T>
    data class Fail(val code: Code, val retryable: Boolean = false) : Reply<Nothing>
}
enum class Code { INVALID, NOT_FOUND, CONFLICT, NO_ACCESS, UNAVAILABLE,
    NO_SOURCE, NO_SLOT, STORAGE_FULL, TIMEOUT, CANCELLED }
data class Ref(val materialId: Id, val page: Int?, val startMs: Long?, val endMs: Long?)
data class Candidate(val text: String, val source: Ref, val confidence: Double?)
data class Draft(val id: Id, val times: List<Candidate>, val courses: List<Id>,
                 val duplicateId: Id?)
data class Confirm(val draftId: Id, val courseId: Id?, val title: String,
    val dueAt: Long?, val zone: String, val submission: String?, val reminderAt: Long?)
data class Saved(val materialId: Id, val assignmentId: Id?)
data class Task(val id: Id, val courseId: Id?, val skillIds: List<Id>,
    val plannedAt: Long?, val dueAt: Long?, val version: Long)
data class ContextInput(val minutes: Int, val paper: Boolean?, val speech: Boolean?)
enum class Mode { READ, SELECT, EXPLAIN, DISCUSS }
data class Offer(val id: Id, val taskId: Id, val skillId: Id, val ref: Ref,
    val mode: Mode, val itemId: Id?, val minutes: Int, val reasons: List<String>)
data class Attempt(val id: Id, val sessionId: Id, val itemId: Id,
    val answer: String?, val hinted: Boolean, val revealed: Boolean, val at: Long)
data class Grade(val attemptId: Id, val correct: Boolean?, val eligible: Boolean,
    val mastery: Double?, val reason: String)
enum class Feedback { TOO_HARD, TOO_EASY, WRONG_SCENE, WRONG_SOURCE }
interface Bucket {
    suspend fun inspect(localFileId: Id): Reply<Draft>
    suspend fun confirm(input: Confirm): Reply<Saved>
    suspend fun search(courseId: Id, query: String): Reply<List<Ref>>
}
interface Planner {
    suspend fun timeline(from: Long, until: Long): Reply<List<Task>>
    suspend fun move(taskId: Id, version: Long, at: Long): Reply<Task>
    suspend fun complete(taskId: Id, version: Long): Reply<Unit>
}
interface Coach {
    suspend fun suggest(taskId: Id?, env: ContextInput, exclude: Set<Id>): Reply<Offer>
    suspend fun feedback(offerId: Id, value: Feedback): Reply<Unit>
}
interface Assessment {
    suspend fun submit(input: Attempt): Reply<Grade>
    suspend fun retract(attemptId: Id): Reply<Unit>
}
