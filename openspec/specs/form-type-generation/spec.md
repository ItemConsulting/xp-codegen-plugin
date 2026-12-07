# form-type-generation Specification

## Purpose

Turns the form of each descriptor into an exported TypeScript type, so application code that reads content data,
component config, site config or macro params is type-checked against the descriptors.

## Requirements

### Requirement: One type per descriptor
The plugin SHALL write `<descriptor directory>/index.d.ts` in the output directory for every descriptor, which exports a
type for its form named after the descriptor. Content types, form fragments, mixins, pages, parts, layouts, macros,
tasks, the id provider, admin tools, admin extensions and APIs get such a type. A descriptor without a form, or with an
empty form, SHALL get `Record<string, never>`.

#### Scenario: Content type
- **GIVEN** `cms/content-types/article/article.yaml`
- **WHEN** `generateTypeScript` runs
- **THEN** `.xp-codegen/cms/content-types/article/index.d.ts` contains `export type Article = { ... };`

#### Scenario: No form
- **GIVEN** a content type `no-form` without `form`
- **WHEN** `generateTypeScript` runs
- **THEN** its file contains `export type NoForm = Record<string, never>;`

### Requirement: Type names
The type name SHALL be the descriptor name in PascalCase: each part between hyphens starts with an upper-case letter.
Leading underscores SHALL be kept, and a name that starts with a digit SHALL get a leading underscore.

#### Scenario: Names are converted
- **GIVEN** descriptors named `my-content-type`, `2-columns` and `_blocks-intro`
- **WHEN** the types are generated
- **THEN** they are named `MyContentType`, `_2Columns` and `_BlocksIntro`

### Requirement: Field names and comments
Every input, item set and option set with a `name` SHALL become a property with that name. Items without a name SHALL
be skipped. A name that isn't a valid identifier (letters, digits, `_` and `$`, not starting with a digit) SHALL be
quoted. The `label` (a string, or the `text` of a localized label) SHALL be
written as a JSDoc comment above the property, with `*/` escaped so the comment isn't closed early.

#### Scenario: Label as comment
- **GIVEN** a TextLine `title` with `label: "Title"`
- **WHEN** the type is generated
- **THEN** the property is preceded by `/**\n * Title\n */`

#### Scenario: Hyphenated name
- **GIVEN** a TextLine named `my-field`
- **WHEN** the type is generated
- **THEN** the property is `"my-field"?: string;`

#### Scenario: Name starting with a digit
- **GIVEN** a TextLine named `2columns`
- **THEN** the property is `"2columns"?: string;`

### Requirement: Occurrences
A property SHALL be optional (`?`) unless `occurrences.min` is 1 or more. A property SHALL accept several values unless
`occurrences.max` is 1 or missing. Since XP stores a single value as the value itself, not as an array, it SHALL also
accept a single value: inputs as `Array<T> | T`, and item sets, option sets and form fragment references as
`OneOrMany<...>`, so the object type is only written once.

#### Scenario: Optional by default
- **GIVEN** a TextLine `textLine` without `occurrences`
- **THEN** it is `textLine?: string;`

#### Scenario: Required and repeatable
- **GIVEN** a TextLine `requiredTextLines` with `occurrences: { min: 1, max: 0 }`
- **THEN** it is `requiredTextLines: Array<string> | string;`

#### Scenario: Repeatable item set
- **GIVEN** an ItemSet `entries` with `occurrences: { min: 0, max: 0 }` and a TextLine `label`
- **THEN** it is `entries?: OneOrMany<{ label?: string; }>;`

### Requirement: The OneOrMany helper type
A file that uses `OneOrMany` SHALL start with `type OneOrMany<T> = Array<T> | T;` and `export {};`, which keeps
`OneOrMany` from being exported. Other files SHALL NOT declare it.

#### Scenario: Helper type
- **GIVEN** a content type with a repeatable ItemSet
- **WHEN** the type is generated
- **THEN** its file starts with `type OneOrMany<T> = Array<T> | T;` followed by `export {};`

#### Scenario: No repeatable sets
- **GIVEN** a content type with only inputs
- **THEN** its file doesn't declare `OneOrMany`

### Requirement: String inputs
The input types `TextLine`, `TextArea`, `HtmlArea`, `Date`, `Time`, `DateTime`, `Instant`, `GeoPoint`,
`ContentSelector`, `ImageSelector`, `MediaSelector`, `AttachmentUploader`, `CustomSelector`, `Tag`, `ContentTypeFilter`
and `PrincipalSelector` SHALL be `string`. Input type names SHALL be matched case-insensitively.

#### Scenario: Date
- **GIVEN** an input `date` of type `Date`
- **THEN** it is `date?: string;`

### Requirement: Other inputs
`Long` and `Double` SHALL be `number`. `CheckBox` SHALL be `boolean`, always required and never an array. Any other
input type, except the option inputs, SHALL be `unknown`.

#### Scenario: Check box
- **GIVEN** a CheckBox `checkBox` without `occurrences`
- **THEN** it is `checkBox: boolean;`

#### Scenario: Unknown input type
- **GIVEN** an input with a type the plugin doesn't know
- **THEN** its property has the type `unknown`

