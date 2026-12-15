package com.vardheon.gridglow

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.vardheon.gridglow.ads.AdsManager
import com.vardheon.gridglow.audio.Haptics
import com.vardheon.gridglow.audio.SoundEngine
import com.vardheon.gridglow.data.Billing
import com.vardheon.gridglow.data.Prefs
import com.vardheon.gridglow.data.Reminders
import com.vardheon.gridglow.online.Analytics
import com.vardheon.gridglow.online.FirebaseState
import com.vardheon.gridglow.online.OnlineService
import com.vardheon.gridglow.online.PlayGamesBridge
import com.vardheon.gridglow.online.RemoteSettings
import kotlinx.coroutines.flow.MutableSharedFlow

/** Application-wide services. */
class GridGlowApp : Application() {
    lateinit var prefs: Prefs; private set
    lateinit var sound: SoundEngine; private set
    lateinit var haptics: Haptics; private set
    lateinit var ads: AdsManager; private set
    lateinit var online: OnlineService; private set
    lateinit var billing: Billing; private set

    /** Fires when a purchase is granted so the UI can celebrate and refresh. */
    val purchaseEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        FirebaseState.init(this)
        RemoteSettings.init()
        Analytics.init(this)
        PlayGamesBridge.init(this)

        sound = SoundEngine(this).apply {
            sfxEnabled = prefs.sound
            load()
        }
        haptics = Haptics(this).apply { enabled = prefs.haptics }
        ads = AdsManager(this, prefs)
        online = OnlineService(this, prefs)
        billing = Billing(this, prefs) { item ->
            if (item.removesAds) ads.onAdsRemoved()
            purchaseEvents.tryEmit(item.id)
        }
        billing.connect()
        Reminders.ensureChannel(this)
        Reminders.schedule(this, prefs.reminders)

        // Music follows the app in and out of the foreground.
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { sound.musicEnabled = prefs.music }
            override fun onStop(owner: LifecycleOwner) { sound.stopMusic() }
        })
    }

    companion object {
        lateinit var instance: GridGlowApp
            private set
    }
}
