package app.mellowclock

import app.mellowclock.ui.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** The theme setting; iOS's ThemeStoreTests checks the same keys. */
class AppThemeTest {
    @Test fun `no saved theme gives Still water`() = assertEquals(AppTheme.STILL_WATER, AppTheme.fromKey(null))

    @Test fun `saved keys match iOS`() {
        assertEquals(AppTheme.MOONLIT_NIGHT, AppTheme.fromKey("moonlitNight"))
        assertEquals(
            listOf("stillWater", "forestMorning", "openSea", "duskChimes", "cherryBlossom", "northernLights", "mountainMist", "moonlitNight"),
            AppTheme.entries.map { it.key },
        )
    }

    @Test fun `an unknown saved theme falls back to Still water`() = assertEquals(AppTheme.STILL_WATER, AppTheme.fromKey("desertDunes"))

    @Test fun `one theme is made for each bundled sound`() =
        assertEquals(listOf("birds", "chimes", "ocean", "water"), AppTheme.entries.mapNotNull { it.soundId }.sorted())
}
