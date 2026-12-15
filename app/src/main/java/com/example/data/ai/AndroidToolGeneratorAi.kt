package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.domain.BilingualText
import com.example.util.configureAppCheck
import com.example.util.ensureFirebaseInitialized
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AndroidToolGenAI"
private const val PRIMARY_TIMEOUT_MS = 40_000L
private const val FALLBACK_TIMEOUT_MS = 45_000L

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
    "deadline exceeded",
)

data class GeneratedAndroidTool(
    val toolHowItWorks: BilingualText,
    val androidAppTitle: String,
    val implementedFeatures: List<BilingualText>,
    val usesInternetPermission: Boolean,
    val mainActivityKt: String,
)

class AndroidToolGeneratorAi(
    private val appContext: Context? = null,
) {

    private val generatedAppSchema = Schema.obj(
        properties = mapOf(
            "toolHowItWorksAr" to Schema.string(
                description = "Clear Arabic explanation of how the repository tool works and what the Android app implements."
            ),
            "toolHowItWorksEn" to Schema.string(
                description = "Clear English explanation of how the repository tool works and what the Android app implements."
            ),
            "androidAppTitle" to Schema.string(
                description = "Short app title suitable for Android launcher (max 25 chars)."
            ),
            "implementedFeaturesAr" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 concise Arabic bullet items describing the working Android features built."
            ),
            "implementedFeaturesEn" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 concise English bullet items describing the working Android features built."
            ),
            "usesInternetPermission" to Schema.boolean(
                description = "True if the generated MainActivity.kt makes network HTTP requests."
            ),
            "mainActivityKt" to Schema.string(
                description = "Complete, self-contained, compilable Kotlin MainActivity.kt in package com.repo2apk.generated using Android Views and Material Components."
            ),
        ),
    )

    private val systemText = """
        You are an expert Android Kotlin engineer. Your job is to inspect a non-Android GitHub repository's README, file structure, and source code, understand exactly how that tool works, and write a complete, genuinely functional, compilable native Android application in a single file `MainActivity.kt` that performs the same tool functionality on Android.

        STRICT COMPILATION RULES FOR `mainActivityKt`:
        1. Must start with `package com.repo2apk.generated`.
        2. `MainActivity` MUST extend `androidx.appcompat.app.AppCompatActivity`.
        3. Only use libraries present in the build target:
           - Standard Kotlin stdlib & `java.*` (`java.net.HttpURLConnection`, `java.net.URL`, `java.security.MessageDigest`, `java.util.*`, etc.)
           - Android SDK (`android.os.Bundle`, `android.view.*`, `android.widget.*`, `android.content.*`, `android.text.*`, `android.graphics.*`, `android.webkit.WebView`, etc.)
           - `org.json.JSONObject`, `org.json.JSONArray`
           - `androidx.core.*` (`core-ktx:1.13.1`), `androidx.appcompat.app.AppCompatActivity` (`appcompat:1.7.0`)
           - `com.google.android.material.*` (`material:1.12.0`: e.g., `MaterialCardView`, `MaterialButton`, `TextInputLayout`, `TextInputEditText`, `MaterialToolbar`)
           - `kotlinx.coroutines.*` + `androidx.lifecycle.lifecycleScope` (with `Dispatchers.IO` / `Dispatchers.Main`)
        4. NEVER use Jetpack Compose (`androidx.compose.*`), NEVER reference XML resources like `R.layout.*` or `R.id.*`, and NEVER use Retrofit, OkHttp, Gson, Moshi, Hilt, or Room. Build the complete Material UI programmatically in Kotlin inside `onCreate`.
        5. Implement REAL interactive tool logic matching how the GitHub tool actually operates (parsers, encoders, calculators, converters, API callers, timers, generators, analyzers, etc.). Never write placeholder `TODO`s, fake mock strings, or static "simulation" text.
        6. Include clean padding, `ScrollView`, clear input fields, action buttons, copy/share output support, and proper error handling so it compiles cleanly under Kotlin 1.9.24 + AGP 8.5.2 (compileSdk 34, minSdk 24) and runs smoothly on any Android phone.
    """.trimIndent()

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = generatedAppSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun resolveFirebaseApp(): FirebaseApp {
        val ctx = appContext
        return if (ctx != null) {
            val app = ensureFirebaseInitialized(ctx)
            configureAppCheck(ctx, null)
            app
        } else {
            FirebaseApp.getInstance()
        }
    }

    private fun aiClient() = Firebase.ai(app = resolveFirebaseApp())

    private val primaryModel by lazy {
        aiClient().generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(systemText) },
        )
    }

    private val fallbackModel by lazy {
        aiClient().generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(systemText) },
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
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
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateNativeAndroidTool(
        fullName: String,
        repoName: String,
        description: String,
        primaryLanguage: String?,
        sourceContextSnippet: String,
    ): Result<GeneratedAndroidTool> {
        return try {
            val prompt = buildString {
                appendLine("Repository: $fullName")
                appendLine("Project Name: $repoName")
                appendLine("Primary Language: ${primaryLanguage ?: "Unknown"}")
                if (description.isNotBlank()) {
                    appendLine("Description: $description")
                }
                appendLine()
                appendLine("Repository Files, README & Source Code:")
                appendLine(sourceContextSnippet.take(14_000))
                appendLine()
                appendLine("Analyze how this tool works and produce the complete working Android `MainActivity.kt` implementing it.")
            }

            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI model returned an empty response."))
            }

            val json = JSONObject(jsonString)
            val howAr = json.getString("toolHowItWorksAr").trim()
            val howEn = json.getString("toolHowItWorksEn").trim()
            val appTitle = json.optString("androidAppTitle", repoName).trim().ifBlank { repoName }
            val usesInternet = json.optBoolean("usesInternetPermission", false)
            val rawKotlin = json.getString("mainActivityKt")
            val normalizedKotlin = normalizeKotlinSource(rawKotlin)

            val featuresArArr = json.optJSONArray("implementedFeaturesAr")
            val featuresEnArr = json.optJSONArray("implementedFeaturesEn")
            val featureCount = minOf(featuresArArr?.length() ?: 0, featuresEnArr?.length() ?: 0)
            val features = (0 until featureCount).map { idx ->
                BilingualText(
                    ar = featuresArArr!!.getString(idx),
                    en = featuresEnArr!!.getString(idx),
                )
            }

            Result.success(
                GeneratedAndroidTool(
                    toolHowItWorks = BilingualText(ar = howAr, en = howEn),
                    androidAppTitle = appTitle,
                    implementedFeatures = features,
                    usesInternetPermission = usesInternet,
                    mainActivityKt = normalizedKotlin,
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI generation timed out after fallback attempt", e)
            Result.failure(IllegalStateException("AI analysis timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI tool generation failed", e)
            Result.failure(e)
        }
    }

    private fun normalizeKotlinSource(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("package com.repo2apk.generated")) {
            trimmed
        } else {
            val withoutPkg = trimmed.lines()
                .dropWhile { it.trim().startsWith("package ") }
                .joinToString("\n")
            "package com.repo2apk.generated\n\n$withoutPkg"
        }
    }
}
