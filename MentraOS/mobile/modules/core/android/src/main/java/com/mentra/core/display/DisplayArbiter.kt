package com.mentra.core.display

import com.mentra.core.Bridge
import com.mentra.core.CoreManager
import com.mentra.core.GlassesStore
import com.mentra.core.sgcs.G1
import java.util.EnumMap
import java.util.concurrent.Executors
import java.util.function.BooleanSupplier

/**
 * Single owner of the glasses display (review bug 4, phase 2).
 *
 * Before this, nine places pushed full-screen BMPs to the G1 with no coordination, so a
 * head-up event could start the dashboard and navigation streams at the same time and the
 * 30 s dashboard timer drew over notifications. Rules now:
 *
 *  - A feature *claims* the screen while it has something to show and *releases* it when done.
 *    The highest-priority claim is the owner. Frames from anyone else are dropped.
 *  - Frames go to one sender thread. Pending frames coalesce (latest wins), owners with a
 *    minimum interval (live captions) are throttled, and a bitmap identical to the one already
 *    on the glasses is not sent again. Every BMP is a flash write on the G1 (review F1/F2).
 *  - When the owner releases, the next claimant is asked to redraw; if nobody is left the
 *    screen is cleared with 0x18 only.
 *  - Taps and head gestures go to the owner only. With no owner, head-up shows the dashboard.
 *
 * Features must never call G1.displayBitmapImage() / sendTextWall() directly.
 */
object DisplayArbiter {

    private const val TAG = "Arbiter"

    enum class Owner(val priority: Int, val minIntervalMs: Long) {
        NOTIFICATION(100, 0),
        SYSTEM(90, 0),
        NAVIGATION(80, 0),
        AI(60, 0),
        TELEPROMPTER(60, 0),
        CAPTIONS(60, 2000),
        TRANSLATE(60, 1500),
        QUICKNOTE(60, 0),
        CLOUD(50, 1000),
        DASHBOARD(10, 0),
    }

    enum class Input { TAP_LEFT, TAP_RIGHT, DOUBLE_TAP, HEAD_UP, HEAD_DOWN }

    sealed class Frame {
        /** 1-bit 576x136 BMP file bytes (normal polarity, as produced by BitmapJavaUtils). */
        class Bitmap(val bmp: ByteArray, val mirrorView: String = "main") : Frame()
        /** Native firmware text (0x4E). Latin only: the firmware font has no Hebrew. */
        class Text(val text: String) : Frame()
        object Clear : Frame()
    }

    /** Implemented by features that own the screen. All calls arrive on the arbiter's control thread. */
    interface Client {
        /** You are the owner again (someone above you released): redraw your current content. */
        fun onGranted() {}
        /** Input while you own the screen. Return true when handled. */
        fun onInput(input: Input): Boolean = false
    }

    private data class Pending(val owner: Owner?, val frame: Frame)

    private val lock = Any()
    private val claims = EnumMap<Owner, Client?>(Owner::class.java)
    private var dashboardClient: Client? = null
    private var pending: Pending? = null
    private var senderBusy = false

    /** What is believed to be on the glasses right now. */
    private var shownOwner: Owner? = null
    private var shownBmp: ByteArray? = null
    private val lastSendAt = EnumMap<Owner, Long>(Owner::class.java)

    @Volatile var headUp = false
        private set

    /**
     * Safety net (phase 2 gate): if no head event arrives for this long after a head-up, treat the
     * head as down. A missed F5 03 (or glasses left on a desk at a head-up angle) otherwise keeps
     * the dashboard owning the screen and rewriting flash on every refresh. Wear detection is
     * switched off at connect, so there is no "not worn" event to fall back on.
     */
    @Volatile internal var headUpTimeoutMs = 20_000L
    private val headEventSeq = java.util.concurrent.atomic.AtomicLong()

