package com.team.learning

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.team.learning.core.ui.Panel
import java.time.LocalTime
import kotlinx.coroutines.launch

@Composable
internal fun ReminderCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = context.store()
    var minute by remember { mutableIntStateOf(prefs.getInt("minute", -1)) }
    var requested by rememberSaveable { mutableIntStateOf(-1) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    fun save(value: Int) {
        minute = value
        prefs.edit().putInt("minute", value).apply()
        if (value < 0) context.getSystemService(android.app.NotificationManager::class.java).cancel(10)
        context.scheduleReview()
        blocked = value >= 0 && !context.canNotify()
    }
    LifecycleResumeEffect(Unit) {
        if (context.canNotify()) {
            blocked = false
            if (minute >= 0) context.scheduleReview()
        } else if (minute >= 0) blocked = true
        onPauseOrDispose { }
    }
    val ask = rememberLauncherForActivityResult(RequestPermission()) {
        if (it) save(requested) else blocked = true
    }
    Panel("每日学习提醒") {
        Text(if (minute < 0) "选一个方便学习的时间。开启后，每天发送一条通知。"
            else "每天 ${LocalTime.of(minute / 60, minute % 60)} 左右提醒 · 系统省电可能延迟")
        if (blocked) {
            Text("通知未获允许，请检查系统通知开关和「每日学习」类别。")
            TextButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }) { Text("打开通知设置") }
        }
        OutlinedButton(onClick = {
            val initial = if (minute >= 0) minute else 1200
            TimePickerDialog(context, { _, h, m ->
                requested = h * 60 + m
                if (context.canNotify()) save(requested)
                else if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                else blocked = true
            }, initial / 60, initial % 60, true).show()
        }) { Text(if (minute < 0) "选择提醒时间" else "修改时间") }
        if (minute >= 0) {
            if (!blocked) TextButton(onClick = { scope.launch { context.deliverReview(true) } }) { Text("发送测试通知") }
            TextButton(onClick = { save(-1) }) { Text("关闭提醒") }
        }
    }
}
