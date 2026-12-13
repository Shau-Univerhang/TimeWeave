package com.team.learning

import com.team.learning.core.contract.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.team.learning.testing.FixtureAi
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import java.util.UUID
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class UiState(val study: Study? = null, val loading: Boolean = true,
    val draft: Draft? = null, val fault: Code? = null, val message: String? = null)

@HiltViewModel
class LearningViewModel @Inject constructor(
    val lesson: Lesson, private val store: StudyStore, private val ai: FixtureAi,
    private val bucket: Bucket, private val planner: Planner, private val coach: Coach,
    private val sessions: Sessions, private val assessment: Assessment, private val clock: DemoClock
) : ViewModel() {
    private val ui = MutableStateFlow(UiState(fault = ai.fault))
    val state = ui.asStateFlow()
    init {
        viewModelScope.launch {
            store.changes.collect { study -> ui.update { it.copy(study = study, loading = false) } }
        }
    }

    private fun runAction(block: suspend () -> Reply<*>) {
        viewModelScope.launch {
            val result = block()
            val message = when ((result as? Reply.Fail)?.code) {
                null -> null
                Code.NO_SLOT -> "可用时间不足，或计划超出截止时间。"
                Code.NO_ACCESS -> "未获得读取权限。可以手动核对。"
                Code.TIMEOUT -> "处理超时，请重试或手动核对。"
                Code.NO_SOURCE -> "没有可用结果，请核对原文。"
                Code.CONFLICT -> "记录已更新，请重新选择。"
                else -> "当前操作不可用，请检查输入。"
            }
            ui.update { it.copy(message = message) }
        }
    }

    fun fault(code: Code?) {
        ai.fault = code
        ui.update { it.copy(fault = code, draft = null, message = null) }
    }

    fun inspect() = runAction {
        bucket.inspect(lesson.fileId).also { r -> ui.update { it.copy(draft = (r as? Reply.Ok)?.value) } }
    }

    fun confirm(due: Long) = runAction {
        bucket.confirm(Confirm(lesson.fileId, lesson.courseId, "第三章作业", due,
            lesson.zone, "课程平台", null)).also { if (it is Reply.Ok) ui.update { state -> state.copy(draft = null) } }
    }

    fun move(s: Study) = runAction { planner.move(s.taskId, s.version, s.plannedAt + 30 * 60_000L) }
    fun submitted(s: Study) = runAction { planner.complete(requireNotNull(s.assignmentId), s.version) }

    fun begin(env: ContextInput) = runAction {
        when (val r = coach.suggest(null, env, emptySet())) {
            is Reply.Fail -> r
            is Reply.Ok -> sessions.start(r.value)
        }
    }

    fun answer(s: Study, session: Session, answer: String) = runAction {
        assessment.submit(Attempt(UUID.randomUUID().toString(), session.id, requireNotNull(session.itemId),
            answer, session.hinted, session.revealed, s.plannedAt))
    }

    fun pause(id: Id, text: String) = runAction {
        when (val r = sessions.explain(id, text)) {
            is Reply.Fail -> r
            is Reply.Ok -> sessions.pause(id)
        }
    }
    fun resume(id: Id) = runAction { sessions.resume(id) }
    fun hint(id: Id) = runAction { sessions.hint(id) }
    fun finish(s: Study, session: Session, explanation: String) = runAction {
        clock.evening(s.plannedAt)
        when (val r = sessions.explain(session.id, explanation)) {
            is Reply.Fail -> r
            is Reply.Ok -> sessions.finish(session.id)
        }
    }
    fun reset() = runAction {
        store.reset()
        fault(null)
        Reply.Ok(Unit)
    }
}
