package com.team.learning.core.data

import androidx.room.*
import kotlinx.coroutines.flow.map

@Entity
data class Course(@PrimaryKey val id: String, val name: String)

@Entity(foreignKeys = [ForeignKey(entity = Course::class, parentColumns = ["id"],
    childColumns = ["course"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["course", "uri"], unique = true)])
data class Material(@PrimaryKey val id: String, val course: String, val name: String, val uri: String)

@Entity(foreignKeys = [ForeignKey(entity = Material::class, parentColumns = ["id"],
    childColumns = ["doc"], onDelete = ForeignKey.CASCADE)], indices = [Index("doc")])
data class Homework(@PrimaryKey val id: String, val doc: String, val page: Int,
                    val title: String, val deadline: Long, val planned: Long, val submitted: Boolean = false)

@Entity(foreignKeys = [ForeignKey(entity = Course::class, parentColumns = ["id"],
    childColumns = ["course"], onDelete = ForeignKey.CASCADE)], indices = [Index("course")])
data class ClassTime(@PrimaryKey val id: String, val course: String, val weekday: Int,
                     val start: Int, val end: Int)

// Each row is an immutable attempt. The latest row per page also supplies its review plan.
@Entity(foreignKeys = [ForeignKey(entity = Material::class, parentColumns = ["id"],
    childColumns = ["doc"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["doc", "page"]), Index(value = ["token"], unique = true)])
data class Reflection(val token: String, val doc: String, val page: Int, val completed: Long?,
                      val due: Long, val clear: Boolean, val rounds: Int,
                      val question: String?, val quote: String?, val model: Boolean, val answer: String,
                      val expected: String? = null, val correct: Boolean? = null, val hinted: Boolean = false,
                      @PrimaryKey(autoGenerate = true) val seq: Long = 0)

@Entity(foreignKeys = [ForeignKey(entity = Material::class, parentColumns = ["id"],
    childColumns = ["doc"], onDelete = ForeignKey.CASCADE)], primaryKeys = ["doc", "page"])
data class PageNote(val doc: String, val page: Int, val body: String)

@Entity
data class ImportState(@PrimaryKey val version: Int)

data class Library(
    val courses: List<Course> = emptyList(), val docs: List<Material> = emptyList(),
    val work: List<Homework> = emptyList(), val classes: List<ClassTime> = emptyList(),
    val history: List<Reflection> = emptyList(), val notes: List<PageNote> = emptyList()
) {
    val reviews = history.distinctBy { it.doc to it.page }.sortedWith(compareBy({ it.due }, { it.page }))
    fun courseName(id: String) = courses.find { it.id == id }?.name.orEmpty()
    fun label(id: String): String = docs.find { it.id == id }?.let { courseName(it.course) + " · " + it.name }.orEmpty()
}

@Dao
interface LibraryDao {
    @Query("SELECT * FROM Course ORDER BY name, id") suspend fun courses(): List<Course>
    @Query("SELECT * FROM Material ORDER BY name, id") suspend fun docs(): List<Material>
    @Query("SELECT * FROM Homework ORDER BY submitted, deadline, id") suspend fun work(): List<Homework>
    @Query("SELECT * FROM ClassTime ORDER BY weekday, start") suspend fun classes(): List<ClassTime>
    @Query("SELECT * FROM Reflection ORDER BY seq DESC") suspend fun history(): List<Reflection>
    @Query("SELECT * FROM PageNote") suspend fun notes(): List<PageNote>
    @Query("SELECT COUNT(*) FROM ImportState WHERE version=1") suspend fun imported(): Int
    @Insert suspend fun markImported(state: ImportState)
    @Insert suspend fun add(course: Course)
    @Insert suspend fun add(doc: Material)
    @Insert suspend fun add(slot: ClassTime)
    @Upsert suspend fun save(work: Homework)
    @Upsert suspend fun save(note: PageNote)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun record(row: Reflection): Long
    @Delete suspend fun remove(course: Course)
    @Delete suspend fun remove(doc: Material)
    @Delete suspend fun remove(slot: ClassTime)
    @Delete suspend fun remove(work: Homework)
    @Delete suspend fun remove(note: PageNote)
    @Query("DELETE FROM Reflection WHERE doc=:doc AND page=:page")
    suspend fun forget(doc: String, page: Int)
    @Query("SELECT COUNT(*) FROM Reflection WHERE due<=:day AND seq IN (SELECT MAX(seq) FROM Reflection GROUP BY doc, page)")
    suspend fun dueCount(day: Long): Int
    @Query("SELECT COUNT(*) FROM Homework WHERE submitted=0 AND deadline<:until")
    suspend fun urgentCount(until: Long): Int
}

@Database(entities = [Course::class, Material::class, Homework::class, ClassTime::class,
    Reflection::class, PageNote::class, ImportState::class], version = 1, exportSchema = true)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun dao(): LibraryDao
    fun observe() = invalidationTracker.createFlow("Course", "Material", "Homework", "ClassTime",
        "Reflection", "PageNote").map {
        withTransaction {
            with(dao()) { Library(courses(), docs(), work(), classes(), history(), notes()) }
        }
    }
}
