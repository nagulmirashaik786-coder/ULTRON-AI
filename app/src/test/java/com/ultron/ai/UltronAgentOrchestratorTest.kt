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
        val securityWork = UltronAgentOrchestrator.plan("Perform an authorised security audit")
            .first { it.specialist == "SECURITY SPECIALIST" }
        assertTrue(securityWork.output.contains("Permission-gated"))
    }

    @Test fun everyNonBlankMissionStartsWithLeadAndEndsWithQuality() {
        val plan = UltronAgentOrchestrator.plan("Prepare a mission brief")
        assertEquals("MISSION LEAD", plan.first().specialist)
        assertEquals("QUALITY SPECIALIST", plan.last().specialist)
    }

    @Test fun repeatedKeywordsNeverDuplicateRoles() {
        val roles = UltronAgentOrchestrator.plan("Build and debug an app with code").map { it.specialist }
        assertEquals(roles.size, roles.distinct().size)
    }

    @Test fun mediaMissionIncludesCreatorSpecialist() {
        val roles = UltronAgentOrchestrator.plan("Edit a video reel with captions and music").map { it.specialist }
        assertTrue("CREATOR SPECIALIST" in roles)
    }
}
