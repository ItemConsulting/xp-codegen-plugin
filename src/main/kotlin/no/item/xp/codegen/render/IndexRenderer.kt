package no.item.xp.codegen.render

/**
 * The descriptors of an index file. The types of [notExported] aren't exported, because their type names are taken by
 * other descriptors. They are still in the maps, as imports.
 */
data class IndexNames(
  val names: List<String>,
  val notExported: Set<String> = emptySet(),
) {
  // E.g. "ArticleView", or 'import("./articleView").ArticleView' if it isn't exported
  fun typeReference(name: String): String = if (name in notExported) "import(\"./$name\").${getTypeName(name)}" else getTypeName(name)
}

/**
 * Renders an index file that exports the types of all the descriptors in a directory
 */
fun renderIndex(
  names: IndexNames,
  indentUnit: String = DEFAULT_INDENT_UNIT,
): String = CodeWriter(indentUnit).apply { exports(names) }.toString()

/**
 * Renders the index file for content types, which adds the content types to the global "XP.ContentTypes"
 */
fun renderContentTypeIndex(
  names: IndexNames,
  appName: String?,
  indentUnit: String = DEFAULT_INDENT_UNIT,
): String =
  CodeWriter(indentUnit)
    .apply {
      exports(names)

      if (appName != null) {
        line()
        block("declare global {", "}") {
          block("namespace XP {", "}") {
            block("interface ContentTypes {", "}") {
              descriptorEntries(names, appName)
            }
          }
        }
      }
    }.toString()

/**
 * Renders the index file for parts, pages or layouts. The map from descriptor key to type is exported as [mapName], and
 * added to the global interface [globalInterfaceName] if [declareGlobals] is true.
 */
fun renderComponentIndex(
  names: IndexNames,
  appName: String?,
  mapName: String,
  globalInterfaceName: String,
  declareGlobals: Boolean,
  indentUnit: String = DEFAULT_INDENT_UNIT,
): String =
  CodeWriter(indentUnit)
    .apply {
      exports(names)

      if (appName != null) {
        line()
        block("export type $mapName = {", "};") {
          descriptorEntries(names, appName)
        }

        if (declareGlobals) {
          line()
          block("declare global {", "}") {
            block("interface $globalInterfaceName {", "}") {
              descriptorEntries(names, appName)
            }
          }
        }
      }
    }.toString()

/**
 * Renders the index file for mixins. The mixins are grouped by application, like in "Content.x".
 */
fun renderMixinIndex(
  names: IndexNames,
  appName: String?,
  declareGlobals: Boolean,
  indentUnit: String = DEFAULT_INDENT_UNIT,
): String =
  CodeWriter(indentUnit)
    .apply {
      exports(names)

      if (appName != null) {
        line()
        block("export type MixinMap = {", "};") {
          mixinEntries(names, appName)
        }

        if (declareGlobals) {
          line()
          block("declare global {", "}") {
            block("interface XpMixin {", "}") {
              mixinEntries(names, appName)
            }
          }
        }
      }
    }.toString()

private fun CodeWriter.exports(names: IndexNames) {
  names.names.filterNot { it in names.notExported }.forEach { name ->
    line("export type ${getTypeName(name)} = import(\"./$name\").${getTypeName(name)};")
  }
}

private fun CodeWriter.descriptorEntries(
  names: IndexNames,
  appName: String,
) {
  names.names.forEach { name -> line("${stringLiteral("$appName:$name")}: ${names.typeReference(name)};") }
}

private fun CodeWriter.mixinEntries(
  names: IndexNames,
  appName: String,
) {
  block("${stringLiteral(appName.replace('.', '-'))}?: {", "};") {
    names.names.forEach { name -> line("${escapeName(name)}?: ${names.typeReference(name)};") }
  }
}
