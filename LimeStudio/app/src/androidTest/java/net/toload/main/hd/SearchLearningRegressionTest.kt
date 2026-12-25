package net.toload.main.hd

import android.content.Context
import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.toload.main.hd.data.Mapping
import net.toload.main.hd.global.LIME
import net.toload.main.hd.global.LIMEPreferenceManager
import net.toload.main.hd.limedb.LimeDB
import net.toload.main.hd.limedb.consumedKeys
import net.toload.main.hd.limedb.correctedTones
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class SearchLearningRegressionTest {
    @Test
    fun correctedToneConsumesAllTypedKeysButLeavesNextSyllable() {
        assertEquals("su3cl3", correctedTones("su43cl63") { it == "su3" || it == "cl3" })
        assertEquals("su43", correctedTones("su43") { false })
        assertEquals("su3 ", correctedTones("su43 ") { true })
        assertEquals(4, consumedKeys("su3", "su43cl3"))
        assertEquals(8, consumedKeys("sucl", "su43cl63g4"))
        assertEquals(3, consumedKeys("su", "su3cl3"))
        assertEquals(2, consumedKeys("su", "su cl3"))
    }

    private fun pick(code: String, word: String) = Mapping().apply {
        setCode(code)
        setWord(word)
        setId(1)
        setExactMatchToCodeRecord()
        setBasescore(150)
    }

    private class TestDb(context: Context) : LimeDB(context) {
        val pairs = LinkedBlockingQueue<String>()
        val phrases = LinkedBlockingQueue<String>()
        var duringLookup: (() -> Unit)? = null

        override fun getMappingByCode(code: String, softKeyboard: Boolean, getAllRecords: Boolean): MutableList<Mapping?> {
            if (code == "bc") duringLookup?.invoke()
            return mutableListOf()
        }

        override fun addOrUpdateRelatedPhraseRecord(pword: String?, cword: String?): Int {
            pairs.add("$pword$cword")
            return 1
        }

        override fun addOrUpdateMappingRecord(table: String, code: String, word: String, score: Int) {
            phrases.add("$table/$code/$word")
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun withSearch(test: (SearchServer, TestDb, MutableList<Mapping?>) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val keys = listOf("candidate_suggestion", "learn_phrase")
        val originalPrefs = keys.associateWith { prefs.all[it] as Boolean? }
        val server = SearchServer(null)
        val db = TestDb(context)
        fun field(name: String) = SearchServer::class.java.getDeclaredField(name).apply { isAccessible = true }
        val adapter = field("dbadapter")
        val previous = adapter.get(null)
        val picks = field("scorelist").get(null) as MutableList<Mapping?>
        val table = server.getTablename()
        try {
            prefs.edit().putBoolean(keys[0], true).putBoolean(keys[1], true).apply()
            field("mLIMEPref").set(server, LIMEPreferenceManager(context))
            adapter.set(null, db)
            server.setTableName(LIME.DB_TABLE_PHONETIC, true, true)
            (field("prefetchThread").get(null) as Thread?)?.join(3000)
            server.initialCache()
            test(server, db, picks)
        } finally {
            if (table.isNotEmpty()) server.setTableName(table, true, true)
            (field("prefetchThread").get(null) as Thread?)?.join(3000)
            adapter.set(null, previous)
            server.initialCache()
            prefs.edit().apply {
                for ((key, value) in originalPrefs) if (value == null) remove(key) else putBoolean(key, value)
            }.apply()
        }
    }

    @Test
    fun resettingCachePreservesPendingPicksAndFinishingIsIsolated() = withSearch { server, db, picks ->
        picks.add(pick("su3", "你"))
        server.initialCache()
        picks.add(pick("cl3", "好"))
        server.postFinishInput()
        assertTrue(picks.isEmpty())
        picks.add(pick("g4", "是"))
        server.postFinishInput()
        assertEquals("你好", db.pairs.poll(3, TimeUnit.SECONDS))
        assertTrue(db.pairs.isEmpty())
    }

    @Test
    fun changingTableLearnsOnlyTheFinishedPhraseUsingItsOriginalTable() = withSearch { server, db, _ ->
        server.addLDPhrase(pick("s3", "你"), false)
        server.addLDPhrase(pick("c3", "好"), true)
        server.addLDPhrase(pick("g4", "是"), false)
        server.setTableName(LIME.DB_TABLE_CUSTOM, false, false)
        server.addLDPhrase(pick("q", "我"), true)
        server.postFinishInput()
        assertEquals("phonetic/sc/你好", db.phrases.poll(3, TimeUnit.SECONDS))
        assertTrue(db.phrases.isEmpty())
    }

    @Test
    fun resettingDuringTheRemainingCodeLookupDoesNotBreakAnotherChain() = withSearch { server, db, _ ->
        val first = pick("a", "一")
        server.makeRunTimeSuggestion("a", mutableListOf(first, pick("a", "二")))
        var reset = false
        db.duringLookup = {
            reset = true
            server.initialCache()
        }
        server.makeRunTimeSuggestion("abc", mutableListOf())
        assertTrue(reset)
        assertEquals(150, first.getBasescore())
    }
}
