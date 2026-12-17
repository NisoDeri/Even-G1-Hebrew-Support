package com.mentra.core.navigation

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import com.mentra.core.display.DisplayArbiter
import com.mentra.core.display.DisplayArbiter.Owner
import com.mentra.core.services.NotificationListener
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Turn-by-turn on the G1, driven by Google Maps / Waze notifications (review section 5, step 1).
 *
 * Fixes vs. the old version:
 *  - draws as soon as an instruction arrives; GPS is optional (only for the head-up trail map);
 *    the old code returned early until a GPS fix existed, so usually nothing was shown;
 *  - re-renders only when the instruction, the distance bucket or the view mode changes, never
 *    on a 3 s timer (each frame is a flash write);
 *  - owns the screen through DisplayArbiter (priority below notifications, above everything else);
 *  - GPS uses the main Looper and is really stopped (removeUpdates); the trail list is thread-safe;
 *  - the screen is released when the navigation app removes its notification or after arrival.
 *
 * Gestures while navigating: head-up = overview (adds GPS trail map if enabled),
 * head-down = normal card, double tap = hide until the next instruction changes.
 */
class NavigationManager private constructor() :
    NotificationListener.OnNotificationReceivedListener, DisplayArbiter.Client {

    companion object {
        private const val TAG = "NavMgr"
        private const val GPS_UPDATE_INTERVAL_MS = 2000L
        private const val ARRIVE_RELEASE_MS = 15_000L
        private const val STALE_RELEASE_MS = 180_000L
        private const val MAX_TRAIL = 200

        @Volatile
        private var instance: NavigationManager? = null

        @JvmStatic
        fun getInstance(): NavigationManager {
            return instance ?: synchronized(this) {
                instance ?: NavigationManager().also { instance = it }
            }
        }

        /** Distance bucket used for change detection: coarse far away, fine close to the turn. */
        @JvmStatic
        fun distanceBucket(meters: Int?): String = when {
            meters == null -> "?"
            meters >= 2000 -> "${meters / 1000}km"
            meters >= 1000 -> "${meters / 500 * 500}"
            meters >= 300 -> "${meters / 100 * 100}"
            meters >= 50 -> "${meters / 50 * 50}"
            else -> "now"
        }
    }

    private val parser = NavigationParser()
    private val renderer = NavigationRenderer()
    private val scheduler = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "NavRender") }

    @Volatile private var isActive = false
    @Volatile private var overview = false
    @Volatile private var hiddenUntilChange = false
    @Volatile private var currentInstruction: NavigationParser.NavInstruction? = null
    @Volatile private var maneuverIcon: Bitmap? = null
    @Volatile private var navNotificationId: Int? = null
    @Volatile private var currentPosition: MapRenderer.GeoPoint? = null
    @Volatile private var currentHeading: Float = 0f
    private val trail: MutableList<MapRenderer.GeoPoint> = Collections.synchronizedList(ArrayList())
    @Volatile private var lastRenderKey: String? = null
    private var releaseTask: ScheduledFuture<*>? = null

    private var locationManager: LocationManager? = null
    private var locationListener: LocationListener? = null

    val isFeatureActive: Boolean get() = isActive

    fun activate(context: Context) {
        if (isActive) return
        isActive = true
        NotificationListener.getInstance(context).addListener(this)
        if (gpsTrailEnabled()) startGpsTracking(context)
        Bridge.log("$TAG: Navigation activated (gps trail=${gpsTrailEnabled()})")
        emitStatus()
    }

    fun deactivate() {
        if (!isActive) return
        isActive = false
        stopGpsTracking()
        releaseTask?.cancel(false)
        currentInstruction = null
        maneuverIcon = null
        lastRenderKey = null
        trail.clear()
        DisplayArbiter.release(Owner.NAVIGATION)
        Bridge.log("$TAG: Navigation deactivated")
        emitStatus()
    }

    fun onGpsTrailSettingChanged() {
        if (!isActive) return
        stopGpsTracking()
        if (gpsTrailEnabled()) startGpsTracking(Bridge.getContext())
        emitStatus()
    }

    fun status(): Map<String, Any> {
        val i = currentInstruction
        return mapOf(
            "active" to isActive,
            "navigating" to (i != null),
            "direction" to (i?.direction?.name ?: ""),
            "instruction" to (i?.instructionText ?: ""),
            "distance" to (i?.distanceText ?: ""),
            "eta" to (i?.etaText ?: ""),
            "hasIcon" to (maneuverIcon != null),
            "gpsTrail" to gpsTrailEnabled(),
            "hasPosition" to (currentPosition != null),
        )
    }

    // ------------------------------------------------------------------ notifications

    override fun onNotificationReceived(notification: NotificationListener.NotificationData) {
        if (!isActive || !notification.isNavigation) return
        val extras = notification.extras
        val subText = extras?.getCharSequence("android.subText")?.toString()
        val bigText = extras?.getCharSequence("android.bigText")?.toString()
        recordSample(notification, subText, bigText)

        val instruction = parser.parseFields(notification.packageName, notification.title, notification.text, subText, bigText)
            ?: return
        val previous = currentInstruction
        currentInstruction = instruction
        navNotificationId = notification.id
        if (notification.largeIcon != null) maneuverIcon = notification.largeIcon
        if (previous?.instructionText != instruction.instructionText) hiddenUntilChange = false

        Bridge.log("$TAG: ${instruction.direction} '${instruction.instructionText.take(40)}' ${instruction.distanceText}")
        emitStatus()
        if (hiddenUntilChange) return

        DisplayArbiter.claim(Owner.NAVIGATION, this)
        render(force = false)
        scheduleRelease(if (instruction.direction == NavigationParser.Direction.ARRIVE) ARRIVE_RELEASE_MS else STALE_RELEASE_MS)
    }

    override fun onNotificationRemoved(packageName: String, notificationId: Int) {
        if (!NavigationParser.isNavigationApp(packageName)) return
        if (navNotificationId != null && navNotificationId != notificationId) return
        Bridge.log("$TAG: navigation notification removed - route ended")
        currentInstruction = null
        maneuverIcon = null
        lastRenderKey = null
        navNotificationId = null
        releaseTask?.cancel(false)
        DisplayArbiter.release(Owner.NAVIGATION)
        emitStatus()
    }

    // ------------------------------------------------------------------ arbiter client

    override fun onGranted() {
        render(force = true)
    }

    override fun onInput(input: DisplayArbiter.Input): Boolean {
        if (currentInstruction == null) return false
        return when (input) {
            DisplayArbiter.Input.HEAD_UP -> { overview = true; render(force = false); true }
            DisplayArbiter.Input.HEAD_DOWN -> { overview = false; render(force = false); true }
            DisplayArbiter.Input.DOUBLE_TAP -> {
                hiddenUntilChange = true
                DisplayArbiter.release(Owner.NAVIGATION)
                true
            }
            DisplayArbiter.Input.TAP_LEFT, DisplayArbiter.Input.TAP_RIGHT -> {
                overview = !overview
                render(force = false)
                true
            }
        }
    }

    // ------------------------------------------------------------------ rendering

    private fun render(force: Boolean) {
        val instruction = currentInstruction ?: return
        scheduler.execute {
            try {
                if (!isActive || !DisplayArbiter.isTop(Owner.NAVIGATION)) return@execute
                val pos = currentPosition
                val showMap = overview && pos != null && gpsTrailEnabled()
                val key = "${instruction.direction}|${instruction.instructionText}|${distanceBucket(instruction.distanceMeters)}|$showMap|${maneuverIcon?.generationId}"
                if (!force && key == lastRenderKey) return@execute
                lastRenderKey = key
                val map = if (showMap) Pair(pos!!, synchronized(trail) { trail.toList() }.takeIf { it.size >= 2 }) else null
                val bmp = renderer.renderCard(instruction, maneuverIcon, map, currentHeading) ?: return@execute
                DisplayArbiter.submitBitmap(Owner.NAVIGATION, bmp, "navigation")
            } catch (e: Exception) {
                Bridge.log("$TAG: render error: ${e.message}")
            }
        }
    }

    private fun scheduleRelease(delayMs: Long) {
        releaseTask?.cancel(false)
        releaseTask = scheduler.schedule({
            Bridge.log("$TAG: no update for ${delayMs / 1000}s - releasing display")
            lastRenderKey = null
            DisplayArbiter.release(Owner.NAVIGATION)
        }, delayMs, TimeUnit.MILLISECONDS)
    }

    private fun emitStatus() {
        try {
            Bridge.sendTypedMessage("navigation_update", HashMap(status()))
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ GPS (optional trail)

    private fun gpsTrailEnabled(): Boolean =
        (GlassesStore.get("core", "navigation_gps_trail") as? Boolean) ?: false

    @SuppressLint("MissingPermission")
    private fun startGpsTracking(context: Context) {
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    val p = MapRenderer.GeoPoint(location.latitude, location.longitude)
                    currentPosition = p
                    if (location.hasBearing()) currentHeading = location.bearing
                    synchronized(trail) {
                        trail.add(p)
                        while (trail.size > MAX_TRAIL) trail.removeAt(0)
                    }
                }

                @Deprecated("Deprecated in API")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }
            // Explicit main Looper: activate() may run on a thread without one, where the old
            // call threw and the generic catch hid it, so GPS never started.
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, GPS_UPDATE_INTERVAL_MS, 5f, listener, Looper.getMainLooper())
            locationManager = lm
            locationListener = listener
            (lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER))
                ?.let { currentPosition = MapRenderer.GeoPoint(it.latitude, it.longitude) }
        } catch (e: SecurityException) {
            Bridge.log("$TAG: GPS permission denied: ${e.message}")
        } catch (e: Exception) {
            Bridge.log("$TAG: Error starting GPS: ${e.message}")
        }
    }

    private fun stopGpsTracking() {
        try {
            locationListener?.let { locationManager?.removeUpdates(it) }
        } catch (_: Exception) {
        }
        locationListener = null
        locationManager = null
        currentPosition = null
    }

    // ------------------------------------------------------------------ Phase 0 samples

    /**
     * When `nav_sample_log` is on, append every navigation notification (all extras + the large
     * icon as PNG) to <external files>/nav_samples/, so the parser can be tuned on real drives:
     *   adb pull /sdcard/Android/data/com.mentra.mentra/files/nav_samples
     */
    private fun recordSample(n: NotificationListener.NotificationData, subText: String?, bigText: String?) {
        if ((GlassesStore.get("core", "nav_sample_log") as? Boolean) != true) return
        try {
            val dir = File(Bridge.getContext().getExternalFilesDir(null), "nav_samples").apply { mkdirs() }
            val ts = System.currentTimeMillis()
            val json = JSONObject()
                .put("time", ts)
                .put("package", n.packageName)
                .put("id", n.id)
                .put("title", n.title)
                .put("text", n.text)
                .put("subText", subText ?: "")
                .put("bigText", bigText ?: "")
            n.extras?.let { extras ->
                val all = JSONObject()
                for (k in extras.keySet()) {
                    @Suppress("DEPRECATION")
                    val v = extras.get(k)
                    if (v is CharSequence || v is Number || v is Boolean) all.put(k, v.toString())
                }
                json.put("extras", all)
            }
            n.largeIcon?.let { icon ->
                val name = "icon_$ts.png"
                FileOutputStream(File(dir, name)).use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
                json.put("icon", name)
            }
            File(dir, "samples.jsonl").appendText(json.toString() + "\n")
        } catch (e: Exception) {
            Bridge.log("$TAG: sample log failed: ${e.message}")
        }
    }
}
