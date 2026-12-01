package com.r4remote.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/** What the screens can ask the activity to do. */
class Actions(
    val scan: (onError: (String) -> Unit) -> Unit,
    val unlock: () -> Unit,
    val canLock: () -> Boolean,
)

class MainActivity : FragmentActivity() {

    private val vm: RemoteViewModel by viewModels()

    // True while the QR scanner or the unlock prompt is on screen, so that
    // leaving the app for them doesn't count as "the app went to the background".
    private var externalUi = false

    private val authenticators =
        BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val actions = Actions(scan = ::scanQr, unlock = ::promptUnlock, canLock = ::canUseLock)
        setContent {
            val ui by vm.ui.collectAsStateWithLifecycle()
            // With the lock on, also hide the app's contents in the recent-apps view.
            LaunchedEffect(ui.lockEnabled) {
                if (ui.lockEnabled) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            R4Theme { App(vm, actions) }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.onForeground()
        if (vm.ui.value.locked && !externalUi) promptUnlock()
    }

    override fun onStop() {
        super.onStop()
        vm.onBackground()
        if (!externalUi && !isChangingConfigurations) vm.lock()
    }

    private fun scanQr(onError: (String) -> Unit) {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        externalUi = true
        GmsBarcodeScanning.getClient(this, options).startScan()
            .addOnSuccessListener { barcode ->
                externalUi = false
                vm.applySetupCode(barcode.rawValue ?: "")?.let(onError)
            }
            .addOnCanceledListener { externalUi = false }
            .addOnFailureListener { e ->
                externalUi = false
                onError("Couldn't open the QR scanner (${e.message}). Use \"Paste setup code\" instead.")
            }
    }

    private fun canUseLock(): Boolean =
        BiometricManager.from(this).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    private fun promptUnlock() {
        if (!canUseLock()) {
            // The phone's own screen lock was removed: don't lock the owner out of the app.
            vm.unlocked()
            return
        }
        externalUi = true
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    externalUi = false
                    vm.unlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    externalUi = false
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock R4 Remote")
                .setSubtitle("Use your fingerprint, face or screen lock")
                .setAllowedAuthenticators(authenticators)
                .build()
        )
    }
}
