package com.team.learning

import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.team.learning.core.data.*
import com.team.learning.core.ui.Panel
import kotlinx.coroutines.*
import java.time.LocalDate

@Composable
internal fun Today(data: Library, current: Material, now: Long, open: (String, Int, Action?) -> Unit,
                   navigate: (Int) -> Unit) {
    val prefs = LocalContext.current.store()
    val today = now.local().toLocalDate()
    val day = today.toEpochDay()
    val pending = data.reviews.count { it.due <= day }
    val finished = data.history.count { it.completed == day }
    val work = data.work.filterNot { it.submitted }
    var minutes by rememberSaveable { mutableIntStateOf(5) }
    var paper by rememberSaveable { mutableStateOf(false) }
    var index by remember(minutes, paper) { mutableIntStateOf(0) }
    val drafts = data.docs.associate { it.id to prefs.getInt("draftPage${it.id}", 0) }.filterValues { it > 0 }
    val positions = data.docs.associate { it.id to prefs.getInt("page${it.id}", 0) + 1 }
    val picks = data.picks(now, minutes, paper, drafts, current.id, positions)
    val next = picks[index % picks.size]
    val enabled = prefs.getBoolean("suggest", true)
    Panel("今日已练 $finished 次    ·    待复习 $pending 页", true) {
        if (enabled) {
            Text(next.action.title, style = MaterialTheme.typography.headlineMedium)
            Text("${data.label(next.doc)}  /  第 ${next.page} 页")
            Text(next.why, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { open(next.doc, next.page, next.action) }) {
                    Text(if (next.action == Action.RESUME) "接着学" else "开始学习")
                }
                if (picks.size > 1) TextButton(onClick = { index++ }) {
                    Text("换一个", color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        } else FilledTonalButton(onClick = { open(current.id, 0, null) }) { Text("打开当前课件") }
    }
    if (enabled) {
        Panel("现在有多久？") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (m in listOf(3, 5, 15)) FilterChip(minutes == m, { minutes = m }, { Text("$m 分钟") })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("方便动笔", Modifier.padding(top = 12.dp))
                Switch(paper, { paper = it })
            }
            Text(when {
                next.action == Action.RESUME -> "优先接回未完成的回答，原题和草稿都在。"
                next.action == Action.READ -> "先通读课件，找出你想弄懂的一个要点。"
                minutes == 15 && paper -> "尝试推导、解释，再举个例子。"
                else -> "用自己的话复述一个要点，无需纸笔。"
            }, style = MaterialTheme.typography.bodySmall)
        }
    }
    Panel("近期作业 · ${work.size} 项待交") {
        for (w in work.take(3)) Text("${w.deadline.pretty()}  ·  ${w.title}" + if (w.deadline < now) "  已逾期" else "")
        TextButton(onClick = { navigate(2) }) { Text("查看计划与课表  →") }
    }
    var done by remember(today) { mutableStateOf(prefs.getString("day${current.course}", "") == today.toString()) }
    Panel(data.courseName(current.course)) {
        Text("手动打卡独立于练习和作业。")
        OutlinedButton(onClick = {
            done = !done
            prefs.edit().putString("day${current.course}", if (done) today.toString() else "").apply()
        }) { Text(if (done) "已打卡 · 撤销" else "今日打卡") }
    }
}

@Composable
internal fun LibraryPanel(data: Library, model: LibraryModel, open: (String, Int) -> Unit, add: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var removing by remember { mutableStateOf<Material?>(null) }
    var entire by remember { mutableStateOf(false) }
    Button(onClick = add) { Text("＋ 添加课程或资料") }
    if (data.docs.isEmpty()) return
    OutlinedTextField(query, { query = it.take(80) }, label = { Text("查课程、资料、笔记或 PDF 原文") },
        singleLine = true, modifier = Modifier.fillMaxWidth())
    val term = query.trim()
    for (course in data.courses) {
        val docs = data.docs.filter { it.course == course.id }
        val matches = docs.filter { data.label(it.id).contains(term, true) }
        if (matches.isEmpty()) continue
        Panel(course.name) {
            for (doc in matches) {
                Text(doc.name, style = MaterialTheme.typography.titleMedium)
                Row {
                    FilledTonalButton(onClick = { open(doc.id, 0) }) { Text("打开") }
                    if (docs.size > 1) TextButton(onClick = { removing = doc; entire = false }) { Text("移除资料") }
                }
            }
            TextButton(onClick = { removing = docs.first(); entire = true }) { Text("移除课程") }
        }
    }
    if (term.isNotEmpty()) SearchPassages(data, term, open)
    removing?.let { doc ->
        AlertDialog(onDismissRequest = { removing = null },
            title = { Text(if (entire) "移除整门「${data.courseName(doc.course)}」？" else "移除「${doc.name}」？") },
            text = { Text("相关作业、笔记、草稿与复习记录将一并删除。移除整门课还会删除录音和课表。原文件保留。") },
            confirmButton = { TextButton(onClick = { model.delete(data, doc, entire) { removing = null } }) { Text("移除") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("取消") } })
    }
}

internal data class Hit(val doc: String, val page: Int, val text: String)

