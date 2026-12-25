package net.toload.main.hd

import android.os.Build
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.toload.main.hd.candidate.CandidateExpandedView
import net.toload.main.hd.candidate.CandidateView
import net.toload.main.hd.data.Mapping
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.*
import java.util.LinkedList
import java.util.concurrent.FutureTask

@RunWith(AndroidJUnit4::class)
class ImeUpstreamRegressionTest {
    private class Ime : LIMEService() {
        val connection = mock(InputConnection::class.java)
        override fun getCurrentInputConnection(): InputConnection = connection

        fun setup() {
            attachBaseContext(InstrumentationRegistry.getInstrumentation().targetContext)
            onCreate()
            onInitializeInterface()
        }

        fun field(name: String) = LIMEService::class.java.getDeclaredField(name).apply { isAccessible = true }

        fun start(info: EditorInfo, restarting: Boolean = false) {
            onStartInput(info, restarting)
            onStartInputView(info, restarting)
        }
    }

    private fun withIme(body: Ime.() -> Unit) {
        val check = FutureTask<Unit> {
            val ime = Ime()
            ime.setup()
            try {
                ime.body()
            } finally {
                ime.onDestroy()
            }
        }
        InstrumentationRegistry.getInstrumentation().runOnMainSync(check)
        check.get()
    }

    private fun textField(id: Int = 1) = EditorInfo().apply {
        packageName = "test.form"
        inputType = EditorInfo.TYPE_CLASS_TEXT
        fieldId = id
        initialSelStart = 4
        initialSelEnd = 4
    }

    @Test
    fun restartedFieldMustMatchBothEditorAndTypedText() = withIme {
        start(textField())
        val buffer = field("mComposing").get(this) as StringBuilder
        buffer.append("ab")
        `when`(connection.getTextBeforeCursor(2, 0)).thenReturn("ab")
        `when`(connection.setComposingRegion(2, 4)).thenReturn(true)
        start(textField(), true)
        assertEquals("ab", buffer.toString())
        verify(connection, atLeastOnce()).setComposingRegion(2, 4)

        `when`(connection.getTextBeforeCursor(2, 0)).thenReturn("cd")
        start(textField(), true)
        assertTrue(buffer.isEmpty())
        buffer.append("ab")
        `when`(connection.getTextBeforeCursor(2, 0)).thenReturn("ab")
        start(textField(2), true)
        assertTrue(buffer.isEmpty())
    }

    @Test
    fun malformedPasswordAndEmailStayEnglishWithoutPrediction() = withIme {
        for (variation in listOf(EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)) {
            start(textField().apply { inputType = variation })
            assertTrue(field("mEnglishOnly").getBoolean(this))
            assertFalse(field("mPredictionOn").getBoolean(this))
            assertEquals(variation == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                field("mPasswordField").getBoolean(this))
        }
        assertEquals(EditorInfo.TYPE_NULL, LIMEService.effectiveInputClass(EditorInfo.TYPE_NULL))
        assertEquals(EditorInfo.TYPE_CLASS_NUMBER, LIMEService.effectiveInputClass(
            EditorInfo.TYPE_CLASS_NUMBER or EditorInfo.TYPE_NUMBER_VARIATION_PASSWORD))
    }

    @Test
    fun fastSpaceCommitsAllTypedKeysWithoutChangingTheOldCandidate() = withIme {
        start(textField())
        val old = Mapping().apply {
            setCode("ab")
            setWord("ab")
            setComposingCodeRecord()
        }
        field("mComposing").set(this, StringBuilder("abcd"))
        field("selectedCandidate").set(this, old)
        LIMEService::class.java.getDeclaredMethod("commitTyped", InputConnection::class.java)
            .apply { isAccessible = true }.invoke(this, connection)
        verify(connection).commitText("abcd", 1)
        assertEquals("ab", old.getWord())
        assertTrue((field("mComposing").get(this) as StringBuilder).isEmpty())
    }

    @Test
    fun staleEnglishCandidatesCannotCommitAnUnrelatedSuffix() = withIme {
        start(textField())
        val shown = LinkedList<Mapping?>().apply {
            add(Mapping().apply { setWord("test") })
        }
        field("mEnglishOnly").setBoolean(this, true)
        field("mCandidateList").set(this, shown)
        field("tempEnglishList").set(this, shown)
        field("tempEnglishWord").set(this, StringBuffer("testing"))
        pickCandidateManually(0)
        pickCandidateManually(-1)
        pickCandidateManually(1)
        verify(connection, never()).commitText(any(), anyInt())
    }

    @Test
    fun emojiInsertionKeepsOriginalEntryAndPunctuation() {
        val punctuation = Mapping().apply { setWord("，"); setChinesePunctuationSymbolRecord() }
        val saved = Mapping().apply { setWord("🙂") }
        val list = mutableListOf<Mapping?>(saved, punctuation)
        val extra = Mapping().apply { setWord("👍"); setEmojiRecord() }
        LIMEService.insertNewEmoji(list, listOf(Mapping(saved), extra, extra), 1)
        assertEquals(listOf(saved, punctuation, extra), list)
        assertTrue(LIMEService.hasRemainder("ab3cd", 3))
        assertFalse(LIMEService.hasRemainder("ab3 ", 3))
        assertFalse(LIMEService.hasRemainder("ab34", 4))
    }

    @Test
    fun expandedRowsFitTheKeyboardAndReachTheLastEntry() = withIme {
        val parent = field("mCandidateView").get(this) as CandidateView
        val expanded = CandidateExpandedView(parent.context, null)
        expanded.setParentCandidateView(parent)
        val words = List(210) { Mapping().apply { setWord("字$it") } }
        expanded.mScreenWidth = 1200
        expanded.setSuggestions(words)
        expanded.measure(0, 0)
        val wideHeight = expanded.measuredHeight
        expanded.mScreenWidth = 160
        expanded.setSuggestions(words)
        expanded.forceLayout()
        expanded.measure(0, 0)
        assertTrue(expanded.measuredHeight > wideHeight)
        repeat(words.size) { expanded.selectNext() }
        assertEquals(words.lastIndex, expanded.mSelectedIndex)
    }

    @Test
    fun visibleNavigationBarCannotShrinkDuringFirstLayout() = withIme {
        val container = field("mCandidateInInputView").get(this) as View
        if (Build.VERSION.SDK_INT < 35) {
            assertEquals(0, container.paddingBottom)
        } else {
            val expected = getSystemService(android.view.WindowManager::class.java)!!
                .currentWindowMetrics.windowInsets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
            assertEquals(expected, container.paddingBottom)
            for (height in listOf(80, 20)) {
                val type = android.view.WindowInsets.Type.navigationBars()
                val insets = android.view.WindowInsets.Builder()
                    .setInsets(type, android.graphics.Insets.of(0, 0, 0, height))
                    .setVisible(type, true)
                    .build()
                container.dispatchApplyWindowInsets(insets)
                assertEquals(80, container.paddingBottom)
            }
        }
    }
}
