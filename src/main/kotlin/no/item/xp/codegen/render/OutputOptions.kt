package no.item.xp.codegen.render

/**
 * Replaces double quotes with single quotes if [singleQuote] is true
 */
fun applyOutputOptions(
  content: String,
  singleQuote: Boolean,
): String = if (singleQuote) content.replace('"', '\'') else content
