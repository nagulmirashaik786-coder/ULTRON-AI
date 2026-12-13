package com.ultron.studio

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import java.util.concurrent.atomic.AtomicInteger

class StudioPipelineTest {
    private val jobIds = AtomicInteger(0)
    private class FakePublisher : VideoPublisher {
        var calls = 0
        override suspend fun publish(videoFile: String): String {
            calls += 1
            return "https://youtube.example/video/approved"
        }
    }

    private val hooks = listOf(
        "Stop scrolling. This changes everything.",
        "You probably missed this simple trick.",
        "Here is what nobody tells you."
    )

    private fun pipeline(
        publisher: FakePublisher,
        store: InMemoryStudioJobStore = InMemoryStudioJobStore(),
        clock: () -> Long = { 1_000_000L },
        sleeper: suspend (Long) -> Unit = {},
        tts: TtsProvider = TtsProvider { VoiceoverResult("/tmp/voice.mp3", listOf(CaptionWord("spoken", 0, 350))) },
        assembler: VideoAssembler = VideoAssembler { _ -> "/tmp/draft.mp4" },
        audit: InMemoryStudioAuditLog = InMemoryStudioAuditLog(),
        learning: InMemoryStudioLearningLog = InMemoryStudioLearningLog()
    ) = StudioPipeline(
        llm = LlmProvider { topic, _, _ -> ScriptDraft("A careful, reviewable script about $topic.", hooks) },
        tts = tts,
        visuals = VisualProvider { listOf(VisualAsset("/tmp/visual-1.jpg", "https://commons.wikimedia.org/wiki/File:Example.jpg", "CC0", "Example Author")) },
        assembler = assembler,
        publisher = publisher,
        store = store,
        idFactory = { "job-test-${jobIds.incrementAndGet()}" },
        clock = clock,
        sleeper = sleeper,
        audit = audit,
        learning = learning
    ) to store

    @Test
    fun prepareDefaultsToVerticalShortAndStopsAtApproval() = runBlocking {
        val publisher = FakePublisher()
        val (pipeline, store) = pipeline(publisher)

        val job = pipeline.prepare("Renewable energy", 500, 100)

        assertEquals(StudioJobStatus.AWAITING_APPROVAL, job.status)
        assertEquals(VideoFormat.SHORT, job.format)
        assertEquals("9:16", job.aspectRatio)
        assertEquals(45, job.durationSeconds)
        assertEquals(3, job.hookOptions.size)
        assertEquals(0, job.selectedHookIndex)
        assertTrue(job.script.orEmpty().startsWith(job.hookOptions.first()))
        assertEquals("/tmp/draft.mp4", job.videoFile)
        assertEquals(0, publisher.calls)
        assertEquals(job, store.get(job.id))
    }

    @Test
    fun hookMustBeSixWordsOrLessToFitTwoSecondOpening() {
        assertFailsWith<IllegalArgumentException> {
            ScriptDraft("Body", listOf("one two three four five six seven", "short hook", "third hook"))
        }
    }

    @Test
    fun selectedHookRegeneratesVoiceAndVideoBeforeApproval() = runBlocking {
        var voiceCalls = 0
        val (pipeline, _) = pipeline(
            FakePublisher(),
            tts = TtsProvider { voiceCalls++; VoiceoverResult("/tmp/voice-$voiceCalls.mp3", listOf(CaptionWord("spoken", 0, 350))) },
            assembler = VideoAssembler { input -> "/tmp/video-${input.script.hashCode()}.mp4" }
        )
        val draft = pipeline.prepare("Clean energy", 100, 0)

        val updated = pipeline.selectHook(draft.id, 1)

        assertEquals(1, updated.selectedHookIndex)
        assertTrue(updated.script.orEmpty().startsWith(hooks[1]))
        assertEquals(2, voiceCalls)
        assertEquals(StudioJobStatus.AWAITING_APPROVAL, updated.status)
        assertTrue(updated.videoFile.orEmpty().contains(updated.script.hashCode().toString()))
    }

    @Test
    fun shortsDurationIsRestrictedToThirtyThroughSixtySeconds() {
        assertEquals(45, StudioRequest().durationSeconds)
        assertFailsWith<IllegalArgumentException> { StudioRequest(durationSeconds = 29) }
        assertFailsWith<IllegalArgumentException> { StudioRequest(durationSeconds = 61) }
    }

