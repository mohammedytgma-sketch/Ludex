package com.example.data

import java.net.URI

/**
 * Central configuration for Ludex Pro subscriptions via Gumroad.
 */
object SubscriptionConfig {
    const val FREE_BOOKMARK_LIMIT = 5
    const val FREE_AI_COACH_DAILY_LIMIT = 3
    const val FREE_STUDIO_FOLLOW_LIMIT = 3
    const val PRO_PRICE_MONTHLY = "$3.00 / month"
    const val PRO_PRICE_SHORT = "$3/mo"

    const val CHECKOUT_URL: String = "https://cashflow0312.gumroad.com/l/Ludex_Pro"
    const val GUMROAD_PRODUCT_PERMALINK: String = "Ludex_Pro"
    const val GUMROAD_VERIFY_URL: String = "https://api.gumroad.com/v2/licenses/verify"

    private val ALLOWED_CHECKOUT_HOSTS = setOf(
        "gumroad.com",
        "www.gumroad.com",
        "checkout.stripe.com",
        "lemonsqueezy.com"
    )

    fun isCheckoutConfigured(): Boolean = safeCheckoutUrl() != null

    /**
     * Validates the configured checkout URL to ensure only allowlisted HTTPS hosts are opened.
     */
    fun safeCheckoutUrl(): String? {
        val candidate = CHECKOUT_URL.trim()
        if (candidate.isEmpty()) return null
        return try {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase() ?: return null
            val hostAllowed = host in ALLOWED_CHECKOUT_HOSTS ||
                host.endsWith(".gumroad.com") ||
                host.endsWith(".lemonsqueezy.com")
            if (scheme == "https" && hostAllowed) candidate else null
        } catch (_: Exception) {
            null
        }
    }
}
