package com.example.noma.data.acquire

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Decides whether an acquisition needs a mobile-data warning.
 * [shouldWarn] is pure so the policy is covered by JVM unit tests.
 */
object AcquireNetworkPolicy {

    /** True when downloads are limited to Wi-Fi and the active network is metered. */
    fun shouldWarn(allowMobileData: Boolean, isMetered: Boolean): Boolean =
        !allowMobileData && isMetered

    /**
     * True when the active network is metered (cellular or a metered hotspot).
     * Returns false when offline so the normal network error path handles it.
     */
    fun isOnMeteredNetwork(context: Context): Boolean {
        val cm = context.applicationContext
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}