    @Test
    fun longFormRemainsAnExplicitLandscapeOption() = runBlocking {
        val (pipeline, _) = pipeline(FakePublisher())
        val job = pipeline.prepare(
            "A longer explanation", 500, 100,
            StudioRequest(format = VideoFormat.LONG_FORM, durationSeconds = 420)
        )
        assertEquals(VideoFormat.LONG_FORM, job.format)
        assertEquals("16:9", job.aspectRatio)
        assertEquals(420, job.durationSeconds)
    }

    @Test
    fun captionsArePassedAsWordByWordTimedCuesToAssembler() = runBlocking {
        var captured: VideoAssemblyInput? = null
        val (pipeline, _) = pipeline(
            FakePublisher(),
            assembler = VideoAssembler { input -> captured = input; "/tmp/captioned.mp4" }
        )
        val job = pipeline.prepare("Caption test", 100, 0)
        val input = assertNotNull(captured)
        assertTrue(input.highlightWordByWord)
        assertTrue(input.captions.isNotEmpty())
        assertTrue(input.captions.all { it.endMillis >= it.startMillis })
        assertEquals(job.durationSeconds, input.durationSeconds)
        assertEquals("9:16", input.format.aspectRatio)
        assertEquals("CC0", input.visualAssets.first().licenseName)
    }

    @Test
    fun dailyChannelCapBlocksAdditionalJobBeforeProviders() = runBlocking {
        val store = InMemoryStudioJobStore()
        val (pipeline, _) = pipeline(FakePublisher(), store, clock = { 10_000_000L })
        val first = pipeline.prepare("Topic one", 100, 0, StudioRequest(cadence = ChannelCadence(1, 5)))
        assertEquals(StudioJobStatus.AWAITING_APPROVAL, first.status)

        val second = pipeline.prepare("Topic two", 100, 0, StudioRequest(cadence = ChannelCadence(1, 5)))
        assertEquals(StudioJobStatus.FAILED, second.status)
        assertEquals("Daily channel video cap reached.", second.error)
    }

    @Test
    fun duplicateTopicIsBlockedAfterNormalization() = runBlocking {
        val (pipeline, _) = pipeline(FakePublisher())
        val first = pipeline.prepare("India's Solar Future!", 100, 0)
        val duplicate = pipeline.prepare("INDIA S SOLAR FUTURE", 100, 0)
        assertEquals(StudioJobStatus.AWAITING_APPROVAL, first.status)
        assertEquals(StudioJobStatus.FAILED, duplicate.status)
        assertEquals("Duplicate topic blocked for this channel.", duplicate.error)
    }

    @Test
    fun weeklyCapIsEnforcedEvenWhenDailyWindowHasRolledOver() = runBlocking {
        var now = 10_000_000L
        val (pipeline, _) = pipeline(FakePublisher(), clock = { now })
        val cap = ChannelCadence(dailyLimit = 1, weeklyLimit = 2)
        assertEquals(StudioJobStatus.AWAITING_APPROVAL, pipeline.prepare("Weekly one", 100, 0, StudioRequest(cadence = cap)).status)
        now += 25L * 60L * 60L * 1000L
        assertEquals(StudioJobStatus.AWAITING_APPROVAL, pipeline.prepare("Weekly two", 100, 0, StudioRequest(cadence = cap)).status)
        now += 25L * 60L * 60L * 1000L
        val third = pipeline.prepare("Weekly three", 100, 0, StudioRequest(cadence = cap))
        assertEquals(StudioJobStatus.FAILED, third.status)
        assertEquals("Weekly channel video cap reached.", third.error)
    }

    @Test
    fun assemblerRetryUsesInjectedSleeper() = runBlocking {
        var calls = 0
        val delays = mutableListOf<Long>()
        val (pipeline, _) = pipeline(
            FakePublisher(),
            assembler = VideoAssembler { calls++; if (calls == 1) error("temporary render failure") else "/tmp/rendered.mp4" },
            sleeper = { delays.add(it) }
        )
        val job = pipeline.prepare("Retry render", 100, 0)
        assertEquals(StudioJobStatus.AWAITING_APPROVAL, job.status)
        assertEquals(2, calls)
        assertEquals(listOf(500L), delays)
    }

