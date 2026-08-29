package com.my.aiassist

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.my.aiassist.engine.AndroidInferenceProvider

import com.my.aiassist.engine.TavilySearchProvider

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val inferenceProvider = remember { AndroidInferenceProvider(applicationContext) }
            val webSearchProvider = remember { TavilySearchProvider() }
            App(
                inferenceProvider = inferenceProvider,
                webSearchProvider = webSearchProvider
            )
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}