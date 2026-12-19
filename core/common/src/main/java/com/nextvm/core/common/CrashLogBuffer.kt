package com.nextvm.core.common

import java.util.ArrayDeque

/**
 * Thread-safe ring buffer of recent engine log lines with sensitive-data redaction.
 *
 * Used by crash diagnostics so crash reports include relevant recent context
 * without leaking passwords, auth tokens, cookies, API keys, or bearer credentials.
 */
object CrashLogBuffer {

    private const val MAX_LINES = 180
    private val buffer = ArrayDeque<String>(MAX_LINES)

    private val REDACTION_PATTERNS = listOf(
        // Bearer / Basic tokens
        Regex("""(?i)(authorization\s*[:=]\s*)(bearer|basic)\s+[^\s,;'"}\]]+""") to "$1$2 [REDACTED]",
        // Key=value or JSON "key":"value" secrets
        Regex("""(?i)("?(?:password|passwd|pwd|secret|token|access_token|refresh_token|id_token|api_key|apikey|client_secret|auth_token|session_id|sessionid|cookie|set-cookie|x-api-key|authorization)"?\s*[:=]\s*"?)([^",\s;}\]]+)("?)""") to "$1[REDACTED]$3",
        // Common API key prefixes
        Regex("""\b(AIza[0-9A-Za-z\-_]{20,}|sk-[0-9A-Za-z\-_]{20,}|ghp_[0-9A-Za-z]{20,}|eyJ[0-9A-Za-z\-_]{10,}\.[0-9A-Za-z\-_]{10,}\.[0-9A-Za-z\-_]{10,})\b""") to "[REDACTED_TOKEN]"
    )

    @Synchronized
    fun append(tag: String, level: String, message: String) {
        val sanitized = redactSensitive(message).take(600)
        val line = "${System.currentTimeMillis()} [$level/$tag] $sanitized"
        if (buffer.size >= MAX_LINES) {
            buffer.removeFirst()
        }
        buffer.addLast(line)
    }

    @Synchronized
    fun snapshot(limit: Int = 100): List<String> {
        if (buffer.isEmpty()) return emptyList()
        val list = buffer.toList()
        return if (list.size <= limit) list else list.takeLast(limit)
    }

    @Synchronized
    fun clear() {
        buffer.clear()
    }

    /**
     * Redact secrets, passwords, auth tokens, cookies, and JWTs from any log/crash text.
     */
    fun redactSensitive(raw: String): String {
        if (raw.isEmpty()) return raw
        var result = raw
        for ((pattern, replacement) in REDACTION_PATTERNS) {
            result = pattern.replace(result, replacement)
        }
        return result
    }
}
