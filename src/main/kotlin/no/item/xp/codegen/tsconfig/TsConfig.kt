package no.item.xp.codegen.tsconfig

import arrow.core.getOrElse
import java.nio.file.Path

/**
 * Entries that must be in a JSON document
 */
sealed interface Required

/**
 * An array that must contain these strings. A string is also there if one of its [alternatives] is.
 */
data class RequiredStrings(
  val values: List<String>,
  val alternatives: Map<String, List<String>> = emptyMap(),
) : Required

/**
 * A JSON value that is written as it is, e.g. `true` or `"ES2015"`. Only used in new files.
 */
data class RequiredLiteral(
  val json: String,
) : Required

/**
 * An object that must contain these members
 */
data class RequiredObject(
  val members: List<Pair<String, Required>>,
) : Required

/**
 * The entries in "tsconfig.json" that make TypeScript find the generated types, where [outputPath] is the path from
 * the directory of "tsconfig.json" to the output directory of the generated types
 */
fun tsConfigRequirements(outputPath: String): RequiredObject =
  RequiredObject(
    listOf(
      "include" to includeStrings(outputPath),
      "compilerOptions" to
        RequiredObject(
          listOf(
            "rootDirs" to rootDirsStrings(outputPath),
            "paths" to RequiredObject(listOf("/*" to rootPathStrings(outputPath))),
          ),
        ),
    ),
  )

/**
 * The content of a new "tsconfig.json": the [tsConfigRequirements] and an XP baseline modelled on Enonic's
 * starter-ts, where [projectPath] is the path from the directory of "tsconfig.json" to the project directory, which
 * has the "node_modules" directory
 */
fun tsConfigBaseline(
  outputPath: String,
  projectPath: String,
): RequiredObject =
  RequiredObject(
    listOf(
      "include" to includeStrings(outputPath),
      "exclude" to RequiredStrings(listOf("**/*.d.ts", "assets/**/*.*")),
      "compilerOptions" to
        RequiredObject(
          listOf(
            "target" to RequiredLiteral("\"ES2015\""),
            "lib" to RequiredStrings(listOf("ES5")),
            "rootDirs" to rootDirsStrings(outputPath),
            "paths" to
              RequiredObject(
                listOf(
                  "/lib/xp/*" to RequiredStrings(listOf("$projectPath/node_modules/@enonic-types/lib-*")),
                  "/*" to rootPathStrings(outputPath),
                ),
              ),
            "types" to RequiredStrings(listOf("@enonic-types/global")),
            "skipLibCheck" to RequiredLiteral("true"),
            "noEmit" to RequiredLiteral("true"),
          ),
        ),
    ),
  )

// Without "include", TypeScript includes "**/*", so ".tsx", ".mts" and ".cts" files are included too. Earlier versions
// of the plugin added "**/*.ts", which is left as it is.
private fun includeStrings(outputPath: String) =
  RequiredStrings(listOf("**/*", "$outputPath/**/*.d.ts"), alternatives = mapOf("**/*" to listOf("**/*.ts")))

private fun rootDirsStrings(outputPath: String) = RequiredStrings(listOf(".", outputPath))

private fun rootPathStrings(outputPath: String) = RequiredStrings(listOf("./*", "$outputPath/*"))

/**
 * Returns the relative path from [tsConfigDir] to [outputDir] with forward slashes, or null if there is no relative
 * path between them (e.g. on different drives on Windows)
 */
fun relativeOutputPath(
  tsConfigDir: Path,
  outputDir: Path,
): String? =
  try {
    tsConfigDir
      .toAbsolutePath()
      .normalize()
      .relativize(outputDir.toAbsolutePath().normalize())
      .toString()
      .replace('\\', '/')
      .ifEmpty { "." }
  } catch (_: IllegalArgumentException) {
    null
  }

/**
 * The result of [updateTsConfig]
 */
data class TsConfigUpdate(
  /**
   * The new content of the file, or null if the file should not be changed
   */
  val content: String?,
  val warnings: List<String>,
)

