package org.fossify.phone.services

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telecom.CallRedirectionService
import android.telecom.PhoneAccountHandle
import androidx.annotation.RequiresApi
import org.fossify.phone.activities.GhostCallActivity
import org.fossify.phone.extensions.config
import org.fossify.phone.extensions.isRealCallRequired
import org.fossify.phone.extensions.withDefaultCountryCode

/**
 * Android asks this service about every outgoing call, including calls started by other apps
 * that never pass through this dialer. With Ghost mode on, those calls are cancelled before they
 * are dialed and the same simulated call screen is shown instead. Emergency numbers are always
 * placed for real, and with Ghost mode off every call is placed unchanged.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class GhostCallRedirectionService : CallRedirectionService() {
    override fun onPlaceCall(
        handle: Uri,
        initialPhoneAccount: PhoneAccountHandle,
        allowInteractiveResponse: Boolean
    ) {
        val number = if (handle.scheme == "tel") handle.schemeSpecificPart.orEmpty() else ""
        if (number.isEmpty() || !config.ghostMode || isRealCallRequired(number)) {
            placeCallUnmodified()
            return
        }

        cancelCall()
        try {
            val intent = GhostCallActivity.getStartIntent(this, withDefaultCountryCode(number))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (_: Exception) {
        }
    }
}
