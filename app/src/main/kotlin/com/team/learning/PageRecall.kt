package com.team.learning

import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.team.learning.core.contract.*
import com.team.learning.core.ui.Panel
import com.team.learning.feature.assessment.PageAssessment
import com.team.learning.feature.bucket.DocumentPages
import com.team.learning.feature.coach.PageCoach
import com.team.learning.feature.planner.PagePlanner
import com.team.learning.feature.session.PageSessions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate

internal fun SharedPreferences.Editor.removeExercise(id: Id, page: Int) =
    remove("task:$id:$page").remove("basis:$id:$page").remove("ai:$id:$page")

private fun SharedPreferences.Editor.clearDraft(id: Id) =
    remove("draftPage$id").remove("answer$id").remove("checking$id")
        .remove("question$id").remove("quote$id").remove("model$id")

internal fun SharedPreferences.Editor.clearRecall(id: Id) =
    clearDraft(id).remove("reviewPage$id").remove("rating$id").remove("due$id").remove("reviews$id")

@Composable
private fun PracticeActions(page: Int, text: String, start: (Exercise?) -> Unit) {
    val exercise = remember(text) { localExercise(text) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val model = desktopModel
    val source = remember(text) { keyPassage(text) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(enabled = !busy, onClick = { start(exercise) }) {
            Text(if (exercise != null) "原文填空" else "回忆第 $page 页")
        }
        if (model != null && source.isNotBlank()) OutlinedButton(enabled = !busy, onClick = { confirm = true }) {
            Text(if (busy) "出题中…" else "本地 AI 出题")
        }
    }
    if (text.isBlank()) Text("此页未提取到文字，可看图后自主回忆。文字提取需 Android 15 及以上的文本 PDF。",
        style = MaterialTheme.typography.bodySmall)
    if (error) Text("出题未成功。请检查电脑上的 Qwen 服务和 ADB 转发，或直接自主回忆。")
    if (exercise != null) TextButton(enabled = !busy, onClick = { start(null) }) { Text("自由回忆第 $page 页") }
    if (confirm && model != null) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("用电脑上的模型出题？") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("仅发送以下摘录到本机端口 18765。请确认 ADB 已连接可信电脑。")
                Text(source, Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()),
                    color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = { TextButton(onClick = {
            confirm = false
            busy = true
            error = false
            scope.launch {
                try {
                    start(Exercise(model.ask(source), source, true))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    error = true
                } finally {
                    busy = false
                }
            }
        }) { Text("发送摘录并出题") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } })
}

