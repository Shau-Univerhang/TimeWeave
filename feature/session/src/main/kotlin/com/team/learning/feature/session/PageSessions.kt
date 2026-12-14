package com.team.learning.feature.session

import com.team.learning.core.contract.*

object PageSessions : RecallSessions {
    override fun start(prompt: RecallPrompt) = RecallSession(prompt)

    override fun check(session: RecallSession): Reply<RecallSession> = when {
        session.phase != RecallPhase.WRITING -> Reply.Fail(Code.CONFLICT)
        session.answer.isBlank() -> Reply.Fail(Code.INVALID)
        else -> Reply.Ok(session.copy(answer = session.answer.trim(), phase = RecallPhase.CHECKING))
    }
}
