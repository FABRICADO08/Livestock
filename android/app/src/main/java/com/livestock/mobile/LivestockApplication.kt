package com.livestock.mobile

import android.app.Application
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

class LivestockApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        val appCheck = FirebaseAppCheck.getInstance()
        if (BuildConfig.DEBUG) {
            // Keep the debug provider out of release compile/runtime dependencies.
            val debugFactoryClass = Class.forName(
                "com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory"
            )
            val debugFactory = debugFactoryClass
                .getMethod("getInstance")
                .invoke(null) as AppCheckProviderFactory
            appCheck.installAppCheckProviderFactory(debugFactory)
        } else {
            appCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
        }
    }
}
