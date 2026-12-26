package net.toload.main.hd

import net.toload.main.hd.global.LIME
import net.toload.main.hd.global.LIMEUtilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DictionarySourceTest {
    @Test
    fun acceptsOnlyUniqueAndExactChecksums() {
        val sha = "ab".repeat(32)
        val line = "$sha  cj.limedb"
        assertEquals(sha, LIMEUtilities.dictionaryChecksum("cj.limedb", "$line\n$sha  cj5.limedb\n"))
        for (invalid in listOf("", "$line\n$line", "abc  cj.limedb", "$line.bak", "$sha  scj.limedb")) {
            assertTrue(runCatching { LIMEUtilities.dictionaryChecksum("cj.limedb", invalid) }.isFailure)
        }
        assertTrue(runCatching { LIMEUtilities.dictionaryChecksum("../cj.limedb", "$sha  ../cj.limedb") }.isFailure)
    }

    @Test
    fun activeTablesUseIndependentReleases() {
        val base = "https://github.com/SamLaio/limeime-database/releases/latest/download/"
        assertEquals(base + "tricode.limedb", LIME.DATABASE_CLOUD_IM_TRICODE)
        assertEquals(base + "phonetic.limedb", LIME.DATABASE_CLOUD_IM_PHONETIC)
        assertEquals(base + "cj.limedb", LIME.DATABASE_CLOUD_IM_CJ)
        assertEquals(base + "array.limedb", LIME.DATABASE_CLOUD_IM_ARRAY)
        assertEquals(base + "dayi.zip", LIME.DATABASE_CLOUD_IM_DAYI)
    }
}
