package com.ultron.ai

/**
 * Safety gate for ULTRON's future security-lab workflows.
 *
 * This validates a single explicitly scoped host. It does not perform network
 * requests, scanning, exploitation, or bypass authorization.
 */
object SecurityScopeRules {
    data class Result(val allowed: Boolean, val message: String)

    private val hostname = Regex(
        "^(?=.{1,253}$)(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)(?:\\.(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?))*$"
    )
    private val ipv4 = Regex("^(?:25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])(?:\\.(?:25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])){3}$")

    fun validate(targetInput: String, authorizationConfirmed: Boolean, purposeInput: String): Result {
        val target = targetInput.trim().removeSuffix(".")
        val purpose = purposeInput.trim()

        if (target.isBlank()) return Result(false, "Enter one host or IP address.")
        if (target.length > 253 || target.contains("://") || target.contains('/') ||
            target.contains('@') || target.contains('*') || target.contains(':') ||
            target.any { it.isWhitespace() }) {
            return Result(false, "Use one hostname or IPv4 address only; URLs, ports, wildcards and paths are not accepted.")
        }
        if ((!hostname.matches(target) && !ipv4.matches(target)) ||
            (target.all { it.isDigit() || it == '.' } && !ipv4.matches(target))) {
            return Result(false, "The target is not a valid hostname or IPv4 address.")
        }
        if (!authorizationConfirmed) {
            return Result(false, "Confirm that you own this system or have written permission to test it.")
        }
        if (purpose.length < 8) {
            return Result(false, "Describe the authorized testing purpose (at least 8 characters).")
        }
        return Result(true, "Scope accepted for an authorized security-lab workflow.")
    }
}
