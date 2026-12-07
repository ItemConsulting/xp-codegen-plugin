# tsconfig-setup Specification

## Purpose

Keeps the consuming project's `src/main/resources/tsconfig.json` pointing at the generated types, so TypeScript code in
the application resolves them without anyone setting up the configuration by hand.

## Requirements

### Requirement: Required tsconfig entries
The plugin SHALL make sure that `src/main/resources/tsconfig.json` in the consuming project has these entries, where
`<output>` is the relative path from `src/main/resources` to the output directory of `generateTypeScript`, written with
forward slashes:
- `include` has `"**/*"` and `"<output>/**/*.d.ts"`
- `compilerOptions.rootDirs` has `"."` and `"<output>"`
- `compilerOptions.paths["/*"]` has `"./*"` and `"<output>/*"`

#### Scenario: Default output directory
- **WHEN** the output directory is the default `.xp-codegen` in the project directory
- **THEN** `<output>` is `../../../.xp-codegen`

#### Scenario: Custom output directory
- **WHEN** the build script sets the output directory of `generateTypeScript` to `generated/types` in the project directory
- **THEN** `<output>` is `../../../generated/types`, and the entries use that path

### Requirement: Create a missing tsconfig.json
When `src/main/resources/tsconfig.json` does not exist, the plugin SHALL create it with the required entries and an XP
baseline modelled on Enonic's starter-ts. `<project>` is the relative path from the file's directory to the project
directory. Indentation SHALL follow the applicable `.editorconfig` (2 spaces by default), with a final newline.

#### Scenario: No tsconfig.json
- **GIVEN** the project has no `src/main/resources/tsconfig.json` and uses the default output directory
- **WHEN** the build runs `generateTypeScript`
- **THEN** the file exists with this content:
  ```json
  {
    "include": ["**/*", "../../../.xp-codegen/**/*.d.ts"],
    "exclude": ["**/*.d.ts", "assets/**/*.*"],
    "compilerOptions": {
      "target": "ES2015",
      "lib": ["ES5"],
      "rootDirs": [".", "../../../.xp-codegen"],
      "paths": {
        "/lib/xp/*": ["../../../node_modules/@enonic-types/lib-*"],
        "/*": ["./*", "../../../.xp-codegen/*"]
      },
      "types": ["@enonic-types/global"],
      "skipLibCheck": true,
      "noEmit": true
    }
  }
  ```

#### Scenario: Ready for an XP project
- **GIVEN** a created `tsconfig.json`, and the npm packages `@enonic-types/global` and `@enonic-types/lib-*` for the XP libraries the code uses are installed in the project directory
- **WHEN** the developer runs `tsc -p src/main/resources`
- **THEN** imports of `/lib/xp/*`, the XP globals (such as `log`, `app` and `resolve`) and the generated types resolve without errors, and no `.js` files are written

#### Scenario: Indentation from .editorconfig
- **GIVEN** an `.editorconfig` that sets `indent_size = 4` for `*.json`
- **WHEN** the plugin creates `tsconfig.json`
- **THEN** the file is indented with 4 spaces

#### Scenario: A tsconfig.json above applies
- **GIVEN** the project has no `src/main/resources/tsconfig.json`, and a `tsconfig.json` in a directory above it, up to the root project directory (e.g. the project directory)
- **WHEN** the build runs `generateTypeScript`
- **THEN** no file is created, a warning names the existing file, and `generateTypeScript` still runs

### Requirement: Add missing entries to an existing tsconfig.json
When `src/main/resources/tsconfig.json` exists, the plugin SHALL add each required string that is missing at the end of
its array, and create any missing array or object (`include`, `compilerOptions`, `rootDirs`, `paths`, `"/*"`) on the
way. A string that is already in the array SHALL NOT be added again.

#### Scenario: Arrays exist with other values
- **GIVEN** `"include": ["src/**/*.ts"]`
- **WHEN** the plugin updates the file
- **THEN** it is `"include": ["src/**/*.ts", "**/*", "../../../.xp-codegen/**/*.d.ts"]`

#### Scenario: Fields are missing
- **GIVEN** a `tsconfig.json` with `compilerOptions` that has `"strict": true` and no `rootDirs` or `paths`, and no `include`
- **WHEN** the plugin updates the file
- **THEN** `"include": ["**/*", "../../../.xp-codegen/**/*.d.ts"]`, `compilerOptions.rootDirs` and `compilerOptions.paths["/*"]` are added with the required strings, and `"strict": true` is kept

#### Scenario: Other path mappings exist
- **GIVEN** `"paths": { "/lib/*": ["./lib/*"] }`
- **WHEN** the plugin updates the file
- **THEN** a `"/*"` mapping is added next to `"/lib/*"`, which is unchanged

