package com.example.odysseyglyph

import org.junit.Assert.*
import org.junit.Test

class PhraseLyricsTest {

    @Test
    fun micro3x5_widthMeasurements_matchExactPixelPitch() {
        assertEquals(3f, GlyphFontEngine.measureTextWidth("A", GlyphFontEngine.FontStyle.MICRO_3X5), 0.001f)
        assertEquals(7f, GlyphFontEngine.measureTextWidth("AB", GlyphFontEngine.FontStyle.MICRO_3X5), 0.001f)
        assertEquals(13f, GlyphFontEngine.measureTextWidth("I GO", GlyphFontEngine.FontStyle.MICRO_3X5), 0.001f)
        assertEquals(20f, GlyphFontEngine.measureTextWidth("YOU UP", GlyphFontEngine.FontStyle.MICRO_3X5), 0.001f)
        assertEquals(22f, GlyphFontEngine.measureTextWidth("NEVER\nGONNA", GlyphFontEngine.FontStyle.MICRO_3X5), 0.001f)
        assertEquals(
            GlyphFontEngine.measureTextWidth("HELLO", GlyphFontEngine.FontStyle.MICRO_3X5),
            GlyphFontEngine.measureTextWidth("hello", GlyphFontEngine.FontStyle.MICRO_3X5),
            0.001f
        )
    }

    @Test
    fun micro3x5_renderTwoLines_keeps2pxRowSeparatorAndCircularBounds() {
        val frame = GlyphFontEngine.renderTextFrame("MORE\nTEXT", GlyphFontEngine.FontStyle.MICRO_3X5, 0f)
        assertEquals(625, frame.size)

        // Ensure circular mask outside r=12 is strictly off
        for (y in 0 until 25) {
            for (x in 0 until 25) {
                val dx = x - 12
                val dy = y - 12
                if (dx * dx + dy * dy > 144) {
                    assertEquals("Pixel ($x,$y) outside circle must be 0", 0.toByte(), frame[y * 25 + x])
                }
            }
        }

        // Top row uses y=6..10, separator uses y=11..12, bottom row uses y=13..17
        val topLit = (6..10).sumOf { y -> (0..24).count { x -> frame[y * 25 + x] != 0.toByte() } }
        val gapLit = (11..12).sumOf { y -> (0..24).count { x -> frame[y * 25 + x] != 0.toByte() } }
        val bottomLit = (13..17).sumOf { y -> (0..24).count { x -> frame[y * 25 + x] != 0.toByte() } }

        assertTrue("Top line must contain lit LEDs", topLit > 0)
        assertEquals("2px vertical separator rows 11..12 must be blank", 0, gapLit)
        assertTrue("Bottom line must contain lit LEDs", bottomLit > 0)
    }

    @Test
    fun micro3x5_renderThreeLines_usesFullVerticalSpanInsideCircle() {
        val frame = GlyphFontEngine.renderTextFrame("READ\nPHRASE\nMODE", GlyphFontEngine.FontStyle.MICRO_3X5, 0f)
        assertEquals(625, frame.size)

        for (y in 0 until 25) {
            for (x in 0 until 25) {
                val dx = x - 12
                val dy = y - 12
                if (dx * dx + dy * dy > 144) {
                    assertEquals("Pixel ($x,$y) outside circle must be 0", 0.toByte(), frame[y * 25 + x])
                }
            }
        }

        val topLit = (4..8).sumOf { y -> (0..24).count { x -> frame[y * 25 + x] != 0.toByte() } }
        val gap1Lit = (0..24).count { x -> frame[9 * 25 + x] != 0.toByte() }
        val midLit = (10..14).sumOf { y -> (0..24).count { x -> frame[y * 25 + x] != 0.toByte() } }
        val gap2Lit = (0..24).count { x -> frame[15 * 25 + x] != 0.toByte() }
        val botLit = (16..20).sumOf { y -> (0..24).count { x -> frame[y * 25 + x] != 0.toByte() } }

        assertTrue(topLit > 0)
        assertEquals("Row 9 separator must be blank", 0, gap1Lit)
        assertTrue(midLit > 0)
        assertEquals("Row 15 separator must be blank", 0, gap2Lit)
        assertTrue(botLit > 0)
    }

