package dev.stuntloc.ui.components

import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MachinedKeyTest {
    @Test
    fun `start stands up and stop is latched in, so the two differ without colour`() {
        assertTrue(keyTravel(KeyLook.Action, false) > 5f)
        assertTrue(keyTravel(KeyLook.Stop, false) < 0f)
        assertTrue(keyTravel(KeyLook.Off, false) in 1f..4f)
        assertNotEquals(keyAccent(KeyLook.Action), keyAccent(KeyLook.Stop))
    }

    @Test
    fun `every key that can be pressed goes down and lights up under the finger`() {
        for (look in KeyLook.entries - KeyLook.Off) {
            assertTrue(keyTravel(look, true) < keyTravel(look, false), "$look")
            assertTrue(keyLight(look, true) > keyLight(look, false), "$look")
        }
    }

    @Test
    fun `a key that cannot be pressed is dark and does not move`() {
        assertEquals(0f, keyLight(KeyLook.Off, true))
        assertEquals(keyTravel(KeyLook.Off, false), keyTravel(KeyLook.Off, true))
    }

    /** The label is moved by the app, the cap by the shader: both must use the same lean, and every uniform must be set. */
    @Test
    fun `shader and app agree`() {
        val shader = File("src/main/res/raw/key.agsl").readText()
        val app = File("src/main/kotlin/dev/stuntloc/ui/components/MachinedKey.kt").readText()
        val lean = Regex("""LEAN = ([\d.]+)""")
        assertEquals(lean.find(app)!!.groupValues[1], lean.find(shader)!!.groupValues[1])
        val declared = Regex("""uniform \w+ (\w+);""").findAll(shader).map { it.groupValues[1] }.toSet()
        val set = Regex("""setFloatUniform\("(\w+)"""").findAll(app).map { it.groupValues[1] }.toSet()
        assertEquals(declared, set)
    }
}
