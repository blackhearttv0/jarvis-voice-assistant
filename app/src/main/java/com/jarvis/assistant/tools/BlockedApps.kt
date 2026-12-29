package com.jarvis.assistant.tools

object BlockedApps {
    private val BLOCKED_KEYWORDS = listOf(
        "bank", "banking", "wallet", "pay", "payment", "authenticator",
        "password", "keypass", "keepass", "bitwarden", "1password", "lastpass",
        "paypal", "venmo", "cashapp", "bkash", "nagad", "rocket", "upay"
    )

    private val RISKY_TAP_LABELS = setOf(
        "send", "post", "publish", "pay", "buy", "purchase", "order",
        "place order", "book", "checkout", "confirm payment", "transfer",
        "delete", "remove", "unsend"
    )

    fun isBlockedApp(packageOrName: String): Boolean {
        val lower = packageOrName.lowercase()
        return BLOCKED_KEYWORDS.any { lower.contains(it) }
    }

    fun isRiskyTapLabel(label: String): Boolean {
        val lower = label.trim().lowercase()
        return RISKY_TAP_LABELS.any { lower == it || lower.startsWith("$it ") }
    }

    fun isLuhnCardNumber(text: String): Boolean {
        val digits = text.filter { it.isDigit() }
        if (digits.length !in 13..19) return false
        var sum = 0
        var alternate = false
        for (i in digits.length - 1 downTo 0) {
            var n = digits[i] - '0'
            if (alternate) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alternate = !alternate
        }
        return sum % 10 == 0
    }
}
