package no.item.xp.codegen.render

import no.item.xp.codegen.model.BooleanField
import no.item.xp.codegen.model.Field
import no.item.xp.codegen.model.NumberField
import no.item.xp.codegen.model.ObjectField
import no.item.xp.codegen.model.OptionSetField
import no.item.xp.codegen.model.StringField
import no.item.xp.codegen.model.TypeModel
import no.item.xp.codegen.model.UnionOfStringLiteralField
import no.item.xp.codegen.model.UnknownField

/**
 * Renders [model] as an exported TypeScript type
 */
fun renderTypeModel(
  model: TypeModel,
  fragmentsImportPath: String,
  indentUnit: String = DEFAULT_INDENT_UNIT,
): String =
  CodeWriter(indentUnit)
    .apply {
      oneOrManyDeclaration(model.fields)
      objectType("export type ${getTypeName(model.name)} = ", ";", model.fields, fragmentsImportPath)
    }.toString()

/**
 * Renders [model] as the global "XP.SiteConfig" interface
 */
fun renderSiteConfig(
  model: TypeModel,
  fragmentsImportPath: String,
  indentUnit: String = DEFAULT_INDENT_UNIT,
): String =
  CodeWriter(indentUnit)
    .apply {
      oneOrManyDeclaration(model.fields)
      line("export type SiteConfig = XP.SiteConfig;")
      line()
      block("declare global {", "}") {
        block("namespace XP {", "}") {
          if (model.fields.isEmpty()) {
            line("interface SiteConfig {}")
          } else {
            block("interface SiteConfig {", "}") {
              fields(model.fields, fragmentsImportPath)
            }
          }
        }
      }
    }.toString()

/**
 * XP stores a single value as the value itself, not as an array with one value. Repeated object types are written as
 * "OneOrMany<{ ... }>", so the object type isn't written twice. Every declaration in a .d.ts file is exported unless
 * the file has "export {}", which keeps OneOrMany out of the IDE's auto-imports.
 */
private fun CodeWriter.oneOrManyDeclaration(fields: List<Field>) {
  if (usesOneOrMany(fields)) {
    line("type OneOrMany<T> = Array<T> | T;")
    line("export {};")
    line()
  }
}

private fun usesOneOrMany(fields: List<Field>): Boolean =
  fields.any { field ->
    when (field) {
      is ObjectField -> field.isArray || usesOneOrMany(field.fields)
      is OptionSetField -> (field.isArray && field.optionList.isNotEmpty()) || usesOneOrMany(field.optionList)
      else -> false
    }
  }

// E.g. 'Array<"a" | "b"> | "a" | "b"'
private fun arrayOrSingle(type: String): String = "Array<$type> | $type"

/**
 * Imports the type from the fragment's own directory, not from the index, which leaves out fragments whose type names
 * collide
 */
fun renderFragmentReference(
  fragmentName: String,
  fragmentsImportPath: String,
): String = "import(\"$fragmentsImportPath/$fragmentName\").${getTypeName(fragmentName)}"

// E.g. 'import("../../form-fragments/link").Link & import("../../form-fragments/seo").Seo'
fun renderFragmentReferences(
  fragmentNames: List<String>,
  fragmentsImportPath: String,
): String = fragmentNames.joinToString(" & ") { renderFragmentReference(it, fragmentsImportPath) }

fun CodeWriter.fields(
  fields: List<Field>,
  fragmentsImportPath: String,
): CodeWriter = separated(fields) { field(it, fragmentsImportPath) }

fun CodeWriter.field(
  field: Field,
  fragmentsImportPath: String,
): CodeWriter =
  apply {
    comment(field.comment)

    when (field) {
      is StringField -> simpleField(field, "string")
      is NumberField -> simpleField(field, "number")
      is BooleanField -> simpleField(field, "boolean")
      is UnknownField -> simpleField(field, "unknown")
      is UnionOfStringLiteralField -> simpleField(field, joinOptionList(field.optionList))
      is ObjectField -> objectField(field, fragmentsImportPath)
      is OptionSetField ->
        if (field.isMultiSelect) {
          multiSelectOptionSetField(field, fragmentsImportPath)
        } else {
          optionSetField(field, fragmentsImportPath)
        }
    }
  }

