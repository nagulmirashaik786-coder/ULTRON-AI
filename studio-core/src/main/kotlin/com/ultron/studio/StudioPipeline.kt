package com.ultron.studio

import java.util.UUID

/**
 * Platform-independent orchestration contract for ULTRON Studio.
 *
 * Provider implementations are supplied by the Android app. This module never
 * uploads content during prepare(); external publishing is reachable only via approve().
 */
enum class StudioJobStatus {
    QUEUED,
    GENERATING_SCRIPT,
    GENERATING_VOICE,
    FETCHING_VISUALS,
    ASSEMBLING,
    AWAITING_APPROVAL,
    APPROVED,
    REJECTED,
    PUBLISHING,
    PUBLISHED,
    FAILED
}

data class StudioJob(
    val id: String,
    val topic: String,
    val budgetLimitMinor: Long,
    val estimatedCostMinor: Long,
    val status: StudioJobStatus,
    val script: String? = null,
    val audioFile: String? = null,
    val visualFiles: List<String> = emptyList(),
    val videoFile: String? = null,
    val publishedUrl: String? = null,
    val error: String? = null
)

fun interface LlmProvider {
    fun createScript(topic: String): String
}

fun interface TtsProvider {
    /** Returns a local audio file path. */
    fun synthesize(text: String): String
}

fun interface VisualProvider {
    /** Returns local visual asset paths. */
    fun fetch(topic: String): List<String>
}

fun interface VideoAssembler {
    /** Returns the assembled local video file path. */
    fun assemble(script: String, audioFile: String, visualFiles: List<String>): String
}

fun interface VideoPublisher {
    /** This method is called only by StudioPipeline.approve(). */
    fun publish(videoFile: String): String
}

interface StudioJobStore {
    fun save(job: StudioJob)
    fun get(id: String): StudioJob?
    fun all(): List<StudioJob>
}

/** In-memory store for core tests and early integration; Android Room replaces this. */
class InMemoryStudioJobStore : StudioJobStore {
    private val jobs = linkedMapOf<String, StudioJob>()

    @Synchronized
    override fun save(job: StudioJob) {
        jobs[job.id] = job
    }

    @Synchronized
    override fun get(id: String): StudioJob? = jobs[id]

    @Synchronized
    override fun all(): List<StudioJob> = jobs.values.toList()
}

class StudioPipeline(
    private val llm: LlmProvider,
    private val tts: TtsProvider,
    private val visuals: VisualProvider,
    private val assembler: VideoAssembler,
    private val publisher: VideoPublisher,
    private val store: StudioJobStore,
    private val idFactory: () -> String = { UUID.randomUUID().toString() }
) {
    /**
     * Creates a video draft and stops at AWAITING_APPROVAL.
     * Cost is an estimate supplied by the caller; it is not a provider invoice.
     */
    @Synchronized
    fun prepare(topic: String, budgetLimitMinor: Long, estimatedCostMinor: Long): StudioJob {
        require(topic.isNotBlank()) { "Topic cannot be blank." }
        require(budgetLimitMinor >= 0L) { "Budget cannot be negative." }
        require(estimatedCostMinor >= 0L) { "Estimated cost cannot be negative." }
        require(estimatedCostMinor <= budgetLimitMinor) {
            "Estimated cost exceeds this video's budget limit."
        }

        var job = StudioJob(
            id = idFactory(),
            topic = topic.trim(),
            budgetLimitMinor = budgetLimitMinor,
            estimatedCostMinor = estimatedCostMinor,
            status = StudioJobStatus.QUEUED
        )
        store.save(job)

        return try {
            job = job.copy(status = StudioJobStatus.GENERATING_SCRIPT)
            store.save(job)
            val script = llm.createScript(job.topic).also {
                require(it.isNotBlank()) { "The script provider returned an empty script." }
            }

            job = job.copy(status = StudioJobStatus.GENERATING_VOICE, script = script)
            store.save(job)
            val audio = tts.synthesize(script).also {
                require(it.isNotBlank()) { "The voice provider returned no audio file." }
            }

            job = job.copy(status = StudioJobStatus.FETCHING_VISUALS, audioFile = audio)
            store.save(job)
            val assets = visuals.fetch(job.topic).filter(String::isNotBlank)
            require(assets.isNotEmpty()) { "No usable visual assets were returned." }

            job = job.copy(status = StudioJobStatus.ASSEMBLING, visualFiles = assets)
            store.save(job)
            val video = assembler.assemble(script, audio, assets).also {
                require(it.isNotBlank()) { "The assembler returned no video file." }
            }

            job.copy(status = StudioJobStatus.AWAITING_APPROVAL, videoFile = video)
                .also(store::save)
        } catch (failure: Exception) {
            job.copy(status = StudioJobStatus.FAILED, error = failure.message ?: "Studio generation failed.")
                .also(store::save)
        }
    }

    /** The only publishing path. The UI must call this only after an explicit Approve tap. */
    @Synchronized
    fun approve(jobId: String): StudioJob {
        val job = store.get(jobId) ?: throw NoSuchElementException("Studio job not found.")
        check(job.status == StudioJobStatus.AWAITING_APPROVAL) {
            "Only a draft awaiting approval can be published."
        }
        val video = job.videoFile?.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("The draft has no assembled video file.")

        var current = job.copy(status = StudioJobStatus.APPROVED)
        store.save(current)
        current = current.copy(status = StudioJobStatus.PUBLISHING)
        store.save(current)

        return try {
            current.copy(status = StudioJobStatus.PUBLISHED, publishedUrl = publisher.publish(video))
                .also(store::save)
        } catch (failure: Exception) {
            current.copy(status = StudioJobStatus.FAILED, error = failure.message ?: "Publishing failed.")
                .also(store::save)
        }
    }

    @Synchronized
    fun reject(jobId: String): StudioJob {
        val job = store.get(jobId) ?: throw NoSuchElementException("Studio job not found.")
        check(job.status == StudioJobStatus.AWAITING_APPROVAL) {
            "Only a draft awaiting approval can be rejected."
        }
        return job.copy(status = StudioJobStatus.REJECTED).also(store::save)
    }
}
