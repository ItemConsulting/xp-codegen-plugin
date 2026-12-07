package no.item.xp.codegen

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.raise.either
import arrow.core.toNonEmptyListOrNull
import no.item.xp.codegen.descriptor.DescriptorKind
import no.item.xp.codegen.descriptor.DescriptorSource
import no.item.xp.codegen.descriptor.FileDescriptorSource
import no.item.xp.codegen.descriptor.JarDescriptorSource
import no.item.xp.codegen.form.FormItem
import no.item.xp.codegen.form.readForm
import no.item.xp.codegen.parse.FormFragmentDescriptor
import no.item.xp.codegen.parse.FormFragments
import no.item.xp.codegen.parse.findFragmentReferences
import no.item.xp.codegen.parse.parseTypeModel
import no.item.xp.codegen.parse.resolveFormFragments
import no.item.xp.codegen.parse.toMacroModel
import no.item.xp.codegen.render.IndexNames
import no.item.xp.codegen.render.getTypeName
import no.item.xp.codegen.render.renderComponentIndex
import no.item.xp.codegen.render.renderContentTypeIndex
import no.item.xp.codegen.render.renderIndex
import no.item.xp.codegen.render.renderMixinIndex
import no.item.xp.codegen.render.renderSiteConfig
import no.item.xp.codegen.render.renderTypeModel
import no.item.xp.codegen.render.resolveFragmentsImportPath
import no.item.xp.codegen.validation.SchemaValidator
import no.item.xp.codegen.yaml.readYaml

data class GenerationSettings(
  val appName: String?,
  val declareGlobals: Boolean,
  /**
   * If false, schema violations in the project's descriptors are warnings. They are always warnings for descriptors in
   * jars, which can't be fixed in the project.
   */
  val failOnSchemaViolations: Boolean = true,
)

/**
 * A file to generate. [path] is relative to the output directory. [render] takes the indentation unit to use.
 */
class GeneratedFile(
  val path: String,
  val render: (indentUnit: String) -> String,
)

data class Generation(
  val files: List<GeneratedFile>,
  val warnings: List<String>,
)

private data class ParsedDescriptor(
  val source: DescriptorSource,
  val items: List<FormItem>,
)

/**
 * Parses and validates all the descriptors in [sources], and returns the TypeScript files to generate for them. All the
 * invalid descriptors are reported. Problems in descriptors in jars can't be fixed in the project, so they are warnings,
 * and those descriptors are left out.
 */
