package com.team.learning

import com.team.learning.core.contract.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.team.learning.core.ai.UnavailableAi
import com.team.learning.core.ui.Panel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@HiltViewModel
class LearningViewModel @Inject constructor() : ViewModel() {
    private val status = MutableStateFlow("正在检查能力")
    val state = status.asStateFlow()
    init {
        viewModelScope.launch {
            status.value = UnavailableAi().capabilities().value.getValue(Ability.OCR).reason
        }
    }
}

@Composable
fun FlavorPage(name: String, model: LearningViewModel, go: (String) -> Unit) {
    val status by model.state.collectAsStateWithLifecycle()
    Panel("真机版 · 工程联调") {
        Text(status)
        Text("当前仅开放导航与能力状态。$name 页面尚未接入真实资料。")
        Text("未请求文件和通知权限，未开启云端服务。")
    }
}
