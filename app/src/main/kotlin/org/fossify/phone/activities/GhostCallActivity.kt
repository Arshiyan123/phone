package org.fossify.phone.activities

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.CallLog.Calls
import android.telephony.SmsManager
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.children
import androidx.core.view.setPadding
import androidx.core.view.updatePadding
import java.text.DateFormat
import java.util.Date
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import org.fossify.commons.extensions.*
import org.fossify.commons.helpers.*
import org.fossify.phone.R
import org.fossify.phone.databinding.ActivityCallBinding
import org.fossify.phone.extensions.*
import org.fossify.phone.helpers.getCallContactByHandle
import org.fossify.phone.models.CallContact

/**
 * Looks like an outgoing call but never talks to the telephony stack: nothing is dialled
 * and no sound is played. The attempt is still written to the call history, with its duration
 * set to however long the screen stayed open - from tapping call to tapping the red end button.
 */
class GhostCallActivity : SimpleActivity() {
    companion object {
        private const val EXTRA_NUMBER = "ghost_call_number"
        private const val EXTRA_START_TIME = "ghost_call_start_time"
        private const val EXTRA_START_ELAPSED_REALTIME = "ghost_call_start_elapsed_realtime"

        fun getStartIntent(context: Context, number: String): Intent {
            return Intent(context, GhostCallActivity::class.java).putExtra(EXTRA_NUMBER, number)
        }
    }

