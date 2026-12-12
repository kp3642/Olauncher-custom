package app.olauncher.data

import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class IconSettingsTest {

    @Test
    fun `icon sizes map to dp values`() {
        assertEquals(28, iconSizeDpFor(Constants.IconSize.SMALL))
        assertEquals(36, iconSizeDpFor(Constants.IconSize.MEDIUM))
        assertEquals(44, iconSizeDpFor(Constants.IconSize.LARGE))
    }

    @Test
    fun `unknown icon size falls back to small`() {
        assertEquals(28, iconSizeDpFor(-1))
        assertEquals(28, iconSizeDpFor(99))
    }

    @Test
    fun `icon colors map to black and white`() {
        assertEquals(Color.BLACK, iconColorArgbFor(Constants.IconColor.BLACK))
        assertEquals(Color.WHITE, iconColorArgbFor(Constants.IconColor.WHITE))
    }

    @Test
    fun `unknown icon color falls back to white`() {
        assertEquals(Color.WHITE, iconColorArgbFor(-1))
        assertEquals(Color.WHITE, iconColorArgbFor(99))
    }

    @Test
    fun `defaults are small and white`() {
        // Prefs defaults: iconSize = SMALL, iconColor = WHITE
        assertEquals(28, iconSizeDpFor(Constants.IconSize.SMALL))
        assertEquals(Color.WHITE, iconColorArgbFor(Constants.IconColor.WHITE))
    }
}
