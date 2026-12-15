package com.team.learning

import com.team.learning.core.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class DiscoverTest {
    private val now = LocalDateTime.of(2026, 12, 14, 9, 55)
    private val old = Material("old", "x", "原课件", "a")
    private val intro = Material("intro", "x", "第一章 课程介绍", "b")
    private val chapter = Material("chapter", "x", "第六章", "c")
    private val files = Library(docs = listOf(old, intro, chapter))
    private val topics = mapOf("chapter" to listOf(Topic(9, "正文", "可以直接学习的内容", 19)))
    private fun suggestions(lib: Library = files, minutes: Int = 5, paper: Boolean = false,
                            paused: Set<String> = emptySet()) =
        lib.suggestions(now.timestamp(), minutes, paper, mapOf("old" to 1, "intro" to 3),
            "intro", emptyMap(), topics, paused)

    @Test fun rejectCoverOutlineAndHousekeeping() {
        val body = "算法的实现过程\n第一步先确定输入输出的数据结构，第二步根据数据的特征选择相应的处理过程。"
        assertNull(topicPage(1, body))
        assertNull(topicPage(3, "教学内容、目标与要求\n$body"))
        assertNull(topicPage(4, "目录\n$body"))
        assertNull(topicPage(5, "联系方式\n$body"))
        assertEquals("算法的实现过程", topicPage(2, body)!!.heading)
        assertTrue(adminOnly("章节1 绪论"))
        assertTrue(adminOnly("课 程\n介 绍"))
        assertNull(topicPage(6, "关于某学科的教学\n$body"))
        assertFalse(adminOnly("第3章 算法实现"))
    }

    @Test fun oldDraftAndIntroDoNotBlockUsefulPages() {
        val row = suggestions().single()
        assertEquals("chapter", row.pick.doc)
        assertEquals(9, row.pick.page)
        assertEquals(Action.READ, row.pick.action)
        assertTrue(suggestions(paused = setOf("chapter")).isEmpty())
        assertEquals(Action.EXPLAIN, suggestions(minutes = 15, paper = true).first().pick.action)
    }

    @Test fun lessonBoundaries() {
        val school = files.copy(classes = listOf(ClassTime("a", "x", 1, 600, 660)))
        assertEquals(3, school.window(now.plusMinutes(2)).minutes)
        assertTrue(school.window(now.plusMinutes(5)).inClass)
        assertFalse(school.window(now.plusMinutes(65)).inClass)
    }

    @Test fun unverifiedLegacyReviewDoesNotResurface() {
        val lib = files.copy(history = listOf(Reflection("t", "old", 2, null,
            now.toLocalDate().toEpochDay(), false, 1, null, null, false, "")))
        assertTrue(lib.suggestions(now.timestamp(), 5, false, emptyMap(), null,
            emptyMap(), emptyMap(), emptySet()).isEmpty())
        assertTrue(lib.suggestions(now.timestamp(), 5, false, emptyMap(), "old", emptyMap(),
            mapOf("old" to listOf(Topic(6, "说明", "旧资料", 25))), emptySet()).isEmpty())
    }

    @Test fun cacheOnlyAcceptsCompleteEntries() {
        val data = decodeTopics("519|3\t9\t原理\t正文\n4\t坏记录\t标题\t内容")
        assertEquals(listOf(Topic(3, "原理", "正文", 9)), data)
    }

    @Test fun readingSkipsOnlyThatPageWithoutChangingAssessment() {
        val pages = mapOf("chapter" to listOf(Topic(3, "前文", "高分内容", 25),
            Topic(9, "第一项", "内容", 9), Topic(12, "第二项", "内容", 5)))
        val next = files.suggestions(now.timestamp(), 5, false, emptyMap(), "chapter",
            mapOf("chapter" to 9), pages, emptySet(), setOf("chapter" to 9))
        assertEquals(12, next.single().pick.page)
        assertTrue(files.history.isEmpty())
    }
}
