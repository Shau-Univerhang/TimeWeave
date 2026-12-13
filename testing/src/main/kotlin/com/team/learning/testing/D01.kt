package com.team.learning.testing

import com.team.learning.core.contract.*
import java.time.ZoneId
import java.time.LocalDateTime

object D01 : AnswerKey {
    private fun id(n: Int) = "00000000-0000-4000-8000-" + n.toString().padStart(12, '0')
    private const val zone = "Asia/Shanghai"
    fun time(value: String) = LocalDateTime.parse(value).atZone(ZoneId.of(zone)).toInstant().toEpochMilli()
    val lesson = Lesson(
        id(1), "操作系统", id(2), "本周五 18:00 前在课程平台提交第三章作业。",
        id(3), 8, "页号 0 → 页框 3     页号 1 → 页框 7     页号 2 → 页框 5", id(4), zone,
        time("2026-12-14T09:55"), time("2026-12-18T18:00"),
        listOf(
            Question(id(5), "页号 2 对应哪个页框？", listOf("2", "5", "7"), "先找页号为 2 的行，再读右侧页框号。"),
            Question(id(6), "页号 1 对应哪个页框？", listOf("1", "3", "7"), "先找页号为 1 的行，再读右侧页框号。")
        )
    )
    override fun verifiedAnswer(itemId: Id) = when (itemId) {
        id(5) -> "5"
        id(6) -> "7"
        else -> null
    }
}

class FixtureAi(private val lesson: Lesson) : LocalAi {
    var fault: Code? = null
    override suspend fun capabilities() = Reply.Ok(
        Ability.entries.associateWith { Capability(it != Ability.CLASSIFY, "仅限 D01 模拟数据") }
    )
    override suspend fun classify(fileId: Id) = Reply.Fail(Code.UNAVAILABLE)
    override suspend fun ocr(fileId: Id): Reply<List<Block>> {
        if (fileId != lesson.fileId) return Reply.Fail(Code.UNAVAILABLE)
        fault?.let { return Reply.Fail(it) }
        return Reply.Ok(listOf(Block(lesson.notice, null, null)))
    }
    override suspend fun extractTimes(raw: String, cleaned: String, reference: Long, zone: String) =
        if (raw == lesson.notice && zone == lesson.zone)
            Reply.Ok(listOf(TimeMatch(0, raw.indexOf(" 前"), listOf(lesson.due))))
        else Reply.Fail(Code.UNAVAILABLE)
}
