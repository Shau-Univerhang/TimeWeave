package com.team.learning.feature.bucket

import com.team.learning.core.contract.*
import java.util.UUID

class SampleBucket(private val store: StudyStore, private val lesson: Lesson, private val ai: LocalAi) : Bucket {
    override suspend fun inspect(localFileId: Id): Reply<Draft> {
        val blocks = when (val r = ai.ocr(localFileId)) {
            is Reply.Fail -> return r
            is Reply.Ok -> r.value
        }
        val raw = blocks.joinToString(" ") { it.text }
        if (raw.isBlank()) return Reply.Fail(Code.NO_SOURCE)
        val times = when (val r = ai.extractTimes(raw, raw, lesson.start, lesson.zone)) {
            is Reply.Fail -> return r
            is Reply.Ok -> r.value.map {
                Candidate(raw.substring(it.start, it.endExclusive), Ref(localFileId, 1, null, null), null)
            }
        }
        return Reply.Ok(Draft(localFileId, times, listOf(lesson.courseId), store.read()?.let { localFileId }))
    }

    override suspend fun confirm(input: Confirm): Reply<Saved> = store.edit { old ->
        if (input.draftId != lesson.fileId || input.courseId != lesson.courseId ||
            input.title.isBlank() || input.zone != lesson.zone) return@edit old to Reply.Fail(Code.INVALID)
        val saved = old ?: Study(input.title, input.dueAt, input.reminderAt ?: lesson.start,
            if (input.dueAt != null || !input.submission.isNullOrBlank()) UUID.randomUUID().toString() else null,
            UUID.randomUUID().toString())
        saved to Reply.Ok(Saved(lesson.fileId, saved.assignmentId))
    }

    override suspend fun search(courseId: Id, query: String): Reply<List<Ref>> {
        if (courseId != lesson.courseId || store.read() == null) return Reply.Ok(emptyList())
        return Reply.Ok(buildList {
            if (lesson.notice.contains(query)) add(Ref(lesson.fileId, 1, null, null))
            if (lesson.text.contains(query)) add(Ref(lesson.materialId, lesson.page, null, null))
        })
    }
}
