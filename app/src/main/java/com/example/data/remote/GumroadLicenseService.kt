package com.example.data.remote

import android.util.Log
import com.example.data.SubscriptionConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "GumroadLicenseService"
private val GUMROAD_KEY_REGEX =
    Regex("^[A-Za-z0-9]{8}-[A-Za-z0-9]{8}-[A-Za-z0-9]{8}-[A-Za-z0-9]{8}$")

sealed interface LicenseVerificationResult {
    data class Valid(val productName: String) : LicenseVerificationResult
    data class Invalid(val message: String) : LicenseVerificationResult
    data class NetworkError(val message: String) : LicenseVerificationResult
}

/**
 * Verifies Ludex Pro license keys directly against Gumroad's live v2 API using OkHttp.
 * Because requests execute natively on Android, browser CORS restrictions do not apply.
 */
class GumroadLicenseService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    fun normalizeKey(raw: String): String = raw.trim().uppercase()

    fun isValidKeyFormat(raw: String): Boolean = GUMROAD_KEY_REGEX.matches(normalizeKey(raw))

    suspend fun verifyLicenseKey(rawKey: String): LicenseVerificationResult =
        withContext(Dispatchers.IO) {
            val normalizedKey = normalizeKey(rawKey)
            if (normalizedKey.isEmpty()) {
                return@withContext LicenseVerificationResult.Invalid(
                    "Please enter your Gumroad license key."
                )
            }
            if (!GUMROAD_KEY_REGEX.matches(normalizedKey)) {
                return@withContext LicenseVerificationResult.Invalid(
                    "Invalid format. Expected XXXXXXXX-XXXXXXXX-XXXXXXXX-XXXXXXXX (35 characters)."
                )
            }

            val formBody = FormBody.Builder()
                .add("product_permalink", SubscriptionConfig.GUMROAD_PRODUCT_PERMALINK)
                .add("license_key", normalizedKey)
                .add("increment_uses_count", "false")
                .build()

            val request = Request.Builder()
                .url(SubscriptionConfig.GUMROAD_VERIFY_URL)
                .post(formBody)
                .header("Accept", "application/json")
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(rawBody) }.getOrNull()

                    if (json == null) {
                        return@withContext if (response.isSuccessful) {
                            LicenseVerificationResult.NetworkError(
                                "Unexpected response from Gumroad. Please try again."
                            )
                        } else {
                            LicenseVerificationResult.Invalid(
                                "License key could not be verified (HTTP ${response.code})."
                            )
                        }
                    }

                    val success = json.optBoolean("success", false)
                    if (!response.isSuccessful || !success) {
                        val apiMessage = json.optString("message").trim()
                        val readable = apiMessage.ifBlank {
                            "License key not found for ${SubscriptionConfig.GUMROAD_PRODUCT_PERMALINK}."
                        }
                        return@withContext LicenseVerificationResult.Invalid(readable)
                    }

                    val purchase = json.optJSONObject("purchase")
                    if (purchase != null) {
                        if (purchase.optBoolean("refunded", false)) {
                            return@withContext LicenseVerificationResult.Invalid(
                                "This license key has been refunded and is no longer active."
                            )
                        }
                        if (purchase.optBoolean("chargebacked", false)) {
                            return@withContext LicenseVerificationResult.Invalid(
                                "This license key was reversed due to a chargeback."
                            )
                        }
                        if (purchase.optBoolean("disputed", false)) {
                            return@withContext LicenseVerificationResult.Invalid(
                                "This license key is currently under a payment dispute."
                            )
                        }
                        val subFailedAt = purchase.optString("subscription_failed_at", "")
                        if (subFailedAt.isNotBlank() && subFailedAt != "null") {
                            return@withContext LicenseVerificationResult.Invalid(
                                "Your subscription payment failed. Please update billing on Gumroad."
                            )
                        }
                    }

                    val productName = purchase?.optString("product_name")
                        ?.takeIf { it.isNotBlank() }
                        ?: "Ludex Pro"
                    LicenseVerificationResult.Valid(productName)
                }
            } catch (e: IOException) {
                Log.w(TAG, "Gumroad verification network error: ${e.message}")
                LicenseVerificationResult.NetworkError(
                    "Unable to reach Gumroad right now. Check your internet connection and try again."
                )
            } catch (e: Exception) {
                Log.e(TAG, "Gumroad verification failed", e)
                LicenseVerificationResult.NetworkError(
                    "Verification failed unexpectedly. Please try again."
                )
            }
        }
}
