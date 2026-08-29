package com.my.aiassist.engine

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AndroidInferenceProvider(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main)
) : InferenceProvider {

    private val modelManager = ModelManager(context)
    private val inferenceEngine = InferenceEngineImpl.getInstance(context)

    private val _isModelAvailable = MutableStateFlow(modelManager.isModelAvailable)
    override val isModelAvailable: StateFlow<Boolean> = _isModelAvailable.asStateFlow()

    private val _isModelLoaded = MutableStateFlow(false)
    override val isModelLoaded: StateFlow<Boolean> = _isModelLoaded.asStateFlow()

    override val isDownloading: StateFlow<Boolean> = modelManager.isDownloading
    override val downloadProgress: StateFlow<Float> = modelManager.downloadProgress
    override val downloadError: StateFlow<String?> = modelManager.errorMessage

    init {
        scope.launch {
            inferenceEngine.state.collect { state ->
                _isModelLoaded.value = state is InferenceEngine.State.ModelReady || 
                                       state is InferenceEngine.State.Generating || 
                                       state is InferenceEngine.State.ProcessingUserPrompt
            }
        }
    }

    override suspend fun checkModelStatus() {
        _isModelAvailable.value = modelManager.isModelAvailable
    }

    override suspend fun downloadModel(): Boolean = withContext(Dispatchers.IO) {
        val success = modelManager.downloadModel()
        _isModelAvailable.value = modelManager.isModelAvailable
        if (success) {
            loadModel()
        }
        success
    }

    override suspend fun loadModel(): Boolean = withContext(Dispatchers.IO) {
        if (!modelManager.isModelAvailable) return@withContext false
        try {
            inferenceEngine.loadModel(modelManager.modelFile.absolutePath)
            _isModelLoaded.value = inferenceEngine.state.value is InferenceEngine.State.ModelReady
            _isModelLoaded.value
        } catch (e: Exception) {
            _isModelLoaded.value = false
            false
        }
    }

    override fun streamResponse(prompt: String, systemPrompt: String?): Flow<String> {
        return inferenceEngine.sendUserPrompt(prompt)
    }
}
