package com.team.learning.feature.coach

import com.team.learning.core.contract.*

object PageCoach : RecallCoach {
    override fun prompt(page: RecallPage) = RecallPrompt(page,
        "不看第 ${page.source.page} 页，用自己的话写下一个要点，再举一个例子。")
}
