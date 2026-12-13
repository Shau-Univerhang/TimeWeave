package com.team.learning.feature.bucket

import com.team.learning.core.contract.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.team.learning.core.ui.*
import java.time.*

@Composable
fun Materials(lesson: Lesson, study: Study?, draft: Draft?, inspect: () -> Unit, confirm: (Long) -> Unit) {
    Panel("课程通知 · 模拟识别") {
        Text(lesson.notice)
        Text("2026 年 12 月 14 日发布   ·   上海时间")
        if (study == null) {
            Button(onClick = inspect) { Text("识别样例通知") }
            if (draft != null) Text("候选时间  " + draft.times.joinToString { it.text })
            var time by rememberSaveable { mutableStateOf("") }
            LaunchedEffect(draft) {
                if (draft != null && time.isBlank()) time = Instant.ofEpochMilli(lesson.due)
                    .atZone(ZoneId.of(lesson.zone)).toLocalDateTime().toString().replace('T', ' ')
            }
            val due = runCatching {
                LocalDateTime.parse(time.trim().replace(' ', 'T')).atZone(ZoneId.of(lesson.zone)).toInstant().toEpochMilli()
            }.getOrNull()
            OutlinedTextField(value = time, onValueChange = { time = it }, singleLine = true,
                label = { Text("核对或手填截止时间") }, placeholder = { Text("2026-12-18 18:00") })
            Text("仅保存在本机，卸载可能丢失记录。")
            Button(onClick = { due?.let(confirm) }, enabled = due != null && due > lesson.start) {
                Text("确认并加入计划")
            }
        } else Text("已归档  ·  " + study.title)
    }
    Panel(lesson.course + "  /  第 ${lesson.page} 页") { Text(lesson.text) }
}
