// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.popup

import org.junit.Assert.assertEquals
import org.junit.Test

class TuckedTest {
    @Test
    fun `what is tucked in comes back in its order`() {
        val tucked = mapOf("a/b" to listOf("c/d", "e/f"), "g/h#10" to listOf("a/b"))
        assertEquals(tucked, Tucked.decode(Tucked.encode(tucked)))
    }

    @Test
    fun `an app with nothing inside is not kept, and nonsense is nothing`() {
        assertEquals(emptyMap<String, List<String>>(), Tucked.decode(Tucked.encode(mapOf("a" to emptyList()))))
        assertEquals(emptyMap<String, List<String>>(), Tucked.decode("{oops"))
        assertEquals(emptyMap<String, List<String>>(), Tucked.decode(null))
    }
}
