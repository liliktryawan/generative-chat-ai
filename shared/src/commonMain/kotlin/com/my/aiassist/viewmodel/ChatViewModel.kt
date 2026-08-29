package com.my.aiassist.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.my.aiassist.engine.InferenceProvider
import com.my.aiassist.model.ChatMode
import com.my.aiassist.model.ChatMessage
import com.my.aiassist.model.MessageRole
import com.my.aiassist.model.MessageStatus
import com.my.aiassist.model.QuickPrompt
import com.my.aiassist.model.WebSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

import com.my.aiassist.engine.WebSearchProvider
import com.my.aiassist.engine.SearchResult

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val inputText: String = "",
    val isGenerating: Boolean = false,
    val chatMode: ChatMode = ChatMode.FAST,
    val modelStatus: String = "Llama 3.2 1B (On-Device)",
    val isModelAvailable: Boolean = false,
    val isModelLoaded: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadError: String? = null,
    val quickPrompts: List<QuickPrompt> = listOf(
        QuickPrompt(
            title = "Jelaskan Konsep",
            prompt = "Jelaskan cara kerja AI lokal di smartphone",
            iconEmoji = "💡"
        ),
        QuickPrompt(
            title = "Bantu Koding",
            prompt = "Contoh coroutines di Kotlin Multiplatform",
            iconEmoji = "💻"
        ),
        QuickPrompt(
            title = "Rangkum & Tips",
            prompt = "Tips optimasi performa memori Android",
            iconEmoji = "📝"
        ),
        QuickPrompt(
            title = "Cari di Web",
            prompt = "Apa inovasi AI terbaru minggu ini?",
            iconEmoji = "🌐"
        )
    )
)

