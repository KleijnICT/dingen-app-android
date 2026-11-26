package app.dingen.android

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Every English string has a Dutch one, and the other way round. */
class StringsTest {
    private val names = Regex("""<(string|plurals) name="([^"]+)"""")

    private fun keys(folder: String): Set<String> =
        names.findAll(File("src/main/res/$folder/strings.xml").readText()).map { it.groupValues[2] }.toSet()

    @Test
    fun dutchCoversEnglish() {
        // The name of the app is not translated.
        assertEquals(keys("values") - "app_name", keys("values-nl"))
    }

    @Test
    fun placeholdersMatch() {
        val placeholder = Regex("""%\d+\$[sd]""")
        fun byKey(folder: String): Map<String, Set<String>> {
            val text = File("src/main/res/$folder/strings.xml").readText()
            return Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""").findAll(text)
                .associate { it.groupValues[1] to placeholder.findAll(it.groupValues[2]).map { m -> m.value }.toSet() }
        }
        val english = byKey("values")
        val dutch = byKey("values-nl")
        for ((key, expected) in english) {
            dutch[key]?.let { assertEquals("placeholders of $key", expected, it) }
        }
    }
}
