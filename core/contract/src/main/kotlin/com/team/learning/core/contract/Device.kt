package com.team.learning.core.contract

enum class Ability { CLASSIFY, OCR, EXTRACT_TIMES }
data class Capability(val available: Boolean, val reason: String)
data class Region(val left: Float, val top: Float, val right: Float, val bottom: Float)
data class Block(val text: String, val bounds: Region?, val confidence: Double?)
data class TimeMatch(val start: Int, val endExclusive: Int, val candidates: List<Long>)

interface LocalAi {
    suspend fun capabilities(): Reply<Map<Ability, Capability>>
    suspend fun classify(fileId: Id): Reply<String>
    suspend fun ocr(fileId: Id): Reply<List<Block>>
    suspend fun extractTimes(raw: String, cleaned: String, reference: Long, zone: String): Reply<List<TimeMatch>>
}

interface Reminders {
    suspend fun schedule(taskId: Id, version: Long, at: Long): Reply<Unit>
    suspend fun cancel(taskId: Id): Reply<Unit>
}
