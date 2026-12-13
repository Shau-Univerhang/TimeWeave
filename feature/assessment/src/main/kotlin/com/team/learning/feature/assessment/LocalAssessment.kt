package com.team.learning.feature.assessment

import com.team.learning.core.contract.*
fun updateMastery(p: Double, correct: Boolean, guess: Double = .2, slip: Double = .1,
                  learn: Double = .1): Double? {
    if (listOf(p, guess, slip, learn).any { it !in 0.0..1.0 }) return null
    val a = p * (if (correct) 1 - slip else slip)
    val b = (1 - p) * (if (correct) guess else 1 - guess)
    if (a + b == 0.0) return null
    val q = a / (a + b)
    return q + (1 - q) * learn
}

class LocalAssessment(private val store: StudyStore, private val keys: AnswerKey) : Assessment {
    override suspend fun submit(input: Attempt): Reply<Grade> = store.edit { s ->
        if (s == null) return@edit null to Reply.Fail(Code.NOT_FOUND)
        s.records.find { it.attempt.id == input.id }?.let {
            return@edit if (it.attempt.sessionId == input.sessionId && it.attempt.itemId == input.itemId && !it.revoked)
                s to Reply.Ok(it.grade) else s to Reply.Fail(Code.CONFLICT)
        }
        val session = s.session
        if (session == null || session.id != input.sessionId || session.itemId != input.itemId ||
            session.state != SessionState.ACTIVE || s.lastGrade != null) return@edit s to Reply.Fail(Code.CONFLICT)
        val attempt = input.copy(hinted = session.hinted || input.hinted, revealed = session.revealed || input.revealed)
        val first = s.records.none { it.attempt.itemId == input.itemId }
        val key = keys.verifiedAnswer(input.itemId)
        val correct = if (key == null || input.answer.isNullOrBlank()) null else input.answer == key
        val eligible = first && !attempt.hinted && !attempt.revealed && correct != null
        val p = if (eligible) updateMastery(s.mastery ?: .4, correct!!) else s.mastery
        val reason = when {
            correct == null -> "待复核，未更新掌握估计"
            !first -> "重复作答，未更新掌握估计"
            attempt.hinted || attempt.revealed -> "使用过提示或揭晓，未更新掌握估计"
            p == null -> "参数异常，待复核"
            else -> "首次独立作答，已更新掌握估计"
        }
        val grade = Grade(input.id, correct, eligible && p != null, p, reason)
        s.copy(session = session.copy(step = Step.EXPLAIN, draftAnswer = input.answer),
            records = s.records + Record(attempt, grade)) to Reply.Ok(grade)
    }

    override suspend fun retract(attemptId: Id): Reply<Unit> = store.edit { s ->
        if (s == null || s.records.none { it.attempt.id == attemptId }) return@edit s to Reply.Fail(Code.NOT_FOUND)
        var p: Double? = null
        val records = s.records.map { r ->
            if (r.revoked || r.attempt.id == attemptId) r.copy(revoked = true)
            else {
                if (r.grade.eligible) p = updateMastery(p ?: .4, r.grade.correct!!)
                r.copy(grade = r.grade.copy(mastery = p))
            }
        }
        s.copy(records = records) to Reply.Ok(Unit)
    }
}