@Composable
internal fun PageRecall(id: Id, uri: Uri, today: LocalDate) {
    val prefs = LocalContext.current.store()
    fun restore(page: Int): RecallSession? {
        if (page < 1) return null
        return PageSessions.start(PageCoach.prompt(RecallPage(id, Ref(id, page, null, null))))
    }
    var session by remember(id) {
        val phase = if (prefs.getBoolean("checking$id", false)) RecallPhase.CHECKING else RecallPhase.WRITING
        mutableStateOf(restore(prefs.getInt("draftPage$id", 0))?.copy(
            answer = prefs.getString("answer$id", "").orEmpty(), phase = phase))
    }
    var queue by remember(id) { mutableStateOf(prefs.reviews(id)) }
    var expanded by remember(id) { mutableStateOf(false) }
    fun save(next: RecallSession?, exercise: Exercise? = null) {
        val edit = prefs.edit()
        if (next == null) edit.clearDraft(id)
        else {
            if (session == null) edit.clearDraft(id).putString("question$id", exercise?.question)
                .putString("quote$id", exercise?.reference).putBoolean("model$id", exercise?.model == true)
            edit.putInt("draftPage$id", next.prompt.page.source.page!!)
                .putString("answer$id", next.answer).putBoolean("checking$id", next.phase == RecallPhase.CHECKING)
        }
        edit.apply()
        session = next
    }
    val active = session
    if (active == null) {
        if (queue.isNotEmpty()) {
            val due = queue.count { it.due <= today }
            Panel(if (due > 0) "今天待复习 · $due 页" else "下次复习 · ${queue.first().due}") {
                for (entry in queue.take(if (expanded) queue.size else 1)) {
                    val label = if (entry.rating == SelfRating.AGAIN) "还需练习" else "能讲清楚"
                    Text("第 ${entry.page} 页  ·  $label  ·  第 ${entry.rounds} 次自评")
                    FilledTonalButton(onClick = {
                        val key = "$id:${entry.page}"
                        val exercise = prefs.getString("task:$key", null)?.let {
                            Exercise(it, prefs.getString("basis:$key", "").orEmpty(), prefs.getBoolean("ai:$key", false))
                        }
                        save(restore(entry.page), exercise)
                    }) {
                        Text("${entry.due}    再次回忆第 ${entry.page} 页")
                    }
                }
                if (queue.size > 1) TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "收起" else "全部复习计划 · ${queue.size} 页")
                }
            }
        }
        OutlinePreview(id, uri) { page, count, text ->
            key(page) {
                PracticeActions(page, text) { exercise ->
                    val source = DocumentPages.locate(id, id, page, count)
                    if (source is Reply.Ok) save(PageSessions.start(PageCoach.prompt(source.value)), exercise)
                }
            }
        }
        return
    }
    val page = active.prompt.page.source.page!!
    val question = prefs.getString("question$id", null) ?: active.prompt.instruction
    val ai = prefs.getBoolean("model$id", false)
    if (active.phase == RecallPhase.WRITING) {
        Panel(if (ai) "第 $page 页 · AI 练习" else "第 $page 页 · 自主练习") {
            Text(question, style = MaterialTheme.typography.titleLarge)
            if (ai) Text("问题由本地模型生成，请对照课件核实。")
            OutlinedTextField(active.answer, { save(active.copy(answer = it.take(1000))) },
                label = { Text("我的回答") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Button(enabled = active.answer.isNotBlank(), onClick = {
                val checked = PageSessions.check(active)
                if (checked is Reply.Ok) save(checked.value)
            }) { Text("对照原页") }
            Text("已保留草稿，随时可以回来。", style = MaterialTheme.typography.bodySmall)
        }
    } else {
        Panel("第 $page 页 · 对照复盘") {
            Text(question)
            Text("我的回答", style = MaterialTheme.typography.labelLarge)
            Text(active.answer)
            prefs.getString("quote$id", null)?.takeIf { it.isNotBlank() }?.let {
                Text("出题时的原句", style = MaterialTheme.typography.labelLarge)
                Text(it, color = MaterialTheme.colorScheme.primary)
            }
        }
        OutlinePreview(id, uri, fixedPage = page) { _, _, _ ->
            Text("对照原页，你能讲清楚这个知识点吗？")
            fun finish(rating: SelfRating) {
                val result = PageAssessment.rate(active, rating)
                if (result !is Reply.Ok) return
                val plan = PagePlanner.plan(result.value, LocalDate.now())
                val next = queue.updatePage(page, plan.due, rating)
                val quote = prefs.getString("quote$id", null)
                prefs.edit().clearDraft(id).remove("reviewPage$id").remove("rating$id").remove("due$id")
                    .putStringSet("reviews$id", next).putString("task:$id:$page", question)
                    .putString("basis:$id:$page", quote).putBoolean("ai:$id:$page", ai).apply()
                queue = decodeReviews(next)
                session = null
            }
            Button(onClick = { finish(SelfRating.AGAIN) }) { Text("还需练习 · 明天再来") }
            OutlinedButton(onClick = { finish(SelfRating.CLEAR) }) { Text("能讲清楚 · 三天后") }
        }
    }
    TextButton(onClick = { save(null) }) { Text("放弃本次练习并清除草稿") }
}
