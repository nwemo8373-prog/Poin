package com.example.ai

import android.content.Context
import android.util.Log
import com.example.core.FirebaseSafe
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

sealed interface AiResultState {
    data object Idle : AiResultState
    data object Loading : AiResultState
    data class Streaming(val text: String, val taskLabel: String) : AiResultState
    data class Success(val text: String, val taskLabel: String) : AiResultState
    data class Error(val message: String) : AiResultState
}

enum class AiProviderMode(val label: String) {
    FIREBASE_AI_LOGIC("Firebase AI Logic (Gemini 4 Hydrogen)"),
    SERVER_MANAGED_GATEWAY("Backend Gateway Router")
}

class NegmAiRepository(private val context: Context) {

    private val systemPrompt = content {
        text(
            """
            You are NEGM AI Assistant inside NEGM CONNECT, a security-focused Android communication platform.
            Rules:
            - Support both Arabic and English fluently. Match the user's language when responding.
            - NEVER invent or fabricate personal identities for unknown phone numbers.
            - For spam/scam detection, evaluate behavioral patterns, phrasing, urgency cues, and phishing indicators objectively.
            - Be concise, structured, and helpful.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPrompt
        )

    private val primaryModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun streamPrompt(prompt: String, taskLabel: String): Flow<AiResultState> = flow {
        if (!FirebaseSafe.isFirebaseAvailable(context)) {
            emit(
                AiResultState.Error(
                    "Firebase AI Logic requires google-services.json in app/. Build locally with Firebase provisioned to enable live Gemini inference."
                )
            )
            return@flow
        }
        emit(AiResultState.Loading)
        try {
            val finalOutput = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        emit(AiResultState.Streaming(buffer.toString(), taskLabel))
                    }
                }
                buffer.toString()
            }
            if (finalOutput.isNotBlank()) {
                emit(AiResultState.Success(finalOutput, taskLabel))
            } else {
                emit(AiResultState.Error("Model returned an empty response."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI request timed out after fallback", e)
            emit(AiResultState.Error("NEGM AI request timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "NEGM AI failed", e)
            emit(AiResultState.Error(e.localizedMessage ?: "NEGM AI encountered an error."))
        }
    }

    fun transcribeAudio(audioBytes: ByteArray, mimeType: String = "audio/mp4"): Flow<AiResultState> = flow {
        if (!FirebaseSafe.isFirebaseAvailable(context)) {
            emit(AiResultState.Error("Firebase AI Logic unavailable without google-services.json."))
            return@flow
        }
        if (audioBytes.size > 18 * 1024 * 1024) {
            emit(AiResultState.Error("Audio clip exceeds 18MB inline limit."))
            return@flow
        }
        emit(AiResultState.Loading)
        try {
            val multimodalPrompt = content {
                inlineData(audioBytes, mimeType)
                text("Transcribe this voice note accurately in its spoken language, and provide a brief translation in Arabic or English.")
            }
            val finalOutput = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(multimodalPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        emit(AiResultState.Streaming(buffer.toString(), "Voice Transcription"))
                    }
                }
                buffer.toString()
            }
            if (finalOutput.isNotBlank()) {
                emit(AiResultState.Success(finalOutput, "Voice Transcription"))
            } else {
                emit(AiResultState.Error("Could not transcribe audio clip."))
            }
        } catch (e: TimeoutCancellationException) {
            emit(AiResultState.Error("Audio transcription timed out."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Audio transcription failed", e)
            emit(AiResultState.Error(e.localizedMessage ?: "Audio transcription failed."))
        }
    }

    companion object {
        private const val TAG = "NegmAiRepository"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
