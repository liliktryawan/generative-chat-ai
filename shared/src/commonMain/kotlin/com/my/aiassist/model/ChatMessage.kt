package com.my.aiassist.model

enum class ChatMode {
    FAST,
    WEB
}

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM
}

enum class MessageStatus {
    IDLE,
    STREAMING,
    ERROR
}

data class WebSource(
    val title: String,
    val url: String,
    val snippet: String
)

data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val text: String,
    val timestamp: Long = 0L,
    val status: MessageStatus = MessageStatus.IDLE,
    val isWebSearched: Boolean = false,
    val sources: List<WebSource> = emptyList()
)

data class QuickPrompt(
    val title: String,
    val prompt: String,
    val iconEmoji: String
)
