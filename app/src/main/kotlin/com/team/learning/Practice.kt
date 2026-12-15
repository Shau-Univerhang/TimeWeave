package com.team.learning

import android.content.SharedPreferences
import java.time.LocalDate
import com.team.learning.core.contract.SelfRating

internal fun interface QuestionModel {
    suspend fun ask(text: String): String
}

internal fun validQuestion(raw: String, source: String): String? {
    val text = raw.trim().replace('?', '？')
    val body = text.removeSuffix("？").trim()
    if (!text.endsWith('？') || body.length !in 4..95 || body.any { it in "<>？\n。" } ||
        body.none { it in '一'..'龥' }) return null
    val original = source.trim().trimEnd('。', '.', '？', '?')
    if (original.isBlank() || body.contains(original, ignoreCase = true)) return null
    return "$body？"
}

internal data class Exercise(val question: String, val reference: String, val model: Boolean = false,
                             val expected: String? = null)

internal fun termExercise(text: String): Exercise? {
    val part = keyPassage(text)
    val split = Regex("称为|是指|定义为|指的是|是|表示| means | is ").find(part) ?: return null
    val term = part.take(split.range.first).trim()
    if (term.length !in 2..18 || term.any { !it.isLetterOrDigit() && it != ' ' }) return null
    val rest = part.drop(split.range.first)
    if (rest.contains(term, ignoreCase = true) || rest.length < 7) return null
    return Exercise("按课件原词填空：____$rest", part, expected = term)
}

internal fun keyPassage(text: String): String {
    val normalized = text.replace(Regex("(?<=[a-zA-Z,])\\s*\\n\\s*(?=[a-z])"), " ")
        .replace(Regex("(?<=[一-龥，、]{12})[ \\t]*\\r?\\n[ \\t]*(?=[一-龥])"), "")
    val parts = normalized.split(Regex("[。！？；\\n]+")).map {
        it.trim().replace(Regex("^(?:[np]\\s+|[Ø•▪]\\s*)"), "").trim()
    }.filter { it.length in 9..350 && it.count(Char::isLetter) >= 7 && "http" !in it }
    return parts.maxByOrNull { part ->
        minOf(part.length, 65) + if (Regex("是|定义|表示|称为|指的是|决定| is | means ").containsMatchIn(part)) 65 else 0
    }.orEmpty()
}

internal fun localExercise(text: String): Exercise? {
    val part = keyPassage(text)
    if (part.isBlank()) return null
    val split = Regex("称为|是指|定义为|指的是|是|表示| means | is ").find(part)
    if (split != null && split.range.first in 2..32 && split.range.last < part.length - 4) {
        return Exercise("补全原句并说明含义：\n" + part.take(split.range.last + 1) + " ____", part)
    }
    val at = part.offsetByCodePoints(0, part.codePointCount(0, part.length) / 2)
    return Exercise("补全这句话，再举一个例子：\n" + part.take(at) + " ____", part)
}

internal data class ReviewEntry(val page: Int, val due: LocalDate, val rating: SelfRating, val rounds: Int)

internal fun decodeReviews(lines: Set<String>): List<ReviewEntry> = lines.mapNotNull {
    runCatching {
        val (page, day, rating, rounds) = it.split('|')
        ReviewEntry(page.toInt(), LocalDate.parse(day), SelfRating.valueOf(rating), rounds.toInt())
            .also { row -> require(row.page > 0 && row.rounds > 0) }
    }.getOrNull()
}.sortedWith(compareBy({ it.due }, { it.page }))

internal fun SharedPreferences.reviews(id: String): List<ReviewEntry> {
    val lines = getStringSet("reviews$id", null)
    if (lines != null) return decodeReviews(lines)
    val legacy = getInt("reviewPage$id", 0)
    return decodeReviews(setOf("$legacy|${getString("due$id", "")}|${getString("rating$id", "")}|1"))
}

internal fun List<ReviewEntry>.updatePage(page: Int, due: LocalDate, rating: SelfRating): Set<String> {
    val rounds = (find { it.page == page }?.rounds ?: 0) + 1
    return (filterNot { it.page == page } + ReviewEntry(page, due, rating, rounds))
        .map { "${it.page}|${it.due}|${it.rating}|${it.rounds}" }.toSet()
}
