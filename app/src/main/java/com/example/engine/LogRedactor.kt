package com.example.engine

object LogRedactor {
    private val SENSITIVE_PARAMS = setOf(
        "sig", "signature", "lsig", "s", "n",
        "token", "pot", "potoken", "po_token",
        "expire", "expires", "ip", "ipbits", "ei",
        "key", "apikey", "api_key", "auth", "authorization",
        "cookie", "cookies", "sid", "hsid", "ssid",
        "lmt", "sparams", "mh", "mm", "mn", "ms", "mv", "mvi",
        "pl", "c", "cver", "id", "initcwndbps", "txp", "xtags",
        "oh", "oe", "_nc_cat", "_nc_ht", "_nc_ohc", "_nc_sid", "ccb",
    )

    private val QUERY_PARAM_REGEX = Regex("""([?&])([A-Za-z0-9_.\-]+)=([^&#\s"']+)""")
    private val AUTH_HEADER_REGEX = Regex(
        """(?i)(authorization|cookie|set-cookie|x-goog-visitor-id)\s*:\s*[^\r\n]+"""
    )

    fun redactLine(raw: String): String {
        val headerRedacted = AUTH_HEADER_REGEX.replace(raw) { match ->
            "${match.groupValues[1]}: [REDACTED]"
        }
        return QUERY_PARAM_REGEX.replace(headerRedacted) { match ->
            val sep = match.groupValues[1]
            val key = match.groupValues[2]
            if (key.lowercase() in SENSITIVE_PARAMS) {
                "$sep$key=[REDACTED]"
            } else {
                match.value
            }
        }
    }

    fun detectQuickJsReport(logLines: List<String>): QuickJsReport {
        var sawMissingRuntime = false
        var sawQuickJs = false
        val matched = mutableListOf<String>()

        for (line in logLines) {
            val lower = line.lowercase()
            if (lower.contains("no supported javascript runtime")) {
                sawMissingRuntime = true
                matched.add(line)
            }
            if (lower.contains("quickjs") ||
                lower.contains("libqjs") ||
                lower.contains("js runtimes:") ||
                lower.contains("js-runtimes")
            ) {
                sawQuickJs = true
                matched.add(line)
            }
        }

        val status = when {
            sawMissingRuntime -> QuickJsStatus.MISSING_RUNTIME_ERROR
            sawQuickJs -> QuickJsStatus.DETECTED
            logLines.isEmpty() -> QuickJsStatus.NOT_CHECKED
            else -> QuickJsStatus.INCONCLUSIVE
        }
        return QuickJsReport(status = status, evidenceLines = matched.distinct().take(10))
    }
}
