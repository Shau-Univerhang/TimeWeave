package com.team.learning.core.ai

import com.team.learning.core.contract.*
// 真机适配入口。尚未接入 SDK，禁止用样例代替探测结果。
class UnavailableAi : LocalAi {
    override suspend fun capabilities() = Reply.Ok(
        Ability.entries.associateWith { Capability(false, "AIUnit 尚未接入") }
    )
    override suspend fun classify(fileId: Id) = Reply.Fail(Code.UNAVAILABLE)
    override suspend fun ocr(fileId: Id) = Reply.Fail(Code.UNAVAILABLE)
    override suspend fun extractTimes(raw: String, cleaned: String, reference: Long, zone: String) =
        Reply.Fail(Code.UNAVAILABLE)
}
