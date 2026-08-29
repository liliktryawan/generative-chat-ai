package com.my.aiassist.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class ModelManager(private val context: Context) {

    private val modelsDir: File
        get() = File(context.filesDir, "models").apply { if (!exists()) mkdirs() }

    val modelFile: File
        get() = File(modelsDir, MODEL_FILE_NAME)

    val isModelAvailable: Boolean
        get() = modelFile.exists() && modelFile.length() > 100_000_000 // Minimum 100MB check

    private val _downloadProgress = MutableStateFlow<Float>(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _isDownloading = MutableStateFlow<Boolean>(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    suspend fun downloadModel(): Boolean = withContext(Dispatchers.IO) {
        if (isModelAvailable) return@withContext true

        _isDownloading.value = true
        _downloadProgress.value = 0f
        _errorMessage.value = null

        val tempFile = File(modelsDir, "$MODEL_FILE_NAME.tmp")

        try {
            var currentUrl = MODEL_URL
            var connection: HttpURLConnection
            var redirectCount = 0

            // Handle HTTP 301/302 Redirects from Hugging Face CDN
            while (true) {
                val url = URL(currentUrl)
                connection = url.openConnection() as HttpURLConnection
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15000
                connection.readTimeout = 30000
                connection.connect()

                val responseCode = connection.responseCode
                if (responseCode == HttpURLConnection.HTTP_MOVED_PERM ||
                    responseCode == HttpURLConnection.HTTP_MOVED_TEMP ||
                    responseCode == 307 || responseCode == 308) {
                    val location = connection.getHeaderField("Location")
                    currentUrl = location
                    redirectCount++
                    if (redirectCount > 5) throw Exception("Too many redirects")
                } else if (responseCode == HttpURLConnection.HTTP_OK) {
                    break
                } else {
                    throw Exception("Server returned HTTP $responseCode")
                }
            }

            val fileLength = connection.contentLengthLong
            val input = connection.inputStream
            val output = FileOutputStream(tempFile)

            val data = ByteArray(16384)
            var total: Long = 0
            var count: Int

            while (input.read(data).also { count = it } != -1) {
                output.write(data, 0, count)
                total += count
                if (fileLength > 0) {
                    _downloadProgress.value = (total.toFloat() / fileLength.toFloat())
                }
            }

            output.flush()
            output.close()
            input.close()

            // Rename temp file to final model file
            if (tempFile.renameTo(modelFile)) {
                _downloadProgress.value = 1f
                _isDownloading.value = false
                true
            } else {
                throw Exception("Gagal menyimpan file model.")
            }
        } catch (e: Exception) {
            tempFile.delete()
            _errorMessage.value = "Download gagal: ${e.message}"
            _isDownloading.value = false
            false
        }
    }

    companion object {
        const val MODEL_FILE_NAME = "Llama-3.2-1B-Instruct-Q4_K_M.gguf"
        const val MODEL_URL = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf"
        const val MODEL_SIZE_DISPLAY = "~800 MB"
    }
}
