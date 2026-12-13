package com.ultron.studio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StudioPipelineTest {
    private class FakePublisher : VideoPublisher {
        var calls = 0
        override fun publish(videoFile: String): String {
            calls += 1
            return "https://youtube.example/video/approved"
        }
    }

    private fun pipeline(
        publisher: FakePublisher,
        store: InMemoryStudioJobStore = InMemoryStudioJobStore()
    ) = StudioPipeline(
        llm = LlmProvider { "A sourced, reviewable script about $it." },
        tts = TtsProvider { "/tmp/voice.mp3" },
        visuals = VisualProvider { listOf("/tmp/visual-1.jpg") },
        assembler = VideoAssembler { _, _, _ -> "/tmp/draft.mp4" },
        publisher = publisher,
        store = store,
        idFactory = { "job-test-1" }
    ) to store

    @Test
    fun prepareStopsAtApprovalAndDoesNotPublish() {
        val publisher = FakePublisher()
        val (pipeline, store) = pipeline(publisher)

        val job = pipeline.prepare("Renewable energy", 500, 100)

        assertEquals(StudioJobStatus.AWAITING_APPROVAL, job.status)
        assertEquals("/tmp/draft.mp4", job.videoFile)
        assertEquals(0, publisher.calls)
        assertEquals(job, store.get(job.id))
    }

    @Test
    fun explicitApprovalIsTheOnlyPublishingPath() {
        val publisher = FakePublisher()
        val (pipeline, _) = pipeline(publisher)
        val draft = pipeline.prepare("Renewable energy", 500, 100)

        val published = pipeline.approve(draft.id)

        assertEquals(1, publisher.calls)
        assertEquals(StudioJobStatus.PUBLISHED, published.status)
        assertTrue(published.publishedUrl.orEmpty().contains("approved"))
    }

    @Test
    fun rejectionNeverPublishesAndCannotBeApprovedLater() {
        val publisher = FakePublisher()
        val (pipeline, _) = pipeline(publisher)
        val draft = pipeline.prepare("Renewable energy", 500, 100)

        val rejected = pipeline.reject(draft.id)

        assertEquals(StudioJobStatus.REJECTED, rejected.status)
        assertEquals(0, publisher.calls)
        assertFailsWith<IllegalStateException> { pipeline.approve(draft.id) }
        assertEquals(0, publisher.calls)
    }

    @Test
    fun overBudgetJobIsRejectedBeforeAnyProviderRuns() {
        val publisher = FakePublisher()
        var providerCalled = false
        val pipeline = StudioPipeline(
            llm = LlmProvider { providerCalled = true; "script" },
            tts = TtsProvider { "audio" },
            visuals = VisualProvider { listOf("visual") },
            assembler = VideoAssembler { _, _, _ -> "video" },
            publisher = publisher,
            store = InMemoryStudioJobStore()
        )

        assertFailsWith<IllegalArgumentException> {
            pipeline.prepare("Topic", budgetLimitMinor = 100, estimatedCostMinor = 101)
        }
        assertFalse(providerCalled)
        assertEquals(0, publisher.calls)
    }

    @Test
    fun failedGenerationIsRecordedAndNeverPublished() {
        val publisher = FakePublisher()
        val store = InMemoryStudioJobStore()
        val pipeline = StudioPipeline(
            llm = LlmProvider { throw IllegalStateException("provider unavailable") },
            tts = TtsProvider { "audio" },
            visuals = VisualProvider { listOf("visual") },
            assembler = VideoAssembler { _, _, _ -> "video" },
            publisher = publisher,
            store = store,
            idFactory = { "failed-job" }
        )

        val failed = pipeline.prepare("Topic", 100, 0)

        assertEquals(StudioJobStatus.FAILED, failed.status)
        assertEquals("provider unavailable", failed.error)
        assertEquals(0, publisher.calls)
        assertEquals(failed, store.get("failed-job"))
    }
}
