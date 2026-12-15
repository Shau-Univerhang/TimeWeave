package com.team.learning

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.team.learning.core.data.*
import com.team.learning.core.ui.Panel
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun CourseHome(model: LibraryModel, sample: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = context.store()
    val state by model.library.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val saving by model.saving.collectAsStateWithLifecycle()
    val data = state
    if (data == null) {
        Column(Modifier.safeDrawingPadding().padding(32.dp)) {
            BrandHeader()
            Text(error.ifBlank { "正在整理本地课程…" })
        }
        return
    }
    var demo by rememberSaveable { mutableStateOf(false) }
    if (demo) {
        BackHandler { demo = false }
        Column(Modifier.statusBarsPadding()) {
            TextButton(onClick = { demo = false }) { Text("‹  返回我的课程") }
            sample()
        }
        return
    }
    val tabs = listOf("今天" to Icons.Default.Home, "资料" to Icons.AutoMirrored.Filled.List,
        "计划" to Icons.Default.DateRange, "学习" to Icons.Default.PlayArrow, "我的" to Icons.Default.Person)
    var page by rememberSaveable { mutableIntStateOf(0) }
    var id by rememberSaveable { mutableStateOf(prefs.getString("active", "").orEmpty()) }
    val doc = data.docs.find { it.id == id } ?: data.docs.firstOrNull()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(page) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000)
        }
    }
    val today = now.local().toLocalDate()
    var action by rememberSaveable { mutableStateOf<Action?>(null) }
    var target by rememberSaveable { mutableIntStateOf(0) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Homework?>(null) }
    var source by remember { mutableStateOf<Material?>(null) }
    var sourcePage by remember { mutableIntStateOf(1) }
    fun open(file: String, number: Int = 0, mode: Action? = null) {
        id = file
        action = mode
        target = number
        prefs.edit().putString("active", file).apply()
        page = 3
    }
    fun plan(file: Material, number: Int, work: Homework?) {
        editing = work
        source = file
        sourcePage = number
    }
    LaunchedEffect(Unit) {
        val intent = (context as? MainActivity)?.intent ?: return@LaunchedEffect
        val key = intent.getStringExtra("offerKey") ?: return@LaunchedEffect
        if (key != prefs.getString("offerKey", null)) return@LaunchedEffect
        prefs.edit().remove("offerKey").apply()
        if (!prefs.getBoolean("suggest", true) || prefs.getInt("minute", -1) < 0) return@LaunchedEffect
        if (now - intent.getLongExtra("offered", 0) !in 0..10_800_000L) return@LaunchedEffect
        val docId = intent.getStringExtra("offerDoc") ?: return@LaunchedEffect
        val number = intent.getIntExtra("offerPage", 0)
        if (data.docs.any { it.id == docId } && number > 0 && prefs.getLong("later:$docId", 0) <= now)
            open(docId, number, Action.READ)
    }
    BackHandler(page != 0) { page = 0 }
    Scaffold(bottomBar = {
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            tabs.forEachIndexed { index, (label, icon) ->
                NavigationBarItem(selected = page == index, onClick = {
                    if (index == 3 && page != 3) { target = 0; action = null }
                    page = index
                }, icon = { Icon(icon, null) }, label = { Text(label) })
            }
        }
    }) { padding ->
        key(page, doc?.id) {
            Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (page == 0) {
                    Text(today.format(DateTimeFormatter.ofPattern("M 月 d 日  ·  E", java.util.Locale.CHINA)),
                        style = MaterialTheme.typography.labelLarge)
                    BrandHeader()
                } else Text(tabs[page].first, style = MaterialTheme.typography.headlineLarge)
                when {
                    page == 4 -> {
                        ProgressPanel(data, today, model) { file, number -> open(file, number) }
                        ReminderCard()
                        Panel("数据与隐私") {
                            var suggest by remember { mutableStateOf(prefs.getBoolean("suggest", true)) }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("个性化学习建议", Modifier.padding(top = 12.dp))
                                Switch(suggest, {
                                    suggest = it
                                    prefs.edit().putBoolean("suggest", it).apply()
                                    if (!it) context.getSystemService(android.app.NotificationManager::class.java).cancel(10)
                                })
                            }
                            Text("资料、作答和录音保存在本机。移除课程会删除学习记录，保留原文件。")
                            TextButton(onClick = { demo = true }) {
                                Text(if (context.packageName.endsWith(".dev")) "体验样例学习流程" else "查看设备能力")
                            }
                        }
                        BrandHeader(true)
                    }
                    page == 1 -> LibraryPanel(data, model, { file, number -> open(file, number) }, { adding = true }, { page = 0 })
                    doc == null -> Panel("从一门课开始", true) {
                        Text("把整学期的课件放进来", style = MaterialTheme.typography.headlineSmall)
                        Text("选一个课程文件夹，按子目录整理 PDF 和图片。也可以只添加一份。")
                        FilledTonalButton(onClick = { page = 1 }) { Text("批量整理课件") }
                        FilledTonalButton(onClick = { adding = true }) { Text("添加第一门课") }
                    }
                    page == 0 -> Today(data, doc, now, model, ::open, { page = it })
                    page == 2 -> Planner(data, doc, now, model, ::plan) { file, number -> open(file, number) }
                    else -> {
                        Text(data.label(doc.id), style = MaterialTheme.typography.titleLarge)
                        PageRecall(doc, data, model, today, target, action, { target = 0; action = null },
                            { plan(doc, it, null) }, { page = 0 })
                        VoiceNote(doc.course)
                        TextButton(onClick = { page = 1 }) { Text("切换资料") }
                    }
                }
            }
        }
    }
    if (adding) ImportDialog(data, model, saving, { adding = false }) {
        adding = false
        open(it)
    }
    source?.let { file ->
        WorkDialog(data, file, sourcePage, editing, model, { source = null }) {
            source = null
            page = 2
        }
    }
    if (error.isNotBlank()) AlertDialog(onDismissRequest = { model.error.value = "" },
        title = { Text("操作未完成") }, text = { Text(error) },
        confirmButton = { TextButton(onClick = { model.error.value = "" }) { Text("知道了") } })
}

