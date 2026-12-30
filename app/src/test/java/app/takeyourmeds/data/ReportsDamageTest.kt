package app.takeyourmeds.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportsDamageTest {
    @Test
    fun `a finding about the file's contents is damage`() {
        assertTrue(reportsDamage("*** in database main ***\nTree 2 page 2: btreeInitPage() returns error code 11"))
        assertTrue(reportsDamage("*** in database main ***\nPage 3 is never used"))
        assertTrue(reportsDamage("*** in database main ***\nPage 2: unable to get the page. error code=11"))
        assertTrue(reportsDamage("*** in database main ***\nPage 2: unable to get the page. error code=779"))
    }

    @Test
    fun `a page that could not be read is not damage`() {
        assertFalse(reportsDamage("*** in database main ***\nPage 2: unable to get the page. error code=266"))
        assertFalse(reportsDamage("*** in database main ***\nPage 2: failed to get page 7"))
        assertFalse(reportsDamage("*** in database main ***\nTree 3 page 4: Failed to read ptrmap key=4"))
        assertFalse(reportsDamage(""))
    }
}
