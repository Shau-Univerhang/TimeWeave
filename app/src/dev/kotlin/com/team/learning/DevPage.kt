package com.team.learning

import com.team.learning.core.contract.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.team.learning.core.ui.*
import com.team.learning.feature.assessment.GradePanel
import com.team.learning.feature.bucket.Materials
import com.team.learning.feature.coach.Options
import com.team.learning.feature.planner.Plan
import com.team.learning.feature.session.Practice

@Composable
fun FlavorPage(name: String, model: LearningViewModel, go: (String) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val s = state.study
    val lesson = model.lesson
    Text("D01   /   模拟数据   ·   上海时间", color = Color(0xFF855513))
    if (state.loading) { CircularProgressIndicator(); return }
    state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    when {
        name == "设置" -> {
            Panel("模拟识别状态") {
                listOf(null to "正常", Code.NO_SOURCE to "无结果", Code.NO_ACCESS to "权限不足",
                    Code.TIMEOUT to "处理超时").forEach { (code, label) ->
                    FilterChip(state.fault == code, { model.fault(code) }, label = { Text(label) })
                }
                Text("只处理内置通知。云端、推送和自动提醒均未启用。")
            }
            var dialog by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { dialog = true }) { Text("重置样例") }
            if (dialog) AlertDialog(onDismissRequest = { dialog = false }, title = { Text("重置 D01？") },
                text = { Text("清空本机样例的计划、作答和进度。") },
                confirmButton = { TextButton({ model.reset(); dialog = false }) { Text("清空") } },
                dismissButton = { TextButton({ dialog = false }) { Text("取消") } })
        }
        name == "资料" -> {
            Materials(lesson, s, state.draft, model::inspect, model::confirm)
            if (s != null) Button({ go("计划") }) { Text("查看计划") }
        }
        s == null -> {
            Panel("操作系统  /  第三章", true) {
                Text("从一条作业通知开始", style = MaterialTheme.typography.headlineSmall)
                Text("核对截止时间，关联第 8 页课件，再用五分钟练习页表查找。")
                FilledTonalButton({ go("资料") }) { Text("打开样例资料") }
            }
        }
        name == "计划" -> Plan(s, lesson, { model.move(s) }, { model.submitted(s) })
        name == "今天" -> {
            Panel("操作系统    /    页表查找", true) {
                Text(if (s.round == 0) "初学" else "复习 · 第 ${s.round} 轮", style = MaterialTheme.typography.headlineSmall)
                Text(dateTime(s.plannedAt, lesson.zone))
                FilledTonalButton({ go("学习") }) { Text("现在学") }
            }
            Panel(s.title) {
                Text(if (s.submitted) "已确认提交" else "待提交  ·  练习完成后仍需单独提交作业")
                s.dueAt?.let { Text("截止  " + dateTime(it, lesson.zone)) }
                TextButton({ go("计划") }) { Text("管理计划") }
            }
        }
        else -> {
            val session = s.session
            val grade = s.lastGrade
            val question = lesson.questions.find { it.id == session?.itemId }
            when (session?.state) {
                SessionState.PAUSED -> Panel("已暂停  ·  第 ${lesson.page} 页") {
                    Text(session.draftAnswer?.let { "上次选择  $it" } ?: "从上次位置继续")
                    Button({ model.resume(session.id) }) { Text("继续学习") }
                }
                SessionState.ACTIVE -> Practice(lesson, session, grade, { model.answer(s, session, it) },
                    { model.hint(session.id) }, { model.pause(session.id, it) },
                    { model.finish(s, session, it) }) {
                    if (grade != null) GradePanel(grade, question?.hint)
                }
                else -> {
                    if (grade != null) {
                        GradePanel(grade, question?.hint)
                        Text("下次复习  " + dateTime(s.plannedAt, lesson.zone))
                    }
                    if (lesson.questions.all { q -> s.records.any { it.attempt.itemId == q.id } })
                        Panel("两道样例题已完成") { Text(lesson.text); Text("可在设置中重置样例。") }
                    else Options(model::begin)
                }
            }
        }
    }
}
