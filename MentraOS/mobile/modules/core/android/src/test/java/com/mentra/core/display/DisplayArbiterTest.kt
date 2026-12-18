package com.mentra.core.display

import com.mentra.core.display.DisplayArbiter.Frame
import com.mentra.core.display.DisplayArbiter.Input
import com.mentra.core.display.DisplayArbiter.Owner
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class DisplayArbiterTest {

    private val sent: MutableList<String> = Collections.synchronizedList(mutableListOf())
    @Volatile private var gate: CountDownLatch? = null

    private fun bmp(tag: Int) = ByteArray(100) { tag.toByte() }

    private fun describe(f: Frame) = when (f) {
        is Frame.Bitmap -> "bmp:${f.bmp[0]}"
        is Frame.Text -> "text:${f.text}"
        Frame.Clear -> "clear"
    }

    @Before
    fun setUp() {
        DisplayArbiter.resetForTest()
        DisplayArbiter.testSink = { f, _ ->
            gate?.await(5, TimeUnit.SECONDS)
            sent.add(describe(f))
            true
        }
    }

    @After
    fun tearDown() {
        DisplayArbiter.testSink = null
        DisplayArbiter.resetForTest()
    }

    @Test
    fun lowerPriorityFramesAreDroppedWhileHigherOwnerHoldsScreen() {
        assertTrue(DisplayArbiter.submitBitmap(Owner.NAVIGATION, bmp(1)))
        DisplayArbiter.awaitIdleForTest()
        assertFalse(DisplayArbiter.submitBitmap(Owner.DASHBOARD, bmp(2)))
        assertFalse(DisplayArbiter.submit(Owner.CLOUD, Frame.Text("hi")))
        DisplayArbiter.awaitIdleForTest()
        assertEquals(listOf("bmp:1"), sent.toList())
        assertEquals(Owner.NAVIGATION, DisplayArbiter.currentOwner())
    }

    @Test
    fun notificationPreemptsAndReleaseRedrawsPreviousOwner() {
        var granted = 0
        DisplayArbiter.claim(Owner.NAVIGATION, object : DisplayArbiter.Client {
            override fun onGranted() {
                granted++
                DisplayArbiter.submitBitmap(Owner.NAVIGATION, bmp(1))
            }
        })
        DisplayArbiter.submitBitmap(Owner.NAVIGATION, bmp(1))
        DisplayArbiter.awaitIdleForTest()
        DisplayArbiter.submitBitmap(Owner.NOTIFICATION, bmp(9))
        DisplayArbiter.awaitIdleForTest()
        DisplayArbiter.release(Owner.NOTIFICATION)
        DisplayArbiter.awaitIdleForTest()

        assertEquals(1, granted)
        assertEquals(listOf("bmp:1", "bmp:9", "bmp:1"), sent.toList())
    }

    @Test
    fun releasingLastOwnerClearsScreen() {
        DisplayArbiter.submitBitmap(Owner.QUICKNOTE, bmp(3))
        DisplayArbiter.awaitIdleForTest()
        DisplayArbiter.release(Owner.QUICKNOTE)
        DisplayArbiter.awaitIdleForTest()
        assertEquals(listOf("bmp:3", "clear"), sent.toList())
        assertEquals(null, DisplayArbiter.currentOwner())
    }

    @Test
    fun releasingNonTopOwnerDoesNotClear() {
        DisplayArbiter.submitBitmap(Owner.NAVIGATION, bmp(1))
        DisplayArbiter.submitBitmap(Owner.NOTIFICATION, bmp(2))
        DisplayArbiter.awaitIdleForTest()
        sent.clear()
        DisplayArbiter.release(Owner.NAVIGATION) // under the notification
        DisplayArbiter.awaitIdleForTest()
        assertEquals(emptyList<String>(), sent.toList())
        assertEquals(Owner.NOTIFICATION, DisplayArbiter.currentOwner())
    }

    @Test
    fun pendingFramesCoalesceLatestWins() {
        gate = CountDownLatch(1) // hold the sender on the first frame
        DisplayArbiter.submitBitmap(Owner.TELEPROMPTER, bmp(1))
        Thread.sleep(50)
        for (i in 2..6) DisplayArbiter.submitBitmap(Owner.TELEPROMPTER, bmp(i))
        gate!!.countDown()
        DisplayArbiter.awaitIdleForTest()
        assertEquals(listOf("bmp:1", "bmp:6"), sent.toList())
    }

    @Test
    fun identicalBitmapIsNotResent() {
        DisplayArbiter.submitBitmap(Owner.DASHBOARD, bmp(4))
        DisplayArbiter.awaitIdleForTest()
        DisplayArbiter.submitBitmap(Owner.DASHBOARD, bmp(4))
        DisplayArbiter.awaitIdleForTest()
        assertEquals(listOf("bmp:4"), sent.toList())

        // An input event means the firmware may have changed screens: resend allowed.
        DisplayArbiter.onInput(Input.TAP_RIGHT)
        DisplayArbiter.awaitIdleForTest()
        DisplayArbiter.submitBitmap(Owner.DASHBOARD, bmp(4))
        DisplayArbiter.awaitIdleForTest()
        assertEquals(listOf("bmp:4", "bmp:4"), sent.toList())
    }

    @Test
    fun headUpShowsDashboardOnlyWhenNobodyOwnsTheScreen() {
        var dashDraws = 0
        DisplayArbiter.setDashboardClient(object : DisplayArbiter.Client {
            override fun onGranted() {
                dashDraws++
                DisplayArbiter.submitBitmap(Owner.DASHBOARD, bmp(7))
            }
        })
        DisplayArbiter.onHeadUp()
        DisplayArbiter.awaitIdleForTest()
        assertEquals(1, dashDraws)
        assertEquals(Owner.DASHBOARD, DisplayArbiter.currentOwner())

        DisplayArbiter.onHeadDown()
        DisplayArbiter.awaitIdleForTest()
        assertEquals(null, DisplayArbiter.currentOwner())
        assertEquals(listOf("bmp:7", "clear"), sent.toList())

        // With navigation on screen, head-up goes to navigation, not the dashboard
        var navInputs = 0
        DisplayArbiter.claim(Owner.NAVIGATION, object : DisplayArbiter.Client {
            override fun onInput(input: Input): Boolean {
                navInputs++
                return true
            }
        })
        DisplayArbiter.onHeadUp()
        DisplayArbiter.awaitIdleForTest()
        assertEquals(1, dashDraws)
        assertEquals(1, navInputs)
        assertEquals(Owner.NAVIGATION, DisplayArbiter.currentOwner())
    }

    @Test
    fun headUpWithoutFollowUpEventTimesOutToHeadDown() {
        DisplayArbiter.headUpTimeoutMs = 150
        DisplayArbiter.setDashboardClient(object : DisplayArbiter.Client {
            override fun onGranted() {
                DisplayArbiter.submitBitmap(Owner.DASHBOARD, bmp(7))
            }
        })
        DisplayArbiter.onHeadUp()
        DisplayArbiter.awaitIdleForTest()
        assertEquals(Owner.DASHBOARD, DisplayArbiter.currentOwner())

        // A newer head-up restarts the timer: still up 100 ms after it.
        Thread.sleep(100)
        DisplayArbiter.onHeadUp()
        Thread.sleep(100)
        assertTrue(DisplayArbiter.headUp)

        // No further head event: treated as head down, dashboard released, screen cleared.
        Thread.sleep(200)
        DisplayArbiter.awaitIdleForTest()
        assertFalse(DisplayArbiter.headUp)
        assertEquals(null, DisplayArbiter.currentOwner())
        assertEquals("clear", sent.last())
    }

    @Test
    fun frameIsNotCommittedWhenOwnerIsReleasedMidTransfer() {
        // The sink plays a slow (~3 s) glasses transfer: it waits, then asks the arbiter's
        // "still wanted?" check right before the CRC, like G1Transport does.
        val transferRunning = CountDownLatch(1)
        val finishTransfer = CountDownLatch(1)
        DisplayArbiter.testSink = { f, stillWanted ->
            if (f is Frame.Bitmap) {
                transferRunning.countDown()
                finishTransfer.await(5, TimeUnit.SECONDS)
            }
            val commit = stillWanted.asBoolean
            sent.add(if (commit) describe(f) else "cancelled:${describe(f)}")
            commit
        }
        DisplayArbiter.submitBitmap(Owner.DASHBOARD, bmp(7))
        assertTrue(transferRunning.await(2, TimeUnit.SECONDS))
        DisplayArbiter.release(Owner.DASHBOARD) // head went down while the frame was on its way
        finishTransfer.countDown()
        DisplayArbiter.awaitIdleForTest()
        assertEquals(listOf("cancelled:bmp:7", "clear"), sent.toList())

        // Next head-up: the same image is sent again (it was never shown).
        DisplayArbiter.submitBitmap(Owner.DASHBOARD, bmp(7))
        DisplayArbiter.awaitIdleForTest()
        assertEquals("bmp:7", sent.last())
    }

    @Test
    fun doubleTapDismissesOwnerThatDoesNotHandleIt() {
        DisplayArbiter.submitBitmap(Owner.QUICKNOTE, bmp(5))
        DisplayArbiter.awaitIdleForTest()
        DisplayArbiter.onInput(Input.DOUBLE_TAP)
        DisplayArbiter.awaitIdleForTest()
        assertEquals(null, DisplayArbiter.currentOwner())
        assertEquals(listOf("bmp:5", "clear"), sent.toList())
    }

    @Test
    fun captionsAreThrottled() {
        val t0 = System.currentTimeMillis()
        DisplayArbiter.submitBitmap(Owner.CAPTIONS, bmp(1))
        DisplayArbiter.awaitIdleForTest()
        DisplayArbiter.submitBitmap(Owner.CAPTIONS, bmp(2))
        DisplayArbiter.awaitIdleForTest()
        val elapsed = System.currentTimeMillis() - t0
        assertEquals(listOf("bmp:1", "bmp:2"), sent.toList())
        assertTrue("second caption frame should wait for the 2 s interval (was ${elapsed}ms)", elapsed >= 1900)
    }
}