/**
 * Adds the [required] entries that are missing in [content], the text of a "tsconfig.json" file, or creates the
 * content from [baseline] if it is null. Only the inserted text is changed, so comments and formatting are kept.
 *
 * @param indentUnit used to indent a new file, and an existing file that has no indented lines
 * @param fileName used in the warnings
 */
fun updateTsConfig(
  content: String?,
  required: RequiredObject,
  baseline: RequiredObject,
  indentUnit: String,
  fileName: String,
): TsConfigUpdate {
  val text = content ?: "{}"
  val root =
    parseJsonc(text).getOrElse {
      return TsConfigUpdate(
        null,
        listOf(
          "Can't add the generated types to $fileName, because it is not valid JSON: ${it.message} (line ${it.line}, column ${it.column})",
        ),
      )
    }

  val skippedWarnings = mutableListOf<String>()
  val toMerge =
    when {
      content == null -> baseline
      root is JsonObject && root["extends"] != null -> withoutReplacedEntries(root, required, "", fileName, skippedWarnings)
      else -> required
    }

  val editor = TsConfigEditor(text, detectIndentUnit(text, root) ?: indentUnit, fileName)
  editor.merge(root, toMerge, path = "")
  val warnings = skippedWarnings + editor.warnings

  return when {
    content == null -> TsConfigUpdate(editor.apply() + "\n", warnings)
    editor.hasEdits -> TsConfigUpdate(editor.apply(), warnings)
    else -> TsConfigUpdate(null, warnings)
  }
}

/**
 * Paths of entries that replace the whole value of the file in "extends" instead of being merged with it
 */
private val REPLACED_ON_EXTENDS = setOf("include", "compilerOptions.rootDirs", "compilerOptions.paths")

/**
 * Removes the entries of [required] that are missing in [value], and would replace the value of the file in "extends",
 * with a warning that tells what to add instead. The entries that are present are kept, and are merged as usual.
 */
private fun withoutReplacedEntries(
  value: JsonObject?,
  required: RequiredObject,
  path: String,
  fileName: String,
  warnings: MutableList<String>,
): RequiredObject =
  RequiredObject(
    required.members.mapNotNull { (key, requiredValue) ->
      val memberPath = memberPath(path, key)
      val existing = value?.get(key)
      when {
        existing == null && memberPath in REPLACED_ON_EXTENDS -> {
          warnings +=
            "Can't add \"$memberPath\" to $fileName, because it would replace the value in the file it extends. " +
            "Add ${toJson(requiredValue)} to \"$memberPath\" yourself, together with the values from that file."
          null
        }

        requiredValue is RequiredObject && memberPath !in REPLACED_ON_EXTENDS -> {
          val members = withoutReplacedEntries(existing as? JsonObject, requiredValue, memberPath, fileName, warnings)
          if (existing == null && members.members.isEmpty()) null else key to members
        }

        else -> key to requiredValue
      }
    },
  )

private fun toJson(required: Required): String =
  when (required) {
    is RequiredStrings -> required.values.joinToString(", ", "[", "]") { quote(it) }
    is RequiredLiteral -> required.json
    is RequiredObject -> required.members.joinToString(", ", "{", "}") { (key, value) -> "${quote(key)}: ${toJson(value)}" }
  }

private data class Edit(
  val start: Int,
  val end: Int,
  val text: String,
)

private sealed interface Layout {
  data object Inline : Layout

  /**
   * One member or element per line, where [indent] is the indentation of the line the value starts on
   */
  data class Multiline(
    val indent: String,
  ) : Layout
}

