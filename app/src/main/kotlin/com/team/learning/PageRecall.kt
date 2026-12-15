package com.team.learning

import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.team.learning.core.contract.*
import com.team.learning.core.ui.Panel
import com.team.learning.feature.assessment.PageAssessment
import com.team.learning.feature.bucket.DocumentPages
import com.team.learning.feature.coach.PageCoach
import com.team.learning.core.data.*
import com.team.learning.feature.session.PageSessions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate

internal fun SharedPreferences.Editor.removeExercise(id: Id, page: Int) =
    remove("task:$id:$page").remove("basis:$id:$page").remove("ai:$id:$page")

private fun SharedPreferences.Editor.clearDraft(id: Id) =
    remove("draftPage$id").remove("answer$id").remove("checking$id")
        .remove("question$id").remove("quote$id").remove("model$id").remove("expected$id").remove("hint$id").remove("token$id")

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
    if (error) Text("模型未返回合适的问题，或连接失败。可用原文练习或自主回忆。")
    termExercise(text)?.let { term ->
        OutlinedButton(enabled = !busy, onClick = { start(term) }) { Text("原词小测 · 自动核对") }
    }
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
internal fun PageRecall(doc: Material, data: Library, model: LibraryModel, today: LocalDate,
                        target: Int, action: Action?, consumed: () -> Unit, plan: (Int) -> Unit, home: () -> Unit) {
    val id = doc.id
    val uri = Uri.parse(doc.uri)
    val prefs = LocalContext.current.store()
    val saving by model.saving.collectAsState()
    fun restore(page: Int): RecallSession? {
        if (page < 1) return null
        return PageSessions.start(PageCoach.prompt(RecallPage(doc.course, Ref(id, page, null, null))))
    }
    var session by remember(id) {
        val phase = if (prefs.getBoolean("checking$id", false)) RecallPhase.CHECKING else RecallPhase.WRITING
        mutableStateOf(restore(prefs.getInt("draftPage$id", 0))?.copy(
            answer = prefs.getString("answer$id", "").orEmpty(), phase = phase))
    }
    var hinted by remember { mutableStateOf(prefs.getBoolean("hint$id", false)) }
    var report by remember { mutableStateOf("") }
    fun save(next: RecallSession?, exercise: Exercise? = null) {
        val edit = prefs.edit()
        if (next == null) edit.clearDraft(id)
        else {
            if (session == null) {
                hinted = false
                report = ""
                edit.clearDraft(id).putString("question$id", exercise?.question)
                    .putString("quote$id", exercise?.reference).putBoolean("model$id", exercise?.model == true)
                    .putString("expected$id", exercise?.expected).putString("token$id", newId())
            }
            edit.putInt("draftPage$id", next.prompt.page.source.page!!)
                .putString("answer$id", next.answer).putBoolean("checking$id", next.phase == RecallPhase.CHECKING)
        }
        edit.apply()
        session = next
    }
    val active = session
    val reviews = data.reviews.filter { it.doc == id }
    fun repeatPage(r: Reflection) = save(restore(r.page), r.question?.let {
        Exercise(it, r.quote.orEmpty(), r.model, r.expected)
    })
    if (active == null) {
        if (report.isNotEmpty()) Panel("已记入学习足迹", true) {
            Text(report)
            FilledTonalButton(onClick = home) { Text("回到今天") }
        }
        OutlinePreview(id, uri, initialPage = target) { page, count, text ->
            key(page) {
                val last = reviews.find { it.page == page }
                if (target == page && action == Action.READ && last == null) {
                    FilledTonalButton(onClick = {
                        val day = LocalDate.now().toEpochDay()
                        val read = if (prefs.getLong("readDay:$id", -1) == day)
                            prefs.getStringSet("readPages:$id", null).orEmpty() else emptySet()
                        prefs.edit().putLong("readDay:$id", day)
                            .putStringSet("readPages:$id", read + page.toString()).apply()
                        home()
                    }) { Text("今天读过了，看看下一条") }
                    Text("仅记录阅读，不影响作业和掌握度。", style = MaterialTheme.typography.bodySmall)
                }
                if (target == page && action == Action.RECALL) {
                    LaunchedEffect(id, page) {
                        if (last != null) repeatPage(last)
                        else save(restore(page), localExercise(text))
                        consumed()
                    }
                }
                if (target == page && action == Action.EXPLAIN) {
                    FilledTonalButton(onClick = {
                        save(restore(page), Exercise("解释第 $page 页的关键步骤，并举一个新例子。", keyPassage(text)))
                    }) { Text("开始解释练习") }
                }
                if (last != null) {
                    Text("第 $page 页 · 第 ${last.rounds} 次自评后安排在 ${LocalDate.ofEpochDay(last.due)} 复查")
                    OutlinedButton(onClick = { repeatPage(last) }) { Text("再次回忆第 $page 页") }
                }
                PracticeActions(page, text) { exercise ->
                    val source = DocumentPages.locate(doc.course, id, page, count)
                    if (source is Reply.Ok) save(PageSessions.start(PageCoach.prompt(source.value)), exercise)
                }
                TextButton(onClick = { plan(page) }) { Text("关联本页添加作业") }
                val note = data.notes.find { it.doc == id && it.page == page }
                var writing by rememberSaveable { mutableStateOf(false) }
                var body by rememberSaveable { mutableStateOf(note?.body.orEmpty()) }
                if (writing) {
                    OutlinedTextField(body, { body = it.take(3000) }, minLines = 2,
                        modifier = Modifier.fillMaxWidth(), label = { Text("第 $page 页笔记") })
                    Button(enabled = !saving, onClick = {
                        val value = body.trim()
                        model.change({ writing = false }) {
                            if (value.isNotEmpty()) save(PageNote(id, page, value))
                            else if (note != null) remove(note)
                        }
                    }) { Text(if (body.isBlank() && note != null) "删除笔记" else "保存笔记") }
                } else {
                    note?.let { Text(it.body) }
                    TextButton(onClick = { writing = true }) { Text(if (note == null) "写页笔记" else "编辑笔记") }
                }
            }
        }
        return
    }
    val page = active.prompt.page.source.page!!
    val question = prefs.getString("question$id", null) ?: active.prompt.instruction
    val ai = prefs.getBoolean("model$id", false)
    val expected = prefs.getString("expected$id", null)
    val quote = prefs.getString("quote$id", null)
    val token = remember(active.prompt) { prefs.getString("token$id", null) ?: newId() }
    if (target > 0 && target != page) Text("本资料有第 $page 页的草稿，完成或放弃后可前往第 $target 页。")
    if (active.phase == RecallPhase.WRITING) {
        Panel(if (ai) "第 $page 页 · AI 练习" else "第 $page 页 · 自主练习") {
            Text(question, style = MaterialTheme.typography.titleLarge)
            if (ai) Text("问题由本地模型生成，请对照课件核实。")
            if (expected != null) {
                if (hinted) Text("首字提示：${expected.take(1)}…  ·  使用提示不更新掌握估计")
                else TextButton(onClick = {
                    hinted = true
                    prefs.edit().putBoolean("hint$id", true).apply()
                }) { Text("给我提示") }
            }
            OutlinedTextField(active.answer, { save(active.copy(answer = it.take(1000))) },
                label = { Text("我的回答") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Button(enabled = active.answer.isNotBlank(), onClick = {
                val checked = PageSessions.check(active)
                if (checked is Reply.Ok) save(checked.value)
            }) { Text("对照原页") }
            TextButton(onClick = home) { Text("暂停并保留草稿") }
        }
    } else {
        val correct = expected?.equals(active.answer.trim(), ignoreCase = true)
        val history = data.history.filter { it.doc == id && it.page == page }
        val days = nextDays(true, history, today.toEpochDay())
        Panel("第 $page 页 · 对照复盘") {
            Text(question)
            Text("我的回答", style = MaterialTheme.typography.labelLarge)
            Text(active.answer)
            if (correct != null) {
                Text(if (correct) "与原词一致" else "原词是「$expected」，不同写法请自行核对。")
                if (hinted || history.any { it.question == question }) Text("提示或重复作答不更新掌握估计。")
            }
            quote?.takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        }
        OutlinePreview(id, uri, fixedPage = page) { _, _, _ ->
            Text("对照原页，你能讲清楚这个知识点吗？")
            fun finish(rating: SelfRating) {
                if (PageAssessment.rate(active, rating) !is Reply.Ok) return
                val clear = rating == SelfRating.CLEAR
                val day = LocalDate.now().toEpochDay()
                val due = day + nextDays(clear, history, day)
                val row = Reflection(token, id, page, day, due, clear, (history.firstOrNull()?.rounds ?: 0) + 1,
                    question, quote, ai, active.answer, expected, correct, hinted)
                model.change({
                    save(null)
                    if (target == page) consumed()
                    report = "第 $page 页 · 下次复查 ${LocalDate.ofEpochDay(due)}。" +
                        if (clear) "能讲清楚，拉长复习间隔。" else "明天再练，先回看原页。"
                }) { record(row) }
            }
            Button(enabled = !saving, onClick = { finish(SelfRating.AGAIN) }) { Text("还需练习 · 明天再来") }
            OutlinedButton(enabled = !saving, onClick = { finish(SelfRating.CLEAR) }) { Text("能讲清楚 · $days 天后") }
        }
    }
    TextButton(enabled = !saving, onClick = { save(null) }) { Text("放弃本次练习并清除草稿") }
}
