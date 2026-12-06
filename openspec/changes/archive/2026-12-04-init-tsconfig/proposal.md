# Proposal

## Why

The generated types in `.xp-codegen/` only help if TypeScript in `src/main/resources` can find them. Today every
project has to set up `include`, `rootDirs` and `paths` in its `tsconfig.json` by hand, following the README. That is
easy to get wrong and goes out of date when the output directory changes. The plugin knows where it writes the types,
so it can keep `src/main/resources/tsconfig.json` pointing at them.

## What Changes

- New Gradle task that creates `src/main/resources/tsconfig.json` in the consuming project if it does not exist, with
  these entries:
  - `include`: `"**/*.ts"` and `"<output>/**/*.d.ts"`
  - `compilerOptions.rootDirs`: `"."` and `"<output>"`
  - `compilerOptions.paths["/*"]`: `"./*"` and `"<output>/*"`

  `<output>` is the relative path from `src/main/resources` to the output directory of `generateTypeScript`. With the
  default `.xp-codegen` that is `../../../.xp-codegen`.
- A new file also gets an XP baseline modelled on Enonic's starter-ts, so a developer can type-check without editing
  it: `exclude` (`**/*.d.ts`, `assets/**/*.*`), `target` `ES2015`, `lib` `["ES5"]`, a `"/lib/xp/*"` path mapping to
  `@enonic-types/lib-*` in `node_modules`, `types` `["@enonic-types/global"]`, `skipLibCheck` and `noEmit`.
- If the file exists, only the three codegen entries are added where they are missing, and the baseline is never added
  to an existing file. Missing strings are added to the existing arrays, and missing arrays and objects are created.
  Nothing that is already there is removed, reordered or duplicated.
- An existing file is edited in place, so comments, formatting, key order and trailing commas survive (the file is
  read as JSONC, like TypeScript does).
- `generateTypeScript` depends on the new task, so it runs on every build. It can also be run on its own or turned off.
- The README section "Update ./tsconfig.json" is rewritten to describe the automatic setup.

## Capabilities

### New Capabilities
- `tsconfig-setup`: how the plugin creates and updates the consuming project's `src/main/resources/tsconfig.json` so
  that TypeScript resolves the generated types.

### Modified Capabilities

## Impact

- `CodegenPlugin.kt`: registers the new task and makes `generateTypeScript` depend on it.
- New code for the task and for editing JSONC in place. No new dependencies; ec4j (already used) decides the
  indentation of a new file.
- New tests: unit tests for the JSONC edits and a Gradle TestKit test for the task.
- `README.md`: the tsconfig section.
- A new file assumes the npm packages `@enonic-types/global` and `@enonic-types/lib-*` are installed in the project
  directory. The plugin does not change `package.json`.
- Consuming projects: on the first build after upgrading, `src/main/resources/tsconfig.json` is created or changed.
  Projects that already have the entries see no change.