private class TsConfigEditor(
  private val text: String,
  private val indentUnit: String,
  private val fileName: String,
) {
  private val edits = mutableListOf<Edit>()
  val warnings = mutableListOf<String>()

  private val eol = if (text.indexOf('\n').let { it > 0 && text[it - 1] == '\r' }) "\r\n" else "\n"

  val hasEdits: Boolean
    get() = edits.isNotEmpty()

  /**
   * Adds what is missing in [value]. [inOneLineParent] is true if the object or array that [value] is in is on one
   * line, so an empty object is filled on one line too.
   */
  fun merge(
    value: JsonValue,
    required: Required,
    path: String,
    inOneLineParent: Boolean = false,
  ) {
    when (required) {
      is RequiredStrings -> {
        if (value !is JsonArray) return warnWrongType(path, "an array")
        val existing =
          value.elements
            .filterIsInstance<JsonString>()
            .map { it.value }
            .toSet()
        val missing =
          required.values.distinct().filter { it !in existing && required.alternatives[it].orEmpty().none(existing::contains) }
        if (missing.isNotEmpty()) {
          insert(
            value.start,
            value.end,
            value.elements,
            value.trailingCommaEnd,
            isObject = false,
            inOneLineParent,
            missing.map { string ->
              { _: Layout -> quote(string) }
            },
          )
        }
      }

      // Literals are only written in new members, and an existing value is kept
      is RequiredLiteral -> {}

      is RequiredObject -> {
        if (value !is JsonObject) return warnWrongType(path, "an object")
        val isOneLine = '\n' !in text.substring(value.start, value.end)
        val missing =
          required.members.filter { (key, requiredValue) ->
            val existing = value[key]
            existing?.let { merge(it, requiredValue, memberPath(path, key), isOneLine) }
            existing == null
          }
        if (missing.isNotEmpty()) {
          val elements = value.members.map { JsonLiteral(it.key.start, it.value.end) }
          insert(
            value.start,
            value.end,
            elements,
            value.trailingCommaEnd,
            isObject = true,
            inOneLineParent,
            missing.map { renderMember(it) },
          )
        }
      }
    }
  }

  /**
   * Inserts [items] at the end of the array or object between [start] and [end]. An empty object is filled on one line
   * if [inOneLineParent], and on several lines otherwise.
   */
  private fun insert(
    start: Int,
    end: Int,
    elements: List<JsonValue>,
    trailingCommaEnd: Int?,
    isObject: Boolean,
    inOneLineParent: Boolean,
    items: List<(Layout) -> String>,
  ) {
    val open = start + 1
    val close = end - 1

    if (elements.isEmpty()) {
      // Whitespace in an empty container is replaced, but comments are kept
      val inner = text.substring(open, close)
      val replaceEnd = if (inner.isBlank()) close else open
      if (isObject && inOneLineParent) {
        // Spaces inside the braces are kept, e.g. "{ }" becomes "{ "a": 1 }"
        val padding = if (inner.isNotEmpty() && inner.isBlank()) " " else ""
        edits += Edit(open, replaceEnd, padding + items.joinToString(", ") { it(Layout.Inline) } + padding)
      } else if (isObject) {
        val indent = lineIndentAt(start)
        edits += Edit(open, replaceEnd, renderMultiline(items, indent + indentUnit) + eol + indent)
      } else {
        edits += Edit(open, replaceEnd, items.joinToString(", ") { it(Layout.Inline) })
      }
      return
    }

    val anchor = trailingCommaEnd ?: elements.last().end
    val comma = if (trailingCommaEnd == null) "," else ""

    if (text.substring(open, elements.first().start).contains('\n')) {
      // Put the new items on their own lines after the comments that follow the last element on its line
      val insertAt = endOfLineAfter(anchor)
      val rendered = renderMultiline(items, lineIndentAt(elements.last().start))
      val trailingComma = if (trailingCommaEnd == null) "" else ","
      edits += Edit(anchor, insertAt, comma + text.substring(anchor, insertAt) + rendered + trailingComma)
    } else {
      val rendered = items.joinToString(", ") { it(Layout.Inline) }
      edits += Edit(anchor, anchor, if (trailingCommaEnd == null) ", $rendered" else " $rendered,")
    }
  }

  private fun renderMultiline(
    items: List<(Layout) -> String>,
    indent: String,
  ): String = items.joinToString(",") { eol + indent + it(Layout.Multiline(indent)) }

  private fun renderMember(member: Pair<String, Required>): (Layout) -> String =
    { layout -> "${quote(member.first)}: ${renderValue(member.second, layout)}" }

  /**
   * Renders [value], where arrays of strings are always on one line
   */
  private fun renderValue(
    value: Required,
    layout: Layout,
  ): String =
    when (value) {
      is RequiredStrings -> {
        value.values.joinToString(", ", "[", "]") { quote(it) }
      }

      is RequiredLiteral -> {
        value.json
      }

      is RequiredObject -> {
        when (layout) {
          is Layout.Inline -> {
            value.members.joinToString(", ", "{ ", " }") { renderMember(it)(layout) }
          }

          is Layout.Multiline -> {
            val indent = layout.indent + indentUnit
            "{" + renderMultiline(value.members.map { renderMember(it) }, indent) + eol + layout.indent + "}"
          }
        }
      }
    }

  /**
   * Returns the offset where text can be inserted on the same line after [offset], after any comments
   */
  private fun endOfLineAfter(offset: Int): Int {
    var i = offset
    while (i < text.length) {
      when {
        text[i] == ' ' || text[i] == '\t' -> {
          i++
        }

        text.startsWith("//", i) -> {
          while (i < text.length && text[i] != '\n' && text[i] != '\r') i++
          return i
        }

        text.startsWith("/*", i) -> {
          i = text.indexOf("*/", i + 2) + 2
        }

        else -> {
          return i
        }
      }
    }
    return i
  }

  private fun lineIndentAt(offset: Int): String {
    val lineStart = text.lastIndexOf('\n', offset - 1) + 1
    return text.substring(lineStart, offset).takeWhile { it == ' ' || it == '\t' }
  }

  private fun warnWrongType(
    path: String,
    expected: String,
  ) {
    warnings += "Can't add the generated types to \"$path\" in $fileName, because it is not $expected"
  }

  /**
   * Returns the text with all the edits applied
   */
  fun apply(): String {
    val result = StringBuilder(text)
    edits.sortedByDescending { it.start }.forEach { result.replace(it.start, it.end, it.text) }
    return result.toString()
  }
}

