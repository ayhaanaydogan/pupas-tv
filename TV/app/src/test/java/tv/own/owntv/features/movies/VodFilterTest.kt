package tv.own.owntv.features.movies

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.own.owntv.features.shell.components.VodFilter

class VodFilterTest {
    @Test fun emptyFilterIsInactive() = assertFalse(VodFilter().active)

    @Test fun yearOrRatingActivates() {
        assertTrue(VodFilter(minYear = 2020).active)
        assertTrue(VodFilter(minRating = 7.0).active)
        assertTrue(VodFilter(2010, 6.0).active)
    }
}
