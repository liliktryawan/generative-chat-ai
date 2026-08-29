package com.my.aiassist.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

class InferenceEngineImpl private constructor(context: Context) : InferenceEngine {

    private val _state = MutableStateFlow<InferenceEngine.State>(InferenceEngine.State.Uninitialized)
    override val state: StateFlow<InferenceEngine.State> = _state.asStateFlow()

    init {
        try {
            System.loadLibrary("llama-engine")
            val nativeLibDir = context.applicationInfo.nativeLibraryDir
            init(nativeLibDir)
            _state.value = InferenceEngine.State.Initialized
        } catch (e: Exception) {
            _state.value = InferenceEngine.State.Error("Gagal inisialisasi native library: ${e.message}")
        }
    }

    override suspend fun loadModel(pathToModel: String) = withContext(Dispatchers.IO) {
        _state.value = InferenceEngine.State.LoadingModel
        val result = load(pathToModel)
        if (result != 0) {
            _state.value = InferenceEngine.State.Error("Gagal memuat file model dari: $pathToModel")
            return@withContext
        }
        val prepResult = prepare()
        if (prepResult != 0) {
            _state.value = InferenceEngine.State.Error("Gagal menyiapkan context model.")
            return@withContext
        }
        _state.value = InferenceEngine.State.ModelReady
    }

    override suspend fun setSystemPrompt(systemPrompt: String) = withContext(Dispatchers.IO) {
        _state.value = InferenceEngine.State.ProcessingSystemPrompt
        val result = processSystemPrompt(systemPrompt)
        if (result != 0) {
            _state.value = InferenceEngine.State.Error("Gagal memproses system prompt.")
        } else {
            _state.value = InferenceEngine.State.ModelReady
        }
    }

    override fun sendUserPrompt(message: String, predictLength: Int): Flow<String> = flow {
        _state.value = InferenceEngine.State.ProcessingUserPrompt
        val result = processUserPrompt(message, predictLength)
        if (result != 0) {
            _state.value = InferenceEngine.State.Error("Gagal memproses user prompt.")
            return@flow
        }

        _state.value = InferenceEngine.State.Generating
        while (true) {
            val token = generateNextToken() ?: break
            if (token.isNotEmpty()) {
                emit(token)
            }
        }
        _state.value = InferenceEngine.State.ModelReady
    }.flowOn(Dispatchers.IO)

    override fun cleanUp() {
        try {
            unload()
            _state.value = InferenceEngine.State.Initialized
        } catch (e: Exception) {
            _state.value = InferenceEngine.State.Error("Gagal cleanup: ${e.message}")
        }
    }

    override fun destroy() {
        try {
            unload()
            shutdown()
            _state.value = InferenceEngine.State.Uninitialized
        } catch (e: Exception) {
            _state.value = InferenceEngine.State.Error("Gagal shutdown: ${e.message}")
        }
    }

    // JNI Declarations
    private external fun init(nativeLibDir: String)
    private external fun load(modelPath: String): Int
    private external fun prepare(): Int
    private external fun systemInfo(): String
    private external fun processSystemPrompt(systemPrompt: String): Int
    private external fun processUserPrompt(userPrompt: String, nPredict: Int): Int
    private external fun generateNextToken(): String?
    private external fun unload()
    private external fun shutdown()

    companion object {
        @Volatile
        private var instance: InferenceEngineImpl? = null

        fun getInstance(context: Context): InferenceEngineImpl {
            return instance ?: synchronized(this) {
                instance ?: InferenceEngineImpl(context.applicationContext).also { instance = it }
            }
        }
    }
}
