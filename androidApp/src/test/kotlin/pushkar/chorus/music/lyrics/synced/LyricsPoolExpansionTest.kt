package pushkar.chorus.music.lyrics.synced

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pushkar.chorus.music.lyrics.LyricsProviderRegistry
import pushkar.chorus.music.lyrics.LyricsSyncLevel

class LyricsPoolExpansionTest {

    @Test
    fun `PetitLyrics wsy XML parses into WORD-synced Chorus lyrics`() {
        val wsy = """
            <wsy>
              <linenum>1</linenum>
              <line>
                <linestring>Hello world</linestring>
                <wordnum>11</wordnum>
                <word><starttime>1000</starttime><chanum>1</chanum><endtime>1200</endtime><wordstring>H</wordstring></word>
                <word><starttime>1200</starttime><chanum>1</chanum><endtime>1400</endtime><wordstring>e</wordstring></word>
                <word><starttime>1400</starttime><chanum>1</chanum><endtime>1600</endtime><wordstring>l</wordstring></word>
                <word><starttime>1600</starttime><chanum>1</chanum><endtime>1800</endtime><wordstring>l</wordstring></word>
                <word><starttime>1800</starttime><chanum>1</chanum><endtime>2000</endtime><wordstring>o</wordstring></word>
                <word><starttime>2000</starttime><chanum>1</chanum><endtime>2050</endtime><wordstring> </wordstring></word>
                <word><starttime>2050</starttime><chanum>1</chanum><endtime>2200</endtime><wordstring>w</wordstring></word>
                <word><starttime>2200</starttime><chanum>1</chanum><endtime>2400</endtime><wordstring>o</wordstring></word>
                <word><starttime>2400</starttime><chanum>1</chanum><endtime>2600</endtime><wordstring>r</wordstring></word>
                <word><starttime>2600</starttime><chanum>1</chanum><endtime>2800</endtime><wordstring>l</wordstring></word>
                <word><starttime>2800</starttime><chanum>1</chanum><endtime>3000</endtime><wordstring>d</wordstring></word>
              </line>
            </wsy>
        """.trimIndent()

        val formatted = PetitLyrics.parseWsyToChorusLyrics(wsy)
        assertNotNull(formatted)
        assertEquals(LyricsSyncLevel.WORD, LyricsSyncLevel.detect(formatted!!))
        assertTrue(formatted.contains("[00:01.00]Hello world"))
        assertTrue(formatted.contains("Hello:1.000:2.000|world:2.050:3.000"))
    }

    @Test
    fun `JioSaavn HTML lyrics clean into plain text lines`() {
        val html = "Line one<br>Line two<br/><br>Line three"
        val cleaned = JioSaavnLyrics.cleanHtmlLyrics(html)
        assertEquals("Line one\nLine two\n\nLine three", cleaned)
    }

    @Test
    fun `LyricsProviderRegistry contains all 17 providers and preserves missing ones on deserialize`() {
        val order = LyricsProviderRegistry.getDefaultProviderOrder()
        assertEquals(17, order.size)
        assertTrue("PetitLyrics" in order)
        assertTrue("JioSaavn" in order)
        assertTrue("Genius" in order)
        assertTrue("BetterLyricsPortato" in order)

        val restored = LyricsProviderRegistry.deserializeProviderOrder("LrcLib,Genius")
        assertEquals(17, restored.size)
        assertEquals("LrcLib", restored[0])
        assertEquals("Genius", restored[1])
        assertTrue("PetitLyrics" in restored)
        assertTrue("JioSaavn" in restored)
    }
}
