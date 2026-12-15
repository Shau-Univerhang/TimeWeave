package com.team.learning

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.team.learning.core.data.Material
import kotlinx.coroutines.*

internal data class Topic(val page: Int, val heading: String, val excerpt: String, val score: Int)

private val housekeeping = Regex(
    "课程介绍|课程要求|课程说明|教学大纲|考核方式|评分标准|教学目标|课程安排|参考书|教学内容|内容目录|^目录|^提纲|绪论|序论|导论|前言|课程概述|编译概述|^ch00|syllabus|course introduction|^outline|^contents|^introduction$",
    RegexOption.IGNORE_CASE)
private val bullets = Regex("""^[^\p{L}\p{N}]+""")
private val signal = Regex("例如|示例|举例|定义|算法|步骤|原理|关系|规则|过程|问题|操作|实现|方法|条件|区别|表示|作用|称为|example|defined|algorithm|procedure", RegexOption.IGNORE_CASE)
private val privateLine = Regex("@|https?://|手机号|联系方式|授课教师|办公地点|QQ群|微信群|学号|电话|邮箱|[0-9]{10,}")

private val spacing = Regex("\\s+")
internal fun adminOnly(name: String) = housekeeping.containsMatchIn(name.trim()) ||
    housekeeping.containsMatchIn(name.replace(spacing, ""))

internal fun topicPage(page: Int, text: String): Topic? {
    if (page < 2 || privateLine.containsMatchIn(text)) return null
    val lines = text.lines().map { it.replace(bullets, "").trim().replace(spacing, " ").removePrefix("n ") }
        .filter { line -> line.count(Char::isLetter) >= 2 }.distinct()
    val heading = lines.firstOrNull() ?: return null
    if (adminOnly(heading) || heading.startsWith("关于") || heading.length > 72 || lines.size < 2) return null
    val body = lines.drop(1).joinToString("  ")
    if (body.count(Char::isLetter) < 28 || adminOnly(body.take(55))) return null
    val signals = signal.findAll(body).take(4).count()
    val score = signals * 3 + (if (signal.containsMatchIn(heading)) 5 else 0) +
        (if (heading.length in 3..32) 3 else 0) + minOf(body.length / 32, 5)
    val excerpt = lines.drop(1).firstOrNull { it.length >= 14 && signal.containsMatchIn(it) }
        ?: lines.drop(1).firstOrNull { it.length >= 12 } ?: body
    return Topic(page, heading.take(48), excerpt.take(86), score)
}

internal suspend fun Context.findTopics(file: Material): List<Topic> = withContext(Dispatchers.IO) {
    val uri = Uri.parse(file.uri)
    if (Build.VERSION.SDK_INT < 35 || adminOnly(file.name)) return@withContext emptyList()
    try {
        if (contentResolver.getType(uri) != "application/pdf") return@withContext emptyList()
        if (file.name == "原课件") {
            val actual = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
            if (actual == null || adminOnly(actual)) {
                store().edit().remove("topics1:${file.id}").apply()
                return@withContext emptyList()
            }
        }
        val key = "topics1:${file.id}"
        val prefs = store()
        val found = mutableListOf<Topic>()
        contentResolver.openFileDescriptor(uri, "r")!!.use { fd ->
            val cacheKey = "v2:${fd.statSize}|"
            val cached = prefs.getString(key, null)
            if (fd.statSize > 0 && cached != null && cached.startsWith(cacheKey) && file.name != "原课件") {
                return@withContext decodeTopics(cached)
            }
            PdfRenderer(fd).use { pdf ->
                val cover = pdf.openPage(0).use { it.textContents.joinToString(" ") { chunk -> chunk.text } }
                if (adminOnly(cover.take(450))) {
                    prefs.edit().remove(key).apply()
                    return@withContext emptyList()
                }
                for (i in 1 until minOf(pdf.pageCount, 18)) {
                    ensureActive()
                    pdf.openPage(i).use { p ->
                        val text = p.textContents.joinToString("\n") { it.text }.take(3500)
                        topicPage(i + 1, text)?.let { found += it }
                    }
                }
            }
            // Keep neighbouring pages too. Ranking is only used to select the first topic.
            val selected = found.sortedByDescending { it.score }
            ensureActive()
            if (selected.isNotEmpty()) prefs.edit().putString(key, cacheKey + selected.joinToString("\n") {
                "${it.page}\t${it.score}\t${it.heading}\t${it.excerpt}"
            }).apply()
            selected
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
}

internal fun decodeTopics(cached: String): List<Topic> =
    cached.substringAfter('|', "").lines().mapNotNull { line ->
        val fields = line.split('\t')
        if (fields.size != 4) return@mapNotNull null
        val page = fields[0].toIntOrNull() ?: return@mapNotNull null
        val score = fields[1].toIntOrNull() ?: return@mapNotNull null
        if (fields[2].startsWith("关于") || adminOnly(fields[2])) return@mapNotNull null
        Topic(page, fields[2], fields[3].removePrefix("n "), score)
    }