    @Test
    fun phraseMode_packsMultiWordLineWithoutBlackStrobeGaps() {
        val lines = listOf(
            1000L to "We go fast don't stop",
            3200L to "Next"
        )
        assertEquals(
            GlyphFontEngine.FontStyle.MICRO_3X5,
            LrcUtils.effectiveFontStyle(GlyphFontEngine.FontStyle.PIXEL_TINY, 3)
        )
        assertEquals(
            GlyphFontEngine.FontStyle.PIXEL_TINY,
            LrcUtils.effectiveFontStyle(GlyphFontEngine.FontStyle.PIXEL_TINY, 0)
        )

        val seenPages = mutableListOf<String>()
        var blankCount = 0
        for (t in 1020L..3150L step 40L) {
            val frame = LrcUtils.getFrameTextAtTime(lines, t, GlyphFontEngine.FontStyle.PIXEL_TINY, 3)
            assertNotNull("Frame must be active inside line duration at $t", frame)
            if (frame!!.first.isEmpty()) {
                blankCount++
            } else if (seenPages.lastOrNull() != frame.first) {
                seenPages.add(frame.first)
            }
        }

        assertEquals(0, blankCount)
        assertEquals(listOf("We go\nfast", "don't\nstop"), seenPages)

        // Verify 3-line packing fits 3+ words across [17px, 23px, 17px] including a 22px middle word
        val chorusLines = listOf(1000L to "I'm gonna give you up", 3200L to "Next")
        val chorusPages = mutableListOf<String>()
        for (t in 1020L..3150L step 40L) {
            val frame = LrcUtils.getFrameTextAtTime(chorusLines, t, GlyphFontEngine.FontStyle.PIXEL_TINY, 3)
            if (frame != null && frame.first.isNotEmpty() && chorusPages.lastOrNull() != frame.first) {
                chorusPages.add(frame.first)
            }
        }
        assertEquals(listOf("I'm\ngonna\ngive", "you up"), chorusPages)
    }

    @Test
    fun phraseMode_insertsBriefBlinkWhenIdenticalPhraseRepeats() {
        val lines = listOf(
            0L to "yeah yeah yeah yeah yeah yeah",
            2000L to "end"
        )

        val beforeMid = LrcUtils.getFrameTextAtTime(lines, 500L, GlyphFontEngine.FontStyle.PIXEL_TINY, 3)
        val repeatBoundary = LrcUtils.getFrameTextAtTime(lines, 1020L, GlyphFontEngine.FontStyle.PIXEL_TINY, 3)
        val afterBlink = LrcUtils.getFrameTextAtTime(lines, 1300L, GlyphFontEngine.FontStyle.PIXEL_TINY, 3)

        assertEquals("yeah\nyeah\nyeah", beforeMid?.first)
        assertEquals("", repeatBoundary?.first)
        assertEquals("yeah\nyeah\nyeah", afterBlink?.first)
    }

    @Test
    fun phraseMode_hyphenatesLongWordAndScrollsMegaWord() {
        val longWordLines = listOf(0L to "Something", 2000L to "End")
        val longFrame = LrcUtils.getFrameTextAtTime(longWordLines, 500L, GlyphFontEngine.FontStyle.PIXEL_TINY, 3)
        assertNotNull(longFrame)
        assertTrue("Long word should hyphenate across 2 lines", longFrame!!.first.contains("-\n"))
        assertTrue(
            "Both hyphenated lines must fit within 21px",
            GlyphFontEngine.measureTextWidth(longFrame.first, GlyphFontEngine.FontStyle.MICRO_3X5) <= 21f
        )

        val megaWordLines = listOf(0L to "Supercalifragilistic", 3000L to "End")
        val startFrame = LrcUtils.getFrameTextAtTime(megaWordLines, 100L, GlyphFontEngine.FontStyle.PIXEL_TINY, 3)
        val endFrame = LrcUtils.getFrameTextAtTime(megaWordLines, 2800L, GlyphFontEngine.FontStyle.PIXEL_TINY, 3)
        assertNotNull(startFrame)
        assertNotNull(endFrame)
        assertEquals("Supercalifragilistic", startFrame!!.first)
        assertEquals(1f, startFrame.second, 0.001f)
        assertTrue("Mega word must scroll left across its slice", endFrame!!.second < -10f)
    }

    @Test
    fun defaultFlashMode_remainsSingleWordStrobeUntouched() {
        val lines = listOf(
            1000L to "Never gonna give you up",
            3200L to "Next"
        )
        val frame = LrcUtils.getFrameTextAtTime(lines, 1050L, GlyphFontEngine.FontStyle.PIXEL_TINY, 0)
        assertEquals("Never", frame?.first)
    }
}
