# Design

## Context

`CodegenPlugin` registers `generateTypeScript` when the `java` plugin is applied. The task's only declared output is
the output directory (`.xp-codegen/` by default). Its inputs are the YAML files under the resource directories, so a
`tsconfig.json` in `src/main/resources` does not affect whether it is up to date. The codebase keeps logic pure and
does file I/O only at the edges (see CLAUDE.md, Architecture), and resolves indentation with ec4j through
`EditorConfigResolver` / `indentUnitOf`. There is no JSON writer that keeps comments, and Jackson (already a dependency)
loses comments and formatting when it writes a file back.

Requirements are in `specs/tsconfig-setup/spec.md`.

## Goals / Non-Goals

**Goals:**
- Keep the editing logic pure (string in, string plus warnings out), so the spec scenarios can be unit tested without
  Gradle.
- Make `initTsConfig` work correctly with Gradle's up-to-date checks, the configuration cache and task dependency
  validation.

**Non-Goals:**
- Following `extends`. Only the file itself is read, so entries that come from a base config are added again locally.
- Recognising equivalent spellings such as `./.xp-codegen` or `../../../.xp-codegen/`. Only exact string matches count
  as already present.
- Removing entries, for example the old output path after `outputDirectory` changes.
- A tsconfig at any other path than `src/main/resources/tsconfig.json`.
- Comments in a new file.
- The starter's explicit per-library `"/lib/xp/<name>"` path entries. They improve IDE auto-import, but go stale when a
  library is added; only the `"/lib/xp/*"` wildcard is written, and users can add the explicit entries themselves.
- `node_modules` anywhere else than in the project directory (e.g. the root of a multi-project build).

## Decisions

### 1. Separate task `InitTsConfigTask`, which `generateTypeScript` depends on

Writing into `src/` from `generateTypeScript` would mean a second output outside its output directory, and every
change to `tsconfig.json` would be bound to type generation. A separate task has its own inputs and outputs, can be
run alone (`./gradlew initTsConfig`) and can be turned off with `enabled = false`.

- `@get:Input entries: ListProperty<String>`: the three `<output>` values (or the whole set of required strings),
  derived from `generateTypeScript.outputDirectory` with a provider. Changing the output directory reruns the task.
- `@get:InputFiles @PathSensitive(ABSOLUTE) editorConfigFiles`: the same candidate list as `generateTypeScript` (the
  helper is shared), because it decides the indentation of a new file.
- `@get:OutputFile tsConfigFile: RegularFileProperty`, by default `src/main/resources/tsconfig.json`. Gradle
  fingerprints outputs after a run, so if the user edits the file afterwards, the task is out of date and runs again,
  which gives the "File edited after a run" scenario for free. When nothing changed, the task is skipped as UP-TO-DATE.
- `@DisableCachingByDefault`: the file is in the source tree and edited in place, so caching it makes no sense.
- `generateTypeScript.dependsOn(initTsConfig)`. A disabled dependency is skipped, so disabling it needs nothing more.

Alternatives: `finalizedBy` (would run even when type generation fails, which is not wanted), and a manual-only task
(the user chose the automatic option).

### 2. `processResources` must run after `initTsConfig`

`initTsConfig` declares an output inside `src/main/resources`, which `processResources` reads. In Gradle 9, a task that
reads another task's output without a declared dependency or ordering fails validation. The plugin therefore configures
`processResources` with `mustRunAfter(initTsConfig)`, which orders the two without forcing `initTsConfig` to run on
`processResources`. Other tasks in the consuming project that read `src/main/resources` (for example an npm or tsc task
with inputs declared on the directory) need the same ordering, and already depend on `generateTypeScript` according to
the README, so they get it through the dependency.

Alternative: not declaring `@OutputFile` and using `outputs.upToDateWhen { false }`. That avoids the validation, but
the task would run every build and could not be up to date.

### 3. Pure core: `updateTsConfig(content: String?, entries, indentUnit): TsConfigUpdate`

Placed in a new `tsconfig/` package. `content == null` means the file does not exist. The result holds the new text
(or "unchanged") and a list of warnings. The task only reads the file, calls this, logs the warnings and writes the
file if the text changed. Writing only on change keeps the file byte-for-byte unchanged (including its modified time)
when nothing is missing.

