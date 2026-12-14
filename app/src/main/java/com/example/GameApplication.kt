package com.example

import android.app.Application
import android.util.Log
import androidx.room.Room
import com.example.audio.HapticManager
import com.example.audio.SoundManager
import com.example.auth.CloudSyncManager
import com.example.data.AccountStorage
import com.example.data.AppDatabase
import com.example.monitoring.SentryCrashReporter
import com.example.payment.PlayBillingManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

class GameApplication : Application() {
    lateinit var database: AppDatabase
        private set

    override fun onCreate() {
        super.onCreate()

        // Detect low-RAM, reduced-motion, and desktop/ChromeOS runtime posture early
        com.example.util.DeviceCapability.initialize(this)

        // Initialize Sentry crash, ANR, and NDK monitoring before registering fallback CrashShield
        // so Sentry's UncaughtExceptionHandler captures every uncaught crash cleanly without duplication.
        SentryCrashReporter.initialize(this)

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("GameApplication", "Global CrashShield intercepted exception on thread ${thread.name}: ${throwable.message}", throwable)
            try {
                // Delegates to Sentry's installed UncaughtExceptionHandler and then Android OS handler
                defaultHandler?.uncaughtException(thread, throwable)
            } catch (_: Throwable) {}
        }

        SoundManager.init(this)

        // Resolve named Firestore DB ID from resources
        try {
            CloudSyncManager.initialize(this)
        } catch (e: Throwable) {
            Log.w("GameApplication", "CloudSyncManager initialization failed: ${e.message}")
            SentryCrashReporter.captureException(e, subsystem = "cloud_sync_init")
        }

        // Pre-initialize MobileAds in debug builds and release builds configured with Google Test Ad IDs;
        // live production builds wait for UMP consent in MainActivity.
        if (com.example.ads.AdManager.supportsTestAdsMode) {
            try {
                com.example.ads.AdManager.isTestAdsActive(this)
                com.example.ads.ConsentManager.initializeMobileAds(this)
            } catch (e: Throwable) {
                Log.w("GameApplication", "AdMob startup initialization deferred: ${e.message}")
                SentryCrashReporter.captureException(e, subsystem = "admob_init")
            }
        }

        // Initialize Room Database with full non-destructive migrations through v10 (including login_history)
        try {
            database = Room.databaseBuilder(
                applicationContext,
                AppDatabase::class.java,
                "crush_candy_db"
            )
                .addMigrations(*AppDatabase.ALL_MIGRATIONS)
                .build()
        } catch (e: Throwable) {
            Log.e("GameApplication", "Disk database open failed, retrying disk recovery: ${e.message}")
            SentryCrashReporter.captureException(e, subsystem = "room_db_open")
            database = Room.databaseBuilder(
                applicationContext,
                AppDatabase::class.java,
                "crush_candy_db"
            )
                .addMigrations(*AppDatabase.ALL_MIGRATIONS)
                .build()
        }

        AccountStorage.init(this)

        // Initialize Google Play Billing 8.0.0 wired to UserDao for verified entitlement fulfillment & reconciliation
        try {
            PlayBillingManager.initialize(this, database.userDao())
        } catch (e: Throwable) {
            Log.w("GameApplication", "PlayBillingManager initialization skipped: ${e.message}")
            SentryCrashReporter.captureException(e, subsystem = "play_billing_init")
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val profile = database.userDao().getUserProfile().firstOrNull()
                if (profile != null) {
                    SoundManager.soundEnabled = profile.soundEnabled
                    SoundManager.musicEnabled = profile.musicEnabled
                    HapticManager.hapticsEnabled = profile.hapticsEnabled
                    SentryCrashReporter.setUserContext(
                        authUid = profile.authUid,
                        isLoggedIn = profile.isLoggedIn,
                        highestUnlockedLevel = profile.highestUnlockedLevel
                    )
                }
            } catch (_: Throwable) {}
        }
    }
}
