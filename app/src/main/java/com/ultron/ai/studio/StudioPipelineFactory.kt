package com.ultron.ai.studio

import android.content.Context
import com.ultron.studio.StudioPipeline
import com.ultron.studio.VideoPublisher

/** Wires the real local providers and durable Room store; publishing must be explicitly injected. */
fun createStudioPipeline(
    context: Context,
    publisher: VideoPublisher
): StudioPipeline {
    val appContext = context.applicationContext
    return StudioPipeline(
        llm = GroqStudioLlmProvider(appContext),
        tts = LocalAndroidStudioTtsProvider(appContext),
        visuals = WikimediaCommonsVisualProvider(appContext),
        assembler = FfmpegKitNextAssembler(appContext),
        publisher = publisher,
        store = createRoomStudioJobStore(appContext),
        audit = createRoomStudioAuditLog(appContext),
        learning = createRoomStudioLearningLog(appContext)
    )
}
