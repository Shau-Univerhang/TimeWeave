package com.team.learning.core.ui

import com.team.learning.core.contract.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun StudyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF83D5C3), onPrimary = Color(0xFF00382F), background = Color(0xFF101916),
        onBackground = Color(0xFFE2EFE9), secondaryContainer = Color(0xFF21463B),
        onSecondaryContainer = Color(0xFFCFF5E5), surface = Color(0xFF1A2724)
    ) else lightColorScheme(
        primary = Color(0xFF176459), onPrimary = Color.White, background = Color(0xFFF4F6F3),
        onBackground = Color(0xFF152F2C), secondaryContainer = Color(0xFFD3EEE2),
        onSecondaryContainer = Color(0xFF104D42), surface = Color.White
    ), content = content)
}

@Composable
fun Panel(title: String, accent: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
        color = if (accent) colors.primary else colors.surface) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

fun dateTime(at: Long, zone: String): String =
    Instant.ofEpochMilli(at).atZone(ZoneId.of(zone)).format(DateTimeFormatter.ofPattern("MM 月 dd 日  HH:mm"))
