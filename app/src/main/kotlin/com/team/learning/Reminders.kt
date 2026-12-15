package com.team.learning

import android.app.*
import android.content.*
import android.os.Build
import java.time.ZonedDateTime
import kotlinx.coroutines.*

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

internal fun Context.showReminder(test: Boolean = false, pending: Int = 0, urgent: Int = 0) {
    if (!canNotify()) return
    if (Build.VERSION.SDK_INT >= 33 &&
        checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED) return
    val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
    val note = Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_review)
        .setContentTitle(if (test) "织时有序 · 提醒预览" else "今天，留五分钟给自己")
        .setContentText(if (pending + urgent == 0) "打开课件，回顾一个知识点。" else "待复习 $pending 页 · 今天截止或逾期的作业 $urgent 项")
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setAutoCancel(true).setContentIntent(open).build()
    getSystemService(NotificationManager::class.java).notify(10, note)
}

class ReviewReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.scheduleReview()
        if (intent.action != "review") return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = LibraryStore.open(context.applicationContext).dao()
                val local = ZonedDateTime.now()
                val today = local.toLocalDate()
                if (dao.classes().conflict(local.toLocalDateTime(), 1) == null) {
                    val pending = dao.dueCount(today.toEpochDay())
                    val urgent = dao.urgentCount(today.plusDays(1).atStartOfDay(local.zone).toInstant().toEpochMilli())
                    if (context.store().getInt("minute", -1) >= 0) context.showReminder(false, pending, urgent)
                }
            } catch (_: Exception) {
                // A locked or unavailable store must not generate a stale notification.
            } finally {
                result.finish()
            }
        }
    }
}
