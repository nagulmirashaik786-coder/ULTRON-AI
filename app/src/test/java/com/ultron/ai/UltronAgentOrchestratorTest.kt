package com.ultron.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UltronAgentOrchestratorTest {
    @Test fun blankMissionHasNoPlan() {
        assertTrue(UltronAgentOrchestrator.plan(" ").isEmpty())
    }

    @Test fun codingMissionIncludesEngineeringAndQuality() {
        val roles = UltronAgentOrchestrator.plan("Build an Android app and debug the error").map { it.specialist }
        assertTrue("ENGINEERING SPECIALIST" in roles)
        assertTrue("QUALITY SPECIALIST" in roles)
        assertEquals(roles.size, roles.distinct().size)
    }

    @Test fun securityMissionIncludesSecuritySpecialist() {
        val roles = UltronAgentOrchestrator.plan("Perform an authorised security audit").map { it.specialist }
        assertTrue("SECURITY SPECIALIST" in roles)
    }

    @Test fun mediaMissionIncludesCreatorSpecialist() {
        val roles = UltronAgentOrchestrator.plan("Edit a video reel with captions and music").map { it.specialist }
        assertTrue("CREATOR SPECIALIST" in roles)
    }
}
