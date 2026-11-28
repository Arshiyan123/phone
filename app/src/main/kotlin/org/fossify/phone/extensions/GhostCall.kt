package org.fossify.phone.extensions

import android.content.Context
import android.net.Uri
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import org.fossify.commons.activities.BaseSimpleActivity
import org.fossify.commons.helpers.isQPlus
import org.fossify.phone.activities.GhostCallActivity

// Always dialled for real, even if the system does not report them as emergency numbers
private val ALWAYS_REAL_NUMBERS = setOf("000", "100", "101", "102", "108", "110", "112", "119", "911", "999", "1098")

@Suppress("DEPRECATION")
fun Context.isRealCallRequired(number: String): Boolean {
    val normalized = PhoneNumberUtils.normalizeNumber(Uri.decode(number).removePrefix("tel:"))
    if (normalized in ALWAYS_REAL_NUMBERS) {
        return true
    }

    return try {
        if (isQPlus()) {
            getSystemService(TelephonyManager::class.java).isEmergencyNumber(normalized)
        } else {
            PhoneNumberUtils.isEmergencyNumber(normalized)
        }
    } catch (e: Exception) {
        PhoneNumberUtils.isEmergencyNumber(normalized)
    }
}

/**
 * Shows the simulated call screen if Ghost mode applies to this number.
 * Returns false if the caller should place a real call.
 */
fun BaseSimpleActivity.startGhostCallIfEnabled(recipient: String): Boolean {
    if (!config.ghostMode || isRealCallRequired(recipient)) {
        return false
    }

    startActivity(GhostCallActivity.getStartIntent(this, Uri.decode(recipient).removePrefix("tel:")))
    return true
}
