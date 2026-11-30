package dev.dotboard

import dev.dotboard.feedback.SoundProfile
import dev.dotboard.theme.KeyStyle
import dev.dotboard.theme.Themes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemesAndSoundsTest {
    @Test fun themeIdsAreUniqueAndResolvable() {
        val ids = Themes.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        Themes.all.forEach { assertEquals(it, Themes.byId(it.id)) }
        assertEquals(Themes.default, Themes.byId("missing"))
    }

    @Test fun requiredThemesExist() {
        val names = Themes.all.map { it.name }
        listOf("Nothing Dark", "Nothing Light", "OLED Black", "Soft Gray", "Christmas", "Tactile").forEach {
            assertTrue(it, it in names)
        }
        assertEquals(KeyStyle.RAISED, Themes.Tactile.keyStyle)
        assertTrue(Themes.Tactile.keyShadow != 0)
    }

    @Test fun oledIsTrueBlack() {
        assertEquals(0xFF000000.toInt(), Themes.OledBlack.background)
    }

    @Test fun blendEndpointsReturnInputs() {
        assertEquals(Themes.NothingDark, Themes.blend(Themes.NothingDark, Themes.NothingLight, 0f))
        assertEquals(Themes.NothingLight, Themes.blend(Themes.NothingDark, Themes.NothingLight, 1f))
    }

    @Test fun soundProfilesAreUniqueWithSafeGain() {
        val ids = SoundProfile.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        SoundProfile.entries.forEach {
            assertEquals(it, SoundProfile.fromId(it.id))
            assertTrue(it.gain > 0f && it.gain <= 1f)
        }
        assertEquals(SoundProfile.DEFAULT, SoundProfile.fromId(null))
    }
}
