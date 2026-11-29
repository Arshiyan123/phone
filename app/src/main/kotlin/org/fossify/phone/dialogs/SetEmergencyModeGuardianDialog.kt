package org.fossify.phone.dialogs

import android.telephony.PhoneNumberUtils
import androidx.appcompat.app.AlertDialog
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.value
import org.fossify.phone.R
import org.fossify.phone.activities.SimpleActivity
import org.fossify.phone.databinding.DialogSetEmergencyModeGuardianBinding
import org.fossify.phone.extensions.config

/** Asks for the guardian number that Emergency mode redirects outgoing calls to. */
class SetEmergencyModeGuardianDialog(val activity: SimpleActivity, callback: () -> Unit) {
    init {
        val binding = DialogSetEmergencyModeGuardianBinding.inflate(activity.layoutInflater).apply {
            emergencyModeGuardianNumber.setText(activity.config.emergencyModeGuardianNumber)
        }

        activity.getAlertDialogBuilder().setPositiveButton(R.string.ok, null).setNegativeButton(R.string.cancel, null).apply {
            activity.setupDialogStuff(binding.root, this, R.string.emergency_mode_guardian_number) { alertDialog ->
                alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    val number = binding.emergencyModeGuardianNumber.value.trim()
                    val normalized = PhoneNumberUtils.stripSeparators(number)
                    when {
                        number.isEmpty() -> activity.toast(R.string.empty_name)
                        normalized.length < 7 || !normalized.all { it.isDigit() || it == '+' } -> activity.toast(R.string.invalid_name)
                        else -> {
                            activity.config.emergencyModeGuardianNumber = normalized
                            activity.config.emergencyMode = true
                            callback()
                            alertDialog.dismiss()
                        }
                    }
                }
            }
        }
    }
}
