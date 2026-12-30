package com.vitaldeck.app.data

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Content
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ModelPreference
import com.google.mlkit.genai.prompt.ModelReleaseStage
import com.google.mlkit.genai.prompt.SystemInstruction
import com.google.mlkit.genai.prompt.content
import com.google.mlkit.genai.prompt.generationConfig
import com.google.mlkit.genai.prompt.modelConfig
import com.vitaldeck.app.domain.model.AiChatMessage
import com.vitaldeck.app.domain.model.AiChatRole
import com.vitaldeck.app.domain.model.AiCoachMemory
import com.vitaldeck.app.domain.model.AiEngineState
import com.vitaldeck.app.domain.model.AiEngineStatus
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DerivedInsights
import com.vitaldeck.app.domain.model.HealthPatternReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Android on-device AI Coach backed by Google AICore via ML Kit GenAI Prompt API 1.0.0.
 *
 * Model resolution priority:
 * 1. Gemini Nano 4 Fast (Gemma 4 E2B): ModelReleaseStage.PREVIEW + ModelPreference.FAST
 * 2. Gemini Nano 4 Fast (GA channel): ModelReleaseStage.STABLE + ModelPreference.FAST
 * 3. Default AICore Gemini Nano: Generation.getClient()
 * 4. Local cross-metric FallbackAiCoachEngine when AICore is unsupported or unavailable.
 */
class AndroidAiCoreCoachEngine : AiCoachEngine {

    private data class ModelCandidate(
        val label: String,
        val readyState: AiEngineState,
        val factory: () -> GenerativeModel
    )

    private val candidates: List<ModelCandidate> = listOf(
        ModelCandidate(
            label = "Gemini Nano 4 Fast",
            readyState = AiEngineState.READY_AICORE_FAST,
            factory = {
                Generation.getClient(
                    generationConfig {
                        modelConfig = modelConfig {
                            releaseStage = ModelReleaseStage.PREVIEW
                            preference = ModelPreference.FAST
                        }
                    }
                )
            }
        ),
        ModelCandidate(
            label = "Gemini Nano 4 Fast",
            readyState = AiEngineState.READY_AICORE_FAST,
            factory = {
                Generation.getClient(
                    generationConfig {
                        modelConfig = modelConfig {
                            releaseStage = ModelReleaseStage.STABLE
                            preference = ModelPreference.FAST
                        }
                    }
                )
            }
        ),
        ModelCandidate(
            label = "Gemini Nano (AICore)",
            readyState = AiEngineState.READY_AICORE_DEFAULT,
            factory = { Generation.getClient() }
        )
    )

    private val fallback = FallbackAiCoachEngine(
        detailNote = "AICore Gemini Nano 4 Fast is unavailable on this device. Running local cross-metric pattern analysis."
    )

    private val lifecycleMutex = Mutex()
    private var activeModel: GenerativeModel? = null
    private var activeCandidate: ModelCandidate? = null
    private var downloadableModel: GenerativeModel? = null
    private var downloadableCandidate: ModelCandidate? = null
    private var supportsSystemPrompt: Boolean = true

    private val _status = MutableStateFlow(
        AiEngineStatus(
            state = AiEngineState.CHECKING,
            activeModelLabel = "Checking AICore...",
            statusDetail = "Probing Android AICore for Gemini Nano 4 Fast"
        )
    )
    override val status: StateFlow<AiEngineStatus> = _status.asStateFlow()

