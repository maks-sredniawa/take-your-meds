package app.takeyourmeds.ui.setup

import app.takeyourmeds.work.PhoneLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupViewModelTest {
    private val limited = PhoneLimits(autostartScreen = true, backgroundRestricted = false, batteryExempt = false)

    @Test
    fun `the battery state is what the last resume read`() {
        val setup = SetupViewModel(limited)
        assertTrue(setup.state.value.limits.limitedByBattery)

        setup.reread(limited.copy(batteryExempt = true))

        assertFalse(setup.state.value.limits.limitedByBattery)
    }

    @Test
    fun `a hand-off that opened nothing is said under its own row until one opens`() {
        val setup = SetupViewModel(limited)

        setup.handedOff(SetupRow.Autostart, opened = false)
        assertEquals(SetupRow.Autostart, setup.state.value.failed)

        setup.handedOff(SetupRow.Battery, opened = true)
        assertEquals(null, setup.state.value.failed)
    }
}
