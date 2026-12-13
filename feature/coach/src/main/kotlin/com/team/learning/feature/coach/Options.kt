package com.team.learning.feature.coach

import com.team.learning.core.contract.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.team.learning.core.ui.Panel

@Composable
fun Options(begin: (ContextInput) -> Unit) {
    var minutes by rememberSaveable { mutableIntStateOf(5) }
    var paper by rememberSaveable { mutableStateOf(false) }
    val env = ContextInput(minutes, paper, false)
    Panel("这次有多少时间？") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(3, 5, 15).forEach { n ->
                FilterChip(minutes == n, { minutes = n }, label = { Text("$n 分钟") })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(paper, { paper = it })
            Text("方便书写或打字")
        }
        Text(when (activity(env, true)) {
            Mode.READ -> "时间较短，回看课件原页。"
            Mode.EXPLAIN -> "选出答案，再用自己的话解释。"
            else -> "静音点选，不需要纸笔。"
        })
        Button(onClick = { begin(env) }) { Text("开始学习") }
    }
}
