package com.ultron.ai

import org.junit.Assert.assertThrows
import org.junit.Test

class HermesConfigRulesTest {
    @Test fun acceptsLocalHermesGateway() {
        HermesConfigRules.validateBaseUrl("http://localhost:8642")
        HermesConfigRules.validateBaseUrl("http://127.0.0.1:8642")
    }

    @Test fun acceptsRemoteHttpsGateway() {
        HermesConfigRules.validateBaseUrl("https://agent.example.com:8642")
    }

    @Test fun rejectsRemoteHttpGateway() {
        assertThrows(IllegalArgumentException::class.java) {
            HermesConfigRules.validateBaseUrl("http://agent.example.com:8642")
        }
    }

    @Test fun rejectsCredentialsAndPaths() {
        assertThrows(IllegalArgumentException::class.java) {
            HermesConfigRules.validateBaseUrl("https://user:pass@agent.example.com")
        }
        assertThrows(IllegalArgumentException::class.java) {
            HermesConfigRules.validateBaseUrl("https://agent.example.com/custom")
        }
    }

    @Test fun rejectsMissingHost() {
        assertThrows(IllegalArgumentException::class.java) {
            HermesConfigRules.validateBaseUrl("https:///")
        }
    }
}