@Composable
private fun SearchPassages(data: Library, term: String, open: (String, Int) -> Unit) {
    val resolver = LocalContext.current.contentResolver
    var results by remember(term, data) { mutableStateOf<List<Hit>?>(null) }
    LaunchedEffect(term, data) {
        delay(450)
        results = withContext(Dispatchers.IO) {
            val hits = data.notes.filter { it.body.contains(term, true) }.map {
                Hit(it.doc, it.page, it.body)
            }.toMutableList()
            if (Build.VERSION.SDK_INT >= 35) for (doc in data.docs) {
                ensureActive()
                if (hits.size >= 20) break
                try {
                    val uri = Uri.parse(doc.uri)
                    if (resolver.getType(uri) != "application/pdf") continue
                    resolver.openFileDescriptor(uri, "r")?.use { fd ->
                        PdfRenderer(fd).use { pdf ->
                            for (i in 0 until minOf(300, pdf.pageCount)) {
                                ensureActive()
                                val text = pdf.openPage(i).use { p ->
                                    p.textContents.joinToString(" ") { it.text }.take(4000)
                                }
                                if (text.contains(term, true)) hits += Hit(doc.id, i + 1, text)
                                if (hits.size >= 20) break
                            }
                        }
                    }
                } catch (_: Exception) { ensureActive() }
            }
            hits.take(20)
        }
    }
    Panel("原文与笔记") {
        Text("最多显示 20 条。Android 15 起查可读取的文本 PDF 前 300 页，每页前 4000 字。", style = MaterialTheme.typography.bodySmall)
        if (results == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (results.isNullOrEmpty()) Text("没有找到相关内容。")
        for (hit in results.orEmpty()) {
            val offset = (hit.text.indexOf(term, ignoreCase = true) - 25).coerceAtLeast(0)
            Text(hit.text.drop(offset).take(130))
            TextButton(onClick = { open(hit.doc, hit.page) }) {
                Text("${data.label(hit.doc)} · 第 ${hit.page} 页  →")
            }
            desktopTutor?.let { tutor ->
                key(term, hit) { Tutor(hit.text.drop(offset).take(480), tutor) }
            }
        }
    }
}

@Composable
internal fun ProgressPanel(data: Library, today: LocalDate, model: LibraryModel, open: (String, Int) -> Unit) {
    val day = today.toEpochDay()
    val week = data.history.filter { it.completed in (day - 6)..day }
    var clear by remember { mutableStateOf<Reflection?>(null) }
    var expanded by remember { mutableStateOf(false) }
    Panel("近七天", true) {
        Text("${week.map { it.completed }.distinct().size} 天  ·  ${week.size} 次练习", style = MaterialTheme.typography.headlineSmall)
        val counts = (day - 6..day).map { d -> week.count { it.completed == d } }
        val peak = counts.max().coerceAtLeast(1)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            counts.forEachIndexed { i, count ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(count.toString(), style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(16.dp).height((4 + 40 * count / peak).dp)
                        .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = if (count == 0) .3f else .92f),
                            RoundedCornerShape(4.dp)))
                    Text(if (i == 6) "今天" else today.minusDays(6L - i).dayOfMonth.toString(),
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text("能讲清楚 ${week.count { it.clear }} 次    还需练习 ${week.count { !it.clear }} 次")
        Text("自评与客观题分开记录。自评不计入正确率。", style = MaterialTheme.typography.bodySmall)
    }
    if (data.history.isEmpty()) return
    Panel("学习足迹") {
        val objective = week.filter { it.correct != null }
        if (objective.isNotEmpty()) Text("近七天原词匹配 ${objective.count { it.correct == true }} / ${objective.size} 次")
        for (row in data.history.take(if (expanded) data.history.size else 4)) {
            val label = row.completed?.let { LocalDate.ofEpochDay(it).toString() } ?: "旧版记录"
            Text("$label  ·  " + if (row.clear) "能讲清楚" else "还需练习")
            row.question?.let { Text(it) }
            if (row.answer.isNotBlank()) Text("我的回答  ${row.answer}")
            val history = data.history.filter { it.doc == row.doc && it.page == row.page }
            if (row == history.first()) history.estimate()?.let {
                Text("本页掌握估计 ${"%.1f".format(it * 100)}% · 仅计首次独立原词题，参数未校准")
            }
            TextButton(onClick = { open(row.doc, row.page) }) { Text("${data.label(row.doc)} · 第 ${row.page} 页") }
            TextButton(onClick = { clear = row }) { Text("清除本页历史") }
            HorizontalDivider()
        }
        if (data.history.size > 4) TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "收起" else "展开全部记录")
        }
    }
    clear?.let { row ->
        AlertDialog(onDismissRequest = { clear = null }, title = { Text("清除第 ${row.page} 页的全部作答与复习计划？") },
            text = { Text(data.label(row.doc)) },
            confirmButton = { TextButton(onClick = { model.change({ clear = null }) { forget(row.doc, row.page) } }) { Text("清除") } },
            dismissButton = { TextButton(onClick = { clear = null }) { Text("取消") } })
    }
}
@Composable
private fun Tutor(passage: String, tutor: QuestionModel) {
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf("概括这段话的关键知识点。") }
    var reply by remember { mutableStateOf("") }
    OutlinedButton(enabled = !busy, onClick = { dialog = true }) {
        Text(if (busy) "正在查阅摘录…" else "用摘录提问或总结")
    }
    if (reply.isNotBlank()) Text(reply)
    if (dialog) AlertDialog(onDismissRequest = { dialog = false }, title = { Text("向电脑上的模型提问") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("仅向本机端口 18765 发送以下问题和摘录。请检查内容，确认 ADB 连接可信电脑。")
                OutlinedTextField(question, { question = it.take(120) }, label = { Text("我的问题") })
                Text(passage)
            }
        }, confirmButton = {
            TextButton(enabled = question.isNotBlank(), onClick = {
                busy = true
                dialog = false
                reply = ""
                scope.launch {
                    try {
                        val answer = tutor.ask("问题：$question\n资料摘录：$passage")
                        reply = "模型回答 · 请核对原页\n$answer"
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        reply = "未得到可用回答。请检查 Qwen 服务或缩短问题。"
                    } finally {
                        busy = false
                    }
                }
            }) { Text("发送并提问") }
        }, dismissButton = { TextButton(onClick = { dialog = false }) { Text("取消") } })
}
