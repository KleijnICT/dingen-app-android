package app.dingen.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The comparison the conformance runner relies on must tell values apart. */
class JsonEqualsTest {
    private fun eq(a: String, b: String) = jsonEquals(parseJson(a), parseJson(b))

    @Test
    fun `objects ignore key order, arrays do not`() {
        assertTrue(eq("""{"a":1,"b":[1,2]}""", """{"b":[1,2],"a":1}"""))
        assertFalse(eq("""[1,2]""", """[2,1]"""))
        assertFalse(eq("""{"a":1}""", """{"a":1,"b":null}"""))
    }

    @Test
    fun `values of different kinds differ`() {
        assertFalse(eq("\"1\"", "1"))
        assertFalse(eq("null", "false"))
        assertFalse(eq("\"a\"", "\"b\""))
        assertFalse(eq("true", "false"))
        assertTrue(eq("1.0", "1"))
        assertFalse(eq("0.5", "0.3333333333333333"))
        assertTrue(jsonEquals(null, parseJson("null")))
    }
}