#### Scenario: Entries already present
- **GIVEN** a `tsconfig.json` that already has every required string
- **WHEN** the plugin runs
- **THEN** the file is byte-for-byte unchanged

#### Scenario: No baseline settings in an existing file
- **GIVEN** an existing `tsconfig.json` without `exclude`, `target`, `lib`, `types`, `skipLibCheck`, `noEmit` or a `"/lib/xp/*"` path mapping
- **WHEN** the plugin updates the file
- **THEN** only the required entries are added, and none of those baseline settings are

#### Scenario: The file extends another
- **GIVEN** a `tsconfig.json` with `extends` and without `include`, `compilerOptions.rootDirs` or `compilerOptions.paths`
- **WHEN** the plugin updates the file
- **THEN** those entries are not added, because they would replace the values in the extended file, and a warning for each tells what to add
- **AND** required strings are still added to those entries that the file already has

### Requirement: Keep the files TypeScript included
The required `include` string SHALL be `"**/*"`, which TypeScript uses when there is no `include`, so `.tsx`, `.mts` and
`.cts` files are included too. An `include` that has `"**/*.ts"`, which earlier versions of the plugin added, SHALL count
as having `"**/*"`, so those files aren't changed.

#### Scenario: No include
- **GIVEN** an existing `tsconfig.json` without `include`
- **WHEN** the plugin updates the file
- **THEN** it has `"include": ["**/*", "../../../.xp-codegen/**/*.d.ts"]`

#### Scenario: Created by an earlier version
- **GIVEN** `"include": ["**/*.ts", "../../../.xp-codegen/**/*.d.ts"]` and the other required entries
- **WHEN** the plugin updates the file
- **THEN** the file is unchanged

#### Scenario: Second run
- **GIVEN** a `tsconfig.json` that the plugin created or completed
- **WHEN** the plugin runs again
- **THEN** the file is unchanged

### Requirement: Preserve the rest of an existing tsconfig.json
When the plugin updates an existing `tsconfig.json`, it SHALL change only what it inserts. Comments, whitespace, key
order, existing values, trailing commas and line endings SHALL be kept, and inserted text SHALL follow the indentation
and line style of the surrounding array or object.

#### Scenario: File with comments
- **GIVEN** a `tsconfig.json` with `//` and `/* */` comments and a trailing comma
- **WHEN** the plugin adds missing entries
- **THEN** the comments and the trailing comma are still in the file, and the result is valid JSONC

#### Scenario: Multi-line array
- **GIVEN** an `include` array with one value per line
- **WHEN** the plugin adds a value
- **THEN** the value is on its own line with the same indentation as the existing values

#### Scenario: Windows line endings
- **GIVEN** a `tsconfig.json` with CRLF line endings
- **WHEN** the plugin adds missing entries
- **THEN** every line in the file still ends with CRLF

### Requirement: Leave an unusable tsconfig.json alone
The plugin SHALL NOT fail the build because of the content of `tsconfig.json`. If the file cannot be parsed as JSONC,
it SHALL be left unchanged with a warning. If a field that should hold an array or object holds another type, that
field SHALL be left unchanged with a warning, and the other entries SHALL still be added.

#### Scenario: Invalid JSON
- **GIVEN** a `tsconfig.json` with a syntax error
- **WHEN** the build runs `generateTypeScript`
- **THEN** the build succeeds, the file is unchanged, and the build log has a warning that names the file

#### Scenario: Not UTF-8
- **GIVEN** a `tsconfig.json` that isn't valid UTF-8, e.g. a Latin-1 file with `å` in a comment
- **WHEN** the plugin runs
- **THEN** the file is byte-for-byte unchanged, and a warning says it isn't UTF-8

#### Scenario: Field of the wrong type
- **GIVEN** `"include": "src"` and no `compilerOptions`
- **WHEN** the plugin updates the file
- **THEN** `include` is unchanged, a warning names the `include` field, and `compilerOptions` is added with `rootDirs` and `paths`

### Requirement: Run with generateTypeScript
The tsconfig update SHALL be a separate Gradle task, `initTsConfig`, which runs whenever `generateTypeScript` runs, can
be run on its own, and is skipped when disabled in the build script. It SHALL be up to date, and not run, when neither
the required entries nor the file have changed since it last ran.

#### Scenario: Normal build
- **WHEN** the user runs `generateTypeScript`
- **THEN** `initTsConfig` runs first

#### Scenario: Disabled
- **GIVEN** the build script has `tasks.named("initTsConfig") { enabled = false }`
- **WHEN** the user runs `generateTypeScript`
- **THEN** the types are generated and `tsconfig.json` is not created or changed

#### Scenario: File edited after a run
- **GIVEN** `initTsConfig` has run, and the user then removes `"**/*"` from `include`
- **WHEN** the user runs `generateTypeScript` again
- **THEN** `initTsConfig` runs and adds `"**/*"` again
