package com.team.learning

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.team.learning.core.data.*
import com.team.learning.core.ui.Panel
import java.time.*

private const val WEEK = "一二三四五六日"
private fun Int.time() = LocalTime.of(this / 60, this % 60).toString()

@Composable
private fun TimeButton(label: String, minute: Int, set: (Int) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        TimePickerDialog(context, { _, h, m -> set(h * 60 + m) }, minute / 60, minute % 60, true).show()
    }) { Text("$label  ${minute.time()}") }
}

@Composable
private fun DateTimeField(title: String, value: Long, set: (Long) -> Unit) {
    val context = LocalContext.current
    val date = value.local().toLocalDate()
    val time = value.local().toLocalTime()
    Text(title, style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = {
            DatePickerDialog(context, { _, y, m, d ->
                set(LocalDate.of(y, m + 1, d).atTime(time).timestamp())
            }, date.year, date.monthValue - 1, date.dayOfMonth).show()
        }) { Text(date.toString()) }
        TimeButton("", time.hour * 60 + time.minute) { set(date.atTime(it / 60, it % 60).timestamp()) }
    }
}

@Composable
internal fun WorkDialog(data: Library, doc: Material, page: Int, existing: Homework?,
                        model: LibraryModel, close: () -> Unit, done: () -> Unit) {
    val now = remember { LocalDateTime.now().withSecond(0).withNano(0) }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var parsing by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var deadline by remember { mutableLongStateOf(existing?.deadline ?: now.plusDays(1).withHour(18).withMinute(0).timestamp()) }
    val free = remember(data, deadline) { data.freeTime(now.plusMinutes(5), deadline, existing?.id) }
    var planned by remember { mutableLongStateOf(existing?.planned ?: free ?: now.plusMinutes(5).timestamp()) }
    val conflict = data.classes.conflict(planned.local(), 15)
    val issue = when {
        deadline < planned + 900_000 -> "请在截止前留出至少 15 分钟。"
        conflict != null -> "与${data.courseName(conflict.course)}上课时间冲突。"
        data.work.any { !it.submitted && it.id != existing?.id && kotlin.math.abs(it.planned - planned) < 900_000 } ->
            "这个时段已有学习安排。"
        data.work.any { it.id != existing?.id && it.doc == doc.id && it.title == title.trim() && it.deadline == deadline } ->
            "已存在同名、同截止时间的作业。"
        else -> ""
    }
    AlertDialog(onDismissRequest = close, title = { Text(if (existing == null) "添加作业" else "修改安排") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${data.label(doc.id)} · 第 $page 页")
                OutlinedTextField(title, { title = it.take(100) }, label = { Text("作业名称") }, singleLine = true)
                TextButton(onClick = { parsing = !parsing }) { Text(if (parsing) "收起通知" else "从通知文字提取时间") }
                if (parsing) {
                    OutlinedTextField(notice, { notice = it.take(2000) }, minLines = 2,
                        label = { Text("粘贴通知，仅在本机提取") })
                    val candidates = remember(notice) { notificationTimes(notice) }
                    if (candidates.isEmpty()) Text("支持 2026年12月18日 18:00 等完整时间。缺少年份或时间时请手选。")
                    else Text("请区分发布时间和提交截止，点选正确的截止时间。")
                    for (candidate in candidates) {
                        TextButton(onClick = {
                            deadline = candidate
                            parsing = false
                        }) { Text("设为截止  ${candidate.local().toString().replace('T', ' ')}") }
                    }
                }
                DateTimeField("提交截止", deadline) { deadline = it }
                DateTimeField("学习时间 · 预留 15 分钟", planned) { planned = it }
                if (free != null) TextButton(onClick = { planned = free }) { Text("使用最近空档  ${free.pretty()}") }
                else Text("未来一周内未找到合适空档，请手动安排。")
                if (issue.isNotEmpty()) Text(issue, color = MaterialTheme.colorScheme.error)
                else if (planned < now.timestamp()) Text("此学习时间已过去，保存后会显示为待处理。")
                Text("按手机时区显示。学习完成后仍需单独确认已提交。", style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = {
            TextButton(enabled = issue.isEmpty() && title.isNotBlank(), onClick = {
                val row = Homework(existing?.id ?: newId(), doc.id, page, title.trim(), deadline, planned)
                model.change(done) { save(row) }
            }) { Text("保存计划") }
        }, dismissButton = { TextButton(onClick = close) { Text("取消") } })
}

@Composable
internal fun Planner(data: Library, doc: Material, now: Long, model: LibraryModel,
                     edit: (Material, Int, Homework?) -> Unit, open: (String, Int) -> Unit) {
    val prefs = LocalContext.current.store()
    var remove by remember { mutableStateOf<Homework?>(null) }
    var past by remember { mutableStateOf(false) }
    val active = data.work.filterNot { it.submitted }
    val today = now.local().toLocalDate().toEpochDay()
    WeekView(data, LocalDate.ofEpochDay(today), open)
    Panel("作业 · ${active.size} 项待提交", true) {
        Text(data.label(doc.id) + " · 当前资料")
        FilledTonalButton(onClick = { edit(doc, prefs.getInt("page${doc.id}", 0) + 1, null) }) {
            Text("添加作业")
        }
        Text("从学习页的任意一页也可以添加作业。", style = MaterialTheme.typography.bodySmall)
    }
    if (active.size != data.work.size) TextButton(onClick = { past = !past }) {
        Text(if (past) "收起已提交" else "查看已提交 · ${data.work.size - active.size}")
    }
    for (w in if (past) data.work else active) {
        val tag = when {
            w.submitted -> "已提交"
            w.deadline < now -> "已逾期"
            w.planned <= now -> "现在学"
            else -> "待开始"
        }
        Panel("$tag  ·  ${w.title}") {
            Text("${data.label(w.doc)} · 第 ${w.page} 页")
            Text("学习  ${w.planned.pretty()}    截止  ${w.deadline.pretty()}")
            if (!w.submitted && data.classes.conflict(w.planned.local(), 15) != null)
                Text("与当前课表冲突，请改期。", color = MaterialTheme.colorScheme.error)
            Row {
                if (!w.submitted) {
                    FilledTonalButton(onClick = { open(w.doc, w.page) }) { Text("去学习") }
                    TextButton(onClick = { edit(data.docs.first { it.id == w.doc }, w.page, w) }) { Text("改期") }
                }
                TextButton(onClick = { model.change { save(w.copy(submitted = !w.submitted)) } }) {
                    Text(if (w.submitted) "撤销提交" else "确认已交")
                }
            }
            TextButton(onClick = { remove = w }) { Text("删除作业") }
        }
    }
    remove?.let { row ->
        AlertDialog(onDismissRequest = { remove = null }, title = { Text("删除「${row.title}」？") },
            confirmButton = { TextButton(onClick = { model.change({ remove = null }) { remove(row) } }) { Text("删除") } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("取消") } })
    }
    Panel("复习日程 · ${data.reviews.size} 页") {
        if (data.reviews.isEmpty()) Text("完成第一次回忆后，这里会显示下次复习日期。")
        for (r in data.reviews) {
            val time = if (r.due < today) "逾期 ${today - r.due} 天" else LocalDate.ofEpochDay(r.due).toString()
            TextButton(onClick = { open(r.doc, r.page) }) {
                Text("$time  ·  ${data.label(r.doc)}  第 ${r.page} 页")
            }
        }
    }
    ClassPanel(data, doc.course, model)
}

@Composable
private fun ClassPanel(data: Library, initial: String, model: LibraryModel) {
    var adding by remember { mutableStateOf(false) }
    Panel("每周课表") {
        Text("安排作业时避开上课时间，课堂期间暂停每日提醒。")
        for (slot in data.classes) {
            Text("周${WEEK[slot.weekday - 1]}  ${slot.start.time()}–${slot.end.time()}  ${data.courseName(slot.course)}")
            TextButton(onClick = { model.change { remove(slot) } }) { Text("移除此时段") }
        }
        OutlinedButton(onClick = { adding = true }) { Text("添加上课时段") }
    }
    if (!adding) return
    var course by remember { mutableStateOf(initial) }
    var day by remember { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }
    var start by remember { mutableIntStateOf(480) }
    var end by remember { mutableIntStateOf(580) }
    val valid = start < end && data.classes.none { it.weekday == day && start < it.end && end > it.start }
    AlertDialog(onDismissRequest = { adding = false }, title = { Text("每周上课时间") }, text = {
        Column {
            CoursePicker(data, course) { course = it }
            Row {
                TextButton(onClick = { day = (day + 5) % 7 + 1 }) { Text("‹") }
                Text("周${WEEK[day - 1]}", Modifier.padding(12.dp))
                TextButton(onClick = { day = day % 7 + 1 }) { Text("›") }
            }
            TimeButton("开始", start) { start = it }
            TimeButton("结束", end) { end = it }
            if (!valid) Text("请检查起止时间或已有课表冲突。")
        }
    }, confirmButton = { TextButton(enabled = valid, onClick = {
        val slot = ClassTime(newId(), course, day, start, end)
        model.change({ adding = false }) { add(slot) }
    }) { Text("保存") } }, dismissButton = { TextButton(onClick = { adding = false }) { Text("取消") } })
}
@Composable
private fun WeekView(data: Library, today: LocalDate, open: (String, Int) -> Unit) {
    var selected by remember(today) { mutableStateOf(today) }
    val monday = selected.minusDays(selected.dayOfWeek.value - 1L)
    val active = data.work.filterNot { it.submitted }
    val schedule = active.flatMap { w -> listOf(w.planned to w, w.deadline to w) }.sortedBy { it.first }
    val entries = schedule.filter { it.first.local().toLocalDate() == selected }
    val reviews = data.reviews.filter { it.due == selected.toEpochDay() }
    val classes = data.classes.filter { it.weekday == selected.dayOfWeek.value }
    Panel("${selected.year} 年 ${selected.monthValue} 月 · ${selected.dayOfMonth} 日") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { selected = selected.minusWeeks(1) }) { Text("‹ 上周") }
            TextButton(onClick = { selected = today }) { Text("今天") }
            TextButton(onClick = { selected = selected.plusWeeks(1) }) { Text("下周 ›") }
        }
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { i ->
                val date = monday.plusDays(i.toLong())
                val marked = schedule.any { it.first.local().toLocalDate() == date } ||
                    data.reviews.any { it.due == date.toEpochDay() }
                Surface(Modifier.weight(1f).clickable { selected = date },
                    shape = RoundedCornerShape(14.dp),
                    color = if (date == selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface) {
                    Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(WEEK[i].toString(), style = MaterialTheme.typography.labelMedium)
                        Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium)
                        Text(if (marked) "•" else " ", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (entries.isEmpty() && reviews.isEmpty() && classes.isEmpty())
            Text("这天还没有安排。", style = MaterialTheme.typography.bodyMedium)
        for (slot in classes) Text("${slot.start.time()}–${slot.end.time()}   ${data.courseName(slot.course)} · 上课")
        for ((at, w) in entries) {
            TextButton(onClick = { open(w.doc, w.page) }) {
                Text("${at.local().toLocalTime()}   ${if (at == w.deadline) "截止" else "学习"} · ${w.title}")
            }
        }
        for (r in reviews) TextButton(onClick = { open(r.doc, r.page) }) {
            Text("复习 · ${data.label(r.doc)} 第 ${r.page} 页")
        }
    }
}