### 4. Edit JSONC by text insertion with a small hand-written parser

To keep comments and formatting, the file is not re-serialised. A small recursive-descent JSONC parser (strings with
escapes, numbers, literals, `//` and `/* */` comments, trailing commas) builds a tree in which each object, array and
string records its source offsets: the start and end offset, the offsets of its elements/members, and whether a
trailing comma follows the last element. Edits are computed against that tree as a list of `(offset, text)`
insertions, which are applied from the last offset to the first so earlier offsets stay valid.

- **Append to an array:** insert after the last element (after its trailing comma if there is one). If the array is
  multi-line (a line break between `[` and the first element), each new value goes on its own line with the
  indentation of the last element. Otherwise it goes on the same line as `, "<value>"`. In an empty array `[]`, the
  values are inserted inline: `["a", "b"]`.
- **Add a member to an object:** the same as for arrays, with `"key": <value>`. A new nested value
  (`compilerOptions`, `paths`) is rendered multi-line, indented one level deeper than the new member. The indent unit
  is taken from the existing file (the indentation of the first indented line), with the editorconfig unit as a
  fallback.
- **Line endings:** the first line break in the file decides `\n` or `\r\n` for inserted text.
- Several missing values in the same array or object become one insertion, so the result reads naturally.
- Keys are compared after unescaping JSON strings. If a key appears twice, the last one is used, as in TypeScript.

Alternatives: Jackson with `ALLOW_COMMENTS`/`ALLOW_TRAILING_COMMA` and rewriting the file (loses comments and
formatting, rejected by the user), or a JSONC library (no maintained JVM library keeps the source positions, and it
would be a new dependency).

### 5. A new file is rendered from a baseline tree

A new file gets more than the entries that are merged into an existing file (see the spec's "Create a missing
tsconfig.json"), and some of its values are not arrays of strings (`true`, `"ES2015"`). So the model gets a
`RequiredLiteral` (a JSON value written as is), and `updateTsConfig` takes two trees:

- `baseline`, from `tsConfigBaseline(outputPath, projectPath)`, used only when the file is missing
- `required`, from `tsConfigRequirements(outputPath)`, used only when merging into an existing file

A missing file is treated as an empty object `{}` that is expanded with `baseline` using the same rendering code and
the editorconfig indent unit, then a final newline is added. That keeps the formatting rules in one place: short arrays
inline, objects multi-line. A unit test checks that the baseline contains every required entry, so a created file is
never changed by the next run. The member order follows the spec example.

Alternative: a static template string that is re-indented. It would duplicate the formatting rules and the codegen
entries.

### 6. The relative path is computed from the actual paths

`<output>` = `tsConfigFile.parentFile.toPath().relativize(outputDirectory.toPath())` with forward slashes. If the two
paths are on different roots (Windows drives), relativising fails. Then the task warns and uses the absolute path with
forward slashes.

`<project>`, used for the `node_modules` path in the baseline, is computed the same way from the tsconfig directory to
the project directory, and is a second `@Input` of the task.

## Risks / Trade-offs

- [The hand-written parser treats some odd but valid JSONC differently from TypeScript] → Small grammar. Unit tests
  for comments in every position, escapes in keys and strings, trailing commas, empty containers, CRLF and nested
  structures. When the parser is unsure, it reports a parse error, which leaves the file unchanged with a warning
  instead of corrupting it.
- [A new file in `src/main/resources` is also packaged into the app jar by `processResources`] → Many XP projects
  already keep a `tsconfig.json` there. Mention it in the README, with an example `exclude` for `processResources`.
- [Tasks in the consuming project that read `src/main/resources` without depending on `generateTypeScript` may fail
  Gradle's dependency validation] → Documented in the README together with the `enabled = false` switch.
- [Entries that come from an `extends` base config are added locally as well] → Harmless for `rootDirs`/`paths`. A
  local `include` replaces the base `include`, so the README says that the plugin manages `include` in this file.
- [A new file references `@enonic-types` packages that may not be installed yet, so `tsc` reports "Cannot find type
  definition file for '@enonic-types/global'" until `npm install` has run] → The README lists the npm packages the file
  expects. The plugin does not change `package.json`.
- [Users upgrading get a changed `tsconfig.json` without asking] → Changes are only additions. Documented as the new
  behaviour in the README, and can be turned off.
