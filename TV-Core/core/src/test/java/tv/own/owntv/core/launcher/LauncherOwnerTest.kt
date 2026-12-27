package tv.own.owntv.core.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.own.owntv.core.database.entity.ProfileEntity

class LauncherOwnerTest {
    private fun profile(id: Long, pinHash: String? = null) =
        ProfileEntity(id = id, name = "p$id", avatarColor = 0, pinHash = pinHash)

    @Test
    fun `the oldest unlocked profile owns the launcher rows`() {
        assertEquals(2L, launcherOwner(listOf(profile(3L), profile(1L, pinHash = "locked"), profile(2L)))?.id)
    }

    @Test
    fun `no profile owns the rows when all are locked or none exist`() {
        assertNull(launcherOwner(listOf(profile(1L, pinHash = "locked"))))
        assertNull(launcherOwner(emptyList()))
    }
}
