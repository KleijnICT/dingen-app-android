package app.dingen.android.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Enter ends a title or checklist item; a pasted line break does not. */
class TypedEnterTest {
    @Test
    fun enterAtTheEndOrInTheMiddle() {
        assertTrue(typedEnter("Buy milk", "Buy milk\n"))
        assertTrue(typedEnter("Buy milk", "Buy\n milk"))
    }

    @Test
    fun aPasteIsNotEnter() {
        assertFalse(typedEnter("Buy", "Buy milk\nand bread"))
        assertFalse(typedEnter("", "line one\nline two"))
        assertFalse(typedEnter("Buy", "Buy\n\n"))
        assertFalse(typedEnter("Buy milk", "Buy milk"))
    }
}
