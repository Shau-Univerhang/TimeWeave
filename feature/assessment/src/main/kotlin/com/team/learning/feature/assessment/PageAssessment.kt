package com.team.learning.feature.assessment

import com.team.learning.core.contract.*

object PageAssessment : SelfAssessment {
    override fun rate(session: RecallSession, rating: SelfRating): Reply<RecallResult> = when {
        session.phase != RecallPhase.CHECKING -> Reply.Fail(Code.CONFLICT)
        session.answer.isBlank() -> Reply.Fail(Code.INVALID)
        else -> Reply.Ok(RecallResult(session.prompt.page, rating))
    }
}
