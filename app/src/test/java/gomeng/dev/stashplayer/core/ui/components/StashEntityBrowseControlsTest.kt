package gomeng.dev.stashplayer.core.ui.components

import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.ui.i18n.stashString
import org.junit.Assert.assertEquals
import org.junit.Test

class StashEntityBrowseControlsTest {
    @Test
    fun filterLabelOmitsZeroAndAppendsActiveCount() {
        val base = stashString(R.string.auto_kr_0092)
        assertEquals(base, stashBrowseFilterLabel(0))
        assertEquals(base, stashBrowseFilterLabel(-1))
        assertEquals("$base (2)", stashBrowseFilterLabel(2))
    }
}
