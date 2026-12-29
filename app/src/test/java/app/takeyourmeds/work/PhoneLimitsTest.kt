package app.takeyourmeds.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** `docs/phase-2.md` §5's table: which rows the setup screen shows, and whether there is a screen at all. */
class PhoneLimitsTest {
    private fun limits(
        autostart: Boolean = false,
        restricted: Boolean = false,
        exempt: Boolean = false,
    ) = PhoneLimits(autostartScreen = autostart, backgroundRestricted = restricted, batteryExempt = exempt)

    @Test
    fun `a stock phone needs neither row, exempt or not`() {
        assertFalse(limits().needsSetup)
        assertFalse(limits(exempt = true).needsSetup)
    }

    @Test
    fun `a Restricted stock phone needs the battery row only`() {
        val limits = limits(restricted = true)

        assertEquals(false to true, limits.showsAutostart to limits.showsBattery)
        assertTrue(limits.needsSetup)
    }

    @Test
    fun `a phone with the autostart screen needs both rows, whatever its battery state`() {
        for (restricted in listOf(true, false)) {
            for (exempt in listOf(true, false)) {
                val limits = limits(autostart = true, restricted = restricted, exempt = exempt)
                assertEquals(true to true, limits.showsAutostart to limits.showsBattery)
            }
        }
    }

    @Test
    fun `only an exempt app that is not Restricted is said not to be limited`() {
        assertFalse(limits(exempt = true).limitedByBattery)
        assertTrue(limits(exempt = true, restricted = true).limitedByBattery)
        assertTrue(limits(exempt = false).limitedByBattery)
    }
}
