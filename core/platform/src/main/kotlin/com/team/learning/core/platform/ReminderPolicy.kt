package com.team.learning.core.platform

import com.team.learning.core.contract.*
fun canNotify(task: Task, expectedVersion: Long, now: Long, active: Boolean,
              enabled: Boolean, permitted: Boolean, protected: Boolean, sent: Boolean): Boolean =
    active && enabled && permitted && !protected && !sent && task.version == expectedVersion &&
        task.plannedAt?.let { it <= now } == true && task.dueAt?.let { now < it } != false