private val IDENTIFIER = Regex("[A-Za-z_$][A-Za-z0-9_$]*")

private fun memberPath(
  path: String,
  key: String,
): String =
  when {
    !IDENTIFIER.matches(key) -> "$path[${quote(key)}]"
    path.isEmpty() -> key
    else -> "$path.$key"
  }

/**
 * Returns the indentation unit of [text]: how much the first member or element on its own line is indented more than
 * the line of its object or array. [root] is the parsed [text]. Comments are ignored, because only values are looked
 * at. Returns null if no member or element is on its own line.
 */
private fun detectIndentUnit(
  text: String,
  root: JsonValue,
): String? {
  fun isIndentation(it: Char) = it == ' ' || it == '\t'

  fun lineStart(offset: Int) = text.lastIndexOf('\n', offset - 1) + 1

  fun lineIndent(offset: Int) = text.substring(lineStart(offset), offset).takeWhile(::isIndentation)

  fun find(value: JsonValue): String? {
    val children =
      when (value) {
        is JsonObject -> value.members.map { it.key.start to it.value }
        is JsonArray -> value.elements.map { it.start to it }
        else -> emptyList()
      }
    val parentIndent = lineIndent(value.start)

    val unit =
      children.firstNotNullOfOrNull { (start, _) ->
        text
          .substring(lineStart(start), start)
          .takeIf { it.all(::isIndentation) && it.length > parentIndent.length && it.startsWith(parentIndent) }
          ?.removePrefix(parentIndent)
          ?.takeIf { it.all { c -> c == ' ' } || it.all { c -> c == '\t' } }
      }
    return unit ?: children.firstNotNullOfOrNull { (_, child) -> find(child) }
  }

  return find(root)
}

private fun quote(value: String): String =
  buildString {
    append('"')
    value.forEach { c ->
      when {
        c == '"' -> append("\\\"")
        c == '\\' -> append("\\\\")
        c == '\n' -> append("\\n")
        c == '\r' -> append("\\r")
        c == '\t' -> append("\\t")
        c < ' ' -> append("\\u%04x".format(c.code))
        else -> append(c)
      }
    }
    append('"')
  }