    @Test
    fun failedAttemptDoesNotBlockRetryOfSameTopic() = runBlocking {
        var visualCalls = 0
        var ids = 0
        val pipeline = StudioPipeline(
            llm = LlmProvider { topic, _, _ -> ScriptDraft("script body about $topic", hooks) },
            tts = TtsProvider { VoiceoverResult("audio", listOf(CaptionWord("spoken", 0, 350))) },
            visuals = VisualProvider {
                visualCalls++
                if (visualCalls <= 2) error("temporary asset outage")
                listOf(VisualAsset("visual", "https://commons.wikimedia.org/wiki/File:Example.jpg", "CC0", "Example Author"))
            },
            assembler = VideoAssembler { _ -> "video" },
            publisher = FakePublisher(),
            store = InMemoryStudioJobStore(),
            idFactory = { "retry-${++ids}" },
            maxProviderAttempts = 2,
            sleeper = {}
        )
        val cadence = ChannelCadence(dailyLimit = 1, weeklyLimit = 2)
        val failed = pipeline.prepare("Retry same topic", 100, 0, StudioRequest(cadence = cadence))
        assertEquals(StudioJobStatus.FAILED, failed.status)
        val retried = pipeline.prepare("Retry same topic", 100, 0, StudioRequest(cadence = cadence))
        assertEquals(StudioJobStatus.AWAITING_APPROVAL, retried.status)
    }

    @Test
    fun dailyAndWeeklyCapsAreScopedToChannel() = runBlocking {
        val (pipeline, _) = pipeline(FakePublisher(), clock = { 10_000_000L })
        val cap = ChannelCadence(dailyLimit = 2, weeklyLimit = 2)
        assertEquals(StudioJobStatus.AWAITING_APPROVAL, pipeline.prepare("A", 100, 0, StudioRequest("channel-a", cadence = cap)).status)
        assertEquals(StudioJobStatus.AWAITING_APPROVAL, pipeline.prepare("B", 100, 0, StudioRequest("channel-a", cadence = cap)).status)
        assertEquals(StudioJobStatus.FAILED, pipeline.prepare("C", 100, 0, StudioRequest("channel-a", cadence = cap)).status)
        assertEquals(StudioJobStatus.AWAITING_APPROVAL, pipeline.prepare("C", 100, 0, StudioRequest("channel-b", cadence = cap)).status)
    }

    @Test
    fun explicitApprovalIsTheOnlyPublishingPath() = runBlocking {
        val publisher = FakePublisher()
        val (pipeline, _) = pipeline(publisher)
        val draft = pipeline.prepare("Renewable energy", 500, 100)

        val published = pipeline.approve(draft.id)

        assertEquals(1, publisher.calls)
        assertEquals(StudioJobStatus.PUBLISHED, published.status)
        assertTrue(published.publishedUrl.orEmpty().contains("approved"))
    }

    @Test
    fun ownerDecisionsAreStoredAsLearningRecordsNotTraining() = runBlocking {
        val learning = InMemoryStudioLearningLog()
        val (pipeline, _) = pipeline(FakePublisher(), learning = learning)
        val draft = pipeline.prepare("Feedback test", 100, 0)
        pipeline.reject(draft.id)
        val types = learning.all().map { it.eventType }
        assertTrue(types.contains("DRAFT_READY"))
        assertTrue(types.contains("OWNER_REJECTED"))
    }

    @Test
    fun consequentialActionsAreWrittenToAuditLog() = runBlocking {
        val audit = InMemoryStudioAuditLog()
        val (pipeline, _) = pipeline(FakePublisher(), audit = audit)
        val draft = pipeline.prepare("Audit test", 100, 0)
        pipeline.reject(draft.id)

        val eventTypes = audit.all().map { it.eventType }
        assertTrue(eventTypes.contains("JOB_CREATED"))
        assertTrue(eventTypes.contains("SCRIPT_REQUESTED"))
        assertTrue(eventTypes.contains("VOICE_REQUESTED"))
        assertTrue(eventTypes.contains("VISUALS_FETCHED"))
        assertTrue(eventTypes.contains("AWAITING_APPROVAL"))
        assertTrue(eventTypes.contains("OWNER_REJECTED"))
    }

    @Test
    fun rejectionNeverPublishesAndCannotBeApprovedLater() = runBlocking {
        val publisher = FakePublisher()
        val (pipeline, _) = pipeline(publisher)
        val draft = pipeline.prepare("Renewable energy", 500, 100)

        val rejected = pipeline.reject(draft.id)

        assertEquals(StudioJobStatus.REJECTED, rejected.status)
        assertEquals(0, publisher.calls)
        assertFailsWith<IllegalStateException> { runBlocking { pipeline.approve(draft.id) } }
        assertEquals(0, publisher.calls)
    }

