package com.trackly.app.feature.lock

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** 身份验证：指纹、面容或锁屏密码（PIN/图案/密码），不依赖 Google 服务。 */
interface Authenticator {
    fun isAvailable(): Boolean
    fun authenticate(title: String, subtitle: String?, onSuccess: () -> Unit)
}

val LocalAuthenticator = staticCompositionLocalOf<Authenticator?> { null }

/**
 * BiometricPrompt 需要在 Activity 创建时构造，所以在 onCreate 里创建本类实例。
 * 允许“弱生物识别 + 设备凭据”，这个组合在所有系统版本上都受支持。
 */
class BiometricAuthenticator(
    private val activity: FragmentActivity,
    private val lockManager: AppLockManager,
) : Authenticator {

    private var pendingSuccess: (() -> Unit)? = null

    private val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                lockManager.endAuthentication()
                pendingSuccess?.invoke()
                pendingSuccess = null
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                lockManager.endAuthentication()
                pendingSuccess = null
            }
        },
    )

    override fun isAvailable(): Boolean =
        BiometricManager.from(activity).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    override fun authenticate(title: String, subtitle: String?, onSuccess: () -> Unit) {
        pendingSuccess = onSuccess
        lockManager.beginAuthentication()
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .apply { if (subtitle != null) setSubtitle(subtitle) }
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        prompt.authenticate(info)
    }

    private companion object {
        const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    }
}
