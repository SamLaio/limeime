package net.toload.main.hd

import android.content.ContextWrapper
import android.content.SharedPreferences
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.toload.main.hd.candidate.CandidateInInputViewContainer
import net.toload.main.hd.global.LIMEPreferenceManager
import net.toload.main.hd.global.PreferenceBackupAdapter
import net.toload.main.hd.keyboard.KeyboardPlacement
import net.toload.main.hd.keyboard.LIMEBaseKeyboard
import net.toload.main.hd.keyboard.LIMEKeyboard
import net.toload.main.hd.keyboard.LIMEKeyboardBaseView
import net.toload.main.hd.keyboard.LIMEKeyboardView
import net.toload.main.hd.keyboard.ProximityKeyDetector
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeyboardPlacementTest {
    private val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences =
            baseContext.getSharedPreferences("keyboard_placement_test", android.content.Context.MODE_PRIVATE)
    }

    @Test
    fun oneHandOnlyInPortraitAndNeverTogetherWithSplit() {
        val left = KeyboardPlacement.resolve(1080, false, 3, 0, 420f)
        val right = KeyboardPlacement.resolve(1080, false, 4, 0, 420f)
        assertTrue(left.showRestore && right.showRestore)
        assertEquals(0, left.left)
        assertTrue(left.right > 0)
        assertEquals(left.right, right.left)
        assertEquals(0, right.right)
        for (mode in 0..4) {
            assertEquals(KeyboardPlacement.FULL, KeyboardPlacement.resolve(1920, true, mode, 0, 420f))
            if (mode <= 2) assertEquals(KeyboardPlacement.FULL, KeyboardPlacement.resolve(1080, false, mode, 0, 420f))
        }
    }

    @Test
    fun numpadMarginsDoNotTypeEvenWhenProximityCorrectionIsEnabled() {
        val pref = LIMEPreferenceManager(context)
        for (anchor in 1..3) {
            pref.numpadAnchor = anchor
            val keyboard = LIMEKeyboard(context, R.xml.phone_number, 0, 1f, 0, 1)
            assertTrue(keyboard.layoutParsed)
            val position = keyboard.placement
            assertFalse(position.showRestore)
            assertEquals(anchor != 1, position.left > 0)
            assertEquals(anchor != 2, position.right > 0)
            if (anchor == 3) assertTrue(kotlin.math.abs(position.left - position.right) <= 1)
            val detector = ProximityKeyDetector()
            detector.setKeyboard(keyboard, 0f, 0f)
            detector.setProximityCorrectionEnabled(true)
            detector.setProximityThreshold(keyboard.minWidth / 3)
            val one = keyboard.keys.first { it.codes[0] == '1'.code }
            val y = one.y + one.height / 2
            assertEquals(keyboard.keys.indexOf(one), detector.getKeyIndexAndNearbyCodes(one.x + one.width / 2, y, null))
            for (x in listOf(position.left - 1, keyboard.minWidth - position.right)) {
                if (x in 0 until keyboard.minWidth) {
                    assertEquals(LIMEKeyboardBaseView.NOT_A_KEY, detector.getKeyIndexAndNearbyCodes(x, y, null))
                }
            }
        }
    }

    @Test
    fun restoreArrowCoversMarginAndPreservesRowHeights() {
        val normal = LIMEKeyboard(context, R.xml.lime_english, 1, 1f, 0, 0)
        for (mode in 3..4) {
            val keyboard = LIMEKeyboard(context, R.xml.lime_english, 1, 1f, 0, mode)
            assertTrue(keyboard.layoutParsed)
            assertEquals(normal.height, keyboard.height)
            if (!keyboard.placement.showRestore) {
                assertTrue(context.resources.displayMetrics.heightPixels < context.resources.displayMetrics.widthPixels)
                continue
            }
            val restore = keyboard.keys.last()
            assertEquals(LIMEBaseKeyboard.KEYCODE_RESTORE_WIDTH, restore.codes[0])
            assertNotNull(restore.icon)
            val detector = ProximityKeyDetector()
            detector.setKeyboard(keyboard, 0f, 0f)
            for (y in listOf(0, keyboard.height / 2, keyboard.height - 1)) {
                assertEquals(keyboard.keys.lastIndex, detector.getKeyIndexAndNearbyCodes(restore.x + restore.width / 2, y, null))
            }
        }
    }

    @Test
    fun candidateStripFollowsVisibleKeyboardOnly() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val themed = ContextThemeWrapper(context, R.style.LIMETheme_Light)
            val container = LayoutInflater.from(themed).inflate(R.layout.inputcandidate, null)
                as CandidateInInputViewContainer
            container.initViews()
            val view = container.findViewById<LIMEKeyboardView>(R.id.keyboard)
            val strip = container.findViewById<View>(R.id.input_candidate_strip)
            LIMEPreferenceManager(context).numpadAnchor = 3
            val keyboard = LIMEKeyboard(themed, R.xml.phone_number, 0, 1f, 0, 0)
            view.keyboard = keyboard
            val width = View.MeasureSpec.makeMeasureSpec(keyboard.minWidth, View.MeasureSpec.EXACTLY)
            val height = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            for (visibility in listOf(View.VISIBLE, View.GONE, View.VISIBLE)) {
                view.visibility = visibility
                container.measure(width, height)
                val expected = if (visibility == View.VISIBLE) keyboard.placement else KeyboardPlacement.FULL
                assertEquals(expected.left, strip.paddingLeft)
                assertEquals(expected.right, strip.paddingRight)
            }
        }
    }

    @Test
    fun backupRestoresBothPositions() {
        val pref = LIMEPreferenceManager(context)
        pref.splitKeyboard = 4
        pref.numpadAnchor = 3
        val backup = PreferenceBackupAdapter.exportManifest(context)
        pref.splitKeyboard = 0
        pref.numpadAnchor = 0
        assertTrue(PreferenceBackupAdapter.restoreManifest(context, backup))
        assertEquals(4, pref.splitKeyboard)
        assertEquals(3, pref.numpadAnchor)
    }
}
