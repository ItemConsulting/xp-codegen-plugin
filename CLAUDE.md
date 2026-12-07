# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

A Gradle plugin (`no.item.xp.codegen`) that reads the YAML descriptors of an Enonic XP 8 application (content types,
form fragments, mixins, parts, pages, layouts, macros, `cms/cms.yaml`, tasks, id provider, admin tools/extensions,
APIs) and generates TypeScript `.d.ts` files in `.xp-codegen/` of the consuming project.

Version 3 only supports XP 8 (YAML). Version 2 supported XP 7 (XML); that code lives in git history under the old
`no.item.xp.plugin` package.

Requires JDK 25 and Gradle 9. The Kotlin `languageVersion`/`apiVersion` is pinned to 2.2 because Gradle 9.0 embeds
Kotlin 2.2, so don't use newer Kotlin standard library APIs.

## Commands

```bash
./gradlew check                          # tests + ktlint + validatePlugins (CI runs test, ktlintCheck, validatePlugins)
./gradlew test
./gradlew test --tests 'no.item.xp.codegen.parse.ResolveFormFragmentsTest'
./gradlew test --tests '*ResolveFormFragmentsTest.fail if form fragments*'   # single test (backtick names)
./gradlew ktlintFormat                   # run before committing
./gradlew validatePlugins
./gradlew test -PupdateSnapshots=true    # rewrite snapshot expected files, then review with git diff
./gradlew publishToMavenLocal            # try the plugin in a real XP project via mavenLocal()
```

## Architecture

The pipeline is split so that everything except file I/O at the edges is pure and testable without Gradle.

1. **`CodegenPlugin`** registers `generateTypeScript` when the `java` plugin is applied. Inputs are the `main`
   resources, jars in the `include` configuration and the `.editorconfig` files that apply to the output directory
   (in it, under it and in its parents). Output defaults to `.xp-codegen/`. It also applies the `idea` plugin and adds the
   output directory to the module's `sourceDirs` and `generatedSourceDirs`, so IntelliJ IDEA warns against editing the
   generated files. Then it registers `initTsConfig`, which `generateTypeScript` depends on and `processResources`
   must run after. `processResources` and the script tasks of the node-gradle plugin (found by class name, so there's no
   dependency on that plugin) depend on `generateTypeScript`, so it runs in every build.
2. **`GenerateTypeScriptTask`** collects descriptor sources, calls `generate()`, fails the build with all error
   messages, deletes previously generated `.d.ts` files, then writes each file.
3. **`collectDescriptorSources`** (`descriptor/`) turns resource files and jar entries into `DescriptorSource`s.
   `DescriptorKind.of(path)` decides the kind from the path (`<dir>/<name>/<name>.yaml|yml`, like XP's
   `DescriptorKeyLocator`). A project descriptor overrides a jar descriptor with the same path; among jars the first
   one wins.
4. **`generate()`** (`Generator.kt`) does all the work:
   - read YAML (`yaml/`) → validate against the XP JSON schema for the kind (`validation/SchemaValidator`)
   - `readForm` → `form.FormItem`: a YAML-level model (Input, FieldSet, ItemSet, OptionSet, FragmentReference)
   - `resolveFormFragments` (`parse/FormFragments.kt`) resolves fragments in dependency order, detects cycles, and
     keeps going after errors so all of them are reported
   - `parseTypeModel` → `model.TypeModel` / `Field`: a TypeScript-level model (string, number, union, object, option
     set…). Input type → field mapping is in `parse/ParseInput.kt`. Macros go through `toMacroModel`, which makes
     number, boolean and unknown fields strings, and every field optional.
   - render (`render/`): `renderTypeModel` for most kinds, `renderSiteConfig` (global `XP.SiteConfig`) for
     `cms/cms.yaml`, and index files per kind (`IndexRenderer`) with maps keyed by `appName`
5. Missing form fragments are ignored with a warning, not an error.
   Schema violations are warnings for jar descriptors, and for project descriptors when `failOnSchemaViolations` is
   false. Every other error in a jar descriptor is a warning too (`report` in `generate()`), and the descriptor is left
   out; invalid jar form fragments are removed and the fragments resolved again, so project descriptors treat them as
   missing. Invalid descriptors are left out of the later steps, which still run, so their errors are reported together.
6. **`InitTsConfigTask`** adds the paths of the output directory to `include`, `compilerOptions.rootDirs` and
   `compilerOptions.paths["/*"]` in `src/main/resources/tsconfig.json` (`tsConfigRequirements`), or creates the file
   with those and an XP baseline modelled on Enonic's starter-ts (`tsConfigBaseline`). `updateTsConfig`
   (`tsconfig/`) is pure: `parseJsonc` keeps the source offsets of every value, so missing entries are inserted as text
   and comments and formatting survive. Problems in the file are warnings, never build failures. The task reads the
   output directory and its own file with `locationOnly`, because the providers would otherwise add task dependencies
   (a cycle).

Other things that span several files:

- **Errors** use Arrow `Either` with the sealed `CodegenError`. Use `mapOrAccumulate` or other accumulation so one
  invalid descriptor doesn't hide errors in the others.
- **Indentation and quotes** are resolved per output file with ec4j (`render/EditorConfig.kt`), so
  `GeneratedFile.render` takes the indent unit as a parameter and renders lazily. Renderers write through `CodeWriter`.
  `quote_type = single` is applied afterwards to the rendered string (`OutputOptions.kt`), which only changes
  string literals and skips comments. Write every string literal with text from descriptors through `stringLiteral`, so it is
  escaped.
- **Repeated values**: XP stores a single value as the value itself, not as an array, so repeated fields accept both:
  `Array<T> | T` for inputs and `_selected`, and `OneOrMany<...>` for objects, declared at the top of the files that use
  it (with `export {}`, so it isn't exported). Only selected options are stored, and an option set with no option
  selected is stored as `{}` unless `selection.min` is 1 or more (`OptionSetField.isSelectionRequired`).
- **Form fragments** used as the only item of a set are rendered as `import("<relative path>/cms/form-fragments/<name>")`
  references instead of being inlined; the relative path comes from `resolveFragmentsImportPath`. They import the
  fragment's own file, not the index.
- **Type name collisions** (`my-part` and `myPart` → `MyPart`) are checked per indexed kind in `checkTypeNames`
  (`Generator.kt`): an error if a project descriptor is involved, otherwise the first jar descriptor is exported and
  the others are only in the maps (`IndexNames.notExported`).
- **JSON schemas** are not in the repo. The `extractXpSchemas` build task pulls them from
  `com.enonic.xp:core-jsonschema:$xpVersion` (see `build.gradle.kts`) into `build/generated/xp-schemas` and bundles them
  as `no/item/xp/codegen/schemas/<kind>.json`. `DescriptorKind.schemaName` must match those file names. Bump
  `xpVersion` to use newer schemas.

## Tests

- Unit tests build form items from inline YAML with the helpers in `src/test/kotlin/no/item/xp/codegen/TestUtils.kt`.
- `GenerateCodeSnapshotTest` runs the real plugin with Gradle TestKit on `src/test/snapshots/<name>/input` and compares
  the output with `src/test/snapshots/<name>/expected`. If `<name>/jar` exists, it is packed into a jar in the
  `include` configuration. Expected files must stay byte-for-byte as generated (`.editorconfig` disables formatting
  there); change them only via `-PupdateSnapshots=true`.
