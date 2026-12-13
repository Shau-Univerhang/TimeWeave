package com.team.learning.feature.assessment

import com.team.learning.core.contract.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.team.learning.core.ui.Panel
import kotlin.math.roundToInt

@Composable
fun GradePanel(grade: Grade, hint: String?) {
    Panel(when (grade.correct) { true -> "回答正确"; false -> "再看一下对应关系"; null -> "待复核" }) {
        if (grade.correct == false && hint != null) Text(hint)
        Text(grade.reason)
        grade.mastery?.let { Text("掌握估计  ${(it * 1000).roundToInt() / 10.0}%  ·  演示参数") }
    }
}
