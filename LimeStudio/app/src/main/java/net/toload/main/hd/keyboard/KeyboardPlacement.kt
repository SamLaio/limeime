package net.toload.main.hd.keyboard

import kotlin.math.roundToInt

/** 左右留白以實體方向計算，按鍵、觸控與候選列共用。 */
internal data class KeyboardPlacement(val left: Int, val right: Int, val showRestore: Boolean) {
    companion object {
        const val ONE_HAND_LEFT = 3
        const val ONE_HAND_RIGHT = 4
        val FULL = KeyboardPlacement(0, 0, false)

        fun resolve(width: Int, landscape: Boolean, mode: Int, numpadAnchor: Int, xdpi: Float): KeyboardPlacement {
            if (width <= 0) return FULL
            val numpad = numpadAnchor in 1..3
            val anchor = when {
                numpad -> numpadAnchor
                landscape -> return FULL
                mode == ONE_HAND_LEFT -> 1
                mode == ONE_HAND_RIGHT -> 2
                else -> return FULL
            }
            // 單手寬度以 60 毫米為上限，數字鍵盤以五欄各 14 毫米計算。
            // 小螢幕保留足夠鍵寬與還原鍵空間，避免裝置回報異常的 xdpi。
            val mm = if (numpad) 70f else 60f
            val maxWidth = (width * 0.8f).roundToInt()
            val target = if (xdpi.isFinite() && xdpi > 0f) {
                (mm * xdpi / 25.4f).roundToInt().coerceIn((width * 0.4f).roundToInt(), maxWidth)
            } else maxWidth
            val gap = width - target
            val left = when (anchor) {
                1 -> 0
                2 -> gap
                else -> gap / 2
            }
            return KeyboardPlacement(left, gap - left, !numpad && gap > 0)
        }
    }
}
