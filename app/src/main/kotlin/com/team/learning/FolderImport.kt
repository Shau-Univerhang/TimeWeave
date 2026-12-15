package com.team.learning

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.team.learning.core.data.*
import kotlinx.coroutines.*

internal fun grantUri(uri: Uri): Uri = if (DocumentsContract.isTreeUri(uri))
    DocumentsContract.buildTreeDocumentUri(requireNotNull(uri.authority), DocumentsContract.getTreeDocumentId(uri))
else uri

private fun identity(uri: Uri): Pair<String?, String> =
    uri.authority to runCatching { DocumentsContract.getDocumentId(uri) }.getOrDefault(uri.toString())

private data class Batch(val root: Uri, val groups: Map<String, List<Material>>, val duplicates: Int, val skipped: Int)

private suspend fun readFolder(context: Context, root: Uri, data: Library): Batch = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val rootId = DocumentsContract.getTreeDocumentId(root)
    val rootDoc = DocumentsContract.buildDocumentUriUsingTree(root, rootId)
    val rootName = resolver.query(rootDoc, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "未分类"
    val pending = ArrayDeque<Pair<String, String?>>()
    pending.add(rootId to null)
    val existing = data.docs.map { identity(Uri.parse(it.uri)) }.toMutableSet()
    val groups = sortedMapOf<String, MutableList<Material>>()
    var duplicates = 0
    var skipped = 0
    var scanned = 0
    while (pending.isNotEmpty()) {
        val (parent, folder) = pending.removeFirst()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(root, parent)
        val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        requireNotNull(resolver.query(children, projection, null, null, null)).use { cursor ->
            while (cursor.moveToNext()) {
                ensureActive()
                require(++scanned <= 1500) { "folder too large" }
                val fileId = cursor.getString(0)
                val name = cursor.getString(1)?.trim().orEmpty()
                val type = cursor.getString(2).orEmpty()
                if (name.isBlank() || name.startsWith(".")) continue
                if (type == Document.MIME_TYPE_DIR) {
                    if (folder == null) pending.add(fileId to name)
                    else skipped++
                    continue
                }
                if (type != "application/pdf" && !type.startsWith("image/")) {
                    skipped++
                    continue
                }
                val uri = DocumentsContract.buildDocumentUriUsingTree(root, fileId)
                if (!existing.add(identity(uri))) { duplicates++; continue }
                val course = folder ?: rootName
                groups.getOrPut(course) { mutableListOf() }.add(
                    Material(newId(), "", name.substringBeforeLast('.').ifBlank { name }, uri.toString()))
            }
        }
    }
    Batch(root, groups, duplicates, skipped)
}

@Composable
internal fun FolderImport(data: Library, model: LibraryModel, finished: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var batch by remember { mutableStateOf<Batch?>(null) }
    val busy by model.saving.collectAsState()
    val tree = rememberLauncherForActivityResult(OpenDocumentTree()) { root ->
        if (root != null) scope.launch {
            loading = true
            try {
                batch = readFolder(context, root, data)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                model.error.value = "无法整理该目录。请选择可读取的课程文件夹，根目录和下级目录合计最多 1500 项。"
            } finally {
                loading = false
            }
        }
    }
    OutlinedButton(enabled = !busy && !loading, onClick = { tree.launch(null) }) {
        Text(if (loading) "正在分组…" else "整理整个文件夹")
    }
    val preview = batch ?: return
    var excluded by remember(preview) { mutableStateOf(emptySet<String>()) }
    val chosen = preview.groups.filterKeys { it !in excluded }
    val total = chosen.values.sumOf { it.size }
    AlertDialog(onDismissRequest = { batch = null }, title = { Text("找到 ${preview.groups.size} 门课") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("按文件夹名称归课，同名课程会合并。只登记 PDF 和图片，保留所选目录的读取权限，原件不移动。")
                for ((name, files) in preview.groups) {
                    Row {
                        Checkbox(name !in excluded, { excluded = if (it) excluded - name else excluded + name })
                        Column(Modifier.weight(1f).padding(top = 8.dp)) {
                            Text("$name · ${files.size} 份", style = MaterialTheme.typography.titleMedium)
                            Text(files.first().name, maxLines = 1, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text("跳过已登记文件 ${preview.duplicates} 份，其他格式或更深目录 ${preview.skipped} 项。")
                if (total == 0) Text("请勾选课程或换一个文件夹。PPT 请先导出 PDF。")
            }
        }, confirmButton = {
            TextButton(enabled = total > 0 && !busy, onClick = {
                model.change({ batch = null; finished() }) {
                    context.contentResolver.takePersistableUriPermission(preview.root, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    val courses = courses()
                    for ((name, files) in chosen) {
                        val course = courses.find { it.name == name } ?: Course(newId(), name).also { add(it) }
                        for (file in files) add(file.copy(course = course.id))
                    }
                }
            }) { Text("归档 $total 份") }
        }, dismissButton = { TextButton(onClick = { batch = null }) { Text("取消") } })
}
