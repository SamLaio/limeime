package net.toload.main.hd.keepass

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import net.toload.main.hd.R

internal fun Context.isKeepassImeEnabled(): Boolean {
    val prefs = PreferenceManager.getDefaultSharedPreferences(this)
    val source = if (prefs.contains("enabled")) prefs
        else getSharedPreferences("keepass_settings", Context.MODE_PRIVATE)
    return source.getBoolean("enabled", false)
}

class LimeKeepassImeUnlockActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (KeepassAutofillLock.isUnlocked(this)) {
            finishWithResult(true)
        } else if (isFingerprintEnabled()) {
            showBiometricPrompt()
        } else {
            KeepassAutofillLock.markUnlocked(this)
            finishWithResult(true)
        }
    }

    private fun isFingerprintEnabled(): Boolean {
        return PreferenceManager.getDefaultSharedPreferences(this)
            .getBoolean(keyFingerprint, false)
    }

    private fun showBiometricPrompt() {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG
        if (BiometricManager.from(this).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(this, R.string.keepass_fingerprint_unavailable, Toast.LENGTH_SHORT).show()
            finishWithResult(false)
            return
        }

        val prompt =
            BiometricPrompt(
                this,
                ContextCompat.getMainExecutor(this),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        KeepassAutofillLock.markUnlocked(this@LimeKeepassImeUnlockActivity)
                        finishWithResult(true)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        finishWithResult(false)
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        Toast.makeText(
                            this@LimeKeepassImeUnlockActivity,
                            R.string.keepass_fingerprint_auth_failed,
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
            )
        val promptInfo =
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.keepass_fingerprint_prompt_title))
                .setSubtitle(getString(R.string.keepass_autofill_unlock_prompt))
                .setAllowedAuthenticators(authenticators)
                .setNegativeButtonText(getString(R.string.dialog_cancel))
                .build()
        prompt.authenticate(promptInfo)
    }

    private fun finishWithResult(unlocked: Boolean) {
        if (isFinishing || isDestroyed) return
        if (unlocked && isKeepassImeEnabled() && KeepassAutofillLock.isUnlocked(this)) {
            try {
                // 趁解鎖畫面仍在前景直接開啟清單，避免輸入法從背景啟動被攔截。
                startActivity(Intent(this, LimeKeepassImeSelectActivity::class.java))
                finish()
                return
            } catch (e: RuntimeException) {
                Toast.makeText(this, getString(R.string.keepass_open_database_failed, e.message.orEmpty()), Toast.LENGTH_SHORT).show()
            }
        }
        sendBroadcast(
            Intent(LimeKeepassImeSelectActivity.actionSelectResult)
                .setPackage(packageName)
                .putExtra(LimeKeepassImeSelectActivity.extraSelected, false),
        )
        finish()
    }

    companion object {
        private const val keyFingerprint = "fingerprint_enabled"
    }
}
