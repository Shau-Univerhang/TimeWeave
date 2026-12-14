package com.team.learning

import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@Composable
internal fun PageFinder(uri: Uri, count: Int, current: Int, select: (Int) -> Unit) {
    val resolver = LocalContext.current.contentResolver
    var open by remember { mutableStateOf(false) }
    var contents by remember(uri) { mutableStateOf<List<String>?>(null) }
    TextButton(onClick = { open = true }) { Text("目录与搜索    ${current + 1} / $count") }
    if (!open) return
    var query by remember { mutableStateOf("") }
    LaunchedEffect(uri) {
        if (contents != null) return@LaunchedEffect
        contents = withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < 35) return@withContext emptyList()
            try {
                resolver.openFileDescriptor(uri, "r")!!.use { fd ->
                    PdfRenderer(fd).use { pdf ->
                        List(minOf(pdf.pageCount, 300)) { i ->
                            ensureActive()
                            pdf.openPage(i).use { page ->
                                page.textContents.joinToString(" ") { it.text }
                                    .take(4000).replace(Regex("\\s+"), " ").trim()
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                ensureActive()
                emptyList()
            }
        }
    }
    AlertDialog(onDismissRequest = { open = false }, title = { Text("定位课件") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(query, { query = it.take(80) }, label = { Text("关键词或页码") }, singleLine = true)
                if (contents == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else if (contents.orEmpty().none { it.isNotBlank() }) Text("未找到文字，可按页码跳转。")
                else if (count > 300) Text("前 300 页支持关键词搜索，其余可按页码跳转。")
                val term = query.trim()
                val matches = (0 until count).filter { i ->
                    term.isEmpty() || term.toIntOrNull() == i + 1 ||
                        contents?.getOrNull(i)?.contains(term, ignoreCase = true) == true
                }
                if (contents != null && matches.isEmpty()) Text("没找到匹配页，试试更短的词。")
                LazyColumn(Modifier.heightIn(max = 350.dp)) {
                    itemsIndexed(matches) { _, i ->
                        val body = contents?.getOrNull(i).orEmpty()
                        val start = (body.indexOf(term, ignoreCase = true) - 8).coerceAtLeast(0)
                        TextButton(onClick = { open = false; select(i) }, modifier = Modifier.fillMaxWidth()) {
                            Text("第 ${i + 1} 页   " + (if (start > 0) "…" else "") + body.drop(start),
                                Modifier.fillMaxWidth(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { open = false }) { Text("关闭") } })
}
