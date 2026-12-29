package app.takeyourmeds

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The theme half of the edge-to-edge window, which stands in for `enableEdgeToEdge()`: `themes.xml`
 * says why that call is not made.
 *
 * **What it deliberately does not assert**: that no source file calls `enableEdgeToEdge()` again.
 * That would mean reading `src/main/java` off disk, and Gradle cannot see a `File(...)` opened in a
 * test body — only `src/main/res` and `translations/` are registered as test inputs
 * (`app/build.gradle.kts`), so a source-reading assertion would go stale silently and report the
 * previous run's verdict. A check that passes because it did not run is worse than no check.
 * `scripts/edge-to-edge.py` is what covers the window on a real device.
 */
class SystemBarsTest {
    @Test
    fun `the theme draws its own system bars and leaves them transparent`() {
        val themes = File("src/main/res/values/themes.xml").readText()

        assertTrue(
            "Theme.App must set windowDrawsSystemBarBackgrounds — without it the two colours " +
                "below are ignored and the app is not edge-to-edge at all.",
            themes.contains("""<item name="android:windowDrawsSystemBarBackgrounds">true</item>"""),
        )
        for (bar in listOf("statusBarColor", "navigationBarColor")) {
            assertTrue(
                "Theme.App must set android:$bar to transparent, or the content is not seen under it.",
                themes.contains("""<item name="android:$bar">@android:color/transparent</item>"""),
            )
        }
    }
}
