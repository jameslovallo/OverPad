package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import com.example.ui.gamepad.ZoneDoubleTapTracker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneDoubleTapTrackerTest {

    private fun tracker() = ZoneDoubleTapTracker(tapSlopPx = 40f, doubleTapSlopPx = 80f)

    private fun tap(tracker: ZoneDoubleTapTracker, pointer: Long, x: Float, downMs: Long): Boolean {
        val id = PointerId(pointer)
        val fired = tracker.onDown(id, Offset(x, 500f), downMs)
        tracker.onUp(id, Offset(x, 500f))
        return fired
    }

    @Test
    fun `two clean taps fire on the second tap`() {
        val tracker = tracker()
        assertFalse(tap(tracker, 0L, 300f, downMs = 1_000L))
        assertTrue(tap(tracker, 0L, 306f, downMs = 1_120L))
    }

    @Test
    fun `next double tap fires again after the first one`() {
        val tracker = tracker()
        assertFalse(tap(tracker, 0L, 300f, downMs = 1_000L))
        assertTrue(tap(tracker, 0L, 300f, downMs = 1_120L))
        assertFalse(tap(tracker, 0L, 300f, downMs = 2_500L))
        assertTrue(tap(tracker, 0L, 300f, downMs = 2_620L))
    }

    @Test
    fun `a look swipe does not count as a tap`() {
        val tracker = tracker()
        val id = PointerId(0L)
        assertFalse(tracker.onDown(id, Offset(300f, 500f), 1_000L))
        tracker.onMove(id, Offset(360f, 500f))
        tracker.onUp(id, Offset(360f, 500f))
        assertFalse(tap(tracker, 0L, 300f, downMs = 1_200L))
    }
}
