package com.my.aiassist

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.viewmodel.compose.viewModel
import com.my.aiassist.engine.InferenceProvider
import com.my.aiassist.ui.ChatScreen
import com.my.aiassist.ui.theme.AIAssistTheme
import com.my.aiassist.viewmodel.ChatViewModel

import com.my.aiassist.engine.WebSearchProvider

@Composable
fun App(
    inferenceProvider: InferenceProvider? = null,
    webSearchProvider: WebSearchProvider? = null
) {
    AIAssistTheme {
        val viewModel: ChatViewModel = viewModel { ChatViewModel(inferenceProvider, webSearchProvider) }
        ChatScreen(viewModel = viewModel)
    }
}

@Preview
@Composable
fun AppPreview() {
    App()
}