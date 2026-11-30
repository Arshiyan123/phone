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

private const val DEFAULT_COUNTRY_PREFIX = "+91"

/**
 * Turns whatever was typed into a full international number, so the call screen, the call
 * history and the SMS report all show the same thing: 9564810205 becomes +919564810205
 * (shown as +91 95648 10205). Numbers that already have a country code are kept, and short
 * codes such as 121 or *#06# are left alone.
 */
fun normalizeGhostCallNumber(rawNumber: String): String {
    val number = PhoneNumberUtils.stripSeparators(rawNumber.trim())
    val isPlainNumber = number.isNotEmpty() && number.all { it.isDigit() || it == '+' } && !number.drop(1).contains('+')
    if (!isPlainNumber) {
        return rawNumber.trim()
    }

    var digits = number.filter { it.isDigit() }
    if (!number.startsWith("+") && digits.startsWith("00")) {
        digits = digits.substring(2)
    }

    val isTollFree = !number.startsWith("+") && digits.length == 11 &&
        (digits.startsWith("1800") || digits.startsWith("1860"))

    return when {
        digits.length < 8 -> number
        digits.length == 12 && digits.startsWith("91") -> "+$digits"
        digits.length == 11 && digits.startsWith("0") -> DEFAULT_COUNTRY_PREFIX + digits.drop(1)
        isTollFree -> DEFAULT_COUNTRY_PREFIX + digits
        digits.length > 10 -> DEFAULT_COUNTRY_PREFIX + digits.takeLast(10)
        else -> DEFAULT_COUNTRY_PREFIX + digits
    }
}

/**
 * For showing a number that may have been dialed by another app or in an old call: adds +91 when
 * it has no country code. Anything that is not a plain number (private or unknown callers,
 * short codes) is returned as it is. Only the display changes, never the stored call.
 */
fun String.withDisplayCountryCode(): String {
    val normalized = normalizeGhostCallNumber(this)
    return if (normalized.startsWith("+")) normalized else this
}

/**
 * The number to actually dial or show for a typed number, always with the +91 country code
 * added. Emergency numbers are never changed.
 */
fun BaseSimpleActivity.withDefaultCountryCode(recipient: String): String {
    if (isRealCallRequired(recipient)) {
        return recipient
    }

    return normalizeGhostCallNumber(recipient)
}

/**
 * Shows the simulated call screen if Ghost mode applies to this number.
 * Returns false if the caller should place a real call.
 */
fun BaseSimpleActivity.startGhostCallIfEnabled(recipient: String): Boolean {
    if (!config.ghostMode || isRealCallRequired(recipient)) {
        return false
    }

    val dialedNumber = withDefaultCountryCode(Uri.decode(recipient).removePrefix("tel:"))
    startActivity(GhostCallActivity.getStartIntent(this, dialedNumber))
    return true
}
