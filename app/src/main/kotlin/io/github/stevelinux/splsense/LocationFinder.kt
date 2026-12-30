package io.github.stevelinux.splsense

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import io.github.stevelinux.splsense.core.Place

/** Looks for the position with the phone's own receivers, for a short time only. */
class LocationFinder(private val context: Context, private val onPlace: (Place) -> Unit) {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var best = Float.MAX_VALUE
    private val giveUp = Runnable(::stop)

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (!location.hasAccuracy() || location.accuracy >= best) return
            best = location.accuracy
            onPlace(Place(location.latitude, location.longitude, location.accuracy.toDouble()))
            if (best <= GOOD_METERS) stop()
        }

        // Abstract before Android 11.
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit

        // Called only by Android 9 and earlier, which crash without it.
        @Suppress("OVERRIDE_DEPRECATION")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (!isAllowed(context)) return
        stop()
        best = Float.MAX_VALUE
        val wanted = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        for (provider in wanted.filter { it in manager.allProviders }) {
            try {
                manager.requestLocationUpdates(provider, 1000, 0f, listener, Looper.getMainLooper())
            } catch (_: SecurityException) {
                // GPS is off limits when only the approximate position is granted.
            }
        }
        handler.postDelayed(giveUp, SEARCH_MILLIS)
    }

    fun stop() {
        handler.removeCallbacks(giveUp)
        manager.removeUpdates(listener)
    }

    companion object {
        private const val GOOD_METERS = 10f
        private const val SEARCH_MILLIS = 120_000L

        val PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

        /** The approximate position is enough to look, though of little use. */
        fun isAllowed(context: Context) = PERMISSIONS.any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
}