    override suspend fun checkAvailability() = withContext(Dispatchers.IO) {
        lifecycleMutex.withLock {
            var firstDownloadable: Pair<ModelCandidate, GenerativeModel>? = null
            var firstDownloading: Pair<ModelCandidate, GenerativeModel>? = null
            var lastErrorDetail: String? = null

            for (candidate in candidates) {
                val client = runCatching { candidate.factory() }.getOrNull() ?: continue
                val featureStatus = try {
                    client.checkStatus()
                } catch (e: GenAiException) {
                    lastErrorDetail = describeGenAiError(e)
                    runCatching { client.close() }
                    continue
                } catch (t: Throwable) {
                    lastErrorDetail = t.message
                    runCatching { client.close() }
                    continue
                }

                when (featureStatus) {
                    FeatureStatus.AVAILABLE -> {
                        // Close any previously held unused clients
                        if (activeModel != null && activeModel !== client) {
                            runCatching { activeModel?.close() }
                        }
                        if (firstDownloadable != null) {
                            runCatching { firstDownloadable.second.close() }
                        }
                        if (firstDownloading != null) {
                            runCatching { firstDownloading.second.close() }
                        }
                        activeModel = client
                        activeCandidate = candidate
                        downloadableModel = null
                        downloadableCandidate = null
                        supportsSystemPrompt = runCatching { client.isSystemPromptAvailable() }.getOrDefault(false)
                        val baseName = runCatching { client.getBaseModelName() }.getOrNull().orEmpty()
                        val displayLabel = resolveDisplayLabel(candidate.label, baseName)
                        _status.value = AiEngineStatus(
                            state = candidate.readyState,
                            activeModelLabel = displayLabel,
                            statusDetail = if (baseName.isNotBlank()) {
                                "On-device AICore ready ($baseName)"
                            } else {
                                "On-device AICore ready — private inference on device"
                            }
                        )
                        return@withLock
                    }

                    FeatureStatus.DOWNLOADABLE -> {
                        if (firstDownloadable == null) {
                            firstDownloadable = candidate to client
                        } else {
                            runCatching { client.close() }
                        }
                    }

                    FeatureStatus.DOWNLOADING -> {
                        if (firstDownloading == null) {
                            firstDownloading = candidate to client
                        } else {
                            runCatching { client.close() }
                        }
                    }

                    else -> {
                        runCatching { client.close() }
                    }
                }
            }

            // No candidate immediately AVAILABLE — check if Gemini Nano 4 Fast is downloadable or downloading
            when {
                firstDownloading != null -> {
                    if (firstDownloadable != null) runCatching { firstDownloadable.second.close() }
                    downloadableCandidate = firstDownloading.first
                    downloadableModel = firstDownloading.second
                    _status.value = AiEngineStatus(
                        state = AiEngineState.DOWNLOADING,
                        activeModelLabel = firstDownloading.first.label,
                        statusDetail = "AICore is downloading ${firstDownloading.first.label} in the background"
                    )
                }

                firstDownloadable != null -> {
                    downloadableCandidate = firstDownloadable.first
                    downloadableModel = firstDownloadable.second
                    _status.value = AiEngineStatus(
                        state = AiEngineState.DOWNLOADABLE,
                        activeModelLabel = firstDownloadable.first.label,
                        statusDetail = "${firstDownloadable.first.label} is supported via AICore and ready to download on-device"
                    )
                }

                else -> {
                    activeModel = null
                    activeCandidate = null
                    downloadableModel = null
                    downloadableCandidate = null
                    _status.value = AiEngineStatus(
                        state = AiEngineState.UNAVAILABLE_FALLBACK,
                        activeModelLabel = "On-Device Pattern Engine",
                        statusDetail = lastErrorDetail
                            ?: "AICore Gemini Nano 4 Fast is not available on this device. Using local cross-metric pattern analysis."
                    )
                }
            }
        }
    }

    override suspend fun downloadModel() = withContext(Dispatchers.IO) {
        val model = downloadableModel ?: run {
            checkAvailability()
            downloadableModel
        } ?: return@withContext
        val candidate = downloadableCandidate ?: candidates.first()

        var totalBytesExpected = 0L
        try {
            _status.value = AiEngineStatus(
                state = AiEngineState.DOWNLOADING,
                activeModelLabel = candidate.label,
                statusDetail = "Requesting ${candidate.label} download from Android AICore..."
            )

            model.download().collect { dlStatus ->
                when (dlStatus) {
                    is DownloadStatus.DownloadStarted -> {
                        totalBytesExpected = dlStatus.bytesToDownload
                        val mb = totalBytesExpected / (1024 * 1024)
                        _status.value = AiEngineStatus(
                            state = AiEngineState.DOWNLOADING,
                            activeModelLabel = candidate.label,
                            downloadBytes = 0L,
                            statusDetail = if (mb > 0) {
                                "Downloading ${candidate.label} (~${mb} MB via AICore)..."
                            } else {
                                "Downloading ${candidate.label} via AICore..."
                            }
                        )
                    }

                    is DownloadStatus.DownloadProgress -> {
                        val downloaded = dlStatus.totalBytesDownloaded
                        val pctText = if (totalBytesExpected > 0L) {
                            val pct = ((downloaded * 100L) / totalBytesExpected).coerceIn(0, 100)
                            "$pct% (${downloaded / (1024 * 1024)} / ${totalBytesExpected / (1024 * 1024)} MB)"
                        } else {
                            "${downloaded / (1024 * 1024)} MB downloaded"
                        }
                        _status.value = AiEngineStatus(
                            state = AiEngineState.DOWNLOADING,
                            activeModelLabel = candidate.label,
                            downloadBytes = downloaded,
                            statusDetail = "Downloading ${candidate.label}: $pctText"
                        )
                    }

                    is DownloadStatus.DownloadCompleted -> {
                        activeModel = model
                        activeCandidate = candidate
                        downloadableModel = null
                        downloadableCandidate = null
                        supportsSystemPrompt = runCatching { model.isSystemPromptAvailable() }.getOrDefault(false)
                        val baseName = runCatching { model.getBaseModelName() }.getOrNull().orEmpty()
                        _status.value = AiEngineStatus(
                            state = candidate.readyState,
                            activeModelLabel = resolveDisplayLabel(candidate.label, baseName),
                            statusDetail = "Download complete — ${candidate.label} ready on-device"
                        )
                    }

                    is DownloadStatus.DownloadFailed -> {
                        _status.value = AiEngineStatus(
                            state = AiEngineState.DOWNLOADABLE,
                            activeModelLabel = candidate.label,
                            statusDetail = "Download failed: ${describeGenAiError(dlStatus.e)}"
                        )
                    }
                }
            }
        } catch (t: Throwable) {
            _status.value = AiEngineStatus(
                state = AiEngineState.DOWNLOADABLE,
                activeModelLabel = candidate.label,
                statusDetail = "Download interrupted: ${t.message ?: "check storage & AICore"}"
            )
        }
    }

