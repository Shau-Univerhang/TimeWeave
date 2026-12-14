package com.team.learning

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.team.learning.core.ui.Panel
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

@Composable
internal fun CourseHome(sample: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = context.store()
    var demo by rememberSaveable { mutableStateOf(false) }
    if (demo) {
        Column(Modifier.statusBarsPadding()) {
            TextButton(onClick = { demo = false }) { Text("‹  返回我的课程") }
            sample()
        }
        return
    }
    val tabs = listOf("今天" to Icons.Default.Home, "课程" to Icons.AutoMirrored.Filled.List,
        "设置" to Icons.Default.Settings)
    var page by rememberSaveable { mutableIntStateOf(0) }
    var ids by remember { mutableStateOf(prefs.getStringSet("ids", emptySet()).orEmpty().sorted()) }
    var id by remember { mutableStateOf(prefs.getString("active", "").orEmpty()) }
    var name by rememberSaveable { mutableStateOf("") }
    var warning by rememberSaveable { mutableStateOf("") }
    var remove by remember { mutableStateOf(false) }
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose { }
    }
    fun select(next: String) {
        id = next
        prefs.edit().putString("active", next).apply()
        page = 0
    }
    fun add(uri: Uri?) {
        if (uri == null) return
        val resolver = context.contentResolver
        runCatching {
            require(uri.scheme == "content")
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.onFailure {
            warning = "无法长期读取这份大纲，请从本机文件重新选择。"
            return
        }
        val next = UUID.randomUUID().toString()
        ids = ids + next
        prefs.edit().putStringSet("ids", ids.toSet()).putString(next, name.trim())
            .putString("uri$next", uri.toString()).apply()
        name = ""
        warning = ""
        select(next)
    }
    val image = rememberLauncherForActivityResult(PickVisualMedia()) { add(it) }
    val document = rememberLauncherForActivityResult(OpenDocument()) { add(it) }
    BackHandler(page != 0) { page = 0 }
    Scaffold(bottomBar = {
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            tabs.forEachIndexed { index, (label, icon) ->
                NavigationBarItem(selected = page == index, onClick = { page = index },
                    icon = { Icon(icon, null) }, label = { Text(label) })
            }
        }
    }) { padding ->
        key(page, id) {
            Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (page == 0) {
                    Text(today.format(DateTimeFormatter.ofPattern("M 月 d 日  ·  E", java.util.Locale.CHINA)),
                        style = MaterialTheme.typography.labelLarge)
                    BrandHeader()
                } else Text(tabs[page].first, style = MaterialTheme.typography.headlineLarge)
                when {
                    page == 2 -> {
                        ReminderCard()
                        Panel("数据与隐私") {
                            Text("只读取你选中的资料。笔记保存在本机，移除课程会删除录音，原文件保留。")
                            TextButton(onClick = { demo = true }) {
                                Text(if (context.packageName.endsWith(".dev")) "体验样例学习流程" else "查看设备能力")
                            }
                        }
                        BrandHeader(true)
                    }
                    page == 1 || ids.isEmpty() -> {
                        if (ids.isNotEmpty()) Panel("我的课程") {
                            ids.forEach { item ->
                                TextButton(onClick = { select(item) }) {
                                    val pending = prefs.reviews(item).count { it.due <= today }
                                    val tag = if (pending > 0) "  ·  待复习 $pending 页" else ""
                                    Text(prefs.getString(item, "").orEmpty() + tag + if (item == id) "  ·  当前" else "")
                                }
                            }
                        }
                        Panel(if (ids.isEmpty()) "01   /   添加第一门课" else "添加课程", true) {
                            Text("选一份课件或大纲", style = MaterialTheme.typography.headlineSmall)
                            Text("拍过的课表、教学计划截图或 PDF 都可以。下次复习时，直接从这里打开。")
                        }
                        Panel("课程信息") {
                            OutlinedTextField(name, { name = it.take(50) }, singleLine = true,
                                label = { Text("课程名称") }, placeholder = { Text("例如  操作系统") },
                                modifier = Modifier.fillMaxWidth())
                            Text("填写名称后选择大纲，即可保存课程。只访问所选文件。", style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = { image.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                                enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("从相册选择大纲") }
                            OutlinedButton(onClick = { document.launch(arrayOf("application/pdf", "image/*")) },
                                enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("选择 PDF 或图片文件") }
                            if (warning.isNotEmpty()) Text(warning)
                        }
                        if (ids.isEmpty()) TextButton(onClick = { page = 2 }) { Text("先设置学习提醒") }
                    }
                    else -> {
                        var done by remember(today) { mutableStateOf(prefs.getString("day$id", "") == today.toString()) }
                        Panel(if (done) "今日已完成" else "今日学习    /    5 MIN", true) {
                            Text(prefs.getString(id, "").orEmpty(), style = MaterialTheme.typography.headlineMedium)
                            Text(if (done) "今天已打卡，明天继续。" else "读一页，合上课件，再讲给自己听。")
                            FilledTonalButton(onClick = {
                                done = !done
                                prefs.edit().putString("day$id", if (done) LocalDate.now().toString() else "").apply()
                            }) { Text(if (done) "撤销打卡" else "今日打卡") }
                        }
                        PageRecall(id, Uri.parse(prefs.getString("uri$id", "")), today)
                        VoiceNote(id)
                        TextButton(onClick = { page = 2 }) { Text("设置每日提醒") }
                        TextButton(onClick = { remove = true }) { Text("移除这门课") }
                    }
                }
            }
        }
    }
    if (remove) AlertDialog(onDismissRequest = { remove = false },
        title = { Text("移除课程、录音和复习记录？") }, text = { Text("大纲原文件不会删除。") },
        confirmButton = { TextButton(onClick = {
            remove = false
            val old = id
            val uri = prefs.getString("uri$old", "")
            ids = ids - old
            val cleanup = prefs.edit()
            prefs.reviews(old).forEach { cleanup.removeExercise(old, it.page) }
            cleanup.putStringSet("ids", ids.toSet()).remove(old).remove("day$old").remove("page$old").remove("uri$old").clearRecall(old).apply()
            select(ids.firstOrNull().orEmpty())
            if (ids.none { prefs.getString("uri$it", "") == uri }) runCatching {
                context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            File(context.filesDir, "$old.m4a").delete()
        }) { Text("移除") } },
        dismissButton = { TextButton(onClick = { remove = false }) { Text("取消") } })
}