### Requirement: Option inputs
A `ComboBox` and a `RadioButton` SHALL be a union of the `value`s of their `options`, each written once as an escaped
string literal. A `RadioButton` SHALL never be an array. A union without values SHALL be `never`.

#### Scenario: Combo box
- **GIVEN** a ComboBox `comboBox` with `occurrences: { min: 0, max: 0 }` and the option values `one`, `two` and `one`
- **THEN** it is `comboBox?: Array<"one" | "two"> | "one" | "two";`, where each value is only written once

#### Scenario: Option values with quotes
- **GIVEN** a RadioButton with the option values `don't` and `say "hi"`
- **THEN** the union is `"don't" | "say \"hi\""`

### Requirement: Field sets
The items of a `FieldSet` SHALL be added to the object the field set is in, since a field set only groups inputs in the
form.

#### Scenario: Field set is flattened
- **GIVEN** a FieldSet with a TextLine `fieldSetTitle`
- **THEN** `fieldSetTitle` is a property of the type itself

### Requirement: Item sets
An `ItemSet` SHALL be a property whose type is an object with its items. An item set without items SHALL be
`Record<string, never>`.

#### Scenario: Nested item sets
- **GIVEN** an ItemSet `contact` with a TextLine `email` and a repeatable ItemSet `phoneNumbers`
- **THEN** `contact` is `{ email?: string; phoneNumbers?: OneOrMany<{ ... }>; }`

### Requirement: Single-select option sets
An `OptionSet` whose `selection.max` is 1 or missing SHALL be a union with one object per option. Each object SHALL have
`_selected` with the name of the option, and a required property named after the option with the option's items, since
XP always stores the selected option. An option without items SHALL be `Record<string, never>`, since XP stores it as an
empty object.

#### Scenario: Single select
- **GIVEN** an OptionSet `singleSelect` with `selection: { min: 1, max: 1 }` and the options `none` (no items) and `text` (a TextArea `text`)
- **THEN** it is `{ _selected: "none"; none: Record<string, never>; } | { _selected: "text"; text: { text?: string; }; }`

### Requirement: Option sets without options
An option set without options SHALL be `Record<string, never>`, since nothing can be selected and it is stored as an
empty object, or `never` if `selection.min` is 1 or more.

#### Scenario: No options
- **GIVEN** an OptionSet `empty` without options or `selection`
- **THEN** it is `empty?: Record<string, never>;`

### Requirement: No selected option
Unless `selection.min` is 1 or more, an option set can be stored without a selected option, as an empty object. XP
defaults to `selection.min` 0. A single-select option set SHALL then also accept `Record<string, never>`, and the
`_selected` of a multi-select option set SHALL be optional.

#### Scenario: Single select without selection
- **GIVEN** an OptionSet `optionalSingleSelect` without `selection`, with the options `yes` and `no`
- **THEN** it is `{ _selected: "yes"; yes: Record<string, never>; } | { _selected: "no"; no: Record<string, never>; } | Record<string, never>`

#### Scenario: Multi select with selection.min 0
- **GIVEN** an OptionSet `multiSelect` with `selection: { min: 0, max: 0 }`
- **THEN** its `_selected` is optional

### Requirement: Multi-select option sets
An `OptionSet` whose `selection.max` is not 1 SHALL be an object with `_selected` as a union of the option names, as
`Array<T> | T` because a single selected option is stored as a string, and an optional property for every option, typed
like in a single-select option set. The options SHALL be optional because XP only stores the selected ones.

#### Scenario: Multi select
- **GIVEN** an OptionSet `multiSelect` with `selection: { min: 1, max: 0 }` and the options `first` and `second`
- **THEN** it is `{ _selected: Array<"first" | "second"> | "first" | "second"; first?: ...; second?: ...; }`

### Requirement: Duplicate field names
Two properties with the same name in the same object SHALL fail the build, naming the fields and the descriptor. This
includes names that come from field sets and form fragments, which are added to the same object.

#### Scenario: Name used twice
- **GIVEN** a content type with a TextLine `title` and a TextArea `title`
- **WHEN** `generateTypeScript` runs
- **THEN** the build fails with `Duplicate field name "title" in "cms/content-types/article/article.yaml"`

### Requirement: Duplicate option names
Two options with the same name in the same option set SHALL fail the build, naming the options, the option set and the
descriptor, since they would become duplicate properties and `_selected` values.

#### Scenario: Option used twice
- **GIVEN** an OptionSet `link` in `article.yaml` with two options named `internal`
- **WHEN** `generateTypeScript` runs
- **THEN** the build fails with `Duplicate option name "internal" in option set "link" in "cms/content-types/article/article.yaml"`

### Requirement: Macro params are optional strings
The params of a macro come from the HTML area as text, and can be left out. Number, boolean and unknown inputs in a
macro's form SHALL be `string`, and every param SHALL be optional, whatever its `occurrences.min` is. Other types and
whether a param accepts several values SHALL be kept.

#### Scenario: Number in a macro
- **GIVEN** a macro `youtube` with a Long `width`
- **THEN** it is `width?: string;`

#### Scenario: Required param
- **GIVEN** a macro with a TextLine `url` with `occurrences: { min: 1, max: 1 }` and a CheckBox `autoplay`
- **THEN** they are `url?: string;` and `autoplay?: string;`
