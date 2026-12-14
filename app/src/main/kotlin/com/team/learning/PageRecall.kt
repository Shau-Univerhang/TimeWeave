package com.team.learning

import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.team.learning.core.contract.*
import com.team.learning.core.ui.Panel
import com.team.learning.feature.assessment.PageAssessment
import com.team.learning.feature.bucket.DocumentPages
import com.team.learning.feature.coach.PageCoach
import com.team.learning.feature.planner.PagePlanner
import com.team.learning.feature.session.PageSessions
import java.time.LocalDate

internal fun SharedPreferences.Editor.clearRecall(id: Id) =
    remove("draftPage$id").remove("answer$id").remove("checking$id")
        .remove("reviewPage$id").remove("rating$id").remove("due$id")

@Composable
internal fun PageRecall(id: Id, uri: Uri, today: LocalDate) {
    val prefs = LocalContext.current.store()
    // One document per course in this version. Never send a content URI to a feature.
    fun start(page: Int, count: Int): RecallSession? {
        val located = DocumentPages.locate(id, id, page, count)
        if (located !is Reply.Ok) return null
        return PageSessions.start(PageCoach.prompt(located.value))
    }
    // Restored references are verified against the actual file before rating.
    fun restore(page: Int): RecallSession? {
        if (page < 1) return null
        val ref = RecallPage(id, Ref(id, page, null, null))
        return PageSessions.start(PageCoach.prompt(ref))
    }
    var session by remember(id) {
        val saved = prefs.getInt("draftPage$id", 0)
        val phase = if (prefs.getBoolean("checking$id", false)) RecallPhase.CHECKING else RecallPhase.WRITING
        mutableStateOf(restore(saved)?.copy(answer = prefs.getString("answer$id", "").orEmpty(), phase = phase))
    }
    var due by remember(id) { mutableStateOf(prefs.getString("due$id", null)) }
    fun save(next: RecallSession?) {
        val edit = prefs.edit()
        if (next == null) edit.remove("draftPage$id").remove("answer$id").remove("checking$id")
        else edit.putInt("draftPage$id", next.prompt.page.source.page!!)
            .putString("answer$id", next.answer).putBoolean("checking$id", next.phase == RecallPhase.CHECKING)
        edit.apply()
        session = next
    }
    val active = session
    if (active == null) {
        val date = due?.let { LocalDate.parse(it) }
        if (date != null) {
            val page = prefs.getInt("reviewPage$id", 0)
            val label = if (prefs.getString("rating$id", "") == SelfRating.AGAIN.name) "还需练习" else "能讲清楚"
            Panel(if (date <= today) "今天待复习" else "下次复习 · $date") {
                Text("第 $page 页   ·   上次自评：$label")
                Button(onClick = { save(restore(page)) }) { Text("再次回忆第 $page 页") }
                Text("每门课保留一条计划。完成新自评后会更新计划。", style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinePreview(id, uri) { page, count ->
            Button(onClick = { save(start(page, count)) }) { Text("隐藏第 $page 页，开始回忆") }
        }
        return
    }

    val page = active.prompt.page.source.page!!
    if (active.phase == RecallPhase.WRITING) {
        Panel("第 $page 页 · 自主回忆") {
            Text(active.prompt.instruction)
            OutlinedTextField(active.answer, { save(active.copy(answer = it.take(1000))) },
                label = { Text("我的回忆") }, minLines = 3)
            Button(enabled = active.answer.isNotBlank(), onClick = {
                val checked = PageSessions.check(active)
                if (checked is Reply.Ok) save(checked.value)
            }) { Text("对照原页") }
            Text("切换页面会保留草稿。", style = MaterialTheme.typography.bodySmall)
        }
    } else {
        Panel("第 $page 页 · 我的回忆") { Text(active.answer) }
        OutlinePreview(id, uri, fixedPage = page) { _, _ ->
            Text("对照原页，你能讲清楚这个知识点吗？")
            fun finish(rating: SelfRating) {
                val result = PageAssessment.rate(active, rating)
                if (result !is Reply.Ok) return
                val plan = PagePlanner.plan(result.value, LocalDate.now())
                prefs.edit().clearRecall(id).putInt("reviewPage$id", page)
                    .putString("rating$id", rating.name).putString("due$id", plan.due.toString()).apply()
                due = plan.due.toString()
                session = null
            }
            Button(onClick = { finish(SelfRating.AGAIN) }) { Text("还需练习") }
            OutlinedButton(onClick = { finish(SelfRating.CLEAR) }) { Text("能讲清楚") }
        }
    }
    TextButton(onClick = { save(null) }) { Text("放弃本次回忆并清除草稿") }
}
