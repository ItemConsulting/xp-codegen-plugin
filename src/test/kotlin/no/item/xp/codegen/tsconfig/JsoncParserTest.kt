package no.item.xp.codegen.tsconfig

import arrow.core.getOrElse
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.fail

class JsoncParserTest {
  @Test
  fun `parse values with their positions`() {
    val text = """{"a": [1, "x", true, null], "b": {}}"""
    val root = parse(text) as JsonObject

    assertEquals(0, root.start)
    assertEquals(text.length, root.end)
    val array = root["a"] as JsonArray
    assertEquals("[1, \"x\", true, null]", text.substring(array.start, array.end))
    assertEquals(listOf("1", "\"x\"", "true", "null"), array.elements.map { text.substring(it.start, it.end) })
    assertEquals("x", (array.elements[1] as JsonString).value)
    assertEquals(emptyList(), (root["b"] as JsonObject).members)
  }

  @Test
  fun `ignore comments in every position`() {
    val text =
      """
      // first
      /* block */ { // after brace
        /* before key */ "a" /* before colon */ : /* before value */ [ // after bracket
          "x" /* after value */ , // after comma
          /* before element */ "y"
          // before end
        ] /* after array */
      } // after document
      /* end */
      """.trimIndent()

    val root = parse(text) as JsonObject
    val array = root["a"] as JsonArray

    assertEquals(listOf("x", "y"), array.elements.map { (it as JsonString).value })
  }

  @Test
  fun `read escapes in keys and strings`() {
    val root = parse("""{"a\"b": "c\\d\/\n\t\u00e6"}""") as JsonObject

    assertEquals(
      "a\"b",
      root.members
        .single()
        .key.value,
    )
    assertEquals("c\\d/\n\tæ", (root.members.single().value as JsonString).value)
  }

  @Test
  fun `record trailing commas`() {
    val text = """{"a": [1, 2,], "b": [3],}"""
    val root = parse(text) as JsonObject

    assertEquals(text.indexOf("2,") + 2, (root["a"] as JsonArray).trailingCommaEnd)
    assertNull((root["b"] as JsonArray).trailingCommaEnd)
    assertEquals(text.length - 1, root.trailingCommaEnd)
  }

  @Test
  fun `parse empty containers`() {
    val root = parse("{ \"a\": [ ], \"b\": { /* empty */ } }") as JsonObject

    assertEquals(emptyList(), (root["a"] as JsonArray).elements)
    assertEquals(emptyList(), (root["b"] as JsonObject).members)
  }

  @Test
  fun `use the last value of a duplicate key`() {
    val root = parse("""{"a": 1, "a": "second"}""") as JsonObject

    assertEquals("second", (root["a"] as JsonString).value)
  }

  @Test
  fun `skip a byte order mark`() {
    assertIs<JsonObject>(parse("\uFEFF{}"))
  }

  @Test
  fun `report syntax errors with their position`() {
    assertEquals(JsoncParseError("Expected ',' or '}'", 2, 10), parseError("{\n  \"a\": 1 \"b\": 2\n}"))
    assertEquals("Unterminated comment", parseError("{} /* end").message)
    assertEquals("Unterminated string", parseError("{\"a").message)
    assertEquals("Unexpected end of the document", parseError("{\"a\": [1,").message)
    assertEquals("Unexpected character ','", parseError("[1,,2]").message)
    assertEquals("Unexpected character ','", parseError("[,]").message)
    assertEquals("Expected a property name in double quotes", parseError("{a: 1}").message)
    assertEquals("Expected a property name in double quotes", parseError("{,}").message)
    assertEquals("Unexpected character 'x' after the end of the document", parseError("{} x").message)
    assertEquals("Invalid escape '\\x' in string", parseError("\"\\x\"").message)
    assertEquals("Control character in string", parseError("\"a\nb\"").message)
    assertEquals("Unexpected character 'T'", parseError("True").message)
    assertEquals("Unexpected end of the document", parseError("").message)
  }

  private fun parse(text: String): JsonValue = parseJsonc(text).getOrElse { fail("Can't parse: $it") }

  private fun parseError(text: String): JsoncParseError = parseJsonc(text).fold({ it }, { fail("Parsed: $it") })
}
