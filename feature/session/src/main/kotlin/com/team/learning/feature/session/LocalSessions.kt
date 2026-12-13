package com.team.learning.feature.session

import com.team.learning.core.contract.*
import java.util.UUID

class LocalSessions(
    private val store: StudyStore,
    private val clock: StudyClock,
    private val planNext: (Study, Long) -> Study
) : Sessions {
    override suspend fun start(offer: Offer): Reply<Session> = store.edit { s ->
        val previous = s?.session
        when {
            s == null || offer.taskId != s.taskId -> s to Reply.Fail(Code.NOT_FOUND)
            previous != null && previous.state != SessionState.FINISHED -> s to Reply.Fail(Code.CONFLICT)
            else -> {
                val session = Session(UUID.randomUUID().toString(), offer.id, offer.itemId, offer.mode,
                    step = if (offer.itemId == null) Step.VIEW else Step.ANSWER)
                s.copy(session = session) to Reply.Ok(session)
            }
        }
    }

    private suspend fun change(id: Id, from: SessionState = SessionState.ACTIVE,
                               update: (Session) -> Session): Reply<Session> = store.edit { s ->
        val session = s?.session
        if (session == null || session.id != id || session.state != from) s to Reply.Fail(Code.CONFLICT)
        else update(session).let { s.copy(session = it) to Reply.Ok(it) }
    }

    override suspend fun pause(sessionId: Id) = change(sessionId) { it.copy(state = SessionState.PAUSED) }
    override suspend fun resume(sessionId: Id) = change(sessionId, SessionState.PAUSED) { it.copy(state = SessionState.ACTIVE) }
    override suspend fun hint(sessionId: Id) = change(sessionId) { it.copy(hinted = true) }
    override suspend fun explain(sessionId: Id, text: String) = change(sessionId) { it.copy(explanation = text) }

    override suspend fun finish(sessionId: Id): Reply<Unit> = store.edit { s ->
        val session = s?.session
        when {
            session == null || session.id != sessionId -> s to Reply.Fail(Code.NOT_FOUND)
            session.state == SessionState.FINISHED -> s to Reply.Ok(Unit)
            session.state != SessionState.ACTIVE -> s to Reply.Fail(Code.CONFLICT)
            else -> planNext(s.copy(session = session.copy(state = SessionState.FINISHED,
                step = Step.REVIEW)), clock.now()) to Reply.Ok(Unit)
        }
    }
}