    @Test
    fun ttsBudgetIsCheckedAfterScriptButBeforePaidVoiceCall() = runBlocking {
        var ttsCalled = false
        val llm = object : LlmProvider {
            override suspend fun createScript(topic: String, format: VideoFormat, durationSeconds: Int) =
                ScriptDraft("script body", hooks)
            override fun estimateCostMinor(topic: String, format: VideoFormat, durationSeconds: Int) = 1L
        }
        val tts = object : TtsProvider {
            override suspend fun synthesize(text: String): VoiceoverResult {
                ttsCalled = true
                return VoiceoverResult("audio", listOf(CaptionWord("word", 0, 200)))
            }
            override fun estimateCostMinor(text: String) = 20L
        }
        val pipeline = StudioPipeline(
            llm = llm,
            tts = tts,
            visuals = VisualProvider { emptyList() },
            assembler = VideoAssembler { _ -> "video" },
            publisher = FakePublisher(),
            store = InMemoryStudioJobStore(),
            sleeper = {}
        )
        val job = pipeline.prepare("Budget test", budgetLimitMinor = 10, estimatedCostMinor = 0)
        assertEquals(StudioJobStatus.FAILED, job.status)
        assertEquals(1L, job.estimatedCostMinor)
        assertFalse(ttsCalled)
        assertTrue(job.script.orEmpty().isNotBlank())
    }

    @Test
    fun overBudgetJobIsRejectedBeforeAnyProviderRuns() = runBlocking {
        val publisher = FakePublisher()
        var providerCalled = false
        val pipeline = StudioPipeline(
            llm = LlmProvider { _, _, _ -> providerCalled = true; ScriptDraft("script", hooks) },
            tts = TtsProvider { VoiceoverResult("audio", listOf(CaptionWord("spoken", 0, 350))) },
            visuals = VisualProvider { listOf(VisualAsset("visual", "https://commons.wikimedia.org/wiki/File:Example.jpg", "Public domain", "Example Author")) },
            assembler = VideoAssembler { _ -> "video" },
            publisher = publisher,
            store = InMemoryStudioJobStore(),
            sleeper = {}
        )

        assertFailsWith<IllegalArgumentException> {
            pipeline.prepare("Topic", budgetLimitMinor = 100, estimatedCostMinor = 101)
        }
        assertFalse(providerCalled)
        assertEquals(0, publisher.calls)
    }

    @Test
    fun freeVisualProviderRetryUsesInjectedSleeper() = runBlocking {
        var attempts = 0
        val delays = mutableListOf<Long>()
        val store = InMemoryStudioJobStore()
        val pipeline = StudioPipeline(
            llm = LlmProvider { topic, _, _ -> ScriptDraft("script body about $topic", hooks) },
            tts = TtsProvider { VoiceoverResult("audio", listOf(CaptionWord("spoken", 0, 350))) },
            visuals = VisualProvider {
                attempts++
                if (attempts == 1) error("temporary visual search failure")
                listOf(VisualAsset("visual", "https://commons.wikimedia.org/wiki/File:Example.jpg", "CC0", "Example Author"))
            },
            assembler = VideoAssembler { _ -> "video" },
            publisher = FakePublisher(),
            store = store,
            idFactory = { "visual-retry-job" },
            sleeper = { delays.add(it) }
        )
        val job = pipeline.prepare("Topic", 100, 0)
        assertEquals(StudioJobStatus.AWAITING_APPROVAL, job.status)
        assertEquals(2, attempts)
        assertEquals(listOf(500L), delays)
    }

    @Test
    fun failedGenerationIsRecordedAndNeverPublished() = runBlocking {
        val publisher = FakePublisher()
        val store = InMemoryStudioJobStore()
        val pipeline = StudioPipeline(
            llm = LlmProvider { _, _, _ -> throw IllegalStateException("provider unavailable") },
            tts = TtsProvider { VoiceoverResult("audio", listOf(CaptionWord("spoken", 0, 350))) },
            visuals = VisualProvider { listOf(VisualAsset("visual", "https://commons.wikimedia.org/wiki/File:Example.jpg", "Public domain", "Example Author")) },
            assembler = VideoAssembler { _ -> "video" },
            publisher = publisher,
            store = store,
            idFactory = { "failed-job" },
            sleeper = {}
        )

        val failed = pipeline.prepare("Topic", 100, 0)

        assertEquals(StudioJobStatus.FAILED, failed.status)
        assertEquals("provider unavailable", failed.error)
        assertEquals(0, publisher.calls)
        assertEquals(failed, store.get("failed-job"))
    }
}
