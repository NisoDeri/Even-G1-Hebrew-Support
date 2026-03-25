package com.mentra.core.navigation

import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import com.mentra.core.Bridge
import com.mentra.core.CoreManager
import com.mentra.core.GlassesStore
import com.mentra.core.services.NotificationListener
import com.mentra.core.sgcs.G1
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Orchestrates navigation display on the G1 glasses.
 *
 * - Listens for Google Maps/Waze notifications to get turn-by-turn text
 * - Tracks GPS position via LocationManager
 * - Renders two display modes:
 *   1) Turn-by-turn: instruction + map sketch (default)
 *   2) Map overview: wider map on head-up gesture
 * - Sends rendered BMP to G1
 */
class NavigationManager private constructor() : NotificationListener.OnNotificationReceivedListener {

    companion object {
        private const val TAG = "NavMgr"
        private const val GPS_UPDATE_INTERVAL_MS = 2000L
        private const val DISPLAY_REFRESH_INTERVAL_S = 3L

        @Volatile
        private var instance: NavigationManager? = null

        @JvmStatic
        fun getInstance(): NavigationManager {
            return instance ?: synchronized(this) {
                instance ?: NavigationManager().also { instance = it }
            }
        }
    }

    private val parser = NavigationParser()
    private val renderer = NavigationRenderer()
    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()

    private var isActive = false
    private var isOverviewMode = false
    private var currentInstruction: NavigationParser.NavInstruction? = null
    private var currentPosition: MapRenderer.GeoPoint? = null
    private var currentHeading: Float = 0f
    private var routePoints: MutableList<MapRenderer.GeoPoint> = mutableListOf()

    private var locationManager: LocationManager? = null
    private var refreshTask: ScheduledFuture<*>? = null

    val isFeatureActive: Boolean get() = isActive

    fun activate(context: Context) {
        if (isActive) return
        isActive = true

        // Register for nav notifications
        NotificationListener.getInstance(context).addListener(this)

        // Start GPS tracking
        startGpsTracking(context)

        // Start periodic display refresh
        refreshTask = scheduler.scheduleAtFixedRate(
            { refreshDisplay() },
            DISPLAY_REFRESH_INTERVAL_S,
            DISPLAY_REFRESH_INTERVAL_S,
            TimeUnit.SECONDS
        )

        Bridge.log("$TAG: Navigation activated")
    }

    fun deactivate() {
        if (!isActive) return
        isActive = false
        stopGpsTracking()
        refreshTask?.cancel(false)
        refreshTask = null
        currentInstruction = null
        routePoints.clear()
        Bridge.log("$TAG: Navigation deactivated")
    }

    override fun onNotificationReceived(notification: NotificationListener.NotificationData) {
        if (!isActive) return
        if (!NavigationParser.isNavigationApp(notification.packageName)) return

        val instruction = parser.parse(notification.packageName, notification.title, notification.text)
        if (instruction != null) {
            currentInstruction = instruction
            Bridge.log("$TAG: Nav instruction: ${instruction.direction} - ${instruction.streetName}")
            refreshDisplay()
        }
    }

    fun onHeadUp() {
        if (!isActive) return
        isOverviewMode = true
        refreshDisplay()
    }

    fun onHeadDown() {
        isOverviewMode = false
        refreshDisplay()
    }

    private fun refreshDisplay() {
        if (!isActive) return
        val instruction = currentInstruction ?: return
        val position = currentPosition ?: return

        scheduler.execute {
            try {
                val arrow = parser.getDirectionArrow(instruction.direction)
                val route = if (routePoints.size >= 2) routePoints.toList() else null

                val bmpData = if (isOverviewMode) {
                    renderer.renderMapOverview(instruction, position, route, currentHeading)
                } else {
                    renderer.renderTurnByTurn(instruction, arrow, position, route, currentHeading)
                }

                if (bmpData != null) {
                    sendToG1(bmpData)
                }
            } catch (e: Exception) {
                Bridge.log("$TAG: Error refreshing nav display: ${e.message}")
            }
        }
    }

    private fun startGpsTracking(context: Context) {
        try {
            locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    currentPosition = MapRenderer.GeoPoint(location.latitude, location.longitude)
                    if (location.hasBearing()) {
                        currentHeading = location.bearing
                    }
                    // Build route trail from positions
                    val point = MapRenderer.GeoPoint(location.latitude, location.longitude)
                    routePoints.add(point)
                    if (routePoints.size > 200) {
                        routePoints.removeAt(0)
                    }
                }

                @Deprecated("Deprecated in API")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }

            try {
                locationManager?.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    GPS_UPDATE_INTERVAL_MS,
                    5f,
                    listener
                )
            } catch (e: SecurityException) {
                Bridge.log("$TAG: GPS permission denied: ${e.message}")
            }

            // Get last known position as initial
            try {
                val lastKnown = locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: locationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (lastKnown != null) {
                    currentPosition = MapRenderer.GeoPoint(lastKnown.latitude, lastKnown.longitude)
                }
            } catch (_: SecurityException) {}
        } catch (e: Exception) {
            Bridge.log("$TAG: Error starting GPS: ${e.message}")
        }
    }

    private fun stopGpsTracking() {
        locationManager = null
    }

    private fun sendToG1(bmpData: ByteArray) {
        val sgc = CoreManager.getInstance().sgc
        if (sgc is G1) {
            sgc.displayBitmapImage(bmpData)
        }
    }
}
