package com.ultron.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class HermesConnectionConfig(val baseUrl: String, val hasKey: Boolean)
data class HermesPendingApproval(val requestId: String, val executionGeneration: Int, val summary: String)
data class HermesRunSnapshot(
    val runId: String,
    val status: String,
    val output: String,
    val error: String,
    val pendingApproval: HermesPendingApproval?
)

object HermesAgentClient {
    private const val PREFS = "igris_hermes"
    private const val KEY_ALIAS = "igris_hermes_api_key_v1"
    private const val DEFAULT_URL = "http://localhost:8642"

    fun config(context: Context): HermesConnectionConfig {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return HermesConnectionConfig(
            prefs.getString("base_url", DEFAULT_URL) ?: DEFAULT_URL,
            readSecret(context).isNotBlank()
        )
    }

    fun saveConfig(context: Context, baseUrl: String, apiKey: String) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        HermesConfigRules.validateBaseUrl(cleanUrl)
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotEmpty() || readSecret(context).isNotBlank()) {
            "Enter the Hermes API key. It will be encrypted on this phone."
        }
        check(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("base_url", cleanUrl).commit()) { "Could not save Hermes settings." }
        if (cleanKey.isNotEmpty()) writeSecret(context, cleanKey)
        require(readSecret(context).isNotBlank()) { "Could not verify the encrypted Hermes key." }
    }

    fun savedRunId(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("last_run_id", "").orEmpty()

    fun checkConnection(context: Context): String {
        val cfg = config(context)
        val key = readSecret(context)
        require(key.isNotBlank()) { "Save the Hermes API key first." }
        val health = request(cfg.baseUrl, "/health", "GET", null, null)
        require(health.optString("status") == "ok") { "Hermes health check did not return OK." }
        val caps = request(cfg.baseUrl, "/v1/capabilities", "GET", key, null)
        val features = caps.optJSONObject("features") ?: JSONObject()
        require(features.optBoolean("run_submission")) { "This Hermes server does not advertise run submission." }
        require(features.optBoolean("run_status")) { "This Hermes server does not advertise run status." }
        require(features.optBoolean("run_stop")) { "This Hermes server does not advertise run cancellation." }
        val approvalSupported = features.optBoolean("run_approval") || features.optBoolean("run_approval_response")
        require(approvalSupported) { "This Hermes server does not advertise owner approval controls." }
        return "CONNECTED • RUNS, STATUS, CANCELLATION AND APPROVALS AVAILABLE"
    }

    fun submitRun(context: Context, mission: String): String {
        require(mission.isNotBlank()) { "Enter a mission first." }
        val cfg = config(context)
        val key = readSecret(context)
        require(key.isNotBlank()) { "Save the Hermes API key first." }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val sessionId = prefs.getString("session_id", null) ?: "igris-" + UUID.randomUUID().toString()
        val instructions = """
            You are Hermes, the delegated agent runtime for the IGRIS Android assistant.
            Act as the mission coordinator. Use configured specialist agents/subagents when they are actually available;
            parallelize independent work where supported, coordinate results, and report which agents really ran.
            If no specialist agents are configured, do the work directly and disclose that fact.
            Do not claim a tool, file change, test, deployment, or external action succeeded unless you verified it.
            Ask the owner before publishing, spending money, linking accounts, deleting data, changing security settings,
            or making any other consequential external change. For security work, require explicit written authorization
            and stay within the exact approved scope. Never bypass access controls or platform protections.
            Return a concise completion report with completed work, verification evidence, blockers, and next action.
        """.trimIndent()
        val payload = JSONObject()
            .put("input", mission.trim())
            .put("session_id", sessionId)
            .put("instructions", instructions)
        val response = request(
            cfg.baseUrl, "/v1/runs", "POST", key, payload,
            mapOf("Idempotency-Key" to UUID.randomUUID().toString())
        )
        val runId = response.optString("run_id")
        require(runId.isNotBlank()) { "Hermes did not return a run ID." }
        prefs.edit().putString("session_id", sessionId).putString("last_run_id", runId).apply()
        return runId
    }

    fun getRun(context: Context, runId: String): HermesRunSnapshot {
        require(runId.isNotBlank()) { "No Hermes run ID is saved." }
        val cfg = config(context)
        val key = readSecret(context)
        require(key.isNotBlank()) { "Save the Hermes API key first." }
        val json = request(cfg.baseUrl, "/v1/runs/${encodePath(runId)}", "GET", key, null)
        val controls = json.optJSONArray("pending_controls")
        val approval = controls?.let { array ->
            if (array.length() == 0) null else {
                val item = array.optJSONObject(0)
                if (item == null) null else {
                    val requestId = item.optString("prompt_id")
                        .ifBlank { item.optString("request_id") }
                    val generation = item.optInt("execution_generation", -1)
                    if (requestId.isBlank() || generation < 0) null else HermesPendingApproval(
                        requestId,
                        generation,
                        item.optString("description").ifBlank {
                            item.optString("command").ifBlank { item.optString("tool").ifBlank { "Hermes is waiting for your approval." } }
                        }
                    )
                }
            }
        }
        return HermesRunSnapshot(
            runId = json.optString("run_id", runId),
            status = json.optString("status", "unknown"),
            output = json.optString("output", ""),
            error = json.optString("error", ""),
            pendingApproval = approval
        )
    }

    fun stopRun(context: Context, runId: String) {
        require(runId.isNotBlank()) { "No active Hermes run is available to stop." }
        val cfg = config(context)
        val key = readSecret(context)
        require(key.isNotBlank()) { "Save the Hermes API key first." }
        request(cfg.baseUrl, "/v1/runs/${encodePath(runId)}/stop", "POST", key, JSONObject())
    }

    fun resolveApproval(context: Context, runId: String, approval: HermesPendingApproval, allow: Boolean) {
        require(runId.isNotBlank()) { "No Hermes run is selected." }
        val cfg = config(context)
        val key = readSecret(context)
        require(key.isNotBlank()) { "Save the Hermes API key first." }
        val payload = JSONObject()
            .put("request_id", approval.requestId)
            .put("execution_generation", approval.executionGeneration)
            .put("choice", if (allow) "once" else "deny")
        request(cfg.baseUrl, "/v1/runs/${encodePath(runId)}/approval", "POST", key, payload)
    }

    private fun request(
        baseUrl: String,
        path: String,
        method: String,
        bearer: String?,
        payload: JSONObject?,
        extraHeaders: Map<String, String> = emptyMap()
    ): JSONObject {
        val connection = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 7000
            connection.readTimeout = 30000
            connection.setRequestProperty("Accept", "application/json")
            if (bearer != null) connection.setRequestProperty("Authorization", "Bearer $bearer")
            extraHeaders.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (payload != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = try { JSONObject(body).optString("detail", JSONObject(body).optString("error", body)) }
                    catch (_: Exception) { body }
                throw IllegalStateException("Hermes HTTP $code: ${detail.take(220)}")
            }
            return if (body.isBlank()) JSONObject() else JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun encodePath(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun keyStoreSecret(): SecretKey {
        val store = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(
            KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun writeSecret(context: Context, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keyStoreSecret())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + encrypted
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("api_key_blob", Base64.encodeToString(packed, Base64.NO_WRAP)).commit()
    }

    private fun readSecret(context: Context): String {
        return try {
            val packed = Base64.decode(
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString("api_key_blob", "").orEmpty(), Base64.NO_WRAP
            )
            if (packed.size <= 12) "" else {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, keyStoreSecret(),
                    GCMParameterSpec(128, packed.copyOfRange(0, 12)))
                String(cipher.doFinal(packed.copyOfRange(12, packed.size)), Charsets.UTF_8)
            }
        } catch (_: Exception) { "" }
    }
}

object HermesConfigRules {
    fun validateBaseUrl(baseUrl: String) {
        val uri = try { URI(baseUrl) } catch (_: Exception) {
            throw IllegalArgumentException("Enter a valid Hermes server URL.")
        }
        val host = uri.host.orEmpty().lowercase()
        val loopback = host == "localhost" || host == "127.0.0.1" || host == "::1"
        require(uri.userInfo == null && uri.fragment == null && uri.query == null &&
            !uri.path.orEmpty().let { it.isNotBlank() && it != "/" }) {
            "Use only the Hermes server origin; do not include credentials, path, query or fragment."
        }
        require(uri.scheme.equals("https", true) || (uri.scheme.equals("http", true) && loopback)) {
            "Use HTTPS for remote servers. HTTP is allowed only for localhost."
        }
        require(host.isNotBlank() && uri.port in -1..65535) { "Enter a valid Hermes server host and port." }
    }
}
