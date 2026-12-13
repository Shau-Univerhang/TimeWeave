package com.team.learning.feature.session

import com.team.learning.core.contract.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import com.team.learning.core.ui.Panel

@Composable
fun Practice(lesson: Lesson, session: Session, grade: Grade?, answer: (String) -> Unit,
             hint: () -> Unit, pause: (String) -> Unit, finish: (String) -> Unit, feedback: @Composable () -> Unit) {
    val question = lesson.questions.find { it.id == session.itemId }
    Panel("${lesson.course}  /  第 ${lesson.page} 页") {
        Text(lesson.text)
        if (question != null) {
            Text(question.prompt, style = MaterialTheme.typography.titleLarge)
            if (grade == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    question.options.forEach { option -> OutlinedButton({ answer(option) }) { Text(option) } }
                }
                if (session.hinted) Text(question.hint) else TextButton(onClick = hint) { Text("查看提示") }
            } else Text("你的选择  " + session.draftAnswer)
        }
    }
    feedback()
    var text by rememberSaveable(session.id) { mutableStateOf(session.explanation) }
    if (grade != null) OutlinedTextField(value = text, onValueChange = { text = it },
        label = { Text("补充解释 · 只记录，不评分") })
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { pause(text) }) { Text("暂停") }
        if (grade != null || question == null) Button({ finish(text) }) { Text("完成本次学习") }
    }
}