fun generate(
  sources: List<DescriptorSource>,
  settings: GenerationSettings,
): Either<NonEmptyList<CodegenError>, Generation> =
  either {
    val sourcesByPath = sources.associateBy { it.relativePath }
    val errors = mutableListOf<CodegenError>()
    val warnings = mutableListOf<String>()

    fun isInJar(path: String?): Boolean = path != null && sourcesByPath[path] is JarDescriptorSource

    fun report(
      error: CodegenError,
      inJar: Boolean,
    ) {
      if (inJar) warnings += "${error.message}\nIt is in an included jar, so no types are generated for it." else errors += error
    }

    // The invalid descriptors are left out, and the rest are checked too, so all the errors are reported at once
    val descriptors =
      sources.mapNotNull { source ->
        either {
          val text = Either.catch { source.readText() }.mapLeft { InvalidYaml(source.relativePath, it.toString()) }.bind()
          val node = readYaml(source.relativePath, text).bind()
          SchemaValidator.validate(source.kind, source.relativePath, node).onLeft { violation ->
            if (settings.failOnSchemaViolations && source is FileDescriptorSource) raise(violation)
            warnings += "${violation.message}\nTypes are generated for it anyway."
          }
          ParsedDescriptor(source, readForm(node))
        }.fold({
          report(it, source is JarDescriptorSource)
          null
        }, { it })
      }

    val fragmentDescriptors =
      descriptors
        .filter { it.source.kind == DescriptorKind.FORM_FRAGMENT }
        .map { FormFragmentDescriptor(it.source.name, it.source.relativePath, it.items) }
    val fragmentPaths = fragmentDescriptors.associate { it.name to it.source }

    // The form fragments that an error in a jar is about
    fun jarFragmentsOf(error: CodegenError): List<String> =
      when (error) {
        is DuplicateFieldNames -> fragmentDescriptors.filter { it.source == error.source && isInJar(it.source) }.map { it.name }
        is CyclicFormFragments -> if (error.names.all { isInJar(fragmentPaths[it]) }) error.names.distinct() else emptyList()
        else -> emptyList()
      }

    // Invalid form fragments in jars are left out, and the rest are resolved again, so the form fragments that include
    // them treat them as missing. That can reveal errors in form fragments that weren't parsed before, so it is repeated.
    var skippedFragments = emptySet<String>()
    var resolvedFragments = resolveFormFragments(fragmentDescriptors)
    while (true) {
      val jarErrors = resolvedFragments.errors.filter { jarFragmentsOf(it).isNotEmpty() }
      if (jarErrors.isEmpty()) break
      jarErrors.forEach { report(it, inJar = true) }
      skippedFragments = skippedFragments + jarErrors.flatMap(::jarFragmentsOf)
      resolvedFragments = resolveFormFragments(fragmentDescriptors.filterNot { it.name in skippedFragments })
    }
    errors += resolvedFragments.errors
    val fragments = resolvedFragments.fragments

    val typeFiles =
      descriptors
        // The errors of the invalid form fragments are already reported
        .filterNot { it.source.kind == DescriptorKind.FORM_FRAGMENT && it.source.name !in fragments }
        .mapNotNull { descriptor ->
          createTypeFile(descriptor, fragments).fold(
            {
              report(it, descriptor.source is JarDescriptorSource)
              null
            },
            { descriptor to it },
          )
        }
    val generated = typeFiles.map { it.first }

    val typeNames = checkTypeNames(generated)
    errors += typeNames.errors

    errors.toNonEmptyListOrNull()?.let { raise(it) }

    Generation(
      files = typeFiles.map { it.second } + createIndexFiles(generated, typeNames.notExported, settings),
      warnings = warnings + findMissingFragmentWarnings(generated, fragments) + typeNames.warnings,
    )
  }

private fun createTypeFile(
  descriptor: ParsedDescriptor,
  fragments: FormFragments,
): Either<CodegenError, GeneratedFile> =
  parseTypeModel(descriptor.source.name, descriptor.items, fragments)
    .mapLeft { it.withSource(descriptor.source.relativePath) }
    .map { model ->
      val path = descriptor.source.relativePath.substringBeforeLast('/') + "/index.d.ts"
      val fragmentsImportPath = resolveFragmentsImportPath(path)

      when (descriptor.source.kind) {
        DescriptorKind.CMS -> GeneratedFile(path) { renderSiteConfig(model, fragmentsImportPath, it) }
        DescriptorKind.MACRO -> GeneratedFile(path) { renderTypeModel(toMacroModel(model), fragmentsImportPath, it) }
        else -> GeneratedFile(path) { renderTypeModel(model, fragmentsImportPath, it) }
      }
    }

/**
 * The kinds that get an index file, which exports the types of all the descriptors of the kind by type name
 */
private val INDEXED_KINDS =
  setOf(
    DescriptorKind.CONTENT_TYPE,
    DescriptorKind.PART,
    DescriptorKind.LAYOUT,
    DescriptorKind.PAGE,
    DescriptorKind.FORM_FRAGMENT,
    DescriptorKind.MIXIN,
    DescriptorKind.MACRO,
    DescriptorKind.TASK,
    DescriptorKind.ADMIN_TOOL,
    DescriptorKind.ADMIN_EXTENSION,
    DescriptorKind.API,
  )

/**
 * The kinds whose index files only re-export the types, with the directory of the index file
 */
private val PLAIN_INDEX_DIRECTORIES =
  mapOf(
    DescriptorKind.FORM_FRAGMENT to "cms/form-fragments",
    DescriptorKind.MACRO to "cms/macros",
    DescriptorKind.TASK to "tasks",
    DescriptorKind.ADMIN_TOOL to "admin/tools",
    DescriptorKind.ADMIN_EXTENSION to "admin/extensions",
    DescriptorKind.API to "apis",
  )

