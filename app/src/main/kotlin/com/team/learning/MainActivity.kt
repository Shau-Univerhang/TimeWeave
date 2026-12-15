package com.team.learning

import com.team.learning.core.contract.*
import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.*
import com.team.learning.core.ui.StudyTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class LearningApp : Application()

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val library: LibraryModel by viewModels()
    private val model: LearningViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { StudyTheme { CourseHome(library) { LearningRoot(model) } } }
    }
}

@Composable
private fun LearningRoot(model: LearningViewModel) {
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    val tabs = listOf("今天" to Icons.Default.Home, "资料" to Icons.AutoMirrored.Filled.List,
        "计划" to Icons.Default.DateRange, "学习" to Icons.Default.PlayArrow, "设置" to Icons.Default.Settings)
    fun go(route: String) = nav.navigate(route) {
        popUpTo("今天") { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    Scaffold(bottomBar = {
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            tabs.forEach { (label, icon) ->
                NavigationBarItem(selected = current?.destination?.route == label,
                    onClick = { go(label) }, label = { Text(label) }, icon = { Icon(icon, null) })
            }
        }
    }) { padding ->
        NavHost(nav, startDestination = "今天", modifier = Modifier.padding(padding)) {
            tabs.forEach { (name, _) ->
                composable(name) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (name == "今天") BrandHeader()
                        else Text(name, style = MaterialTheme.typography.headlineLarge)
                        if (name == "设置") BrandHeader(showEnglish = true)
                        FlavorPage(name, model, ::go)
                    }
                }
            }
        }
    }
}

@Composable
internal fun BrandHeader(showEnglish: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.brand_name), style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.brand_slogan), style = MaterialTheme.typography.bodyMedium)
        if (showEnglish) {
            Text(stringResource(R.string.brand_slogan_en), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
