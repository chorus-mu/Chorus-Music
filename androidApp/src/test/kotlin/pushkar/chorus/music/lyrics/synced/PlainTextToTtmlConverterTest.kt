package pushkar.chorus.music.lyrics.synced

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pushkar.chorus.music.ui.component.parseChorusLyricsToSynced

class PlainTextToTtmlConverterTest {

    @Test
    fun `plain provider lyrics reach the TTML converter instead of producing an empty view`() {
        val raw = """
            [Verse 1]
            First line here
            Second line right after
        """.trimIndent()

        val parsed = parseChorusLyricsToSynced(raw)

        assertEquals(listOf("First line here", "Second line right after"), parsed.map { it.text })
        assertTrue(PlainTextToTtmlConverter.isPlainTextOnly(parsed))

        val converted = PlainTextToTtmlConverter.convertToTtmlLines(raw, trackDurationMs = 60_000L)
        assertEquals(2, converted.size)
        assertTrue(converted.all { it.timeMs > 0L && it.isWordSynced })
        assertTrue(converted[1].timeMs >= converted[0].timeMs)
    }

    @Test
    fun `extractSingableLines strips Genius headers and tags dual vocalists`() {
        val raw = """
            [Intro: Artist A]
            Hello world (ooh)
            
            [Chorus: Artist B]
            Singing back to you
            
            [Bridge: Artist A & Artist B]
            Together now
            12 ContributorsEmbed
        """.trimIndent()

        val parsed = PlainTextToTtmlConverter.extractSingableLines(raw)
        assertEquals(3, parsed.size)
        assertEquals("Hello world (ooh)", parsed[0].text)
        assertEquals("v1", parsed[0].agent)
        assertEquals("Singing back to you", parsed[1].text)
        assertEquals("v2", parsed[1].agent)
        assertTrue(parsed[1].stanzaBreakBefore)
        assertEquals("Together now", parsed[2].text)
        assertEquals("v1000", parsed[2].agent)
    }

    @Test
    fun `convertToTtmlLines produces monotonic synced word lines and splits backing vocals`() {
        val raw = """
            [Verse 1]
            First line here (yeah)
            Second line right after
        """.trimIndent()

        val lines = PlainTextToTtmlConverter.convertToTtmlLines(raw, trackDurationMs = 60_000L)
        assertEquals(2, lines.size)
        assertTrue(lines.all { it.timeMs > 0L && (it.sungUntilMs ?: 0L) > it.timeMs && it.isWordSynced })
        assertTrue(lines[1].timeMs >= (lines[0].sungUntilMs ?: lines[0].timeMs) - 50L)
        assertEquals("First line here", lines[0].text)
        assertNotNull(lines[0].background)
        assertEquals("(yeah)", lines[0].background?.text)
        assertTrue(lines[0].background?.isWordSynced == true)
        val bgSpan = (lines[0].background?.sungUntilMs ?: 0L) - (lines[0].background?.timeMs ?: 0L)
        assertTrue("Expected smooth >= 650ms backing sweep, was $bgSpan", bgSpan >= 650L)
    }

    @Test
    fun `alignWithVocalProbs skips silent intro and mid-song instrumental gap`() {
        val parsed = PlainTextToTtmlConverter.extractSingableLines(
            """
            Line one in verse
            
            Line two after solo
            """.trimIndent()
        )
        // 300 frames * 32ms = 9.6s total:
        // frames 0..99 (0..3.2s): silent intro
        // frames 100..149 (3.2..4.8s): vocal 1
        // frames 150..229 (4.8..7.36s): silent instrumental break (2.56s)
        // frames 230..299 (7.36..9.6s): vocal 2
        val probs = FloatArray(300) { idx ->
            when {
                idx in 100..149 -> 0.9f
                idx in 230..299 -> 0.9f
                else -> 0.02f
            }
        }

        val aligned = PlainTextToTtmlConverter.alignWithVocalProbs(parsed, probs, frameMs = 32f)
        assertEquals(2, aligned.size)
        assertTrue("Line 1 should start after 3.2s intro, was ${aligned[0].timeMs}", aligned[0].timeMs >= 3_100L)
        assertTrue("Line 2 should land after 7.3s solo, was ${aligned[1].timeMs}", aligned[1].timeMs >= 7_200L)
        assertFalse(aligned.any { it.isGap })
    }

