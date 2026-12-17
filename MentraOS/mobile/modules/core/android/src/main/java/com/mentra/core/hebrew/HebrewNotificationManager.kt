package com.mentra.core.hebrew

import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import com.mentra.core.display.DisplayArbiter
import com.mentra.core.display.DisplayArbiter.Owner
import com.mentra.core.services.NotificationListener
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Manages a queue of notifications and renders them as Hebrew-capable bitmaps
 * on the G1 glasses. Handles TouchBar navigation (prev/next/exit) and
 * lifecycle of the notification display feature.
 *
 * This class listens for notifications via the existing NotificationListener,
 * checks for Hebrew content, renders to BMP, and pushes to the G1.
 */
class HebrewNotificationManager private constructor() :
    NotificationListener.OnNotificationReceivedListener {

    companion object {
        private const val MAX_QUEUE_SIZE = 20
        private const val TAG = "HebrewNotifMgr"

        @Volatile
        private var instance: HebrewNotificationManager? = null

        @JvmStatic
        fun getInstance(): HebrewNotificationManager {
            return instance ?: synchronized(this) {
                instance ?: HebrewNotificationManager().also { instance = it }
            }
        }
    }

    data class NotificationEntry(
        val id: String,
        val packageName: String,
        val appName: String,
        val title: String,
        val body: String,
        val timestamp: Long,
        val hasHebrew: Boolean,
        val pageCount: Int
    )

    private val renderer = HebrewTextRenderer()
    private val queue = CopyOnWriteArrayList<NotificationEntry>()
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val scheduler = java.util.concurrent.Executors.newSingleThreadScheduledExecutor()

    private var currentIndex = 0
    private var currentPage = 0
    private var isActive = false
    var isDisplaying = false
        private set
    /** Highest-priority display owner: taps page through notifications while one is shown. */
    private val displayClient = object : DisplayArbiter.Client {
        override fun onGranted() {
            if (isDisplaying) executor.execute { displayCurrentNotification() }
        }

        override fun onInput(input: DisplayArbiter.Input): Boolean {
            when (input) {
                DisplayArbiter.Input.TAP_RIGHT -> onNextTap()
                DisplayArbiter.Input.TAP_LEFT -> onPreviousTap()
                DisplayArbiter.Input.DOUBLE_TAP -> onExitTap()
                // Keep the notification up through head movements until it times out.
                DisplayArbiter.Input.HEAD_UP, DisplayArbiter.Input.HEAD_DOWN -> Unit
            }
            return true
        }
    }
    private val unreadCounts = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private var dismissTask: java.util.concurrent.ScheduledFuture<*>? = null
    private val notifDisplaySeconds: Long
        get() = (GlassesStore.get("core", "notification_dismiss_seconds") as? Number)?.toLong() ?: 10L

    val queueSize: Int get() = queue.size
    val isFeatureActive: Boolean get() = isActive

    /**
     * Enables Hebrew notification mirroring. Call when user activates the feature.
     */
    fun activate(context: android.content.Context) {
        if (isActive) return
        isActive = true
        NotificationListener.getInstance(context).addListener(this)
        Bridge.log("$TAG: Activated Hebrew notification mirroring")
    }

    /**
     * Disables Hebrew notification mirroring and clears the glasses display.
     */
    fun deactivate(context: android.content.Context) {
        if (!isActive) return
        isActive = false
        NotificationListener.getInstance(context).removeListener(this)
        clearGlassesDisplay()
        Bridge.log("$TAG: Deactivated Hebrew notification mirroring")
    }

    override fun onNotificationReceived(notification: NotificationListener.NotificationData) {
        // Turn-by-turn updates belong to NavigationManager, not the notification popup.
        if (notification.isNavigation) return
        Bridge.log("$TAG: >>> onNotificationReceived from ${notification.packageName}: '${notification.title}' / '${notification.text.take(50)}'")
        if (!isActive) {
            Bridge.log("$TAG: Feature not active, skipping")
            return
        }
        if (!isHebrewMirroringEnabled()) {
            Bridge.log("$TAG: Hebrew mirroring disabled in settings, skipping")
            return
        }
        if (isDndEnabled()) {
            Bridge.log("$TAG: DND mode active, skipping display")
            return
        }

        val fullText = "${notification.title} ${notification.text}"
        val hasHebrew = HebrewTextRenderer.containsHebrew(fullText)
        val useImageForLatin = GlassesStore.get("core", "hebrew_image_for_latin") as? Boolean ?: false

        Bridge.log("$TAG: hasHebrew=$hasHebrew, useImageForLatin=$useImageForLatin, title='${notification.title}'")

        // Render all notifications as BMP when either flag is set or Hebrew is detected
        if (!hasHebrew && !useImageForLatin) {
            Bridge.log("$TAG: Non-Hebrew notification, skipping bitmap render")
            return
        }

        val mirrorApps = getMirrorAppsList()
        if (mirrorApps.isNotEmpty() && notification.packageName !in mirrorApps) {
            Bridge.log("$TAG: App ${notification.packageName} not in mirror list, skipping")
            return
        }

        // Track unread count per app
        val appLabel = getAppLabel(notification.packageName)
        unreadCounts[notification.packageName] = (unreadCounts[notification.packageName] ?: 0) + 1

        // Extract body -- handle grouped/bundled notifications
        val body = extractNotificationBody(notification)

        val pageCount = renderer.calculatePageCount(notification.title, body)

        val entry = NotificationEntry(
            id = "${notification.packageName}-${notification.id}-${notification.timestamp}",
            packageName = notification.packageName,
            appName = appLabel,
            title = notification.title,
            body = body,
            timestamp = notification.timestamp,
            hasHebrew = hasHebrew,
            pageCount = pageCount
        )

        addToQueue(entry)

        // A burst (e.g. a WhatsApp group) is safe: the arbiter keeps only the newest pending
        // frame, so at most one transfer is in flight plus one queued.
        executor.execute {
            currentIndex = 0
            currentPage = 0
            displayCurrentNotification()
        }
    }

    private fun extractNotificationBody(notification: NotificationListener.NotificationData): String {
        // Try to get bundled text lines (e.g. WhatsApp group messages)
        val extras = notification.extras
        if (extras != null) {
            val textLines = extras.getCharSequenceArray("android.textLines")
            if (textLines != null && textLines.isNotEmpty()) {
                return textLines.last().toString()
            }
            val bigText = extras.getCharSequence("android.bigText")
            if (bigText != null && bigText.isNotBlank()) {
                return bigText.toString()
            }
        }
        return notification.text
    }

    override fun onNotificationRemoved(packageName: String, notificationId: Int) {
        // Optionally remove from queue
    }

    // --- TouchBar Navigation ---

    /**
     * Called on right single tap — advance to next notification or next page.
     */
    fun onNextTap() {
        if (!isActive || queue.isEmpty()) return
        executor.execute {
            val current = queue.getOrNull(currentIndex) ?: return@execute
            if (currentPage < current.pageCount - 1) {
                currentPage++
            } else if (currentIndex < queue.size - 1) {
                currentIndex++
                currentPage = 0
            }
            displayCurrentNotification()
        }
    }

    /**
     * Called on left single tap — go to previous notification or previous page.
     */
    fun onPreviousTap() {
        if (!isActive || queue.isEmpty()) return
        executor.execute {
            if (currentPage > 0) {
                currentPage--
            } else if (currentIndex > 0) {
                currentIndex--
                val prev = queue.getOrNull(currentIndex)
                currentPage = (prev?.pageCount ?: 1) - 1
            }
            displayCurrentNotification()
        }
    }

    /**
     * Called on double tap — exit notification view.
     */
    fun onExitTap() {
        if (!isActive) return
        dismissTask?.cancel(false)
        isDisplaying = false
        clearGlassesDisplay()
        Bridge.log("$TAG: Exited notification view via double tap")
    }

    // --- Display ---

    private fun displayCurrentNotification() {
        val entry = queue.getOrNull(currentIndex) ?: return
        isDisplaying = true

        Bridge.log("$TAG: Rendering notification ${currentIndex + 1}/${queue.size}, " +
                "page ${currentPage + 1}/${entry.pageCount}: ${entry.title}")

        val totalUnread = unreadCounts.values.sum()

        val bmpData = renderer.renderNotificationV2(
            appName = entry.appName,
            title = entry.title,
            body = entry.body,
            pageIndex = currentPage,
            totalPages = entry.pageCount,
            unreadCount = totalUnread,
            packageName = entry.packageName
        )

        if (bmpData == null) {
            Bridge.log("$TAG: Failed to render notification bitmap")
            return
        }

        DisplayArbiter.claim(Owner.NOTIFICATION, displayClient)
        DisplayArbiter.submitBitmap(Owner.NOTIFICATION, bmpData, "main")
        scheduleAutoDismiss()

        val eventData = HashMap<String, Any>()
        eventData["index"] = currentIndex
        eventData["page"] = currentPage
        eventData["totalNotifications"] = queue.size
        eventData["totalPages"] = entry.pageCount
        eventData["title"] = entry.title
        eventData["appName"] = entry.appName
        Bridge.sendTypedMessage("hebrew_notification_displayed", eventData)
    }

    private fun scheduleAutoDismiss() {
        dismissTask?.cancel(false)
        dismissTask = scheduler.schedule({
            if (isDisplaying) {
                Bridge.log("$TAG: Auto-dismissing notification after ${notifDisplaySeconds}s")
                isDisplaying = false
                // The arbiter hands the screen back (navigation, dashboard if head is up, ...)
                // or clears it. It no longer redraws the dashboard with the head down.
                DisplayArbiter.release(Owner.NOTIFICATION)
            }
        }, notifDisplaySeconds, java.util.concurrent.TimeUnit.SECONDS)
    }

    private fun clearGlassesDisplay() {
        DisplayArbiter.release(Owner.NOTIFICATION)
    }

    // --- Queue Management ---

    private fun addToQueue(entry: NotificationEntry) {
        // J023: Replace existing notification from the same source (dedup)
        val dupKey = "${entry.packageName}-${entry.title}"
        val existingIdx = queue.indexOfFirst {
            "${it.packageName}-${it.title}" == dupKey
        }
        if (existingIdx >= 0) {
            queue.removeAt(existingIdx)
            Bridge.log("$TAG: Replaced existing notification for $dupKey")
        }
        queue.add(0, entry)
        while (queue.size > MAX_QUEUE_SIZE) {
            queue.removeAt(queue.size - 1)
        }
        Bridge.log("$TAG: Queue size: ${queue.size}")
    }

    fun clearQueue() {
        queue.clear()
        currentIndex = 0
        currentPage = 0
    }

    fun getQueueSnapshot(): List<Map<String, Any>> {
        return queue.map { entry ->
            mapOf(
                "id" to entry.id,
                "appName" to entry.appName,
                "title" to entry.title,
                "body" to entry.body.take(100),
                "timestamp" to entry.timestamp,
                "hasHebrew" to entry.hasHebrew,
                "pageCount" to entry.pageCount
            )
        }
    }

    // --- Settings Helpers ---

    private fun isHebrewMirroringEnabled(): Boolean {
        return GlassesStore.get("core", "hebrew_mirroring_enabled") as? Boolean ?: true
    }

    private fun isDndEnabled(): Boolean {
        return GlassesStore.get("core", "notification_dnd") as? Boolean ?: false
    }

    @Suppress("UNCHECKED_CAST")
    private fun getMirrorAppsList(): Set<String> {
        val list = GlassesStore.get("core", "hebrew_mirror_apps") as? List<String>
        return list?.toSet() ?: emptySet()
    }

    private fun getAppLabel(packageName: String): String {
        return try {
            val context = Bridge.getContext()
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            packageName.substringAfterLast('.')
        }
    }

    /**
     * Render and send arbitrary Hebrew text to the glasses.
     * Useful for testing, dashboard, navigation hints, etc.
     */
    fun sendTextToGlasses(text: String, fontSize: Float = 20f) {
        HebrewDisplayPipeline.showTransient(Owner.SYSTEM, text, fontSize, notifDisplaySeconds * 1000)
    }

    /**
     * Preview a notification render as a base64-encoded PNG (for phone-side debug UI).
     */
    fun previewNotificationBitmap(
        appName: String,
        title: String,
        body: String
    ): String? {
        return try {
            val bitmap = android.graphics.Bitmap.createBitmap(
                HebrewTextRenderer.DISPLAY_WIDTH,
                HebrewTextRenderer.DISPLAY_HEIGHT,
                android.graphics.Bitmap.Config.ARGB_8888
            )
            val bmpBytes = renderer.renderNotification(appName, title, body)
            if (bmpBytes != null) {
                val decoded = android.graphics.BitmapFactory.decodeByteArray(bmpBytes, 0, bmpBytes.size)
                if (decoded != null) {
                    val stream = java.io.ByteArrayOutputStream()
                    decoded.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream)
                    android.util.Base64.encodeToString(stream.toByteArray(), android.util.Base64.NO_WRAP)
                } else null
            } else null
        } catch (e: Exception) {
            Bridge.log("$TAG: Preview error: ${e.message}")
            null
        }
    }
}