/**
 * Writes an object type with [fields], or "Record<string, never>" if there are no fields
 */
private fun CodeWriter.objectType(
  prefix: String,
  suffix: String,
  fields: List<Field>,
  fragmentsImportPath: String,
) {
  if (fields.isEmpty()) {
    line("${prefix}Record<string, never>$suffix")
  } else {
    block("$prefix{", "}$suffix") { fields(fields, fragmentsImportPath) }
  }
}

// E.g. "name?:"
private fun declaration(field: Field): String = "${escapeName(field.name)}${if (field.isNullable) "?" else ""}:"

private fun CodeWriter.simpleField(
  field: Field,
  type: String,
) {
  line("${declaration(field)} ${if (field.isArray) arrayOrSingle(type) else type};")
}

private fun CodeWriter.objectField(
  field: ObjectField,
  fragmentsImportPath: String,
) {
  if (field.fragmentNames.isNotEmpty()) {
    val type = renderFragmentReferences(field.fragmentNames, fragmentsImportPath)
    line("${declaration(field)} ${if (field.isArray) "OneOrMany<$type>" else type};")
  } else if (field.isArray) {
    objectType("${declaration(field)} OneOrMany<", ">;", field.fields, fragmentsImportPath)
  } else {
    objectType("${declaration(field)} ", ";", field.fields, fragmentsImportPath)
  }
}

/**
 * Writes a union of the options, and "Record<string, never>" for no selected option unless a selection is required.
 * The "| " prefix takes one level of indentation, so the content of each option is indented by two more levels.
 */
private fun CodeWriter.optionSetField(
  field: OptionSetField,
  fragmentsImportPath: String,
) {
  // Without options, nothing can be selected. It is stored as an empty object, unless a selection is required.
  if (field.optionList.isEmpty()) {
    simpleField(field, if (field.isSelectionRequired) "never" else "Record<string, never>")
    return
  }

  line(if (field.isArray) "${declaration(field)} OneOrMany<" else declaration(field))

  // The last member of the union ends the declaration, unless it is closed by ">;"
  val end = if (field.isArray) "" else ";"

  indent {
    field.optionList.forEachIndexed { index, option ->
      line("| {")
      indent(2) {
        comment("Selected")
        line("_selected: ${stringLiteral(option.name)};")
        line()
        comment(option.comment)
        optionValue(option, fragmentsImportPath)
      }
      indent {
        line(if (index == field.optionList.lastIndex && field.isSelectionRequired) "}$end" else "}")
      }
    }

    if (!field.isSelectionRequired) {
      line("| Record<string, never>$end")
    }
  }

  if (field.isArray) {
    line(">;")
  }
}

private fun CodeWriter.multiSelectOptionSetField(
  field: OptionSetField,
  fragmentsImportPath: String,
) {
  val open = if (field.isArray) "${declaration(field)} OneOrMany<{" else "${declaration(field)} {"
  val close = if (field.isArray) "}>;" else "};"

  block(open, close) {
    comment("Selected")
    val selected = if (field.isSelectionRequired) "_selected:" else "_selected?:"
    line("$selected ${arrayOrSingle(joinOptionList(field.optionList.map { it.name }))};")

    field.optionList.forEach { option ->
      line()
      comment(option.comment)
      optionValue(option, fragmentsImportPath)
    }
  }
}

private fun CodeWriter.optionValue(
  option: ObjectField,
  fragmentsImportPath: String,
) {
  if (option.fragmentNames.isNotEmpty()) {
    line("${declaration(option)} ${renderFragmentReferences(option.fragmentNames, fragmentsImportPath)};")
  } else {
    // An option without items is stored as an empty object
    objectType("${declaration(option)} ", ";", option.fields, fragmentsImportPath)
  }
}
