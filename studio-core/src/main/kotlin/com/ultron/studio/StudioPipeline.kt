package com.ultron.studio

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.UUID

enum class StudioJobStatus {
    QUEUED, GENERATING_SCRIPT, GENERATING_VOICE, FETCHING_VISUALS, ASSEMBLING,
    AWAITING_APPROVAL, APPROVED, REJECTED, PUBLISHING, PUBLISHED, FAILED
}

enum class VideoFormat(val aspectRatio: String) {
    SHORT("9:16"), LONG_FORM("16:9")
}

data class ChannelCadence(val dailyLimit: Int = 2, val weeklyLimit: Int = 7) {
    init {
        require(dailyLimit > 0) { "Daily channel cap must be at least one." }
        require(weeklyLimit >= dailyLimit) { "Weekly channel cap cannot be lower than the daily cap." }
    }
}

data class StudioRequest(
    val channelId: String = "default",
    val format: VideoFormat = VideoFormat.SHORT,
    val durationSeconds: Int = 45,
    val cadence: ChannelCadence = ChannelCadence()
) {
    init {
        require(channelId.isNotBlank()) { "Channel ID cannot be blank." }
        when (format) {
            VideoFormat.SHORT -> require(durationSeconds in 30..60) { "Shorts must be 30–60 seconds." }
            VideoFormat.LONG_FORM -> require(durationSeconds in 61..3600) { "Long-form videos must be 61–3600 seconds." }
        }
    }
}

data class ScriptDraft(val body: String, val hookOptions: List<String>) {
    init {
        require(body.isNotBlank()) { "Script body cannot be blank." }
        require(hookOptions.size == 3) { "Exactly three hook options are required." }
        require(hookOptions.all { it.isNotBlank() && it.trim().split(Regex("\\s+")).size <= 6 }) {
            "Each hook must be short enough to land in the first two seconds (maximum six words)."
        }
    }
}

data class CaptionWord(val text: String, val startMillis: Long, val endMillis: Long)

data class VoiceoverResult(val audioFile: String, val captions: List<CaptionWord>) {
    init {
        require(audioFile.isNotBlank()) { "Voice provider returned no audio file." }
        require(captions.isNotEmpty()) { "Voice provider returned no word-level alignment." }
    }
}

data class VisualAsset(
    val localPath: String,
    val sourcePageUrl: String,
    val licenseName: String,
    val attribution: String
)

data class VideoAssemblyInput(
    val script: String,
    val audioFile: String,
    val visualAssets: List<VisualAsset>,
    val format: VideoFormat,
    val durationSeconds: Int,
    val captions: List<CaptionWord>,
    val highlightWordByWord: Boolean = true
)

data class StudioJob(
    val id: String,
    val topic: String,
    val budgetLimitMinor: Long,
    val estimatedCostMinor: Long,
    val status: StudioJobStatus,
    val channelId: String = "default",
    val format: VideoFormat = VideoFormat.SHORT,
    val aspectRatio: String = VideoFormat.SHORT.aspectRatio,
    val durationSeconds: Int = 45,
    val script: String? = null,
    val scriptBody: String? = null,
    val hookOptions: List<String> = emptyList(),
    val selectedHookIndex: Int = 0,
    val audioFile: String? = null,
    val captions: List<CaptionWord> = emptyList(),
    val visualAssets: List<VisualAsset> = emptyList(),
    val videoFile: String? = null,
    val publishedUrl: String? = null,
    val createdAtEpochMillis: Long = System.currentTimeMillis(),
    val error: String? = null
) {
    val selectedHook: String? get() = hookOptions.getOrNull(selectedHookIndex)
}

fun interface LlmProvider {
    suspend fun createScript(topic: String, format: VideoFormat, durationSeconds: Int): ScriptDraft
    fun estimateCostMinor(topic: String, format: VideoFormat, durationSeconds: Int): Long = 0L
}

fun interface TtsProvider {
    suspend fun synthesize(text: String): VoiceoverResult
    fun estimateCostMinor(text: String): Long = 0L
}

fun interface VisualProvider {
    suspend fun fetch(topic: String): List<VisualAsset>
}

fun interface VideoAssembler {
    suspend fun assemble(input: VideoAssemblyInput): String
}

