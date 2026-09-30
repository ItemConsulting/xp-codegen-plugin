package no.item.xp.codegen.render

import arrow.core.Either
import org.ec4j.core.Resource
import org.ec4j.core.ResourcePropertiesService
import org.ec4j.core.model.Property
import java.nio.file.Path

/**
 * The formatting of a generated file
 */
data class OutputStyle(
  val indentUnit: String = DEFAULT_INDENT_UNIT,
  val singleQuote: Boolean = false,
)

/**
 * Finds the formatting to use in a generated file, based on the ".editorconfig" files that apply to the file
 */
class EditorConfigResolver {
  private val service = ResourcePropertiesService.default_()

  fun resolveOutputStyle(file: Path): Either<Throwable, OutputStyle> =
    Either.catch {
      val properties = service.queryProperties(Resource.Resources.ofPath(file.toAbsolutePath(), Charsets.UTF_8))
      OutputStyle(indentUnitOf(properties.properties), isSingleQuote(properties.properties))
    }
}

/**
 * Returns the string written once per indentation level, based on "indent_style", "indent_size" and "tab_width"
 */
fun indentUnitOf(properties: Map<String, Property>): String {
  fun positiveIntOf(name: String): Int? = properties.valueOf(name)?.toIntOrNull()?.takeIf { it > 0 }

  return if (properties.valueOf("indent_style") == "tab") {
    "\t"
  } else {
    // "indent_size = tab" uses "tab_width"
    " ".repeat(positiveIntOf("indent_size") ?: positiveIntOf("tab_width") ?: DEFAULT_INDENT_UNIT.length)
  }
}

/**
 * Returns true if "quote_type" is "single"
 */
fun isSingleQuote(properties: Map<String, Property>): Boolean = properties.valueOf("quote_type") == "single"

private fun Map<String, Property>.valueOf(name: String): String? =
  this[name]
    ?.takeUnless { it.isUnset }
    ?.sourceValue
    ?.trim()
    ?.lowercase()
