package com.team.learning.core.data

import com.team.learning.core.contract.*
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// 单课程联调专用表。题目、原文由 dev 资源提供，数据库只保存用户操作。
@Entity
data class Checkpoint(
    @PrimaryKey val slot: Int, val title: String, val dueAt: Long?, val plannedAt: Long,
    val assignmentId: String?, val taskId: String, val version: Long, val submitted: Boolean,
    val stage: Int, val round: Int, @Embedded(prefix = "session_") val session: Session?
)

@Entity
data class AttemptRow(
    @PrimaryKey val seq: Long, @Embedded val attempt: Attempt,
    @Embedded(prefix = "grade_") val grade: Grade, val revoked: Boolean
)

@Dao
interface StudyDao {
    @Query("SELECT * FROM Checkpoint WHERE slot = 1") suspend fun checkpoint(): Checkpoint?
    @Query("SELECT * FROM AttemptRow ORDER BY seq") suspend fun attempts(): List<AttemptRow>
    @Upsert suspend fun save(row: Checkpoint)
    @Upsert suspend fun save(rows: List<AttemptRow>)
    @Query("DELETE FROM Checkpoint") suspend fun clearCheckpoint()
    @Query("DELETE FROM AttemptRow") suspend fun clearAttempts()
}

@Database(entities = [Checkpoint::class, AttemptRow::class], version = 1, exportSchema = true)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun dao(): StudyDao
}

class RoomStudyStore(private val db: StudyDatabase) : StudyStore {
    private val dao = db.dao()
    override val changes: Flow<Study?> =
        db.invalidationTracker.createFlow("Checkpoint", "AttemptRow").map { read() }

    private suspend fun load(): Study? {
        val c = dao.checkpoint() ?: return null
        return Study(c.title, c.dueAt, c.plannedAt, c.assignmentId, c.taskId, c.version,
            c.submitted, c.stage, c.round, c.session,
            dao.attempts().map { Record(it.attempt, it.grade, it.revoked) })
    }

    override suspend fun read() = db.withTransaction { load() }

    override suspend fun <T> edit(change: (Study?) -> Pair<Study?, Reply<T>>): Reply<T> =
        db.withTransaction {
            val before = load()
            val (s, reply) = change(before)
            if (reply is Reply.Ok && s != null && s != before) {
                dao.save(Checkpoint(1, s.title, s.dueAt, s.plannedAt, s.assignmentId, s.taskId,
                    s.version, s.submitted, s.stage, s.round, s.session))
                if (s.records != before?.records) {
                    dao.clearAttempts()
                    dao.save(s.records.mapIndexed { i, r ->
                        AttemptRow(i.toLong(), r.attempt, r.grade, r.revoked)
                    })
                }
            }
            reply
        }

    override suspend fun reset() = db.withTransaction {
        dao.clearAttempts()
        dao.clearCheckpoint()
    }
}
