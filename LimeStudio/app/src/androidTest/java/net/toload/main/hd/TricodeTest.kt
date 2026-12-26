package net.toload.main.hd

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.toload.main.hd.data.ImConfig
import net.toload.main.hd.global.LIME
import net.toload.main.hd.global.LIMEPreferenceManager
import net.toload.main.hd.keyboard.LIMEBaseKeyboard
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TricodeTest {
    @Test
    fun reverseLookupPreservesCj4AndAddsTricodeAtIndex14() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val isolated = target.getSharedPreferences("tricode_test", Context.MODE_PRIVATE)
        val prefs = LIMEPreferenceManager(object : ContextWrapper(target) {
            override fun getSharedPreferences(name: String?, mode: Int) = isolated
        })
        val state = try {
            prefs.syncIMActivatedState(mutableListOf(
                ImConfig().apply { code = "tricode" },
                ImConfig().apply { code = "cj4" },
                ImConfig().apply {
                    code = "cj"
                    isDisable = true
                }
            ))
            prefs.iMActivatedState
        } finally {
            isolated.edit().clear().apply()
        }
        assertEquals("13;14", state)
        val options = LIMEPreferenceManager.buildReverseLookupOptions(state, "無")
        assertEquals(listOf("none", "cj4", "tricode"), LIMEPreferenceManager.reverseLookupValues(options).toList())
        assertEquals(listOf("無", "四碼倉頡輸入法", "三碼輸入法"), LIMEPreferenceManager.reverseLookupLabels(options).toList())
        assertEquals("三碼", LIME.IM_SHORT_NAMES[14])
    }

    @Test
    fun keyboardProvidesAllMappingKeysAndShiftedSymbols() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun printableKeys(layout: Int): String {
            val keyboard = LIMEBaseKeyboard(context, layout, 1f, 0, LIMEBaseKeyboard.SPLIT_KEYBOARD_NEVER)
            return keyboard.keys.map { it.codes.first() }.filter { it > 32 }
                .joinToString("") { it.toChar().toString() }
        }
        assertEquals("1234567890qwertyuiopasdfghjkl;zxcvbnm,./'", printableKeys(R.xml.lime_num_sym2))
        assertEquals("!@#\$%^&*()QWERTYUIOPASDFGHJKL:ZXCVBNM<>?\"", printableKeys(R.xml.lime_num_sym2_shift))
    }
}
