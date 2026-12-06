package no.item.xp.codegen.tsconfig

import arrow.core.Either

/**
 * A value in a JSONC document, with its position in the source text, so it can be edited without rewriting the
 * rest of the document
 */
sealed interface JsonValue {
  /**
   * The offset of the first character of the value
   */
  val start: Int

  /**
   * The offset after the last character of the value
   */
  val end: Int
}

data class JsonString(
  override val start: Int,
  override val end: Int,
  val value: String,
) : JsonValue

/**
 * A number, `true`, `false` or `null`
 */
data class JsonLiteral(
  override val start: Int,
  override val end: Int,
) : JsonValue

data class JsonArray(
  override val start: Int,
  override val end: Int,
  val elements: List<JsonValue>,
  /**
   * The offset after the comma that follows the last element, if there is one
   */
  val trailingCommaEnd: Int?,
) : JsonValue

data class JsonMember(
  val key: JsonString,
  val value: JsonValue,
)

data class JsonObject(
  override val start: Int,
  override val end: Int,
  val members: List<JsonMember>,
  /**
   * The offset after the comma that follows the last member, if there is one
   */
  val trailingCommaEnd: Int?,
) : JsonValue {
  /**
   * Returns the value of [key]. If the key is used more than once, the last one wins, like in TypeScript.
   */
  operator fun get(key: String): JsonValue? = members.lastOrNull { it.key.value == key }?.value
}

data class JsoncParseError(
  val message: String,
  val line: Int,
  val column: Int,
)

/**
 * Parses JSON with comments and trailing commas, like the "tsconfig.json" files that TypeScript reads
 */
fun parseJsonc(text: String): Either<JsoncParseError, JsonValue> =
  try {
    Either.Right(JsoncParser(text).parseDocument())
  } catch (e: JsoncException) {
    val lineStart = text.lastIndexOf('\n', e.offset - 1) + 1
    val line = text.substring(0, lineStart).count { it == '\n' } + 1
    Either.Left(JsoncParseError(e.message, line, e.offset - lineStart + 1))
  }

private class JsoncException(
  override val message: String,
  val offset: Int,
) : RuntimeException(message)

private val NUMBER = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")
private val LITERALS = listOf("true", "false", "null")

private class JsoncParser(
  private val text: String,
) {
  private var pos = 0

  fun parseDocument(): JsonValue {
    if (text.startsWith('﻿')) pos = 1
    skipTrivia()
    val value = parseValue()
    skipTrivia()
    if (pos < text.length) fail("Unexpected character '${text[pos]}' after the end of the document")
    return value
  }

  private fun parseValue(): JsonValue =
    when (val c = peek()) {
      '{' -> parseObject()
      '[' -> parseArray()
      '"' -> parseString()
      else -> if (c == '-' || c in '0'..'9') parseNumber() else parseLiteral()
    }

  private fun parseObject(): JsonObject {
    val start = pos++
    val members = mutableListOf<JsonMember>()
    var trailingCommaEnd: Int? = null
    skipTrivia()
    while (peek() != '}') {
      if (peek() != '"') fail("Expected a property name in double quotes")
      val key = parseString()
      skipTrivia()
      if (peek() != ':') fail("Expected ':' after the property name")
      pos++
      skipTrivia()
      members += JsonMember(key, parseValue())
      skipTrivia()
      trailingCommaEnd = parseSeparator('}')
    }
    pos++
    return JsonObject(start, pos, members, trailingCommaEnd)
  }

  private fun parseArray(): JsonArray {
    val start = pos++
    val elements = mutableListOf<JsonValue>()
    var trailingCommaEnd: Int? = null
    skipTrivia()
    while (peek() != ']') {
      elements += parseValue()
      skipTrivia()
      trailingCommaEnd = parseSeparator(']')
    }
    pos++
    return JsonArray(start, pos, elements, trailingCommaEnd)
  }

  /**
   * Reads the comma after an element, and returns the offset after it. Returns null if the container ends instead.
   */
  private fun parseSeparator(close: Char): Int? =
    when (peek()) {
      ',' -> {
        pos++
        val commaEnd = pos
        skipTrivia()
        commaEnd
      }

      close -> {
        null
      }

      else -> {
        fail("Expected ',' or '$close'")
      }
    }

  private fun parseString(): JsonString {
    val start = pos++
    val value = StringBuilder()
    while (true) {
      if (pos >= text.length) fail("Unterminated string", start)
      val c = text[pos++]
      when {
        c == '"' -> return JsonString(start, pos, value.toString())
        c == '\\' -> value.append(parseEscape())
        c < ' ' -> fail("Control character in string", pos - 1)
        else -> value.append(c)
      }
    }
  }

  private fun parseEscape(): Char {
    if (pos >= text.length) fail("Unterminated string")
    return when (val c = text[pos++]) {
      '"', '\\', '/' -> {
        c
      }

      'b' -> {
        '\b'
      }

      'f' -> {
        '\u000C'
      }

      'n' -> {
        '\n'
      }

      'r' -> {
        '\r'
      }

      't' -> {
        '\t'
      }

      'u' -> {
        val hex = text.substring(pos, minOf(pos + 4, text.length))
        if (hex.length != 4 || !hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
          fail("Invalid unicode escape in string")
        }
        pos += 4
        hex.toInt(16).toChar()
      }

      else -> {
        fail("Invalid escape '\\$c' in string", pos - 2)
      }
    }
  }

  private fun parseNumber(): JsonLiteral {
    val match = NUMBER.matchAt(text, pos) ?: fail("Invalid number")
    val start = pos
    pos = match.range.last + 1
    return JsonLiteral(start, pos)
  }

  private fun parseLiteral(): JsonLiteral {
    val literal =
      LITERALS.firstOrNull { text.startsWith(it, pos) && text.getOrNull(pos + it.length)?.isLetterOrDigit() != true }
        ?: fail("Unexpected character '${text[pos]}'")
    val start = pos
    pos += literal.length
    return JsonLiteral(start, pos)
  }

  /**
   * Skips whitespace and comments
   */
  private fun skipTrivia() {
    while (pos < text.length) {
      when {
        text[pos] == ' ' || text[pos] == '\t' || text[pos] == '\n' || text[pos] == '\r' -> {
          pos++
        }

        text.startsWith("//", pos) -> {
          while (pos < text.length && text[pos] != '\n') pos++
        }

        text.startsWith("/*", pos) -> {
          val commentEnd = text.indexOf("*/", pos + 2)
          if (commentEnd < 0) fail("Unterminated comment")
          pos = commentEnd + 2
        }

        else -> {
          return
        }
      }
    }
  }

  private fun peek(): Char {
    if (pos >= text.length) fail("Unexpected end of the document")
    return text[pos]
  }

  private fun fail(
    message: String,
    offset: Int = pos,
  ): Nothing = throw JsoncException(message, offset)
}
