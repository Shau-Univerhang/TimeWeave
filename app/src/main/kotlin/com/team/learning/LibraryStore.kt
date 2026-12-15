package com.team.learning

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.room.withTransaction
import com.team.learning.core.contract.SelfRating
import com.team.learning.core.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID

internal fun newId() = UUID.randomUUID().toString()

internal object LibraryStore {
    @Volatile private var instance: LibraryDatabase? = null

    suspend fun open(context: Context): LibraryDatabase {
        val db = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, LibraryDatabase::class.java,
                "library.db").build().also { instance = it }
        }
        val prefs = context.store()
        db.withTransaction {
            val dao = db.dao()
            if (dao.imported() != 0) return@withTransaction
            for (id in prefs.getStringSet("ids", emptySet()).orEmpty()) {
                val uri = requireNotNull(prefs.getString("uri$id", null))
                dao.add(Course(id, prefs.getString(id, null) ?: "未命名课程"))
                dao.add(Material(id, id, "原课件", uri))
                for (r in prefs.reviews(id)) {
                    val key = "$id:${r.page}"
                    dao.record(Reflection(key, id, r.page, null, r.due.toEpochDay(),
                        r.rating == SelfRating.CLEAR, r.rounds, prefs.getString("task:$key", null),
                        prefs.getString("basis:$key", null), prefs.getBoolean("ai:$key", false), ""))
                }
            }
            dao.markImported(ImportState(1))
        }
        // Retire legacy copies only after the transaction commits. Drafts and page positions keep their IDs.
        if (prefs.contains("ids")) {
            val cleanup = prefs.edit()
            for (id in prefs.getStringSet("ids", emptySet()).orEmpty()) {
                for (r in prefs.reviews(id)) cleanup.removeExercise(id, r.page)
                cleanup.remove(id).remove("uri$id").remove("reviewPage$id").remove("rating$id")
                    .remove("due$id").remove("reviews$id")
            }
            cleanup.remove("ids").apply()
        }
        return db
    }
}

internal class LibraryModel(app: Application) : AndroidViewModel(app) {
    val library = MutableStateFlow<Library?>(null)
    val error = MutableStateFlow("")
    val saving = MutableStateFlow(false)
    val topics = MutableStateFlow<Map<String, List<Topic>>>(emptyMap())
    private lateinit var db: LibraryDatabase

    init {
        viewModelScope.launch {
            library.map { it?.docs.orEmpty() }.distinctUntilChanged().collectLatest { docs ->
                val ids = docs.map { it.id }.toSet()
                topics.value = topics.value.filterKeys { it in ids }
                // Interleave courses so the first suggestions don't all come from one large folder.
                val order = docs.groupBy { it.course }.values.flatMap { group ->
                    group.mapIndexed { i, doc -> i to doc }
                }.sortedBy { it.first }
                for ((_, file) in order) {
                    if (file.id in topics.value) continue
                    val pages = app.findTopics(file)
                    topics.value = topics.value + (file.id to pages)
                }
            }
        }
        viewModelScope.launch {
            try {
                db = LibraryStore.open(app)
                db.observe().collect { library.value = it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error.value = "无法读取本地资料库。已保留原数据，请检查存储空间后重启。"
            }
        }
    }

    fun change(done: () -> Unit = {}, action: suspend LibraryDao.() -> Unit) {
        if (saving.value) return
        saving.value = true
        viewModelScope.launch {
            try {
                db.withTransaction { db.dao().action() }
                runCatching { getApplication<Application>().getSystemService(NotificationManager::class.java).cancel(10) }
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error.value = "保存失败，请检查文件授权和存储空间后重试。"
            } finally {
                saving.value = false
            }
        }
    }

    fun delete(data: Library, doc: Material, entire: Boolean, done: () -> Unit) {
        val context = getApplication<Application>()
        val removed = if (entire) data.docs.filter { it.course == doc.course } else listOf(doc)
        change({
            val prefs = context.store().edit()
            for (file in removed) {
                prefs.clearRecall(file.id).remove("page${file.id}").remove("topics1:${file.id}").remove("later:${file.id}")
                    .remove("readDay:${file.id}").remove("readPages:${file.id}")
            }
            val kept = (data.docs - removed.toSet()).map { grantUri(Uri.parse(it.uri)) }.toSet()
            for (grant in removed.map { grantUri(Uri.parse(it.uri)) }.distinct()) {
                if (grant !in kept) runCatching {
                    context.contentResolver.releasePersistableUriPermission(grant, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            if (entire) {
                prefs.remove("day${doc.course}")
                File(context.filesDir, "${doc.course}.m4a").delete()
            }
            prefs.apply()
            done()
        }) {
            if (entire) remove(data.courses.first { it.id == doc.course }) else remove(doc)
        }
    }
}