    private val sender = Executors.newSingleThreadExecutor { r -> Thread(r, "DisplaySender") }
    private val control = Executors.newSingleThreadExecutor { r -> Thread(r, "DisplayControl") }
    private val headTimer = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "DisplayHeadTimer").apply { isDaemon = true }
    }

    // Debug counters
    @Volatile private var framesSent = 0L
    @Volatile private var framesDropped = 0L
    @Volatile private var framesDeduped = 0L
    @Volatile private var framesCoalesced = 0L
    @Volatile private var lastEvent = ""

    // ------------------------------------------------------------------ ownership

    fun claim(owner: Owner, client: Client? = null) {
        val becameTop: Boolean
        synchronized(lock) {
            val prevTop = topLocked()
            claims[owner] = client ?: claims[owner]
            becameTop = prevTop != owner && topLocked() == owner
        }
        if (becameTop) note("$owner claimed the screen")
    }

    fun release(owner: Owner) {
        var next: Owner? = null
        var nextClient: Client? = null
        var clear = false
        synchronized(lock) {
            if (!claims.containsKey(owner)) return
            val wasTop = topLocked() == owner
            claims.remove(owner)
            if (pending?.owner == owner) pending = null
            if (wasTop) {
                next = topLocked()
                nextClient = next?.let { claims[it] }
                if (next == null) clear = true
            }
        }
        note("$owner released" + (next?.let { " -> $it" } ?: if (clear) " -> clear" else ""))
        if (clear) enqueue(Pending(null, Frame.Clear))
        nextClient?.let { c -> control.execute { safe { c.onGranted() } } }
    }

    fun isClaimed(owner: Owner) = synchronized(lock) { claims.containsKey(owner) }

    fun isTop(owner: Owner) = synchronized(lock) { topLocked() == owner }

    fun currentOwner(): Owner? = synchronized(lock) { topLocked() }

    private fun topLocked(): Owner? = claims.keys.maxByOrNull { it.priority }

    /** The dashboard is not a normal claimant: it is shown on head-up when nobody owns the screen. */
    fun setDashboardClient(client: Client?) {
        synchronized(lock) { dashboardClient = client }
        if (client == null) release(Owner.DASHBOARD)
    }

    // ------------------------------------------------------------------ frames

    /**
     * Show [frame] for [owner]. Claims the screen if needed. Returns false when a higher
     * priority owner holds the screen (the frame is dropped; you will get onGranted() later).
     */
    fun submit(owner: Owner, frame: Frame): Boolean {
        synchronized(lock) {
            if (!claims.containsKey(owner)) claims[owner] = null
            if (topLocked() != owner) {
                framesDropped++
                return false
            }
        }
        enqueue(Pending(owner, frame))
        return true
    }

    fun submitBitmap(owner: Owner, bmp: ByteArray?, mirrorView: String = "main"): Boolean {
        if (bmp == null) return false
        return submit(owner, Frame.Bitmap(bmp, mirrorView))
    }

    private fun enqueue(p: Pending) {
        synchronized(lock) {
            if (pending != null) framesCoalesced++
            pending = p
            if (senderBusy) return
            senderBusy = true
        }
        sender.execute { drain() }
    }

    private fun drain() {
        while (true) {
            var p = synchronized(lock) {
                val next = pending
                pending = null
                if (next == null) senderBusy = false
                next
            } ?: return

            // Throttle streaming owners; a newer frame for the same owner replaces this one.
            val owner = p.owner
            if (owner != null && owner.minIntervalMs > 0) {
                val wait = (lastSendAt[owner] ?: 0L) + owner.minIntervalMs - System.currentTimeMillis()
                if (wait > 0) {
                    try { Thread.sleep(wait) } catch (_: InterruptedException) {}
                    synchronized(lock) {
                        val newer = pending
                        if (newer != null && newer.owner == owner) {
                            pending = null
                            framesCoalesced++
                            p = newer
                        }
                    }
                }
            }

            // The owner may have been released or outranked while this frame waited.
            if (p.frame !is Frame.Clear && p.owner != null && !isTop(p.owner!!)) {
                framesDropped++
                continue
            }
            safe { send(p) }
        }
    }

    /**
     * Test hook: when set, frames go here instead of the glasses. Returns transfer success. The
     * second argument is the same "still wanted?" check the glasses transfer gets before its CRC.
     */
    @Volatile internal var testSink: ((Frame, BooleanSupplier) -> Boolean)? = null

    internal fun resetForTest() {
        synchronized(lock) {
            claims.clear()
            dashboardClient = null
            pending = null
            shownOwner = null
            shownBmp = null
            lastSendAt.clear()
        }
        headUp = false
        headEventSeq.incrementAndGet() // cancels any pending head-up timeout
        headUpTimeoutMs = 20_000L
        framesSent = 0; framesDropped = 0; framesDeduped = 0; framesCoalesced = 0
    }

    /** Test helper: block until the sender and control threads are idle. */
    internal fun awaitIdleForTest(timeoutMs: Long = 5000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val l1 = java.util.concurrent.CountDownLatch(1)
            control.execute { l1.countDown() }
            l1.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
            val l2 = java.util.concurrent.CountDownLatch(1)
            sender.execute { l2.countDown() }
            l2.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
            if (synchronized(lock) { pending == null && !senderBusy }) return
            Thread.sleep(5)
        }
    }

    private fun send(p: Pending) {
        val frame = p.frame
        // A full-screen BMP takes ~3 s and is shown only when its CRC is sent. If the owner was
        // released or outranked meanwhile (e.g. head down while the dashboard was on its way),
        // the transport skips the CRC and the frame never appears.
        val owner = p.owner
        val stillWanted = BooleanSupplier { owner == null || isTop(owner) }
        val sink = testSink
        if (sink != null) {
            if (frame is Frame.Bitmap && shownBmp?.contentEquals(frame.bmp) == true) {
                framesDeduped++
                return
            }
            val ok = sink(frame, stillWanted)
            if (ok) {
                framesSent++
                shownOwner = if (frame is Frame.Clear) null else p.owner
                shownBmp = (frame as? Frame.Bitmap)?.bmp
            }
            p.owner?.let { lastSendAt[it] = System.currentTimeMillis() }
            return
        }
        val sgc = CoreManager.getInstance().sgc ?: return
        when (frame) {
            is Frame.Bitmap -> {
                val same = shownBmp?.contentEquals(frame.bmp) == true
                if (same) {
                    framesDeduped++
                    shownOwner = p.owner
                    return
                }
                val ok = if (sgc is G1) {
                    if (depthDisparityEnabled()) sendWithDisparity(sgc, frame.bmp, stillWanted)
                    else sgc.displayBitmapImage(frame.bmp, stillWanted)
                } else {
                    sgc.displayBitmap(android.util.Base64.encodeToString(frame.bmp, android.util.Base64.NO_WRAP))
                }
                if (ok) {
                    shownBmp = frame.bmp
                    shownOwner = p.owner
                    framesSent++
                    Bridge.emitBitmapToMirror(frame.bmp, frame.mirrorView)
                } else {
                    shownBmp = null
                }
            }
            is Frame.Text -> {
                sgc.sendTextWall(frame.text)
                shownBmp = null
                shownOwner = p.owner
                framesSent++
            }
            Frame.Clear -> {
                if (sgc is G1) sgc.clearBmpDisplay() else sgc.clearDisplay()
                shownBmp = null
                shownOwner = null
                Bridge.emitClearToMirror()
            }
        }
        p.owner?.let { lastSendAt[it] = System.currentTimeMillis() }
    }

    /**
     * Experimental (review bug 12, "verify"): perceived depth on a binocular display comes from
     * horizontal disparity, so each eye gets the same frame shifted by +-d pixels.
     */
    private fun sendWithDisparity(g1: G1, bmp: ByteArray, stillWanted: BooleanSupplier): Boolean {
        val depth = (GlassesStore.get("core", "dashboard_depth") as? Number)?.toInt() ?: 5
        val d = ((depth - 5) * 2).coerceIn(-10, 10)
        if (d == 0) return g1.displayBitmapImage(bmp, stillWanted)
        val left = BmpTools.shiftHorizontally(bmp, -d)
        val right = BmpTools.shiftHorizontally(bmp, d)
        return g1.displayBitmapImagePerEye(left, right, stillWanted)
    }

    private fun depthDisparityEnabled(): Boolean =
        (GlassesStore.get("core", "g1_depth_disparity") as? Boolean) ?: false

    // ------------------------------------------------------------------ input

    @JvmStatic
    fun onHeadUp() {
        headUp = true
        val seq = headEventSeq.incrementAndGet()
        headTimer.schedule({
            if (headUp && headEventSeq.get() == seq) {
                note("no head event for ${headUpTimeoutMs / 1000}s after head-up: treating as head down")
                onHeadDown()
            }
        }, headUpTimeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        invalidateShown() // the firmware may have switched to its own screen
        control.execute {
            val (top, client) = synchronized(lock) { topLocked().let { it to it?.let { o -> claims[o] } } }
            if (top != null && top != Owner.DASHBOARD) {
                if (client?.onInput(Input.HEAD_UP) != true) {
                    // Owner ignores head-up: make sure its content is (re)drawn.
                    client?.let { safe { it.onGranted() } }
                }
                return@execute
            }
            val dash = synchronized(lock) { dashboardClient } ?: return@execute
            claim(Owner.DASHBOARD, dash)
            safe { dash.onGranted() }
        }
    }

    @JvmStatic
    fun onHeadDown() {
        headUp = false
        headEventSeq.incrementAndGet()
        control.execute {
            val (top, client) = synchronized(lock) { topLocked().let { it to it?.let { o -> claims[o] } } }
            when {
                top == Owner.DASHBOARD -> release(Owner.DASHBOARD)
                top != null -> client?.let { safe { it.onInput(Input.HEAD_DOWN) } }
            }
        }
    }

    @JvmStatic
    fun onInput(input: Input) {
        invalidateShown()
        control.execute {
            val (top, client) = synchronized(lock) { topLocked().let { it to it?.let { o -> claims[o] } } }
            if (top == null) return@execute
            val handled = client?.let { c -> safeBool { c.onInput(input) } } ?: false
            // Default: double tap dismisses whoever owns the screen.
            if (!handled && input == Input.DOUBLE_TAP) release(top)
        }
    }

    /** Called when the glasses (re)connect: redraw the owner, the old image may be gone. */
    @JvmStatic
    fun onGlassesReady() {
        invalidateShown()
        control.execute {
            val client = synchronized(lock) { topLocked()?.let { claims[it] } }
            client?.let { safe { it.onGranted() } }
        }
    }

    fun onGlassesDisconnected() {
        invalidateShown()
    }

    private fun invalidateShown() {
        shownBmp = null
    }

    // ------------------------------------------------------------------ debug

    fun snapshot(): Map<String, Any> = synchronized(lock) {
        mapOf(
            "owner" to (topLocked()?.name ?: "none"),
            "claims" to claims.keys.map { it.name },
            "headUp" to headUp,
            "framesSent" to framesSent,
            "framesDropped" to framesDropped,
            "framesDeduped" to framesDeduped,
            "framesCoalesced" to framesCoalesced,
            "lastEvent" to lastEvent,
        )
    }

    private fun note(msg: String) {
        lastEvent = msg
        Bridge.log("$TAG: $msg")
    }

    private inline fun safe(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Bridge.log("$TAG: error ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private inline fun safeBool(block: () -> Boolean): Boolean = try {
        block()
    } catch (e: Exception) {
        Bridge.log("$TAG: error ${e.javaClass.simpleName}: ${e.message}")
        false
    }
}
