package com.github.jvsena42.loopky

import android.app.Application
import coil3.SingletonImageLoader
import com.github.jvsena42.loopky.data.homegate.PubkyEnvironment
import com.github.jvsena42.loopky.data.repository.SignerRepository
import com.github.jvsena42.loopky.data.storage.resolveStartupEnvironment
import com.github.jvsena42.loopky.data.unsplash.deobfuscateUnsplashKey
import com.github.jvsena42.loopky.di.initKoinAndroid
import com.github.jvsena42.loopky.ui.components.loopkyImageLoader
import com.github.jvsena42.loopky.ui.importflow.sweepImportSpools
import com.github.jvsena42.loopky.util.Log
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.logger.Level

class LoopkyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        com.github.jvsena42.loopky.domain.model.JapaneseAnswerSupport.dictionaryReader =
            com.github.jvsena42.loopky.ui.study.AndroidJapaneseDictionary::reading
        com.github.jvsena42.loopky.domain.model.JapaneseAnswerSupport.dictionaryAlternatives = {
            com.github.jvsena42.loopky.ui.study.AndroidJapaneseDictionary.alternatives(applicationContext, it)
        }
        android.app.UiModeManager::class.java.let { manager ->
            if (android.os.Build.VERSION.SDK_INT >= 31) getSystemService(manager)?.setApplicationNightMode(android.app.UiModeManager.MODE_NIGHT_YES)
        }
        // Must precede any Pubky network call: without it the first TLS handshake panics on a
        // background task and sign-in fails with an unexplained "auth request expired".
        // Private edition does not initialize network transport.
        // Before anything can spool a file of its own: whatever is there belongs to a process
        // that is gone, and a 500 MB deck is not something to leave in someone's cache.
        cacheDir.sweepImportSpools()
        // Every card picture set from an address goes through this loader, and the only thing
        // it changes is the User-Agent — hosts that refuse a generic `okhttp/4.x` (Wikimedia
        // answers 403) otherwise render as a blank half-card with nothing reporting why.
        SingletonImageLoader.setSafe(::loopkyImageLoader)
        // The one place that knows whether this is a debug build: `commonMain` cannot read
        // BuildConfig and `:shared` generates none. Log.d is a no-op until this runs, which is
        // the safe direction to fail in.
        Log.debugEnabled = BuildConfig.DEBUG
        initKoinAndroid(
            // A fallback only: a key the user saves in Settings wins, and this one is never
            // shown to them. Ships scrambled so it is not a literal in the dex — a speed bump
            // against APK scanners, not protection. See UnsplashKeyObfuscation.
            unsplashFallbackKey = deobfuscateUnsplashKey(BuildConfig.UNSPLASH_ACCESS_KEY_OBF),
            // Which network this build talks to, whole: the Homegate that mints signup tokens,
            // the homeserver they are valid on, the web client, and the Nexus indexer. Staging on
            // debug, production on release — see androidApp/build.gradle.kts. A debug build can
            // override it from Settings; a release cannot (#42).
            pubkyEnvironment = resolveStartupEnvironment(
                context = this,
                buildDefault = PubkyEnvironment.fromNameOrProduction(BuildConfig.PUBKY_ENV),
                allowStoredOverride = BuildConfig.DEBUG,
            ),
            // A locally-run Nexus, and nothing else (#58) — blank unless local.properties names
            // one. Guarded on DEBUG as well as pinned blank in the release build type, for the
            // same reason the environment override is: a shipped build reads production (#205).
            localNexusBaseUrl = if (BuildConfig.DEBUG) BuildConfig.LOCAL_NEXUS_BASE_URL else "",
        ) {
            // Koin's own logger, gated for the same reason as Log.d: it narrates every definition
            // it resolves, which is noise a shipped build has no use for.
            androidLogger(if (BuildConfig.DEBUG) Level.INFO else Level.NONE)
            androidContext(this@LoopkyApp)
        }
        get<com.github.jvsena42.loopky.data.pubky.MutableSessionProvider>().set(
            com.github.jvsena42.loopky.data.pubky.privateSession()
        )
    }
}
