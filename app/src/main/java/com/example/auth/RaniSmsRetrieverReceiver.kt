package com.example.auth

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.google.android.gms.auth.api.phone.SmsRetriever
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status

private const val TAG = "RaniSmsRetriever"

object SmsRetrieverHelper {
    fun startListening(
        context: Context,
        onStarted: () -> Unit = {},
        onFailed: (String) -> Unit = {}
    ) {
        try {
            val client = SmsRetriever.getClient(context)
            client.startSmsRetriever()
                .addOnSuccessListener {
                    Log.d(TAG, "SMS Retriever API started listening for 6-digit OTP")
                    onStarted()
                }
                .addOnFailureListener { err ->
                    Log.w(TAG, "SMS Retriever start failed: ${err.message}")
                    onFailed(err.localizedMessage ?: "SMS Retriever unavailable")
                }
        } catch (e: Exception) {
            Log.w(TAG, "SMS Retriever init threw: ${e.message}")
            onFailed(e.localizedMessage ?: "SMS Retriever unavailable")
        }
    }
}

class RaniSmsRetrieverReceiver(
    private val onOtpReceived: (String) -> Unit,
    private val onTimeout: () -> Unit = {}
) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != SmsRetriever.SMS_RETRIEVED_ACTION) return
        val extras = intent.extras ?: return

        @Suppress("DEPRECATION")
        val status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(SmsRetriever.EXTRA_STATUS, Status::class.java)
        } else {
            extras.getParcelable(SmsRetriever.EXTRA_STATUS) as? Status
        } ?: return

        when (status.statusCode) {
            CommonStatusCodes.SUCCESS -> {
                val message = extras.getString(SmsRetriever.EXTRA_SMS_MESSAGE)
                val otp = OtpCodeExtractor.extractSixDigitCode(message)
                if (!otp.isNullOrBlank()) {
                    Log.i(TAG, "SMS Retriever captured 6-digit OTP automatically")
                    onOtpReceived(otp)
                }
            }
            CommonStatusCodes.TIMEOUT -> {
                Log.d(TAG, "SMS Retriever timed out waiting for OTP SMS")
                onTimeout()
            }
        }
    }
}
