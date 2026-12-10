package pushkar.chorus.music.ui.theme

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.min

class ArtworkPaletteExtractorTest {

    private fun buildPixels(vararg blocks: Pair<IntArray, Int>): IntArray {
        val total = blocks.sumOf { it.second }
        val pixels = IntArray(total)
        var offset = 0
        for ((rgb, count) in blocks) {
            val argb = (0xFF shl 24) or (rgb[0] shl 16) or (rgb[1] shl 8) or rgb[2]
            repeat(count) {
                pixels[offset++] = argb
            }
        }
        return pixels
    }

    @Test
    fun findsDominantHue() {
        val pixels = buildPixels(
            intArrayOf(204, 34, 34) to 900,
            intArrayOf(32, 32, 32) to 100,
        )
        val primary = ArtworkPaletteExtractor.extractFromPixels(pixels).primary
        assertNotNull("a red image is colourful", primary)
        assertTrue("hue was ${primary!!.h}", primary.h < 0.02f || primary.h > 0.98f)
        assertTrue("saturation was ${primary.s}", primary.s > 0.5f)
    }

    @Test
    fun averagesAcrossBinBoundary() {
        val pixels = buildPixels(
            intArrayOf(255, 0, 60) to 500,
            intArrayOf(255, 60, 0) to 500,
        )
        val primary = ArtworkPaletteExtractor.extractFromPixels(pixels).primary
        assertNotNull("a red image is colourful", primary)
        assertTrue("hue was ${primary!!.h}", primary.h < 0.02f || primary.h > 0.98f)
    }

    @Test
    fun ignoresGreyscaleArtwork() {
        val pixels = buildPixels(
            intArrayOf(18, 18, 18) to 500,
            intArrayOf(200, 200, 200) to 500,
        )
        val palette = ArtworkPaletteExtractor.extractFromPixels(pixels)
        assertNull(palette.primary)
        assertNull(palette.toThemeSeedColor(darkTheme = true))
        assertNull(palette.toThemeSeedColor(darkTheme = false))
    }

    @Test
    fun ignoresSmallSplashOfColour() {
        val pixels = buildPixels(
            intArrayOf(120, 120, 120) to 990,
            intArrayOf(0, 180, 255) to 10,
        )
        assertNull(ArtworkPaletteExtractor.extractFromPixels(pixels).primary)
    }

    @Test
    fun lightAccentWinsOnDarkCover() {
        val pixels = buildPixels(
            intArrayOf(170, 110, 220) to 350,
            intArrayOf(120, 20, 20) to 350,
            intArrayOf(8, 8, 8) to 300,
        )
        val primary = ArtworkPaletteExtractor.extractFromPixels(pixels).primary
        assertNotNull("a dark cover names its light accent", primary)
        assertTrue("hue was ${primary!!.h}", primary.h > 0.7f && primary.h < 0.88f)
    }

    @Test
    fun namesRunnerUpWhenTwoFamiliesExist() {
        val pixels = buildPixels(
            intArrayOf(220, 40, 40) to 600,
            intArrayOf(40, 120, 220) to 300,
            intArrayOf(120, 120, 120) to 100,
        )
        val palette = ArtworkPaletteExtractor.extractFromPixels(pixels)
        assertNotNull(palette.primary)
        val second = palette.secondary
        assertNotNull("two families name two hues", second)
        val diff = abs(palette.primary!!.h - second!!.h)
        val gap = min(diff, 1f - diff)
        assertTrue("hues gap was $gap", gap > 0.1f)
    }

    @Test
    fun oneFamilyNamesNoRunnerUp() {
        val pixels = buildPixels(
            intArrayOf(90, 30, 130) to 800,
            intArrayOf(10, 10, 12) to 200,
        )
        val palette = ArtworkPaletteExtractor.extractFromPixels(pixels)
        assertNotNull(palette.primary)
        assertNull(palette.secondary)
    }

    @Test
    fun seedColorAdaptsToDarkAndLightMode() {
        val pixels = buildPixels(intArrayOf(34, 150, 220) to 500)
        val palette = ArtworkPaletteExtractor.extractFromPixels(pixels)
        assertNotNull(palette.toThemeSeedColor(darkTheme = true))
        assertNotNull(palette.toThemeSeedColor(darkTheme = false))
    }
}
