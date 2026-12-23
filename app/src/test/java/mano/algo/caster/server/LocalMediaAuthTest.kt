package mano.algo.caster.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalMediaAuthTest {
    private val known = setOf("new")

    @Test fun anOldCookieDoesNotBeatTheNewPassInTheAddress() {
        assertEquals("new", LocalMediaAuth.pickToken(null, "new", "old") { it in known })
    }

    @Test fun theCookieIsUsedWhenTheAddressHasNoPass() {
        assertEquals("new", LocalMediaAuth.pickToken(null, null, "new") { it in known })
    }

    @Test fun anUnknownPassStaysUnknown() {
        assertEquals("zzz", LocalMediaAuth.pickToken(null, "zzz", "old") { it in known })
        assertNull(LocalMediaAuth.pickToken(null, null, null) { it in known })
    }
}