    private val binding by viewBinding(ActivityCallBinding::inflate)
    private var proximityWakeLock: PowerManager.WakeLock? = null
    private var isMicrophoneOff = false
    private var isSpeakerOn = false
    private var number: String = ""
    private var callStartTime = 0L
    private var callStartElapsedRealtime = 0L
    private var wasLogged = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)

        number = intent.getStringExtra(EXTRA_NUMBER) ?: ""
        if (number.isEmpty()) {
            finish()
            return
        }

        setupEdgeToEdge(
            padTopSystem = listOf(binding.callHolder),
            padBottomSystem = listOf(binding.callHolder),
        )

        updateTextColors(binding.callHolder)
        initViews()
        initButtons()
        disableSounds(binding.root)
        showContact(number)

        if (savedInstanceState == null) {
            if (config.ghostModeReportNumber.isNotBlank() && !hasPermission(PERMISSION_SEND_SMS)) {
                handlePermission(PERMISSION_SEND_SMS) {}
            }

            callStartTime = System.currentTimeMillis()
            callStartElapsedRealtime = SystemClock.elapsedRealtime()
        } else {
            callStartTime = savedInstanceState.getLong(EXTRA_START_TIME)
            callStartElapsedRealtime = savedInstanceState.getLong(EXTRA_START_ELAPSED_REALTIME)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(EXTRA_START_TIME, callStartTime)
        outState.putLong(EXTRA_START_ELAPSED_REALTIME, callStartElapsedRealtime)
    }

    override fun onResume() {
        super.onResume()
        enableProximitySensor()
    }

    override fun onPause() {
        super.onPause()
        // keep the lock while the proximity sensor itself has turned the screen off
        if (isFinishing) {
            disableProximitySensor()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        disableProximitySensor()
        // fallback for when the screen is left without tapping the end button (home button,
        // task switch, the app getting killed, etc) - still record how long it was open
        logCallIfNeeded()
    }

    // only the end call button leaves the screen
    override fun onBackPressedCompat(): Boolean {
        if (binding.dialpadWrapper.isVisible()) {
            binding.dialpadWrapper.beInvisible()
        }
        return true
    }

    private fun initViews() = binding.apply {
        incomingCallHolder.beGone()
        ongoingCallHolder.beVisible()
        controlsSingleCall.beVisible()
        controlsTwoCalls.beGone()
        callManage.beGone()
        callEnd.beVisible()
        callStatusLabel.text = getString(R.string.dialing)

        arrayOf(callToggleHold, callAdd).forEach {
            it.isEnabled = false
            it.alpha = LOWER_ALPHA
        }

        val iconColor = getProperBackgroundColor().getContrastColor()
        val inactiveColor = getProperTextColor().adjustAlpha(0.10f)
        arrayOf(callToggleMicrophone, callToggleSpeaker, callDialpad, callToggleHold, callAdd).forEach {
            it.applyColorFilter(iconColor)
            it.background.applyColorFilter(inactiveColor)
        }

        arrayOf(dialpadClose, dialpadClearChar).forEach {
            it.applyColorFilter(getProperTextColor())
        }

        dialpadInput.disableKeyboard()
        dialpadWrapper.setBackgroundColor(
            if (isSystemInDarkMode()) {
                getProperBackgroundColor().lightenColor(2)
            } else {
                getProperBackgroundColor()
            }
        )
    }

    private fun initButtons() = binding.apply {
        callEnd.setOnClickListener {
            disableProximitySensor()
            logCallIfNeeded()
            finish()
        }

        callToggleMicrophone.setOnClickListener {
            isMicrophoneOff = !isMicrophoneOff
            toggleButtonColor(callToggleMicrophone, isMicrophoneOff)
        }

        callToggleSpeaker.setOnClickListener {
            isSpeakerOn = !isSpeakerOn
            toggleButtonColor(callToggleSpeaker, isSpeakerOn)
        }

        callDialpad.setOnClickListener {
            dialpadWrapper.updatePadding(
                bottom = root.bottom - callEnd.top + resources.getDimensionPixelSize(R.dimen.activity_margin)
            )
            dialpadWrapper.beVisible()
        }

        dialpadClose.setOnClickListener {
            dialpadWrapper.beInvisible()
        }

        dialpadClearChar.setOnClickListener {
            dialpadInput.dispatchKeyEvent(dialpadInput.getKeyEvent(KeyEvent.KEYCODE_DEL))
        }

        dialpadInclude.apply {
            mapOf(
                dialpad0Holder to '0', dialpad1Holder to '1', dialpad2Holder to '2',
                dialpad3Holder to '3', dialpad4Holder to '4', dialpad5Holder to '5',
                dialpad6Holder to '6', dialpad7Holder to '7', dialpad8Holder to '8',
                dialpad9Holder to '9', dialpadAsteriskHolder to '*', dialpadHashtagHolder to '#'
            ).forEach { (button, char) ->
                button.setOnClickListener { dialpadInput.addCharacter(char) }
            }

            dialpad0Holder.setOnLongClickListener { dialpadInput.addCharacter('+'); true }

            arrayOf(
                dialpad0Holder, dialpad1Holder, dialpad2Holder, dialpad3Holder, dialpad4Holder,
                dialpad5Holder, dialpad6Holder, dialpad7Holder, dialpad8Holder, dialpad9Holder,
                dialpadPlusHolder, dialpadAsteriskHolder, dialpadHashtagHolder
            ).forEach {
                it.background = ResourcesCompat.getDrawable(resources, R.drawable.pill_background, theme)
                it.background?.alpha = LOWER_ALPHA_INT
            }
        }
    }

    private fun disableSounds(view: View) {
        view.isSoundEffectsEnabled = false
        if (view is ViewGroup) {
            view.children.forEach { disableSounds(it) }
        }
    }

    private fun toggleButtonColor(view: ImageView, enabled: Boolean) {
        val background = if (enabled) getProperPrimaryColor() else getProperTextColor().adjustAlpha(0.10f)
        val icon = if (enabled) getProperPrimaryColor() else getProperBackgroundColor()
        view.background.applyColorFilter(background)
        view.applyColorFilter(icon.getContrastColor())
    }

    private fun showContact(number: String) {
        showAvatar("")
        binding.callerNameLabel.text = formatForDisplay(number)
        binding.callerNumber.beGone()

        getCallContactByHandle(applicationContext, "tel:$number") { contact ->
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    showContactDetails(contact)
                }
            }
        }
    }

    private fun formatForDisplay(phoneNumber: String): String {
        return if (config.formatPhoneNumbers) phoneNumber.formatPhoneNumber() else phoneNumber
    }

    private fun showContactDetails(contact: CallContact) {
        val (name, photoUri, number, numberLabel) = contact
        binding.callerNameLabel.text = name.ifEmpty { getString(R.string.unknown_caller) }
        if (number.isNotEmpty() && number != name) {
            binding.callerNumber.text = if (numberLabel.isNotEmpty()) "$number - $numberLabel" else number
            binding.callerNumber.beVisible()
        }
        showAvatar(photoUri)
    }

    private fun showAvatar(photoUri: String) {
        binding.callerAvatar.apply {
            if (photoUri.isEmpty()) {
                val color = getProperPrimaryColor()
                setBackgroundResource(R.drawable.circle_background)
                setImageResource(R.drawable.ic_person_vector)
                setPadding(resources.getDimensionPixelSize(R.dimen.activity_margin))
                applyColorFilter(color.getContrastColor())
                background.applyColorFilter(color)
            } else {
                background = null
                setPadding(0)
                clearColorFilter()
                Glide.with(this)
                    .load(photoUri)
                    .apply(RequestOptions.circleCropTransform())
                    .into(this)
            }
        }
    }

    /** Writes the call history entry exactly once per screen, with its final duration. */
    private fun logCallIfNeeded() {
        if (wasLogged || number.isEmpty() || callStartElapsedRealtime == 0L) {
            return
        }
        wasLogged = true

        val durationSeconds = ((SystemClock.elapsedRealtime() - callStartElapsedRealtime) / 1000L)
            .coerceAtLeast(0L)
            .toInt()

        handlePermission(PERMISSION_WRITE_CALL_LOG) { granted ->
            if (granted) {
                ensureBackgroundThread {
                    try {
                        val values = ContentValues().apply {
                            put(Calls.NUMBER, number)
                            put(Calls.NUMBER_PRESENTATION, Calls.PRESENTATION_ALLOWED)
                            put(Calls.TYPE, Calls.OUTGOING_TYPE)
                            put(Calls.DATE, callStartTime)
                            put(Calls.DURATION, durationSeconds)
                        }
                        contentResolver.insert(Calls.CONTENT_URI, values)
                    } catch (e: Exception) {
                        showErrorToast(e)
                    }
                }
            }
        }

        sendReportSmsIfNeeded(number, durationSeconds)
    }

    private fun sendReportSmsIfNeeded(dialedNumber: String, durationSeconds: Int) {
        val reportNumber = config.ghostModeReportNumber
        if (reportNumber.isBlank()) {
            return
        }

        // the permission has to be granted beforehand (Settings, or when the call screen opens):
        // asking now would never be answered because this screen is closing
        if (!hasPermission(PERMISSION_SEND_SMS)) {
            return
        }

        val appContext = applicationContext
        val time = DateFormat.getDateTimeInstance().format(Date(callStartTime))
        val message = getString(R.string.ghost_mode_report_sms, formatForDisplay(dialedNumber), durationSeconds, time)
        ensureBackgroundThread {
            try {
                @Suppress("DEPRECATION")
                val smsManager = if (isSPlus()) {
                    appContext.getSystemService(SmsManager::class.java)
                } else {
                    SmsManager.getDefault()
                }
                val parts = smsManager.divideMessage(message)
                smsManager.sendMultipartTextMessage(reportNumber, null, parts, null, null)
            } catch (e: Exception) {
                appContext.showErrorToast(e)
            }
        }
    }

    private fun enableProximitySensor() {
        if (!config.disableProximitySensor && proximityWakeLock?.isHeld != true) {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            proximityWakeLock = powerManager.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "org.fossify.phone:ghost_wake_lock")
            proximityWakeLock!!.acquire(10 * MINUTE_SECONDS * 1000L)
        }
    }

    private fun disableProximitySensor() {
        if (proximityWakeLock?.isHeld == true) {
            proximityWakeLock!!.release()
        }
    }
}
