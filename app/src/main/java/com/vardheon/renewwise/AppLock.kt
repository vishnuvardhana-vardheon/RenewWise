package com.vardheon.renewwise

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent

/** Optional lock using the phone's own screen lock (PIN, pattern, password or fingerprint). RenewWise stores no PIN. */
object AppLock {
    /** True when the phone has a screen lock set, so there is something to unlock with. */
    fun available(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    @Suppress("DEPRECATION")
    fun unlockIntent(context: Context): Intent? =
        context.getSystemService(KeyguardManager::class.java)
            ?.createConfirmDeviceCredentialIntent(tr("Unlock RenewWise"), tr("Your vehicle documents are private"))

    /** After this long in the background the app locks again. */
    const val RELOCK_AFTER_MS = 60_000L
}
