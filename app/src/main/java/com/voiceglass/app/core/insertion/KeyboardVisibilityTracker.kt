package com.voiceglass.app.core.insertion

data class WindowBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val isInputMethod: Boolean
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
}

data class OverlayCoordinates(val x: Int, val y: Int)

object KeyboardVisibilityTracker {

    fun findVisibleImeBounds(windows: List<WindowBounds>): WindowBounds? {
        return windows.firstOrNull { win ->
            win.isInputMethod && win.width > 0 && win.height > 80
        }
    }

    fun computeOverlayPosition(
        screenWidth: Int,
        screenHeight: Int,
        imeBounds: WindowBounds?,
        overlayWidth: Int,
        overlayHeight: Int,
        savedOffsetX: Int,
        savedOffsetY: Int,
        marginPx: Int
    ): OverlayCoordinates {
        val maxX = (screenWidth - overlayWidth - marginPx).coerceAtLeast(marginPx)
        val maxY = (screenHeight - overlayHeight - marginPx).coerceAtLeast(marginPx)

        val defaultX = (screenWidth - overlayWidth - marginPx * 2).coerceIn(marginPx, maxX)
        val defaultY = if (imeBounds != null) {
            (imeBounds.top - overlayHeight - marginPx).coerceIn(marginPx, maxY)
        } else {
            (screenHeight * 2 / 3 - overlayHeight).coerceIn(marginPx, maxY)
        }

        val targetX = if (savedOffsetX >= 0) savedOffsetX.coerceIn(marginPx, maxX) else defaultX
        val targetY = if (savedOffsetY >= 0) {
            if (imeBounds != null) {
                savedOffsetY.coerceIn(marginPx, (imeBounds.top - overlayHeight - marginPx / 2).coerceAtLeast(marginPx))
            } else {
                savedOffsetY.coerceIn(marginPx, maxY)
            }
        } else {
            defaultY
        }

        return OverlayCoordinates(x = targetX, y = targetY)
    }
}
