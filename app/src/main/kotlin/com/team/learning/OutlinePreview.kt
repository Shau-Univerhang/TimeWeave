package com.team.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.team.learning.core.ui.Panel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun OutlinePreview(id: String, uri: Uri, fixedPage: Int? = null, initialPage: Int = 0,
                            actions: @Composable (Int, Int, String) -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val prefs = LocalContext.current.store()
    var index by rememberSaveable(uri.toString(), fixedPage) {
        mutableIntStateOf(fixedPage?.minus(1) ?: initialPage.takeIf { it > 0 }?.minus(1) ?: prefs.getInt("page$id", 0))
    }
    var pages by remember { mutableIntStateOf(1) }
    var bitmap by remember(index) { mutableStateOf<Bitmap?>(null) }
    var text by remember(index) { mutableStateOf("") }
    var failed by remember(index) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(uri, index, retry) {
        val number = index
        val result = withContext(Dispatchers.IO) {
            runCatching {
                if (resolver.getType(uri) == "application/pdf") {
                    resolver.openFileDescriptor(uri, "r")!!.use { fd ->
                        PdfRenderer(fd).use { pdf ->
                            if (fixedPage != null) require(fixedPage in 1..pdf.pageCount)
                            pdf.openPage(number.coerceAtMost(pdf.pageCount - 1)).use { page ->
                                val scale = 1800f / maxOf(page.width, page.height)
                                val out = Bitmap.createBitmap((page.width * scale).toInt(),
                                    (page.height * scale).toInt(), Bitmap.Config.ARGB_8888)
                                out.eraseColor(android.graphics.Color.WHITE)
                                page.render(out, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val body = if (android.os.Build.VERSION.SDK_INT >= 35) runCatching {
                                    page.textContents.joinToString("\n") { it.text }.take(6000)
                                }.getOrDefault("") else ""
                                Triple(out, pdf.pageCount, body)
                            }
                        }
                    }
                } else {
                    require(fixedPage == null || fixedPage == 1)
                    val image = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                        decoder.setTargetSampleSize((maxOf(info.size.width, info.size.height) / 1600).coerceAtLeast(1))
                    }
                    Triple(image, 1, "")
                }
            }.getOrNull()
        }
        failed = result == null
        pages = result?.second ?: pages
        if (result != null) {
            index = number.coerceAtMost(pages - 1)
            prefs.edit().putInt("page$id", index).apply()
        }
        text = result?.third.orEmpty()
        bitmap = result?.first
    }
    var large by remember { mutableStateOf(false) }
    var warning by remember { mutableStateOf("") }
    val grant = rememberLauncherForActivityResult(OpenDocument()) { selected ->
        if (selected != null) {
            if (selected != uri) warning = "文件地址不同，请选择原文件。新资料请单独导入。"
            else runCatching {
                resolver.takePersistableUriPermission(selected, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                warning = ""
                retry++
            }.onFailure { warning = "无法获得长期读取授权。" }
        }
    }
    Panel("课件 · 点按放大") {
        if (fixedPage == null && pages > 1) PageFinder(uri, pages, index) { index = it }
        if (fixedPage == null && bitmap != null) actions(index + 1, pages, text)
        bitmap?.let {
            Image(it.asImageBitmap(), "大纲第 ${index + 1} 页",
                Modifier.fillMaxWidth().aspectRatio(it.width.toFloat() / it.height)
                    .clickable { large = true })
        } ?: Text(if (failed) "无法显示，请检查原文件是否已移动或加密，或重新授权资料。" else "正在读取…")
        if (failed) {
            OutlinedButton(onClick = { grant.launch(arrayOf("application/pdf", "image/*")) }) { Text("重新授权原文件") }
            if (warning.isNotEmpty()) Text(warning)
        }
        if (fixedPage == null && pages > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { index-- }, enabled = index > 0) { Text("上一页") }
            Text("${index + 1} / $pages", Modifier.padding(top = 12.dp))
            TextButton(onClick = { index++ }, enabled = index + 1 < pages) { Text("下一页") }
        }
        if (fixedPage != null && bitmap != null) actions(index + 1, pages, text)
    }
    if (large) Dialog(onDismissRequest = { large = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            var zoom by remember(index) { mutableFloatStateOf(1f) }
            var shift by remember(index) { mutableStateOf(Offset.Zero) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { large = false }) { Text("关闭", color = Color.White) }
                TextButton(onClick = { zoom = if (zoom == 1f) 2f else 1f; shift = Offset.Zero }) {
                    Text(if (zoom == 1f) "放大" else "还原", color = Color.White)
                }
            }
            if (fixedPage == null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(enabled = index > 0, onClick = { index-- }) { Text("上一页", color = Color.White) }
                Text("${index + 1} / $pages", Modifier.padding(12.dp), color = Color.White)
                TextButton(enabled = index + 1 < pages, onClick = { index++ }) { Text("下一页", color = Color.White) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer { clip = true }) {
                bitmap?.let { page ->
                    Image(page.asImageBitmap(), "第 ${index + 1} 页",
                        Modifier.fillMaxSize().pointerInput(index) {
                            detectTransformGestures { _, pan, factor, _ ->
                                zoom = (zoom * factor).coerceIn(1f, 5f)
                                val x = size.width * (zoom - 1f) / 2
                                val y = size.height * (zoom - 1f) / 2
                                shift = Offset((shift.x + pan.x).coerceIn(-x, x),
                                    (shift.y + pan.y).coerceIn(-y, y))
                            }
                        }.graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = shift.x
                            translationY = shift.y
                        })
                } ?: Text(if (failed) "读取失败" else "正在读取…", color = Color.White)
            }

        }
    }
}
