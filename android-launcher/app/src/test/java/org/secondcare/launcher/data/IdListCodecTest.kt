package org.secondcare.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class IdListCodecTest {

    @Test
    fun `round trip keeps the order`() {
        val ids = listOf("b", "a", "c")

        assertEquals(ids, IdListCodec.decode(IdListCodec.encode(ids)))
    }

    @Test
    fun `missing or blank preference means an empty list`() {
        assertEquals(emptyList<String>(), IdListCodec.decode(null))
        assertEquals(emptyList<String>(), IdListCodec.decode(""))
        assertEquals(emptyList<String>(), IdListCodec.decode("   "))
    }

    @Test
    fun `a corrupted preference never crashes the home`() {
        assertEquals(emptyList<String>(), IdListCodec.decode("not json"))
        assertEquals(emptyList<String>(), IdListCodec.decode("""{"id":"a"}"""))
    }

    @Test
    fun `blank and duplicate ids are removed`() {
        val encoded = IdListCodec.encode(listOf(" a ", "", "a", "b"))

        assertEquals(listOf("a", "b"), IdListCodec.decode(encoded))
    }

    @Test
    fun `an empty list is encoded as an empty json array`() {
        assertEquals("[]", IdListCodec.encode(emptyList()))
        assertEquals(emptyList<String>(), IdListCodec.decode("[]"))
    }
}
