package com.ultron.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityScopeRulesTest {
    @Test fun acceptsAuthorizedDomainWithPurpose() {
        assertTrue(SecurityScopeRules.validate("example.com", true, "My owned test site").allowed)
    }

    @Test fun acceptsAuthorizedPrivateLabIp() {
        assertTrue(SecurityScopeRules.validate("192.168.1.10", true, "Home lab assessment").allowed)
    }

    @Test fun rejectsMissingAuthorization() {
        assertFalse(SecurityScopeRules.validate("example.com", false, "My test site").allowed)
    }

    @Test fun rejectsUrlPathsPortsAndWildcards() {
        assertFalse(SecurityScopeRules.validate("https://example.com/login", true, "Authorized test").allowed)
        assertFalse(SecurityScopeRules.validate("example.com:443", true, "Authorized test").allowed)
        assertFalse(SecurityScopeRules.validate("*.example.com", true, "Authorized test").allowed)
    }

    @Test fun rejectsInvalidHostAndEmptyPurpose() {
        assertFalse(SecurityScopeRules.validate("not a host", true, "Authorized test").allowed)
        assertFalse(SecurityScopeRules.validate("999.999.999.999", true, "Authorized test").allowed)
        assertFalse(SecurityScopeRules.validate("example.com", true, "short").allowed)
    }
}
