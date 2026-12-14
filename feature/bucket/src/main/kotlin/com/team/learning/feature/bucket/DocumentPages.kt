package com.team.learning.feature.bucket

import com.team.learning.core.contract.*

object DocumentPages : PageSource {
    override fun locate(courseId: Id, materialId: Id, page: Int, pageCount: Int): Reply<RecallPage> {
        if (courseId.isBlank() || materialId.isBlank()) return Reply.Fail(Code.INVALID)
        if (page !in 1..pageCount) return Reply.Fail(Code.NO_SOURCE)
        return Reply.Ok(RecallPage(courseId, Ref(materialId, page, null, null)))
    }
}
