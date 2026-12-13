package com.team.learning.feature.planner

import com.team.learning.core.contract.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import com.team.learning.core.ui.*

@Composable
fun Plan(s: Study, lesson: Lesson, move: () -> Unit, submit: () -> Unit) {
    Panel(if (s.round == 0) "初学" else "第 ${s.round} 次复习") {
        Text(dateTime(s.plannedAt, lesson.zone), style = MaterialTheme.typography.titleLarge)
        Text(if (s.round == 0) "已关联第三章课件" else "复习档位 ${s.stage}  ·  改期不会改变档位")
        OutlinedButton(onClick = move) { Text("推迟 30 分钟") }
    }
    Panel(s.title) {
        s.dueAt?.let { Text("截止  " + dateTime(it, lesson.zone)) }
        if (s.submitted) Text("已确认提交")
        else if (s.assignmentId != null) Button(onClick = submit) { Text("我已提交作业") }
    }
}
