package com.team.learning

import android.app.*
import android.content.*
import android.os.Build
import java.time.ZonedDateTime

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

internal fun Context.showReminder(test: Boolean = false) {
    if (!canNotify()) return
    if (Build.VERSION.SDK_INT >= 33 &&
        checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED) return
    val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
    val today = java.time.LocalDate.now()
    val pending = store().getStringSet("ids", emptySet()).orEmpty().sumOf { id ->
        store().reviews(id).count { it.due <= today }
    }
    val note = Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_review)
        .setContentTitle(if (test) "织时有序 · 提醒预览" else "今天，留五分钟给自己")
        .setContentText(if (pending == 0) "打开课件，回顾一个知识点。" else "有 $pending 页待复习，去课程里看看吧。")
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setAutoCancel(true).setContentIntent(open).build()
    getSystemService(NotificationManager::class.java).notify(10, note)
}

class ReviewReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "review" && context.store().getInt("minute", -1) >= 0) {
            context.showReminder()
        }
        context.scheduleReview()
    }
}