    @Test
    fun `convertToSyncedLines and alignWithVocalProbs with wordByWord=false produce line-synced without words`() {
        val raw = """
            [Verse 1]
            First line here (yeah)
            Second line right after
        """.trimIndent()

        val synced = PlainTextToTtmlConverter.convertToSyncedLines(raw, trackDurationMs = 60_000L)
        assertEquals(2, synced.size)
        assertTrue(synced.all { it.timeMs > 0L && (it.sungUntilMs ?: 0L) > it.timeMs })
        assertTrue(synced.none { it.isWordSynced })
        assertNotNull(synced[0].background)
        assertFalse(synced[0].background?.isWordSynced == true)

        val parsed = PlainTextToTtmlConverter.extractSingableLines(raw)
        val probs = FloatArray(300) { idx -> if (idx in 50..250) 0.9f else 0.02f }
        val alignedSynced = PlainTextToTtmlConverter.alignWithVocalProbs(
            parsed,
            probs,
            frameMs = 32f,
            wordByWord = false,
        )
        assertEquals(2, alignedSynced.size)
        assertTrue(alignedSynced.all { it.timeMs > 0L })
        assertTrue(alignedSynced.none { it.isWordSynced })
    }

    @Test
    fun `resolveLines respects Converted syllable and Converted synced toggles across all lyric types`() {
        val plainRaw = "First plain line\nSecond plain line"
        val plainBase = parseChorusLyricsToSynced(plainRaw)

        // Plain text + Converted syllable ON -> word-by-word
        val plainSyllable = PlainTextToTtmlConverter.resolveLines(
            plainRaw, plainBase, 60_000L, convertedSyllable = true, convertedSynced = false
        )
        assertTrue(plainSyllable.all { it.timeMs > 0L && it.isWordSynced })

        // Plain text + Converted syllable OFF + Converted synced ON -> line-synced (no word-by-word)
        val plainLineSynced = PlainTextToTtmlConverter.resolveLines(
            plainRaw, plainBase, 60_000L, convertedSyllable = false, convertedSynced = true
        )
        assertTrue(plainLineSynced.all { it.timeMs > 0L && !it.isWordSynced })

        // Plain text + both OFF -> plain text (timeMs == 0L, no word-by-word)
        val plainUntimed = PlainTextToTtmlConverter.resolveLines(
            plainRaw, plainBase, 60_000L, convertedSyllable = false, convertedSynced = false
        )
        assertTrue(plainUntimed.all { it.timeMs == 0L && !it.isWordSynced })

        val lrcRaw = "[00:10.00]First synced line\n[00:15.00]Second synced line"
        val lrcBase = parseChorusLyricsToSynced(lrcRaw)

        // Line-synced LRC + Converted syllable ON -> word-by-word
        val lrcSyllable = PlainTextToTtmlConverter.resolveLines(
            lrcRaw, lrcBase, 60_000L, convertedSyllable = true, convertedSynced = false
        )
        assertTrue(lrcSyllable.filter { !it.isGap }.all { it.isWordSynced })

        // Line-synced LRC + Converted syllable OFF (even if Converted synced ON) -> stays line-synced
        val lrcLineOnly = PlainTextToTtmlConverter.resolveLines(
            lrcRaw, lrcBase, 60_000L, convertedSyllable = false, convertedSynced = true
        )
        assertTrue(lrcLineOnly.filter { !it.isGap }.all { it.timeMs > 0L && !it.isWordSynced })

        // Native word-by-word TTML / Enhanced LRC -> always stays word-by-word even when Converted syllable OFF
        val nativeRaw = "[00:10.00]<00:10.00>Hello <00:10.50>world\n[00:15.00]<00:15.00>Next <00:15.50>line"
        val nativeBase = parseChorusLyricsToSynced(nativeRaw)
        val nativeResolved = PlainTextToTtmlConverter.resolveLines(
            nativeRaw, nativeBase, 60_000L, convertedSyllable = false, convertedSynced = false
        )
        assertTrue(nativeResolved.filter { !it.isGap }.all { it.isWordSynced })
    }

    @Test
    fun `LrcToTtmlConverter preserves LRC line timestamps and introOffsetMs shifts plain-text start`() {
        val lrcRaw = "[00:12.34]First line\n[00:17.50]Second line"
        val lrcBase = parseChorusLyricsToSynced(lrcRaw).filter { !it.isGap }
        val converted = LrcToTtmlConverter.convertToTtmlLines(lrcBase)
        assertEquals(12_340L, converted[0].timeMs)
        assertEquals(17_500L, converted[1].timeMs)
        assertEquals(12_340L, converted[0].words.first().startMs)

        val plainWithIntro = PlainTextToTtmlConverter.convertToTtmlLines(
            "Line one\nLine two",
            trackDurationMs = 120_000L,
            introOffsetMs = 22_000L,
        )
        assertTrue(plainWithIntro.first().timeMs >= 22_000L)
    }
}
