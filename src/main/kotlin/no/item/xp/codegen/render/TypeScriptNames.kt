package no.item.xp.codegen.render

import java.util.Locale

/**
 * Returns a TypeScript type name based on the name of a descriptor. E.g. "my-content-type" becomes "MyContentType".
 * Leading underscores are kept, and the letter after them is upper-cased, so "_my-fragment" becomes "_MyFragment".
 */
fun getTypeName(name: String): String {
  if (name.firstOrNull()?.isDigit() == true) {
    return getTypeName("_$name")
  }

  val baseName = name.split(".")[0]
  val prefix = baseName.takeWhile { it == '_' }

  return prefix +
    baseName
      .drop(prefix.length)
      .split("-")
      .joinToString("") { part -> part.replaceFirstChar { it.titlecase(Locale.ROOT) } }
}

private val IDENTIFIER = Regex("^[A-Za-z_$][A-Za-z0-9_$]*$")

/**
 * Returns [name] as a property name: as it is if it is a valid identifier, otherwise as a string literal
 */
fun escapeName(name: String): String = if (IDENTIFIER.matches(name)) name else stringLiteral(name)

/**
 * Returns [value] as a double-quoted TypeScript string literal, with the characters that need it escaped. Every string
 * literal in the generated code must be written with this, so [applyOutputOptions] can change the quotes.
 */
fun stringLiteral(value: String): String =
  buildString {
    append('"')
    value.forEach { char ->
      when (char) {
        '"' -> append("\\\"")
        '\\' -> append("\\\\")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        '\t' -> append("\\t")
        else -> if (char < ' ') append("\\u%04x".format(char.code)) else append(char)
      }
    }
    append('"')
  }

/**
 * Returns a union of string literals. An empty union is "never".
 */
fun joinOptionList(optionList: List<String>): String =
  if (optionList.isEmpty()) {
    "never"
  } else {
    optionList.distinct().joinToString(" | ") { stringLiteral(it) }
  }

/**
 * Returns the relative import path from the directory of the file at [outputPath] to the generated form fragments.
 * The path points to the directory, so it resolves to `cms/form-fragments/index.d.ts` that exports every fragment.
 * Both paths are relative to the output directory.
 */
fun resolveFragmentsImportPath(outputPath: String): String {
  val fromDirectory = outputPath.split('/').dropLast(1)
  val fragmentsDirectory = listOf("cms", "form-fragments")
  val commonLength = fromDirectory.zip(fragmentsDirectory).takeWhile { (a, b) -> a == b }.size
  val relativePath =
    (List(fromDirectory.size - commonLength) { ".." } + fragmentsDirectory.drop(commonLength))
      .joinToString("/")

  return if (relativePath.startsWith(".")) relativePath else "./$relativePath"
}
