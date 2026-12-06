package no.item.xp.codegen.render

/**
 * Changes the double-quoted string literals in [content] to single-quoted ones if [singleQuote] is true. Comments are
 * kept as they are. [content] is generated code, where every string literal is written with [stringLiteral].
 */
fun applyOutputOptions(
  content: String,
  singleQuote: Boolean,
): String = if (singleQuote) toSingleQuotes(content) else content

private fun toSingleQuotes(content: String): String {
  val out = StringBuilder(content.length)
  var i = 0

  while (i < content.length) {
    when {
      content.startsWith("/*", i) -> {
        val end = content.indexOf("*/", i + 2).let { if (it < 0) content.length else it + 2 }
        out.append(content, i, end)
        i = end
      }

      content.startsWith("//", i) -> {
        val end = content.indexOf('\n', i).let { if (it < 0) content.length else it }
        out.append(content, i, end)
        i = end
      }

      content[i] == '"' -> {
        out.append('\'')
        i++
        while (i < content.length && content[i] != '"') {
          when {
            content[i] == '\\' && i + 1 < content.length -> {
              // An escaped double quote doesn't need the backslash in a single-quoted literal
              if (content[i + 1] != '"') out.append('\\')
              out.append(content[i + 1])
              i += 2
            }

            content[i] == '\'' -> {
              out.append("\\'")
              i++
            }

            else -> {
              out.append(content[i])
              i++
            }
          }
        }
        out.append('\'')
        i++
      }

      else -> {
        out.append(content[i])
        i++
      }
    }
  }

  return out.toString()
}
