# Tasks

## 1. JSONC parser with source positions

- [x] 1.1 Add a JSONC parser in `src/main/kotlin/no/item/xp/codegen/tsconfig/` that builds a tree of objects, arrays, strings and other values with source offsets and trailing-comma info, and returns a parse error with the position for invalid input; verify with `./gradlew test --tests '*JsoncParserTest*'` covering `//` and `/* */` comments in every position, escaped keys/strings, trailing commas, empty containers, duplicate keys (last wins) and syntax errors

## 2. Pure tsconfig update

- [x] 2.1 Implement `updateTsConfig(content: String?, entries, indentUnit)`, which returns the new text or "unchanged" plus warnings, by inserting missing array values and object members as text (design §4–5); verify with `*UpdateTsConfigTest*` unit tests, one per scenario in "Create a missing tsconfig.json", "Add missing entries to an existing tsconfig.json" and "Preserve the rest of an existing tsconfig.json" (including CRLF, multi-line arrays, inline arrays, `[]`, comments and trailing comma, all present → unchanged)
- [x] 2.2 Handle unusable input: a parse error gives "unchanged" plus a warning that names the file, and a field of the wrong type is skipped with a warning while the other entries are still added; verify with the "Leave an unusable tsconfig.json alone" scenarios in `*UpdateTsConfigTest*`
- [x] 2.3 Add the function that computes the required strings from the tsconfig directory and output directory (forward slashes, with the absolute-path fallback and a warning when the paths can't be relativised); verify with unit tests for the default `../../../.xp-codegen` and a custom output directory

## 3. Gradle task and wiring

- [x] 3.1 Add `InitTsConfigTask` (`@Input` entries, `@InputFiles` editorconfig candidates, `@OutputFile` tsconfig file, `@DisableCachingByDefault`). It reads the file, calls `updateTsConfig` with the editorconfig indent unit, logs warnings and writes only when the text changed; verify with `./gradlew validatePlugins`
- [x] 3.2 In `CodegenPlugin`, register `initTsConfig` (group `build`, a description), derive its entries from `generateTypeScript.outputDirectory`, share the editorconfig candidate helper, make `generateTypeScript` depend on it and make `processResources` `mustRunAfter` it; verify with `./gradlew check`
- [x] 3.3 Add a TestKit test class (in the style of `IdeaModuleTest`) for the "Run with generateTypeScript" scenarios and the integration cases. It checks that `generateTypeScript --configuration-cache` creates the file, that a second run reports `initTsConfig` UP-TO-DATE, that an edit after a run is fixed, that `enabled = false` leaves no file, that a custom `outputDirectory` gives the right paths, that 4-space `.editorconfig` indentation is used and that `build` (with `processResources`) passes Gradle's dependency validation; verify with `./gradlew test --tests '*InitTsConfigTest*'`
- [x] 3.4 Check that the existing `GenerateCodeSnapshotTest` still passes unchanged (a tsconfig is now created in the temp project but is outside the compared `.xp-codegen` paths); verify with `./gradlew test --tests '*GenerateCodeSnapshotTest*'`

## 4. Documentation

- [x] 4.1 Rewrite the README section "Update ./tsconfig.json". It should describe the automatic `src/main/resources/tsconfig.json` setup and show the resulting file, and cover how to import generated types through `rootDirs`/`paths`, turning it off with `tasks.named("initTsConfig") { enabled = false }`, the `extends`/`include` caveat, the fact that the file is packaged by `processResources` (with an `exclude` example), and ordering for custom tasks that read `src/main/resources`. Verify that the README snippets match the TestKit test output
- [x] 4.2 Update the Architecture section of `CLAUDE.md` with `initTsConfig` and the `tsconfig/` package; verify by reading the section next to `CodegenPlugin.kt`

## 5. Final check

- [x] 5.1 Run `./gradlew ktlintFormat check` and verify that it passes, then try `publishToMavenLocal` against a real XP 8 project that has a commented `tsconfig.json` and verify that the diff only has the added entries

## 6. XP baseline for new files

- [x] 6.1 Add `RequiredLiteral` and `tsConfigBaseline(outputPath, projectPath)`, and make `updateTsConfig` render the baseline when the file is missing and merge only the required entries otherwise (design §5); verify with `*UpdateTsConfigTest*`: the two "create" tests updated to the spec's content, a test that the baseline contains every required entry, and a test for the "No baseline settings in an existing file" scenario
- [x] 6.2 Add the `<project>` path as a second `@Input` of `InitTsConfigTask` (with the same absolute-path fallback as `<output>`), and update `EXPECTED_TSCONFIG` in `InitTsConfigTest`; verify with `./gradlew test --tests '*InitTsConfigTest*'` and `./gradlew validatePlugins`
- [x] 6.3 Update the README tsconfig section with the new-file example, the npm packages it expects (`@enonic-types/global`, `@enonic-types/lib-*`) and that the baseline is only written to new files; also update the `InitTsConfigTask` item in `CLAUDE.md`; verify that the README example matches `EXPECTED_TSCONFIG`
- [x] 6.4 Copy `/home/tomaj/code/enonic/starter-ts` to the scratchpad (with its `node_modules`), delete `src/main/resources/tsconfig.json`, create it with the plugin and run `tsc -p src/main/resources` to check the "Ready for an XP project" scenario; verify 0 errors and no `.js` files written, then run `./gradlew ktlintFormat check` and verify it passes