class ChatViewModel(
    private val inferenceProvider: InferenceProvider? = null,
    private val webSearchProvider: WebSearchProvider? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null

    init {
        inferenceProvider?.let { provider ->
            viewModelScope.launch {
                provider.checkModelStatus()
                if (provider.isModelAvailable.value && !provider.isModelLoaded.value) {
                    _uiState.update { it.copy(modelStatus = "Memuat model ke RAM...") }
                    provider.loadModel()
                }
            }

            viewModelScope.launch {
                provider.isModelAvailable.collect { available ->
                    _uiState.update { it.copy(isModelAvailable = available) }
                }
            }

            viewModelScope.launch {
                provider.isModelLoaded.collect { loaded ->
                    _uiState.update {
                        it.copy(
                            isModelLoaded = loaded,
                            modelStatus = if (loaded) "Llama 3.2 1B (Ready)" else "Model Belum Dimuat"
                        )
                    }
                }
            }

            viewModelScope.launch {
                provider.isDownloading.collect { downloading ->
                    _uiState.update { it.copy(isDownloading = downloading) }
                }
            }

            viewModelScope.launch {
                provider.downloadProgress.collect { progress ->
                    _uiState.update { it.copy(downloadProgress = progress) }
                }
            }

            viewModelScope.launch {
                provider.downloadError.collect { err ->
                    _uiState.update { it.copy(downloadError = err) }
                }
            }
        }
    }

    fun startDownloadModel() {
        inferenceProvider?.let { provider ->
            viewModelScope.launch {
                _uiState.update { it.copy(modelStatus = "Mendownload Llama 3.2 1B...") }
                provider.downloadModel()
            }
        }
    }

    fun onInputTextChange(newText: String) {
        _uiState.update { it.copy(inputText = newText) }
    }

    fun setChatMode(mode: ChatMode) {
        _uiState.update { it.copy(chatMode = mode) }
    }

    fun clearChat() {
        generationJob?.cancel()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                isGenerating = false,
                inputText = ""
            )
        }
    }

    fun sendMessage(customPrompt: String? = null) {
        val textToSend = customPrompt ?: _uiState.value.inputText.trim()
        if (textToSend.isBlank() || _uiState.value.isGenerating) return

        val userMessage = ChatMessage(
            id = generateId(),
            role = MessageRole.USER,
            text = textToSend,
            timestamp = 0L,
            status = MessageStatus.IDLE
        )

        val assistantMessageId = generateId()
        val isWebSearched = _uiState.value.chatMode == ChatMode.WEB

        val initialAssistantMessage = ChatMessage(
            id = assistantMessageId,
            role = MessageRole.ASSISTANT,
            text = if (isWebSearched) "🔍 Menelusuri web terkini..." else "",
            timestamp = 0L,
            status = MessageStatus.STREAMING,
            isWebSearched = isWebSearched,
            sources = emptyList()
        )

        _uiState.update {
            it.copy(
                messages = it.messages + userMessage + initialAssistantMessage,
                inputText = "",
                isGenerating = true
            )
        }

        generationJob = viewModelScope.launch {
            if (isWebSearched) {
                // Perform real Web Search via WebSearchProvider (Tavily)
                try {
                    val searchResult = webSearchProvider?.search(textToSend)
                        ?: SearchResult(error = "Fitur Web Search belum diinisialisasi.")

                    if (searchResult.error != null && searchResult.contextText.isEmpty() && searchResult.answer == null) {
                        _uiState.update { state ->
                            state.copy(
                                isGenerating = false,
                                messages = state.messages.map { msg ->
                                    if (msg.id == assistantMessageId) {
                                        msg.copy(
                                            text = "Gagal melakukan penelusuran web: ${searchResult.error}",
                                            status = MessageStatus.ERROR
                                        )
                                    } else msg
                                }
                            )
                        }
                        return@launch
                    }

                    // Clear search status and start streaming answer (sources will be revealed after completion)
                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages.map { msg ->
                                if (msg.id == assistantMessageId) {
                                    msg.copy(
                                        text = "",
                                        sources = emptyList(),
                                        status = MessageStatus.STREAMING
                                    )
                                } else msg
                            }
                        )
                    }

                    if (inferenceProvider != null && inferenceProvider.isModelLoaded.value && searchResult.contextText.isNotEmpty()) {
                        // On-device RAG: Feed structured web context to Llama 3.2
                        val contextForLlama = buildString {
                            if (!searchResult.answer.isNullOrBlank()) {
                                appendLine("Fakta Ringkas: ${searchResult.answer}")
                            }
                            if (searchResult.contextText.isNotBlank()) {
                                appendLine("Rincian Berita:")
                                appendLine(searchResult.contextText.take(600))
                            }
                        }.trim()

                        val ragPrompt = """
                            Gunakan data referensi web terkini berikut untuk menjawab pertanyaan pengguna secara langsung, akurat, dan informatif dalam Bahasa Indonesia.
                            
                            [REFERENSI WEB]
                            $contextForLlama
                            
                            [PERTANYAAN]
                            $textToSend
                            
                            [JAWABAN]
                        """.trimIndent()

                        var accumulatedText = ""
                        inferenceProvider.streamResponse(ragPrompt)
                            .catch { e ->
                                _uiState.update { state ->
                                    state.copy(
                                        isGenerating = false,
                                        messages = state.messages.map { msg ->
                                            if (msg.id == assistantMessageId) {
                                                msg.copy(
                                                    text = accumulatedText.ifEmpty { searchResult.answer ?: "Error saat memproses data web: ${e.message}" },
                                                    sources = searchResult.sources,
                                                    status = if (accumulatedText.isNotEmpty() || searchResult.answer != null) MessageStatus.IDLE else MessageStatus.ERROR
                                                )
                                            } else msg
                                        }
                                    )
                                }
                            }
                            .collect { token ->
                                for (char in token) {
                                    accumulatedText += char
                                    val current = accumulatedText
                                    _uiState.update { state ->
                                        state.copy(
                                            messages = state.messages.map { msg ->
                                                if (msg.id == assistantMessageId) {
                                                    msg.copy(
                                                        text = current,
                                                        status = MessageStatus.STREAMING
                                                    )
                                                } else msg
                                            }
                                        )
                                    }
                                    delay(15)
                                }
                            }

                        _uiState.update { state ->
                            state.copy(
                                isGenerating = false,
                                messages = state.messages.map { msg ->
                                    if (msg.id == assistantMessageId) {
                                        msg.copy(
                                            sources = searchResult.sources,
                                            status = MessageStatus.IDLE
                                        )
                                    } else msg
                                }
                            )
                        }
                    } else {
                        // Direct summary fallback
                        val answerText = searchResult.answer
                            ?: (if (searchResult.contextText.isNotEmpty()) "Berikut rangkuman dari hasil pencarian web:\n\n${searchResult.contextText}" else "Tidak ditemukan hasil yang relevan.")

                        val words = answerText.split(" ")
                        var currentText = ""

                        for (i in words.indices) {
                            currentText += (if (i == 0) "" else " ") + words[i]
                            val updatedText = currentText

                            _uiState.update { state ->
                                state.copy(
                                    messages = state.messages.map { msg ->
                                        if (msg.id == assistantMessageId) {
                                            msg.copy(
                                                text = updatedText,
                                                status = MessageStatus.STREAMING
                                            )
                                        } else msg
                                    }
                                )
                            }
                            delay(20)
                        }

                        _uiState.update { state ->
                            state.copy(
                                isGenerating = false,
                                messages = state.messages.map { msg ->
                                    if (msg.id == assistantMessageId) {
                                        msg.copy(
                                            sources = searchResult.sources,
                                            status = MessageStatus.IDLE
                                        )
                                    } else msg
                                }
                            )
                        }
                    }
                } catch (e: Exception) {
                    _uiState.update { state ->
                        state.copy(
                            isGenerating = false,
                            messages = state.messages.map { msg ->
                                if (msg.id == assistantMessageId) {
                                    msg.copy(
                                        text = "Terjadi kendala saat penelusuran web: ${e.message}",
                                        status = MessageStatus.ERROR
                                    )
                                } else msg
                            }
                        )
                    }
                }
            } else if (inferenceProvider != null && inferenceProvider.isModelLoaded.value) {
                // Real On-Device Llama 3.2 Inference (Offline Mode)
                var accumulatedText = ""
                inferenceProvider.streamResponse(textToSend)
                    .catch { e ->
                        _uiState.update { state ->
                            state.copy(
                                isGenerating = false,
                                messages = state.messages.map { msg ->
                                    if (msg.id == assistantMessageId) {
                                        msg.copy(
                                            text = accumulatedText.ifEmpty { "Error saat inferensi: ${e.message}" },
                                            status = MessageStatus.ERROR
                                        )
                                    } else msg
                                }
                            )
                        }
                    }
                    .collect { token ->
                        for (char in token) {
                            accumulatedText += char
                            val current = accumulatedText
                            _uiState.update { state ->
                                state.copy(
                                    messages = state.messages.map { msg ->
                                        if (msg.id == assistantMessageId) {
                                            msg.copy(
                                                text = current,
                                                status = MessageStatus.STREAMING
                                            )
                                        } else msg
                                    }
                                )
                            }
                            delay(15) // Smooth character typing effect
                        }
                    }

                _uiState.update { state ->
                    state.copy(
                        isGenerating = false,
                        messages = state.messages.map { msg ->
                            if (msg.id == assistantMessageId) {
                                msg.copy(status = MessageStatus.IDLE)
                            } else msg
                        }
                    )
                }
            } else {
                // Offline fallback simulation when model is not yet loaded
                try {
                    delay(350)
                    val fullResponse = "Halo! Model Llama 3.2 1B belum siap atau sedang dimuat ke memori.\n\n" +
                            "Silakan pastikan model sudah terunduh dan siap digunakan untuk inferensi offline."

                    val words = fullResponse.split(" ")
                    var currentText = ""

                    for (i in words.indices) {
                        currentText += (if (i == 0) "" else " ") + words[i]
                        val updatedText = currentText

                        _uiState.update { state ->
                            state.copy(
                                messages = state.messages.map { msg ->
                                    if (msg.id == assistantMessageId) {
                                        msg.copy(
                                            text = updatedText,
                                            status = MessageStatus.STREAMING
                                        )
                                    } else msg
                                }
                            )
                        }
                        delay(25)
                    }

                    _uiState.update { state ->
                        state.copy(
                            isGenerating = false,
                            messages = state.messages.map { msg ->
                                if (msg.id == assistantMessageId) {
                                    msg.copy(status = MessageStatus.IDLE)
                                } else msg
                            }
                        )
                    }
                } catch (e: Exception) {
                    _uiState.update { state ->
                        state.copy(
                            isGenerating = false,
                            messages = state.messages.map { msg ->
                                if (msg.id == assistantMessageId) {
                                    msg.copy(
                                        text = msg.text.ifEmpty { "Terjadi kendala saat menghasilkan respons." },
                                        status = MessageStatus.ERROR
                                    )
                                } else msg
                            }
                        )
                    }
                }
            }
        }
    }

    fun stopGenerating() {
        generationJob?.cancel()
        _uiState.update { state ->
            state.copy(
                isGenerating = false,
                messages = state.messages.map { msg ->
                    if (msg.status == MessageStatus.STREAMING) {
                        msg.copy(status = MessageStatus.IDLE)
                    } else msg
                }
            )
        }
    }

    private var idCounter = 0L
    private fun generateId(): String = "msg_${++idCounter}_${kotlin.random.Random.nextInt(1000, 9999)}"
}