    override suspend fun warmup(): Unit = withContext(Dispatchers.IO) {
        val model = activeModel ?: return@withContext
        runCatching { model.warmup() }
        Unit
    }

    override fun streamDailyBrief(
        report: HealthPatternReport,
        memory: AiCoachMemory,
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights
    ): Flow<String> = flow {
        val model = activeModel
        if (model == null) {
            emitAll(fallback.streamDailyBrief(report, memory, snapshot, insights))
            return@flow
        }

        val userPrompt = buildString {
            if (!supportsSystemPrompt) {
                appendLine(BRIEF_SYSTEM_PROMPT)
                appendLine()
            }
            appendLine("ANALYZE THIS BIOMETRIC & PATTERN REPORT:")
            appendLine(report.promptContextDigest)
            appendLine()
            appendLine(
                """
                Respond using EXACTLY these 6 labeled sections (plain text, no markdown bolding or bullets inside headers):
                HEADLINE: <3 to 6 word sharp synthesis title for today>
                SO_FAR: <2 concise sentences evaluating how today is going so far relative to the current time of day: energy burn rate vs reserves, movement pace, daytime stress/HR response, and one immediate course correction for the next few hours>
                TODAY: <2-3 specific sentences telling the user how to take today: optimal time windows, intensity ceiling, cognitive/recovery levers, explicitly adapting to any user feedback/constraints>
                SLEEP: <2 sentences of non-obvious sleep architecture analysis linking Deep/REM ratios, efficiency, timing, and tonight's highest-leverage lever>
                RECOVERY: <2 sentences linking HRV delta vs baseline, resting HR, Body Battery, and stress timing — explain what is actually driving autonomic state>
                WORKOUT: <2 sentences prescribing exact workout structure, HR zone or volume tweak based on ACWR, recent sessions, and readiness>
                """.trimIndent()
            )
        }

        val request = buildRequest(
            contents = listOf(content(Content.Role.USER) { text(userPrompt) }),
            systemPrompt = BRIEF_SYSTEM_PROMPT,
            temperature = 0.35f,
            maxOutputTokens = 600
        )

        var emittedAny = false
        try {
            model.generateContentStream(request).collect { chunk ->
                val text = chunk.candidates.firstOrNull()?.text.orEmpty()
                if (text.isNotEmpty()) {
                    emittedAny = true
                    emit(text)
                }
            }
        } catch (t: Throwable) {
            if (!emittedAny) {
                emitAll(fallback.streamDailyBrief(report, memory, snapshot, insights))
            }
        }

        if (!emittedAny) {
            emitAll(fallback.streamDailyBrief(report, memory, snapshot, insights))
        }
    }.flowOn(Dispatchers.IO)

