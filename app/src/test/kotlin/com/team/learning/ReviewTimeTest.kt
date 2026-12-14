package com.team.learning

import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewTimeTest {
    private val now = ZonedDateTime.parse("2026-12-14T19:00:00+08:00")

    @Test fun upcomingTimeIsToday() {
        assertEquals(now.plusHours(1), nextReview(now, 1200))
    }

    @Test fun sameTimeDoesNotRepeatImmediately() {
        assertEquals(now.plusDays(1), nextReview(now, 1140))
    }

    @Test fun midnightRollsOver() {
        assertEquals(now.plusHours(5), nextReview(now, 0))
    }
}
