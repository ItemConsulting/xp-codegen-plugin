package no.item.xp.codegen.render

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class OutputOptionsTest {
  @Test
  fun `keep double quotes by default`() {
    val content = "size?: \"small\";\n"

    assertEquals(content, applyOutputOptions(content, singleQuote = false))
  }

  @Test
  fun `use single quotes in string literals`() {
    assertEquals(
      "export type A = import('./a').A;\nsize?: 'small' | 'large';\n",
      applyOutputOptions("export type A = import(\"./a\").A;\nsize?: \"small\" | \"large\";\n", singleQuote = true),
    )
  }

  @Test
  fun `escape single quotes and unescape double quotes`() {
    val content = "value?: ${joinOptionList(listOf("don't", "say \"hi\"", "a\\b"))};"

    assertEquals("value?: 'don\\'t' | 'say \"hi\"' | 'a\\\\b';", applyOutputOptions(content, singleQuote = true))
  }

  @Test
  fun `keep quotes in comments`() {
    val content = "/**\n * Say \"hi\", don't\n */\n// \"line\"\nvalue?: \"/* not a comment */\";\n"

    assertEquals(
      "/**\n * Say \"hi\", don't\n */\n// \"line\"\nvalue?: '/* not a comment */';\n",
      applyOutputOptions(content, singleQuote = true),
    )
  }
}
