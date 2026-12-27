package com.safalguard.app

import android.app.Application
import com.safalguard.app.security.ProtectionPreferences
import com.safalguard.app.security.ProtectionSessionManager

class SafalGuardApp : Application() {
    val preferences: ProtectionPreferences by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ProtectionPreferences(this)
    }

    val sessionManager: ProtectionSessionManager = ProtectionSessionManager()

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        @Volatile
        lateinit var instance: SafalGuardApp
            private set
    }
}
