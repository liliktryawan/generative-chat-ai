package com.my.aiassist.engine

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface InferenceProvider {
    val isModelAvailable: StateFlow<Boolean>
    val isModelLoaded: StateFlow<Boolean>
    val isDownloading: StateFlow<Boolean>
    val downloadProgress: StateFlow<Float>
    val downloadError: StateFlow<String?>

    suspend fun checkModelStatus()
    suspend fun downloadModel(): Boolean
    suspend fun loadModel(): Boolean
    fun streamResponse(prompt: String, systemPrompt: String? = null): Flow<String>
}