fun interface VideoPublisher {
    suspend fun publish(videoFile: String): String
}

interface StudioJobStore {
    suspend fun save(job: StudioJob)
    suspend fun get(id: String): StudioJob?
    suspend fun all(): List<StudioJob>
}

class InMemoryStudioJobStore : StudioJobStore {
    private val mutex = Mutex()
    private val jobs = linkedMapOf<String, StudioJob>()

    override suspend fun save(job: StudioJob) = mutex.withLock { jobs[job.id] = job }
    override suspend fun get(id: String): StudioJob? = mutex.withLock { jobs[id] }
    override suspend fun all(): List<StudioJob> = mutex.withLock { jobs.values.toList() }
}

class StudioPipeline(
    private val llm: LlmProvider,
    private val tts: TtsProvider,
    private val visuals: VisualProvider,
    private val assembler: VideoAssembler,
    private val publisher: VideoPublisher,
    private val store: StudioJobStore,
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxProviderAttempts: Int = 2,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
    private val audit: StudioAuditLog = InMemoryStudioAuditLog(),
    private val learning: StudioLearningLog = InMemoryStudioLearningLog()
) {
    private val mutex = Mutex()

    suspend fun prepare(
        topic: String,
        budgetLimitMinor: Long,
        estimatedCostMinor: Long,
        request: StudioRequest = StudioRequest()
    ): StudioJob = mutex.withLock {
        require(topic.isNotBlank()) { "Topic cannot be blank." }
        require(budgetLimitMinor >= 0L) { "Budget cannot be negative." }
        require(estimatedCostMinor >= 0L) { "Estimated cost cannot be negative." }
        require(estimatedCostMinor <= budgetLimitMinor) {
            "Estimated cost exceeds this video's budget limit."
        }
        val llmEstimate = llm.estimateCostMinor(topic.trim(), request.format, request.durationSeconds)
        require(llmEstimate >= 0L) { "LLM cost estimate cannot be negative." }
        val initialEstimate = estimatedCostMinor + llmEstimate
        require(initialEstimate <= budgetLimitMinor) {
            "LLM estimate exceeds this video's budget limit."
        }
        require(maxProviderAttempts >= 1) { "At least one provider attempt is required." }

        val now = clock()
        val job = StudioJob(
            id = idFactory(), topic = topic.trim(), budgetLimitMinor = budgetLimitMinor,
            estimatedCostMinor = initialEstimate, status = StudioJobStatus.QUEUED,
            channelId = request.channelId, format = request.format,
            aspectRatio = request.format.aspectRatio, durationSeconds = request.durationSeconds,
            createdAtEpochMillis = now
        )
        val normalizedTopic = normalizeTopic(topic)
        val existing = store.all().filter { it.channelId == request.channelId && it.status != StudioJobStatus.FAILED }
        val duplicate = existing.any { normalizeTopic(it.topic) == normalizedTopic }
        val dayStart = now - 24L * 60L * 60L * 1000L
        val weekStart = now - 7L * 24L * 60L * 60L * 1000L
        val lastDayCount = existing.count { it.createdAtEpochMillis >= dayStart }
        val lastWeekCount = existing.count { it.createdAtEpochMillis >= weekStart }

        if (duplicate || lastDayCount >= request.cadence.dailyLimit || lastWeekCount >= request.cadence.weeklyLimit) {
            val reason = when {
                duplicate -> "Duplicate topic blocked for this channel."
                lastDayCount >= request.cadence.dailyLimit -> "Daily channel video cap reached."
                else -> "Weekly channel video cap reached."
            }
            val blocked = job.copy(status = StudioJobStatus.FAILED, error = reason).persist()
            record(blocked, if (duplicate) "DUPLICATE_BLOCKED" else "CHANNEL_CAP_BLOCKED", reason)
            return@withLock blocked
        }

        store.save(job)
        var current = job
        try {
            record(job, "JOB_CREATED", "format=${job.format.name}; aspect=${job.aspectRatio}; budget_usd_cents=${job.budgetLimitMinor}")
            current = job.copy(status = StudioJobStatus.GENERATING_SCRIPT).persist()
            record(current, "SCRIPT_REQUESTED", "model=Groq; format=${current.format.name}")
            val draft = llm.createScript(current.topic, current.format, current.durationSeconds)
            current = current.copy(
                status = StudioJobStatus.GENERATING_VOICE,
                scriptBody = draft.body,
                hookOptions = draft.hookOptions,
                selectedHookIndex = 0,
                script = composeScript(draft.hookOptions[0], draft.body)
            ).persist()
            record(current, "SCRIPT_GENERATED", "hook_options=${draft.hookOptions.size}; voiceover_chars=${current.script.orEmpty().length}")

            val voiceText = current.script.orEmpty()
            val voiceEstimate = tts.estimateCostMinor(voiceText)
            require(voiceEstimate >= 0L) { "TTS cost estimate cannot be negative." }
            val projectedCost = current.estimatedCostMinor + voiceEstimate
            require(projectedCost <= current.budgetLimitMinor) {
                "Voice-over estimate exceeds this video's approved budget cap."
            }
            current = current.copy(estimatedCostMinor = projectedCost).persist()
            record(current, "VOICE_REQUESTED", "model=eleven_v3; estimated_total_usd_cents=$projectedCost")
            val voiceover = tts.synthesize(voiceText)
            current = current.copy(
                status = StudioJobStatus.FETCHING_VISUALS,
                audioFile = voiceover.audioFile,
                captions = voiceover.captions
            ).persist()
            record(current, "VOICE_GENERATED", "word_timings=${voiceover.captions.size}")

            val assets = retryProvider { visuals.fetch(current.topic) }.filter { it.localPath.isNotBlank() && it.sourcePageUrl.isNotBlank() && it.licenseName.isNotBlank() }
            require(assets.isNotEmpty()) { "No usable openly licensed visual assets were returned." }
            current = current.copy(status = StudioJobStatus.ASSEMBLING, visualAssets = assets).persist()
            record(current, "VISUALS_FETCHED", "asset_count=${assets.size}; licenses=${assets.map { it.licenseName }.distinct().joinToString(",")}")

            val video = assemble(current)
            current = current.copy(status = StudioJobStatus.AWAITING_APPROVAL, videoFile = video).persist()
            record(current, "AWAITING_APPROVAL", "video_ready=true; publish_not_started=true")
            recordLearning(current, "DRAFT_READY")
            current
        } catch (failure: Exception) {
            val failed = current.copy(status = StudioJobStatus.FAILED, error = failure.message ?: "Studio generation failed.").persist()
            record(failed, "GENERATION_FAILED", failed.error.orEmpty())
            failed
        }
    }

    suspend fun selectHook(jobId: String, hookIndex: Int): StudioJob = mutex.withLock {
        val job = store.get(jobId) ?: throw NoSuchElementException("Studio job not found.")
        check(job.status == StudioJobStatus.AWAITING_APPROVAL) {
            "A hook can only be changed on a draft awaiting approval."
        }
        require(hookIndex in job.hookOptions.indices) { "Hook selection is out of range." }
        if (hookIndex == job.selectedHookIndex) return@withLock job
        val script = composeScript(job.hookOptions[hookIndex], job.scriptBody.orEmpty())
        val additionalCost = tts.estimateCostMinor(script)
        require(additionalCost >= 0L && job.estimatedCostMinor + additionalCost <= job.budgetLimitMinor) {
            "Changing this hook would exceed the approved budget cap."
        }
        var current = job.copy(
            status = StudioJobStatus.GENERATING_VOICE,
            selectedHookIndex = hookIndex,
            script = script,
            estimatedCostMinor = job.estimatedCostMinor + additionalCost
        ).persist()
        record(current, "HOOK_SELECTED", "selected_hook_index=$hookIndex; additional_usd_cents=$additionalCost")
        recordLearning(current, "HOOK_SELECTED")
        record(current, "VOICE_REQUESTED", "model=eleven_v3; hook_rebuild=true")
        return@withLock try {
            val voiceover = tts.synthesize(script)
            current = current.copy(
                status = StudioJobStatus.ASSEMBLING,
                audioFile = voiceover.audioFile,
                captions = voiceover.captions
            ).persist()
            record(current, "VOICE_GENERATED", "word_timings=${voiceover.captions.size}; hook_rebuild=true")
            val video = assemble(current)
            current = current.copy(status = StudioJobStatus.AWAITING_APPROVAL, videoFile = video).persist()
            record(current, "VIDEO_REBUILT", "awaiting_approval=true")
            current
        } catch (failure: Exception) {
            val failed = current.copy(status = StudioJobStatus.FAILED, error = failure.message ?: "Hook update failed.").persist()
            record(failed, "HOOK_REBUILD_FAILED", failed.error.orEmpty())
            failed
        }
    }

    suspend fun approve(jobId: String): StudioJob = mutex.withLock {
        val job = store.get(jobId) ?: throw NoSuchElementException("Studio job not found.")
        check(job.status == StudioJobStatus.AWAITING_APPROVAL) {
            "Only a draft awaiting approval can be published."
        }
        val video = job.videoFile?.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("The draft has no assembled video file.")
        record(job, "OWNER_APPROVED", "explicit_approval=true")
        recordLearning(job, "OWNER_APPROVED")
        var current = job.copy(status = StudioJobStatus.APPROVED).persist()
        current = current.copy(status = StudioJobStatus.PUBLISHING).persist()
        record(current, "PUBLISHING_STARTED", "publisher=YouTube")
        try {
            current = current.copy(status = StudioJobStatus.PUBLISHED, publishedUrl = publisher.publish(video)).persist()
            record(current, "PUBLISHED", "url=${current.publishedUrl.orEmpty()}")
            current
        } catch (failure: Exception) {
            val failed = current.copy(status = StudioJobStatus.FAILED, error = failure.message ?: "Publishing failed.").persist()
            record(failed, "PUBLISH_FAILED", failed.error.orEmpty())
            failed
        }
    }

    suspend fun reject(jobId: String): StudioJob = mutex.withLock {
        val job = store.get(jobId) ?: throw NoSuchElementException("Studio job not found.")
        check(job.status == StudioJobStatus.AWAITING_APPROVAL) {
            "Only a draft awaiting approval can be rejected."
        }
        record(job, "OWNER_REJECTED", "explicit_rejection=true")
        recordLearning(job, "OWNER_REJECTED")
        job.copy(status = StudioJobStatus.REJECTED).persist()
    }

    private suspend fun recordLearning(job: StudioJob, eventType: String) {
        learning.append(
            StudioLearningRecord(
                jobId = job.id,
                channelId = job.channelId,
                topic = job.topic,
                eventType = eventType,
                selectedHookIndex = job.selectedHookIndex,
                createdAtEpochMillis = clock()
            )
        )
    }

    private suspend fun record(job: StudioJob, eventType: String, details: String) {
        audit.append(
            StudioAuditEvent(
                jobId = job.id,
                channelId = job.channelId,
                eventType = eventType,
                details = details,
                createdAtEpochMillis = clock()
            )
        )
    }

    private suspend fun StudioJob.persist(): StudioJob {
        store.save(this)
        return this
    }

    private suspend fun <T> retryProvider(block: suspend () -> T): T {
        var lastFailure: Exception? = null
        repeat(maxProviderAttempts) { attempt ->
            try { return block() }
            catch (failure: Exception) {
                lastFailure = failure
                if (attempt < maxProviderAttempts - 1) sleeper(500L * (attempt + 1))
            }
        }
        throw lastFailure ?: IllegalStateException("Provider failed without an error.")
    }

    private suspend fun assemble(job: StudioJob): String {
        val script = job.script ?: error("Missing script.")
        val audio = job.audioFile ?: error("Missing voice audio.")
        require(job.captions.isNotEmpty()) { "Word-level TTS alignment is required before rendering captions." }
        return retryProvider {
            assembler.assemble(
                VideoAssemblyInput(script, audio, job.visualAssets, job.format, job.durationSeconds, job.captions)
            ).also { require(it.isNotBlank()) { "The assembler returned no video file." } }
        }
    }

    private fun composeScript(hook: String, body: String) = hook.trim() + "\\n" + body.trim()

    private fun normalizeTopic(topic: String): String =
        topic.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().replace(Regex("\\s+"), " ")
}
