package com.my.aiassist.engine

import com.my.aiassist.model.WebSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class TavilySearchProvider(
    private val apiKey: String = "YOUR_TAVILY_API_KEY"
) : WebSearchProvider {

    override suspend fun search(query: String): SearchResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || apiKey == "YOUR_TAVILY_API_KEY") {
            return@withContext SearchResult(
                error = "Tavily API Key belum dikonfigurasi. Silakan masukkan API Key Anda di TavilySearchProvider.kt."
            )
        }

        try {
            val url = URL("https://api.tavily.com/search")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                doOutput = true
                connectTimeout = 15000
                readTimeout = 20000
            }

            val requestJson = JSONObject().apply {
                put("api_key", apiKey)
                put("query", query)
                put("search_depth", "basic")
                put("include_answer", true)
                put("max_results", 3)
            }

            OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                writer.write(requestJson.toString())
                writer.flush()
            }

            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                val errorStream = connection.errorStream?.let { BufferedReader(InputStreamReader(it)).readText() }
                return@withContext SearchResult(error = "Tavily API Error ($responseCode): $errorStream")
            }

            val responseText = connection.inputStream.bufferedReader().use { it.readText() }
            val jsonResponse = JSONObject(responseText)

            val answer = if (jsonResponse.has("answer") && !jsonResponse.isNull("answer")) {
                jsonResponse.getString("answer")
            } else null

            val sources = mutableListOf<WebSource>()
            val contextBuilder = StringBuilder()

            if (jsonResponse.has("results")) {
                val resultsArray = jsonResponse.getJSONArray("results")
                val count = minOf(3, resultsArray.length())
                for (i in 0 until count) {
                    val item = resultsArray.getJSONObject(i)
                    val title = item.optString("title", "Sumber Web")
                    val itemUrl = item.optString("url", "")
                    val rawContent = item.optString("content", "")
                    val cleanSnippet = rawContent.replace(Regex("\\s+"), " ").trim().take(220)

                    if (itemUrl.isNotEmpty()) {
                        sources.add(
                            WebSource(
                                title = title,
                                url = itemUrl,
                                snippet = cleanSnippet
                            )
                        )
                    }

                    if (cleanSnippet.isNotEmpty()) {
                        contextBuilder.append("${i + 1}. $title: $cleanSnippet\n")
                    }
                }
            }

            SearchResult(
                answer = answer,
                sources = sources,
                contextText = contextBuilder.toString().trim()
            )
        } catch (e: Exception) {
            SearchResult(error = "Gagal melakukan pencarian web: ${e.message}")
        }
    }
}
