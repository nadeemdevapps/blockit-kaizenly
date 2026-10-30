package com.kaizenly.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetArtTest {
    @Test
    fun presetHeroUsesTheReferenceWidthForEachMode() {
        val contentWidth = 176f
        val contentHeight = 93f

        val idleHeroWidth = WidgetArt.presetHeroWidth(contentWidth, countdown = false)
        val countdownHeroWidth = WidgetArt.presetHeroWidth(contentWidth, countdown = true)

        assertEquals(63.92f, idleHeroWidth, 0.001f)
        assertEquals(144f, countdownHeroWidth, 0.001f)
        assertTrue(WidgetArt.useStackedDigits(idleHeroWidth, contentHeight))
        assertFalse(WidgetArt.useStackedDigits(countdownHeroWidth, contentHeight))
    }

    @Test
    fun presetGapMatchesTheReferenceApi31Calculation() {
        assertEquals(8f, WidgetArt.boxGap(133, count = 1), 0.001f)
        assertEquals(6.6f, WidgetArt.boxGap(133, count = 2), 0.001f)
        assertEquals(6.6f, WidgetArt.boxGap(133, count = 3), 0.001f)
    }

    @Test
    fun presetIconsUseTheReferenceVerticalInset() {
        assertEquals(21, WidgetArt.presetIconVerticalPaddingPx(133, count = 2, density = 3f))
    }

    @Test
    fun presetTextUsesBothReferenceWidthAndHeightLimits() {
        assertEquals(15.91875f, WidgetArt.presetTextSizeSp(276, 133, count = 2), 0.001f)
        assertEquals(12.374f, WidgetArt.presetTextSizeSp(110, 133, count = 2), 0.01f)
        assertEquals(8f, WidgetArt.boxGap(133, count = 2, dynamicSpacing = false), 0.001f)
    }

}
