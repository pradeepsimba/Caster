package mano.algo.caster.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadLayoutTest {

    @Test
    fun theBuiltInLayoutHasEveryControlOnTheScreen() {
        val l = GamepadLayout.builtIn()
        assertEquals("Default", l.name)
        assertEquals(GamepadControl.entries.size, l.items.size)
        assertEquals(GamepadControl.entries.toSet(), l.items.map { it.control }.toSet())
        assertEquals(l.items.size, l.items.map { it.id }.toSet().size)
        l.items.forEach {
            assertTrue("${it.control} x", it.x in 0f..1f)
            assertTrue("${it.control} y", it.y in 0f..1f)
            assertTrue("${it.control} size", it.size in GamepadLayout.MIN_SIZE..GamepadLayout.MAX_SIZE)
        }
    }

    @Test
    fun everyButtonHasItsOwnBitAndSticksHaveNone() {
        val bits = GamepadControl.entries.filter { !it.stick }.map { it.bit }
        assertEquals(bits.size, bits.toSet().size)
        bits.forEach { assertTrue(it != 0 && it and GamepadState.ALL_BUTTONS == it) }
        assertEquals(2, GamepadControl.entries.count { it.stick })
        assertTrue(GamepadControl.RIGHT_STICK.right)
        assertFalse(GamepadControl.LEFT_STICK.right)
    }

    @Test
    fun controlsCanBeAddedMovedResizedAndRemoved() {
        var l = GamepadLayout("Racing")
        l = l.add(GamepadControl.CROSS).add(GamepadControl.LEFT_STICK)
        assertEquals(2, l.items.size)
        assertEquals(2, l.items.map { it.id }.toSet().size)
        val id = l.items[0].id

        l = l.move(id, 0.2f, -0.1f)
        assertEquals(0.7f, l.items[0].x, 1e-6f)
        assertEquals(0.4f, l.items[0].y, 1e-6f)
        l = l.move(id, 5f, -5f) // stays on the screen
        assertEquals(1f, l.items[0].x, 0f)
        assertEquals(0f, l.items[0].y, 0f)

        l = l.resize(id, 5f)
        assertEquals(GamepadLayout.MAX_SIZE, l.items[0].size, 0f)
        l = l.resize(id, -5f)
        assertEquals(GamepadLayout.MIN_SIZE, l.items[0].size, 0f)

        l = l.remove(id)
        assertEquals(listOf(GamepadControl.LEFT_STICK), l.items.map { it.control })
        // an id that does not exist changes nothing
        assertEquals(l, l.move(999, 0.1f, 0.1f).resize(999, 0.1f).remove(999))
        // the id of a removed control is not reused for a control that is still there
        assertTrue(l.add(GamepadControl.L1).items.map { it.id }.toSet().size == 2)
    }

    @Test
    fun aLayoutSurvivesSavingAndLoading() {
        val l = GamepadLayout("Mario Kart").add(GamepadControl.R2, 0.9f, 0.2f).add(GamepadControl.RIGHT_STICK, 0.3f, 0.7f)
        val book = GamepadLayoutBook().create("Zelda", GamepadLayout.builtIn()).with(l).use("Mario Kart")
        val back = GamepadLayoutBook.fromJson(book.toJson())
        assertEquals(book.layouts.map { it.name }, back.layouts.map { it.name })
        assertEquals("Mario Kart", back.active)
        val read = back.layouts.first { it.name == "Mario Kart" }
        assertEquals(2, read.items.size)
        assertEquals(GamepadControl.R2, read.items[0].control)
        assertEquals(0.9f, read.items[0].x, 1e-6f)
        assertEquals(GamepadControl.entries.size, back.layouts.first { it.name == "Zelda" }.items.size)
    }

    @Test
    fun badSavedDataGivesAnEmptyBookNotACrash() {
        assertEquals(GamepadLayoutBook(), GamepadLayoutBook.fromJson(null))
        assertEquals(GamepadLayoutBook(), GamepadLayoutBook.fromJson(""))
        assertEquals(GamepadLayoutBook(), GamepadLayoutBook.fromJson("{not json"))
        assertEquals(GamepadLayoutBook(), GamepadLayoutBook.fromJson("[1,2]"))

        val odd = """{"active":"A","layouts":[
            {"name":"A","items":[{"id":1,"c":"CROSS","x":2.5,"y":-3,"s":9},{"id":2,"c":"NOPE","x":0.5,"y":0.5,"s":0.2},{"id":3,"c":"L1"}]},
            {"name":"  ","items":[]},
            {"name":"Default","items":[]},
            {"name":"a","items":[]},
            "junk"]}"""
        val book = GamepadLayoutBook.fromJson(odd)
        assertEquals(listOf("A"), book.layouts.map { it.name }) // blank, built-in name and duplicates (ignoring case) dropped
        val item = book.layouts[0].items.single() // the unknown control and the one without numbers are skipped
        assertEquals(1f, item.x, 0f)
        assertEquals(0f, item.y, 0f)
        assertEquals(GamepadLayout.MAX_SIZE, item.size, 0f)
    }

    @Test
    fun theBuiltInLayoutCannotBeChangedOrDeleted() {
        val book = GamepadLayoutBook()
        assertEquals(book, book.with(GamepadLayout("Default").add(GamepadControl.UP)))
        assertEquals(book, book.delete("Default"))
        assertEquals("Default", book.current().name)
        assertEquals(1, book.all().size)
    }

    @Test
    fun layoutsAreCreatedCopiedChosenAndDeleted() {
        var book = GamepadLayoutBook()
        book = book.create("  Forza  ")
        assertEquals("Forza", book.active)
        assertTrue(book.current().items.isEmpty())

        book = book.create("forza", GamepadLayout.builtIn()) // the same name again gets a number
        assertEquals("forza 2", book.active)
        assertEquals(GamepadControl.entries.size, book.current().items.size)

        book = book.create("Default") // the built-in name is taken too
        assertEquals("Default 2", book.active)

        book = book.use("Forza")
        assertEquals("Forza", book.current().name)
        assertEquals("Forza", book.use("no such layout").active)

        book = book.delete("Forza") // deleting the one in use goes back to the built-in one
        assertEquals("Default", book.active)
        assertEquals(listOf("forza 2", "Default 2"), book.layouts.map { it.name })

        assertEquals(book, book.create("   ")) // a blank name creates nothing
    }

    @Test
    fun namesAreCleaned() {
        assertEquals("a b", GamepadLayout.cleanName("a\nb"))
        assertEquals("x".repeat(GamepadLayout.MAX_NAME), GamepadLayout.cleanName("x".repeat(100)))
        assertNull(GamepadLayout.cleanName(" \n\t "))
        assertEquals("Zelda 3", GamepadLayout.uniqueName("Zelda", listOf("zelda", "Zelda 2")))
        assertEquals("Zelda", GamepadLayout.uniqueName("Zelda", listOf("Mario")))
    }

    @Test
    fun noControlOfTheBuiltInLayoutCoversAnotherOnCommonScreens() {
        for ((w, h) in listOf(1920f to 1080f, 2520f to 1080f, 2400f to 1080f, 1280f to 720f)) {
            val unit = minOf(w, h)
            fun rect(i: LayoutItem): FloatArray {
                val cw = i.size * unit * (if (i.control.wide) 1.45f else 1f)
                val ch = i.size * unit * (if (i.control.wide) 0.77f else 1f)
                return floatArrayOf(i.x * w - cw / 2, i.y * h - ch / 2, i.x * w + cw / 2, i.y * h + ch / 2)
            }
            val items = GamepadLayout.builtIn().items
            for (a in items) for (b in items) {
                if (a.id >= b.id) continue
                val ra = rect(a)
                val rb = rect(b)
                val overlapX = minOf(ra[2], rb[2]) - maxOf(ra[0], rb[0])
                val overlapY = minOf(ra[3], rb[3]) - maxOf(ra[1], rb[1])
                // a stick is round: its bounding box corners are empty, so sticks only need to clear the buttons' boxes by the circle
                val overlaps = overlapX > 2f && overlapY > 2f
                if (a.control.stick || b.control.stick) {
                    val s = if (a.control.stick) a else b
                    val o = if (a.control.stick) b else a
                    val ro = rect(o)
                    val cx = s.x * w
                    val cy = s.y * h
                    val nearestX = cx.coerceIn(ro[0], ro[2])
                    val nearestY = cy.coerceIn(ro[1], ro[3])
                    val dist = Math.hypot((cx - nearestX).toDouble(), (cy - nearestY).toDouble())
                    assertTrue("${a.control} and ${b.control} overlap on ${w}x$h", dist >= s.size * unit / 2 - 2)
                } else {
                    assertTrue("${a.control} and ${b.control} overlap on ${w}x$h", !overlaps)
                }
            }
            for (i in items) {
                assertTrue(i.x in 0f..1f && i.y in 0f..1f)
                assertTrue("${i.control} falls off the bottom on ${w}x$h", rect(i)[3] <= h + 1f)
            }
        }
    }
}
