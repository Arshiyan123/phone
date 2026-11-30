package org.fossify.phone.extensions

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import org.fossify.commons.helpers.isQPlus

/**
 * Calls started by other apps are placed by Android directly, without passing through this
 * dialer. Holding the "call redirection" role lets Ghost mode stop them before they are dialed.
 */
fun Context.isCallRedirectionRoleSupported(): Boolean {
    return isQPlus() && getSystemService(RoleManager::class.java)?.isRoleAvailable(RoleManager.ROLE_CALL_REDIRECTION) == true
}

fun Context.isCallRedirectionRoleHeld(): Boolean {
    return isQPlus() && getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_CALL_REDIRECTION) == true
}

fun Context.createCallRedirectionRoleIntent(): Intent? {
    return if (isQPlus()) {
        getSystemService(RoleManager::class.java)?.createRequestRoleIntent(RoleManager.ROLE_CALL_REDIRECTION)
    } else {
        null
    }
}
