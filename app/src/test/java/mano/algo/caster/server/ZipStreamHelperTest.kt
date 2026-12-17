package mano.algo.caster.server

import org.junit.Assert.assertEquals
import org.junit.Test

class ZipStreamHelperTest {
    @Test
    fun parseIdListFiltersInvalidAndDeduplicates() {
        val parsed = ZipStreamHelper.parseIdList("10, 20, -5, abc, 20, 30", maxCount = 5)
        assertEquals(listOf(10L, 20L, 30L), parsed)
    }

    @Test
    fun deduplicateEntryNameSanitizesAndNumbersCollisions() {
        val used = HashSet<String>()
        assertEquals("clip.mp4", ZipStreamHelper.deduplicateEntryName("../dir/clip.mp4", used))
        assertEquals("CLIP (1).mp4", ZipStreamHelper.deduplicateEntryName("CLIP.mp4", used))
        assertEquals("clip (2).mp4", ZipStreamHelper.deduplicateEntryName("clip.mp4", used))
        assertEquals("a_b_c.jpg", ZipStreamHelper.deduplicateEntryName("a:b*c.jpg", used))
    }
}
