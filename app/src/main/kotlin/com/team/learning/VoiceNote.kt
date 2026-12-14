package com.team.learning

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import com.team.learning.core.ui.Panel
import java.io.File

@Suppress("DEPRECATION")
@Composable
internal fun VoiceNote(id: String) {
    val context = LocalContext.current
    val file = File(context.filesDir, "$id.m4a")
    val temp = File(context.filesDir, "$id.tmp")
    var exists by remember { mutableStateOf(file.exists()) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var error by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }

    fun stop() {
        player?.release()
        player = null
        val active = recorder ?: return
        recorder = null
        runCatching {
            active.stop()
            if (!context.store().contains(id)) return@runCatching
            check(temp.length() > 0 && temp.renameTo(file))
            exists = true
        }.onFailure { error = "录音太短或存储不足，请重新录制。" }
        active.release()
        temp.delete()
    }

    LifecycleStartEffect(id) { onStopOrDispose { stop() } }

    fun record() {
        error = ""
        runCatching {
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            recorder = r
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setOutputFile(temp)
            r.setMaxDuration(300000)
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) stop()
            }
            r.prepare()
            r.start()
        }.onFailure {
            recorder?.release()
            recorder = null
            temp.delete()
            error = "无法启动麦克风，请检查权限或稍后再试。"
        }
    }
    val permission = rememberLauncherForActivityResult(RequestPermission()) {
        if (it) record() else error = "未开启麦克风。可在系统应用权限中开启，其他功能不受影响。"
    }
    Panel("语音笔记") {
        Text(when {
            recorder != null -> "正在录音 · 离开页面或满 5 分钟自动保存"
            exists -> "已保存在本机 · 仅此课程可见"
            else -> "用麦克风记下一个疑问。每门课可保留一条，最长 5 分钟。"
        })
        if (error.isNotEmpty()) Text(error)
        Row {
            if (recorder != null) Button(onClick = { stop() }) { Text("停止并保存") }
            else if (!exists) OutlinedButton(onClick = {
                val mic = Manifest.permission.RECORD_AUDIO
                if (context.checkSelfPermission(mic) == PackageManager.PERMISSION_GRANTED) record()
                else permission.launch(mic)
            }) { Text("开始录音") }
            else {
                OutlinedButton(onClick = {
                    if (player != null) stop()
                    else runCatching {
                        val p = MediaPlayer()
                        player = p
                        p.setDataSource(file.path)
                        p.setOnCompletionListener { stop() }
                        p.prepare()
                        p.start()
                    }.onFailure { stop(); error = "录音暂时无法播放。" }
                }) { Text(if (player == null) "播放笔记" else "停止播放") }
                TextButton(onClick = { stop(); confirm = true }) { Text("删除录音") }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("删除这条录音？") },
        confirmButton = { TextButton(onClick = {
            exists = !file.delete() && file.exists()
            confirm = false
        }) { Text("删除") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } })
}
