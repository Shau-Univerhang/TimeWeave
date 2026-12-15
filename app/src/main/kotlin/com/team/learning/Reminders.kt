package com.team.learning

import android.app.*
import android.content.*
import android.os.Build
import java.time.ZonedDateTime
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

internal fun nextReview(now: ZonedDateTime, minute: Int): ZonedDateTime {
    fun at(day: ZonedDateTime) = day.toLocalDate().atTime(minute / 60, minute % 60).atZone(now.zone)
    return at(now).takeIf { it > now } ?: at(now.plusDays(1))
}

internal const val CHANNEL = "daily_review"
internal fun Context.store() = getSharedPreferences("courses", Context.MODE_PRIVATE)
internal fun Context.canNotify(): Boolean {
    val manager = getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel(CHANNEL, "每日学习", NotificationManager.IMPORTANCE_HIGH))
    return manager.areNotificationsEnabled() &&
        manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
}

internal fun Context.scheduleReview() {
    val manager = getSystemService(AlarmManager::class.java)
    val alarm = PendingIntent.getBroadcast(this, 2, Intent(this, ReviewReceiver::class.java)
        .setAction("review"), PendingIntent.FLAG_IMMUTABLE)
    manager.cancel(alarm)
    val minute = store().getInt("minute", -1)
    if (minute in 0..1439 && canNotify()) {
        val next = nextReview(ZonedDateTime.now(), minute)
        manager.set(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), alarm)
    }
}

internal fun Context.showReminder(test: Boolean = false, pending: Int = 0, urgent: Int = 0, choice: Suggestion? = null) {
    if (!canNotify()) return
    if (Build.VERSION.SDK_INT >= 33 &&
        checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED) return
    val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val key = newId()
    store().edit().putString("offerKey", key).apply()
    if (choice != null) intent.putExtra("offerKey", key).putExtra("offerDoc", choice.pick.doc)
        .putExtra("offerPage", choice.pick.page).putExtra("offered", System.currentTimeMillis())
    val open = PendingIntent.getActivity(this, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val summary = if (pending + urgent == 0) "打开课件，回顾一个知识点。" else "待复习 $pending 页 · 今天截止或逾期的作业 $urgent 项"
    val note = Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_review)
        .setContentTitle(if (test) "织时有序 · 提醒预览" else choice?.let { "${it.minutes} 分钟 · ${it.title}" } ?: "今天的学习安排")
        .setContentText(choice?.let { "第 ${it.pick.page} 页 · ${it.pick.why}" } ?: summary)
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setAutoCancel(true).setContentIntent(open).build()
    getSystemService(NotificationManager::class.java).notify(10, note)
}

internal suspend fun Context.deliverReview(test: Boolean = false) {
    val db = LibraryStore.open(applicationContext)
    val local = ZonedDateTime.now()
    val data = db.observe().first()
    val window = data.window(local.toLocalDateTime())
    if (!test && window.inClass) return
    val today = local.toLocalDate()
    val pending = data.reviews.count { it.due <= today.toEpochDay() }
    val urgent = data.work.count { !it.submitted && it.deadline.local().toLocalDate() <= today }
    val prefs = store()
    if (!test && prefs.getInt("minute", -1) < 0) return
    val choice = if (prefs.getBoolean("suggest", true)) {
        val topics = data.docs.associate { it.id to decodeTopics(prefs.getString("topics1:${it.id}", "").orEmpty()) }
        recommend(data, local.toInstant().toEpochMilli(), window.minutes, false,
            prefs.getString("active", null), topics).firstOrNull()
    } else null
    showReminder(test, pending, urgent, choice)
}

class ReviewReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.scheduleReview()
        if (intent.action != "review") return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                context.deliverReview()
            } catch (_: Exception) {
                // A locked or unavailable store must not generate a stale notification.
            } finally {
                result.finish()
            }
        }
    }
}
