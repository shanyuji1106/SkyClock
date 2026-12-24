package com.justin.skyclock

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.justin.skyclock.content.BarColors
import com.justin.skyclock.content.BarLayout
import com.justin.skyclock.content.Face
import com.justin.skyclock.content.Menu
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class BarLayoutTest {
    @Test fun glassTransmitsSceneColorOutsideLabels() {
        for (colors in listOf(BarColors.light, BarColors.dark)) {
            val white = colors.backing.compositeOver(Color.White)
            val black = colors.backing.compositeOver(Color.Black)
            assertTrue(white.red - black.red >= .69f)
            assertTrue(white.green - black.green >= .69f)
            assertTrue(white.blue - black.blue >= .69f)
        }
        assertTrue(BarColors.light.center.compositeOver(BarColors.light.backing).alpha < .45f)
        assertTrue(BarColors.dark.center.compositeOver(BarColors.dark.backing).alpha < .60f)
    }

    @Test fun glyphEdgesRetainContrastEvenWithoutCompositorBlur() {
        for (colors in listOf(BarColors.light, BarColors.dark)) {
            assertEquals(1f, colors.ink.alpha)
            // Includes samples from the light and dark third rows of the AppKit reference.
            for (background in listOf(Color.White, Color.Black, Color(0xFFB1A9D4),
                Color(0xFFE3B8C9), Color(0xFFFEE1AC), Color(0xFF264062), Color(0xFF404D62))) {
                val plate = colors.center.compositeOver(colors.backing.compositeOver(background))
                for (overlay in listOf(Color.Transparent, colors.selection, BarColors.action)) {
                    val feather = colors.feather.compositeOver(overlay.compositeOver(plate))
                    val surface = colors.outline.compositeOver(feather).luminance()
                    val text = colors.ink.luminance()
                    val ratio = (maxOf(text, surface) + .05f) / (minOf(text, surface) + .05f)
                    assertTrue("Text contrast $ratio", ratio >= 4.5f)
                }
            }
        }
    }

    @Test fun onlyTheMainMenuTimesOutAndTheDialCannotDismissAnyMenu() {
        assertEquals(Menu.FACE, Menu.onLaunch("STARS"))
        assertEquals(Menu.MAIN, Menu.onLaunch(null))
        for (face in Face.entries) assertEquals(Menu.MAIN, Menu.onLaunch(face.name))
        assertEquals(listOf(Menu.HIDDEN), Menu.entries.filter { it.clockOpensControls })
        assertEquals(listOf(Menu.MAIN), Menu.entries.filter { it.autoHide })
    }

    @Test fun clockMatchesThreeAppKitCapsules() = with(BarLayout) {
        val height = hit + 2 * inset
        val actual = listOf(2 * mode(false), 2 * setting(false), close(false))
        // Third row in design/mac-material/Reference.m, measured in points.
        val native = listOf(256, 240, 116)
        for (i in actual.indices) {
            assertTrue(abs((actual[i] + 2 * inset) / height.toFloat() - native[i] / 64f) < .025f)
        }
        assertTrue(abs(inset / height.toFloat() - 8 / 64f) < .01f)
    }

    @Test fun everyMenuFitsAtMinimumSize() = with(BarLayout) {
        val menus = listOf(
            listOf(2 * mode(false), 2 * setting(false), close(false)),
            listOf(2 * mode(true), play + reset, 2 * setting(true) + close(true)),
            listOf(command, face * Face.entries.size, command),
            listOf(command, size * 4, command),
            listOf(command, size * 4, hint + command)
        )
        for (groups in menus) {
            val total = groups.sum() + groups.size * 2 * inset + (groups.size - 1) * gap + 2 * margin
            assertTrue("Width $total dp", total <= host)
        }
        assertTrue(host <= 990 - 2 * 12)
        assertTrue(hit >= 64)
    }
}
