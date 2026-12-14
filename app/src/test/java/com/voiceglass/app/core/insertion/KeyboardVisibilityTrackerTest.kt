package com.voiceglass.app.core.insertion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardVisibilityTrackerTest {

    @Test
    fun findsVisibleImeWindowAndPlacesOverlayJustAboveGboard() {
        val windows = listOf(
            WindowBounds(0, 0, 1080, 2400, isInputMethod = false),
            WindowBounds(0, 1550, 1080, 2400, isInputMethod = true)
        )
        val ime = KeyboardVisibilityTracker.findVisibleImeBounds(windows)
        assertNotNull(ime)

        val coords = KeyboardVisibilityTracker.computeOverlayPosition(
            screenWidth = 1080,
            screenHeight = 2400,
            imeBounds = ime,
            overlayWidth = 160,
            overlayHeight = 160,
            savedOffsetX = -1,
            savedOffsetY = -1,
            marginPx = 32
        )
        assertTrue(coords.y + 160 <= ime!!.top)
        assertEquals(1550 - 160 - 32, coords.y)
    }

    @Test
    fun returnsNullWhenKeyboardHiddenAndClampsSavedCoordinates() {
        val windows = listOf(WindowBounds(0, 0, 1080, 2400, isInputMethod = false))
        assertNull(KeyboardVisibilityTracker.findVisibleImeBounds(windows))

        val coords = KeyboardVisibilityTracker.computeOverlayPosition(
            screenWidth = 1080,
            screenHeight = 2400,
            imeBounds = null,
            overlayWidth = 160,
            overlayHeight = 160,
            savedOffsetX = 9999,
            savedOffsetY = 9999,
            marginPx = 32
        )
        assertEquals(1080 - 160 - 32, coords.x)
        assertEquals(2400 - 160 - 32, coords.y)
    }
}
