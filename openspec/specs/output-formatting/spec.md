# output-formatting Specification

## Purpose

Writes the generated files in the project's own code style, so they match the rest of the code and formatters and
linters don't fight them, and keeps the output directory in step with the descriptors.

## Requirements

### Requirement: Indentation from .editorconfig
Each generated file SHALL be indented according to the `.editorconfig` files that apply to it: `indent_style = tab`
uses tabs, otherwise `indent_size` spaces (or `tab_width` if `indent_size` is `tab`). Without a setting, two spaces SHALL
be used. If the `.editorconfig` files can't be read, the default SHALL be used with a warning.

#### Scenario: Tabs
- **GIVEN** an `.editorconfig` in the project directory with `indent_style = tab` for `*.ts`
- **WHEN** `generateTypeScript` runs
- **THEN** the generated files are indented with tabs

#### Scenario: No .editorconfig
- **GIVEN** a project without `.editorconfig` files
- **THEN** the generated files are indented with two spaces

### Requirement: Quotes from .editorconfig
When `quote_type = single` applies to a generated file, its string literals SHALL use `'` instead of `"`, with `'`
escaped and `\"` unescaped inside them. Comments SHALL be left unchanged. Without the setting, `"` SHALL be used.

#### Scenario: Single quotes
- **GIVEN** an `.editorconfig` with `quote_type = single` and a ComboBox with the values `news` and `don't`
- **WHEN** `generateTypeScript` runs
- **THEN** the union is `'news' | 'don\'t'`, and a label `Say "hi"` in a comment is unchanged

### Requirement: The output directory belongs to the plugin
The output directory SHALL only hold generated files. Before writing, the plugin SHALL delete every `.d.ts` file and
every empty directory in it, so types of removed descriptors disappear. Other files, such as an `.editorconfig`, SHALL be
kept.

#### Scenario: Removed descriptor
- **GIVEN** the types have been generated, and the content type `article` is then removed
- **WHEN** `generateTypeScript` runs
- **THEN** `.xp-codegen/cms/content-types/article/` no longer exists

### Requirement: Formatting changes are picked up
Changing an `.editorconfig` that applies to the generated files SHALL make `generateTypeScript` run again: one in the
output directory, in a directory under it, or in one of its parent directories.

#### Scenario: .editorconfig added to a custom output directory
- **GIVEN** `outputDirectory` is `generated/types`, and the types have been generated
- **WHEN** `generated/types/.editorconfig` with `indent_style = tab` is added, and the build runs again
- **THEN** `generateTypeScript` isn't up to date, and the files are indented with tabs