private data class TypeNameCheck(
  val errors: List<DuplicateTypeNames>,
  val warnings: List<String>,
  val notExported: Map<DescriptorKind, Set<String>>,
)

/**
 * Finds descriptors of the same kind whose names give the same type name (e.g. "my-part" and "myPart"), which can't
 * both be exported from the index file. If one of them is in the project, it can be renamed, so that is an error.
 * If all of them are in jars, the first one is exported, and the others can be imported from their own directories.
 */
private fun checkTypeNames(descriptors: List<ParsedDescriptor>): TypeNameCheck {
  val collisions =
    descriptors
      .map { it.source }
      .filter { it.kind in INDEXED_KINDS }
      .groupBy { it.kind to getTypeName(it.name) }
      .filterValues { it.size > 1 }

  val errors = mutableListOf<DuplicateTypeNames>()
  val warnings = mutableListOf<String>()
  val notExported = mutableMapOf<DescriptorKind, Set<String>>()

  collisions.forEach { (key, sources) ->
    val (kind, typeName) = key
    if (sources.any { it is FileDescriptorSource }) {
      errors += DuplicateTypeNames(typeName, sources.map { it.relativePath })
    } else {
      val (exported, others) = sources.first() to sources.drop(1)
      notExported[kind] = notExported[kind].orEmpty() + others.map { it.name }
      warnings +=
        "Descriptors ${sources.joinToString(" and ") { "\"${it.relativePath}\"" }} in included jars both get the type name " +
        "\"$typeName\". Only \"${exported.relativePath}\" is exported from the index file. Import the others from their own " +
        "directories."
    }
  }

  return TypeNameCheck(errors, warnings, notExported)
}

private fun createIndexFiles(
  descriptors: List<ParsedDescriptor>,
  notExported: Map<DescriptorKind, Set<String>>,
  settings: GenerationSettings,
): List<GeneratedFile> {
  val appName = settings.appName
  val declareGlobals = settings.declareGlobals

  fun namesOf(kind: DescriptorKind) =
    descriptors
      .filter { it.source.kind == kind }
      .map { it.source.name }
      .distinct()
      .sorted()
      .takeIf { it.isNotEmpty() }
      ?.let { IndexNames(it, notExported[kind].orEmpty()) }

  return listOfNotNull(
    namesOf(DescriptorKind.CONTENT_TYPE)?.let { names ->
      GeneratedFile("cms/content-types/index.d.ts") { renderContentTypeIndex(names, appName, it) }
    },
    namesOf(DescriptorKind.PART)?.let { names ->
      GeneratedFile("cms/parts/index.d.ts") { renderComponentIndex(names, appName, "PartMap", "XpPartMap", declareGlobals, it) }
    },
    namesOf(DescriptorKind.LAYOUT)?.let { names ->
      GeneratedFile("cms/layouts/index.d.ts") { renderComponentIndex(names, appName, "LayoutMap", "XpLayoutMap", declareGlobals, it) }
    },
    namesOf(DescriptorKind.PAGE)?.let { names ->
      GeneratedFile("cms/pages/index.d.ts") { renderComponentIndex(names, appName, "PageMap", "XpPageMap", declareGlobals, it) }
    },
    namesOf(DescriptorKind.MIXIN)?.let { names ->
      GeneratedFile("cms/mixins/index.d.ts") { renderMixinIndex(names, appName, declareGlobals, it) }
    },
  ) +
    PLAIN_INDEX_DIRECTORIES.mapNotNull { (kind, directory) ->
      namesOf(kind)?.let { names -> GeneratedFile("$directory/index.d.ts") { renderIndex(names, it) } }
    }
}

private fun findMissingFragmentWarnings(
  descriptors: List<ParsedDescriptor>,
  fragments: FormFragments,
): List<String> =
  descriptors.flatMap { descriptor ->
    findFragmentReferences(descriptor.items)
      .distinct()
      .filterNot { it in fragments }
      .map { "Missing form fragment \"$it\" is ignored in \"${descriptor.source.relativePath}\"" }
  }
