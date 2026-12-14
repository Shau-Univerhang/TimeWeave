package com.team.learning.feature.planner

import com.team.learning.core.contract.*
import java.time.LocalDate

object PagePlanner : RecallPlanner {
    override fun plan(result: RecallResult, today: LocalDate): RecallPlan {
        val days = when (result.rating) {
            SelfRating.AGAIN -> 1L
            SelfRating.CLEAR -> 3L
        }
        return RecallPlan(result, today, today.plusDays(days))
    }
}
