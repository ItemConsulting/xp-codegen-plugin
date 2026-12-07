package no.item.xp.codegen.parse

import no.item.xp.codegen.model.BooleanField
import no.item.xp.codegen.model.NumberField
import no.item.xp.codegen.model.ObjectField
import no.item.xp.codegen.model.OptionSetField
import no.item.xp.codegen.model.StringField
import no.item.xp.codegen.model.TypeModel
import no.item.xp.codegen.model.UnionOfStringLiteralField
import no.item.xp.codegen.model.UnknownField

/**
 * The params of a macro are passed in from the HtmlArea, so they are always strings, and any of them can be left out
 */
fun toMacroModel(model: TypeModel): TypeModel =
  model.copy(
    fields =
      model.fields.map { field ->
        when (field) {
          is NumberField,
          is BooleanField,
          is UnknownField,
          -> StringField(field).copy(isNullable = true)
          is StringField -> field.copy(isNullable = true)
          is UnionOfStringLiteralField -> field.copy(isNullable = true)
          is ObjectField -> field.copy(isNullable = true)
          is OptionSetField -> field.copy(isNullable = true)
        }
      },
  )
