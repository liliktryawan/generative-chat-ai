package com.my.aiassist.engine

import com.my.aiassist.model.WebSource

data class SearchResult(
    val answer: String? = null,
    val sources: List<WebSource> = emptyList(),
    val contextText: String = "",
    val error: String? = null
)

interface WebSearchProvider {
    suspend fun search(query: String): SearchResult
}
