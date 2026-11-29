package org.fossify.phone.dialogs

import android.telephony.PhoneNumberUtils
import androidx.appcompat.app.AlertDialog
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.value
import org.fossify.commons.helpers.PERMISSION_SEND_SMS
import org.fossify.phone.R
import org.fossify.phone.activities.SimpleActivity
import org.fossify.phone.databinding.DialogSetGhostModeReportNumberBinding
import org.fossify.phone.extensions.config

/**
 * Asks for the number that Ghost mode texts a report to after every simulated call: the
 * number that was dialed, and how long the screen stayed open before the end button was tapped.
 * Leaving it blank turns the reports off without touching Ghost mode itself.
 */
class SetGhostModeReportNumberDialog(val activity: SimpleActivity, callback: () -> Unit) {
    init {
        val binding = DialogSetGhostModeReportNumberBinding.inflate(activity.layoutInflater).apply {
            ghostModeReportNumber.setText(activity.config.ghostModeReportNumber)
        }

        activity.getAlertDialogBuilder().setPositiveButton(R.string.ok, null).setNegativeButton(R.string.cancel, null).apply {
            activity.setupDialogStuff(binding.root, this, R.string.ghost_mode_report_number) { alertDialog ->
                alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    val number = binding.ghostModeReportNumber.value.trim()
                    val normalized = PhoneNumberUtils.stripSeparators(number)
                    when {
                        number.isEmpty() -> {
                            activity.config.ghostModeReportNumber = ""
                            callback()
                            alertDialog.dismiss()
                        }

                        normalized.length < 7 || !normalized.all { it.isDigit() || it == '+' } -> activity.toast(R.string.invalid_name)

                        else -> {
                            activity.config.ghostModeReportNumber = normalized
                            callback()
                            alertDialog.dismiss()
                            activity.handlePermission(PERMISSION_SEND_SMS) {}
                        }
                    }
                }
            }
        }
    }
}
