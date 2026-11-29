package org.fossify.phone.extensions

import android.net.Uri
import org.fossify.commons.activities.BaseSimpleActivity

/**
 * When Emergency mode is on, every outgoing call (except a real emergency number) is placed
 * to the saved guardian number instead of the number the child dialed. The in-call screen and
 * call log are not touched here - they show the real call that was placed, to the guardian,
 * so nothing about where the call actually went is hidden from whoever is holding the phone.
 */
fun BaseSimpleActivity.getEmergencyModeRedirectTarget(recipient: String): String? {
    if (!config.emergencyMode) {
        return null
    }

    if (isRealCallRequired(recipient)) {
        return null
    }

    val guardianNumber = config.emergencyModeGuardianNumber
    if (guardianNumber.isBlank()) {
        return null
    }

    return guardianNumber
}