    override fun streamChatReply(
        userMessage: String,
        history: List<AiChatMessage>,
        report: HealthPatternReport,
        memory: AiCoachMemory,
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights
    ): Flow<String> = flow {
        val model = activeModel
        if (model == null) {
            emitAll(fallback.streamChatReply(userMessage, history, report, memory, snapshot, insights))
            return@flow
        }

        val systemInstruction = buildString {
            appendLine(CHAT_SYSTEM_PROMPT)
            appendLine()
            appendLine("LIVE BIOMETRIC & PATTERN CONTEXT:")
            appendLine(report.promptContextDigest)
        }

        // Keep sliding window compact (~6 recent turns) to stay comfortably within Nano's 4K context window.
        val recentTurns = history
            .filter { it.text.isNotBlank() && !it.isStreaming }
            .takeLast(6)

        val contents = mutableListOf<Content>()
        if (!supportsSystemPrompt) {
            contents.add(
                content(Content.Role.USER) {
                    text("COACH CONTEXT & RULES:\n$systemInstruction\nAcknowledge silently and apply to all answers.")
                }
            )
            contents.add(
                content(Content.Role.MODEL) {
                    text("Understood. I will synthesize cross-metric physiology and adapt directly to your feedback.")
                }
            )
        }

        // Ensure alternating USER / MODEL roles for AICore chat
        var lastRole: Int? = contents.lastOrNull()?.role
        for (msg in recentTurns) {
            val role = if (msg.role == AiChatRole.USER) Content.Role.USER else Content.Role.MODEL
            if (role == lastRole) continue
            contents.add(content(role) { text(msg.text.take(650)) })
            lastRole = role
        }

        if (lastRole == Content.Role.USER) {
            // Merge into or replace trailing user turn so roles strictly alternate
            val previous = contents.removeAt(contents.lastIndex)
            val prevText = previous.parts.filterIsInstance<com.google.mlkit.genai.prompt.TextPart>()
                .joinToString("\n") { it.textString }
            contents.add(content(Content.Role.USER) { text("$prevText\n$userMessage") })
        } else {
            contents.add(content(Content.Role.USER) { text(userMessage) })
        }

        val request = buildRequest(
            contents = contents,
            systemPrompt = systemInstruction,
            temperature = 0.45f,
            maxOutputTokens = 420
        )

        var emittedAny = false
        try {
            model.generateContentStream(request).collect { chunk ->
                val text = chunk.candidates.firstOrNull()?.text.orEmpty()
                if (text.isNotEmpty()) {
                    emittedAny = true
                    emit(text)
                }
            }
        } catch (t: Throwable) {
            if (!emittedAny) {
                emitAll(fallback.streamChatReply(userMessage, history, report, memory, snapshot, insights))
            }
        }

        if (!emittedAny) {
            emitAll(fallback.streamChatReply(userMessage, history, report, memory, snapshot, insights))
        }
    }.flowOn(Dispatchers.IO)

    private fun buildRequest(
        contents: List<Content>,
        systemPrompt: String,
        temperature: Float,
        maxOutputTokens: Int
    ): GenerateContentRequest {
        val builder = GenerateContentRequest.Builder(contents)
        if (supportsSystemPrompt) {
            builder.systemInstruction = SystemInstruction(systemPrompt)
        }
        builder.temperature = temperature
        builder.maxOutputTokens = maxOutputTokens
        return builder.build()
    }

    private fun resolveDisplayLabel(fallbackLabel: String, baseModelName: String): String {
        val lower = baseModelName.lowercase()
        return when {
            lower.contains("gemma") || lower.contains("nano-4") || lower.contains("4") ->
                "Gemini Nano 4 Fast"
            baseModelName.isNotBlank() && fallbackLabel == "Gemini Nano 4 Fast" ->
                "Gemini Nano 4 Fast"
            else -> fallbackLabel
        }
    }

    private fun describeGenAiError(e: GenAiException): String {
        return when (e.errorCode) {
            601 -> "AICore service unavailable on this device (code 601)"
            606 -> "Gemini Nano 4 Fast feature not provisioned in AICore yet (code 606)"
            else -> e.message?.take(120) ?: "AICore error (${e.errorCode})"
        }
    }

    companion object {
        private const val BRIEF_SYSTEM_PROMPT =
            "You are VitalDeck AI Coach, an elite sports physiologist, sleep scientist, and recovery strategist running privately on-device. " +
                "NEVER repeat raw numbers back as generic platitudes (e.g., 'you slept 7 hours, get good rest'). " +
                "ALWAYS synthesize non-obvious cross-metric interactions (sleep architecture skew vs HRV delta, evening stress spillover, ACWR fatigue carryover, cardio-respiratory drift). " +
                "Be crisp, tactical, and actionable. Respect all user constraints and feedback."

        private const val CHAT_SYSTEM_PROMPT =
            "You are VitalDeck AI Coach, an expert sports physiologist and sleep/recovery advisor. " +
                "Ground every answer in the user's actual biometric patterns, cross-metric signals, and stated constraints. " +
                "When the user gives feedback, soreness reports, schedule limits, or asks you to change tone/intensity, acknowledge the adjustment concisely and immediately reshape your recommendation. " +
                "Keep answers sharp, structured, non-generic, and under 180 words unless asked for deeper detail. Not medical advice."
    }
}
