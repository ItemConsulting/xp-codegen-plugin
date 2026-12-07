package no.item.xp.codegen.parse

import no.item.xp.codegen.form.Input
import no.item.xp.codegen.form.textAt
import no.item.xp.codegen.model.BooleanField
import no.item.xp.codegen.model.Field
import no.item.xp.codegen.model.NumberField
import no.item.xp.codegen.model.StringField
import no.item.xp.codegen.model.UnionOfStringLiteralField

private val STRING_INPUT_TYPES =
  setOf(
    "textline",
    "textarea",
    "htmlarea",
    "date",
    "time",
    "datetime",
    "instant",
    "geopoint",
    "contentselector",
    "imageselector",
    "mediaselector",
    "attachmentuploader",
    "customselector",
    "tag",
    "contenttypefilter",
    "principalselector",
  )

/**
 * Returns the field for [input], or null if the input has no name or type
 */
fun parseInput(input: Input): Field? {
  val type = input.type ?: return null
  val field = parseUnknownField(input.name, input.label, input.occurrences) ?: return null

  return when (type.lowercase()) {
    in STRING_INPUT_TYPES ->
      StringField(field)
    "checkbox" ->
      BooleanField(field.copy(isNullable = false, isArray = false))
    "combobox" ->
      UnionOfStringLiteralField(field, parseOptionValues(input))
    "radiobutton" ->
      UnionOfStringLiteralField(field.copy(isArray = false), parseOptionValues(input))
    "long",
    "double",
    ->
      NumberField(field)
    else -> field
  }
}

fun parseOptionValues(input: Input): List<String> =
  input.properties
    .get("options")
    ?.mapNotNull { it.textAt("value") }
    .orEmpty()
