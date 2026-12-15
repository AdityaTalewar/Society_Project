package com.example.payments

import android.content.Intent
import android.net.Uri
import java.util.Locale

data class UpiPaymentResult(
    val succeeded: Boolean,
    val submitted: Boolean,
    val referenceId: String?,
    val rawStatus: String
)

object PaymentGatewayHelper {

    fun buildUpiPaymentIntent(
        upiId: String,
        payeeName: String,
        transactionNote: String,
        amount: Double,
        currencySymbol: String
    ): Intent {
        val currencyCode = if (currencySymbol == "$") "USD" else "INR"
        val formattedAmount = String.format(Locale.US, "%.2f", amount.coerceAtLeast(0.0))
        val uri = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", upiId.trim())
            .appendQueryParameter("pn", payeeName.trim())
            .appendQueryParameter("tn", transactionNote.trim())
            .appendQueryParameter("am", formattedAmount)
            .appendQueryParameter("cu", currencyCode)
            .build()

        return Intent(Intent.ACTION_VIEW, uri)
    }

    fun parseUpiResponse(data: Intent?): UpiPaymentResult {
        val responseStr = data?.getStringExtra("response").orEmpty()
        if (responseStr.isBlank()) {
            return UpiPaymentResult(
                succeeded = false,
                submitted = false,
                referenceId = null,
                rawStatus = "CANCELLED"
            )
        }
        val params = responseStr.split("&")
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    pair.substring(0, idx).lowercase(Locale.US) to Uri.decode(pair.substring(idx + 1))
                } else null
            }
            .toMap()

        val status = params["status"]?.uppercase(Locale.US) ?: "UNKNOWN"
        val ref = params["approvalrefno"]?.takeIf { it.isNotBlank() }
            ?: params["txnref"]?.takeIf { it.isNotBlank() }
            ?: params["txnid"]?.takeIf { it.isNotBlank() }

        return UpiPaymentResult(
            succeeded = status == "SUCCESS",
            submitted = status == "SUBMITTED",
            referenceId = ref,
            rawStatus = status
        )
    }

    fun buildSafeCheckoutIntent(url: String): Result<Intent> = runCatching {
        val trimmed = url.trim()
        require(trimmed.startsWith("https://")) {
            "Gateway checkout URL must start with https://"
        }
        val parsed = Uri.parse(trimmed)
        require(parsed.scheme == "https" && !parsed.host.isNullOrBlank()) {
            "Invalid HTTPS payment gateway link"
        }
        Intent(Intent.ACTION_VIEW, parsed)
    }
}