@Composable
private fun ImportDialog(data: Library, model: LibraryModel, saving: Boolean, cancel: () -> Unit,
                         opened: (String) -> Unit) {
    val resolver = LocalContext.current.contentResolver
    var name by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var uri by rememberSaveable { mutableStateOf("") }
    var course by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(OpenDocument()) { file ->
        if (file != null && file.scheme == "content") {
            uri = file.toString()
            title = ""
        }
    }
    LaunchedEffect(uri) {
        if (uri.isNotEmpty() && title.isBlank()) {
            val display = withContext(Dispatchers.IO) {
                runCatching {
                    resolver.query(Uri.parse(uri), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                }.getOrNull()
            }
            if (title.isBlank()) title = display.orEmpty().take(80).ifBlank { "课件" }
        }
    }
    val duplicate = data.docs.find { it.uri == uri && it.course == course }
    val conflict = course.isEmpty() && data.courses.any { it.name == name.trim() }
    AlertDialog(onDismissRequest = cancel, title = { Text("添加资料") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CoursePicker(data, course, true) { course = it }
            if (course.isEmpty()) OutlinedTextField(name, { name = it.take(50) },
                label = { Text("新课程名称") }, singleLine = true)
            if (conflict) Text("已有同名课程，请在上方选择它。")
            OutlinedButton(onClick = { picker.launch(arrayOf("application/pdf", "image/*")) }) {
                Text(if (uri.isEmpty()) "选择 PDF 或图片" else "重新选择文件")
            }
            if (uri.isNotEmpty()) OutlinedTextField(title, { title = it.take(80) },
                label = { Text("资料名称") }, singleLine = true)
            if (duplicate != null) Text("已添加过「${duplicate.name}」，可以直接打开。")
        }
    }, confirmButton = {
        TextButton(enabled = !saving && uri.isNotEmpty() && title.isNotBlank() && !conflict &&
            (course.isNotEmpty() || name.isNotBlank()), onClick = {
            if (duplicate != null) opened(duplicate.id)
            else {
                val file = Material(newId(), course.ifBlank { newId() }, title.trim(), uri)
                val create = course.isEmpty()
                val courseName = name.trim()
                model.change({ opened(file.id) }) {
                    resolver.takePersistableUriPermission(Uri.parse(file.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (create) add(Course(file.course, courseName))
                    add(file)
                }
            }
        }) { Text(if (duplicate != null) "打开" else "加入课程") }
    }, dismissButton = { TextButton(onClick = cancel) { Text("取消") } })
}

@Composable
internal fun CoursePicker(data: Library, selected: String, allowNew: Boolean = false, select: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { menu = true }) {
            Text(data.courseName(selected).ifBlank { "新建课程" } + "  ▾")
        }
        DropdownMenu(menu, { menu = false }) {
            if (allowNew) DropdownMenuItem({ Text("新建课程") }, { select(""); menu = false })
            for (c in data.courses) DropdownMenuItem({ Text(c.name) }, { select(c.id); menu = false })
        }
    }
}
