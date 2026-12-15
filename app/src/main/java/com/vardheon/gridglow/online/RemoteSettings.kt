package com.vardheon.gridglow.online

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings

/** True when the app was built with a google-services.json and Firebase initialised. */
object FirebaseState {
    var available = false
        private set

    fun init(context: Context) {
        available = runCatching { FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null }
            .getOrDefault(false)
        Log.i("GridGlow", "Firebase available: $available")
    }
}

/** Remote Config wrapper with local defaults; works offline and without Firebase. */
object RemoteSettings {
    private var rc: FirebaseRemoteConfig? = null

    fun init() {
        if (!FirebaseState.available) return
        runCatching {
            val c = FirebaseRemoteConfig.getInstance()
            c.setConfigSettingsAsync(remoteConfigSettings { minimumFetchIntervalInSeconds = 3600 })
            c.fetchAndActivate()
            rc = c
        }
    }

    fun long(key: String, default: Long): Long {
        val c = rc ?: return default
        val v = c.getValue(key)
        return if (v.source == FirebaseRemoteConfig.VALUE_SOURCE_STATIC) default else runCatching { v.asLong() }.getOrDefault(default)
    }

    fun bool(key: String, default: Boolean): Boolean {
        val c = rc ?: return default
        val v = c.getValue(key)
        return if (v.source == FirebaseRemoteConfig.VALUE_SOURCE_STATIC) default else v.asBoolean()
    }
}

/** Thin analytics wrapper so the rest of the app never touches Firebase directly. */
object Analytics {
    private var fa: FirebaseAnalytics? = null

    fun init(context: Context) {
        if (FirebaseState.available) fa = runCatching { FirebaseAnalytics.getInstance(context) }.getOrNull()
    }

    fun log(event: String, vararg params: Pair<String, Any>) {
        val a = fa ?: return
        val b = Bundle()
        params.forEach { (k, v) ->
            when (v) {
                is Int -> b.putLong(k, v.toLong()); is Long -> b.putLong(k, v)
                is Double -> b.putDouble(k, v); else -> b.putString(k, v.toString())
            }
        }
        a.logEvent(event, b)
    }

    fun setConsent(granted: Boolean) {
        fa?.setAnalyticsCollectionEnabled(granted)
    }
}
