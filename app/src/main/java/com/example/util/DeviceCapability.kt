package com.example.util

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings

/**
 * Runtime hardware, accessibility, and connectivity profiling so Bonbon Bloom adapts cleanly
 * across 2GB Android Go phones, flagship devices, foldables, tablets, Chromebooks, and PC.
 */
object DeviceCapability {

    @Volatile
    var isLowRamDevice: Boolean = false
        private set

    @Volatile
    var isReducedMotionEnabled: Boolean = false
        private set

    @Volatile
    var isDesktopEnvironment: Boolean = false
        private set

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        isLowRamDevice = try {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.isLowRamDevice == true
        } catch (_: Throwable) {
            false
        }

        isReducedMotionEnabled = try {
            val animScale = Settings.Global.getFloat(
                appContext.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            )
            animScale <= 0f
        } catch (_: Throwable) {
            false
        }

        isDesktopEnvironment = try {
            val pm = appContext.packageManager
            val hasPcFeature = pm.hasSystemFeature(PackageManager.FEATURE_PC)
            val hasArc = pm.hasSystemFeature("org.chromium.arc") ||
                pm.hasSystemFeature("org.chromium.arc.device_management")
            val noTouchscreen = !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
            hasPcFeature || hasArc || noTouchscreen
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Scales particle burst size based on hardware RAM and user reduced-motion preference.
     */
    fun scaleParticleCount(requestedCount: Int): Int {
        if (requestedCount <= 0 || isReducedMotionEnabled) return 0
        return if (isLowRamDevice) {
            (requestedCount / 3).coerceIn(2, 10)
        } else {
            requestedCount.coerceAtMost(35)
        }
    }

    /**
     * Maximum concurrent particles allowed in the overlay to sustain 60fps on budget GPUs.
     */
    fun maxTotalParticles(): Int {
        if (isReducedMotionEnabled) return 0
        return if (isLowRamDevice) 24 else 90
    }

    /**
     * Checks live network availability safely without crashing on restricted/offline devices.
     */
    fun isNetworkAvailable(context: Context): Boolean {
        return try {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val activeNetwork = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
            } else {
                @Suppress("DEPRECATION")
                cm.activeNetworkInfo?.isConnected == true
            }
        } catch (_: Throwable) {
            true
        }
    }
}
