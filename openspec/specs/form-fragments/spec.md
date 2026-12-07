# form-fragments Specification

## Purpose

Lets forms reuse form fragments (`cms/form-fragments`) and still get complete types, with each fragment's type
generated once and referenced where that reads better than copying its fields.

## Requirements

### Requirement: Fragment types
Every form fragment SHALL get its own type, like other descriptors, and `cms/form-fragments/index.d.ts` SHALL export all
of them. A fragment can include other fragments, so fragments SHALL be resolved after the fragments they include.

#### Scenario: Fragment that includes a fragment
- **GIVEN** a fragment `address` with the TextLines `street` and `postalCode` and `include: "link"`, where `link` has `url` and `openInNewTab`
- **WHEN** `generateTypeScript` runs
- **THEN** `Address` has `street`, `postalCode`, `url` and `openInNewTab`, and `cms/form-fragments/index.d.ts` exports both `Address` and `Link`

### Requirement: References to fragments
A fragment SHALL be referenced in a form with `include: "<name>"`, or with an item of type `FormFragment` and
`name: "<name>"`.

#### Scenario: FormFragment item
- **GIVEN** a form with `- type: "FormFragment"` and `name: "address"`
- **THEN** it is handled like `- include: "address"`

### Requirement: Inlined fields
A fragment that is included next to other items SHALL have its fields added to the object it is included in, as if
they were written there.

#### Scenario: Fragment among other items
- **GIVEN** a content type with a TextLine `title` and `include: "address"`, where `address` has `street`, `postalCode` and the fields of `link`
- **THEN** the type has the properties `title`, `street`, `postalCode`, `url` and `openInNewTab`

#### Scenario: Fragment in an item set with other items
- **GIVEN** an ItemSet `titledLink` with a TextLine `linkTitle` and `include: "link"`
- **THEN** `titledLink` is an object with `linkTitle` and the fields of `link`

### Requirement: Imported fragment types
When the items of an item set, or of an option in an option set, are only references to existing fragments, the
property SHALL be typed with an `import()` of those fragments' types instead of copying their fields. Several
fragments SHALL be joined as an intersection (`&`). The import path SHALL be the relative path from the generated file
to the fragment's own directory, `cms/form-fragments/<name>` in the output directory.

#### Scenario: Only one fragment
- **GIVEN** a repeatable ItemSet `links` whose only item is `include: "link"`, in `cms/content-types/fragment-usage`
- **THEN** it is `links?: OneOrMany<import("../../form-fragments/link").Link>;`

#### Scenario: Only fragments
- **GIVEN** an ItemSet `linkWithList` with `include: "link"` and `include: "link-list"`
- **THEN** it is `linkWithList?: import("../../form-fragments/link").Link & import("../../form-fragments/link-list").LinkList;`

#### Scenario: Option with only a fragment
- **GIVEN** an option `internal` whose only item is `include: "link"`
- **THEN** the option's property is `internal: import("../../form-fragments/link").Link;`

#### Scenario: Fragment left out of the index
- **GIVEN** the fragments `my-link` and `myLink` in an included jar, so `myLink` isn't exported from the index file
- **WHEN** an ItemSet whose only item is `include: "myLink"` is generated
- **THEN** it is typed with `import("../../form-fragments/myLink").MyLink`, which still works

#### Scenario: Site config
- **GIVEN** `cms/cms.yaml` with an option whose only item is `include: "link"`
- **THEN** the import path in `cms/index.d.ts` is `"./form-fragments"`

### Requirement: Missing fragments
A reference to a fragment that doesn't exist SHALL be ignored with a warning that names the fragment and the
descriptor, and SHALL NOT fail the build. An item set whose only items are missing fragments SHALL be
`Record<string, never>`.

#### Scenario: Missing fragment
- **GIVEN** a content type that includes `missing-fragment`, which doesn't exist
- **WHEN** `generateTypeScript` runs
- **THEN** it logs `Missing form fragment "missing-fragment" is ignored in "<path of the descriptor>"`, and the types are generated

### Requirement: Cyclic fragments
Fragments that include each other in a cycle SHALL fail the build with an error that shows the cycle. A fragment that
includes a fragment in the cycle SHALL fail too, without repeating the error. Errors in other descriptors SHALL be
reported in the same build.

#### Scenario: Fragment includes itself
- **GIVEN** a fragment `cyclic` that includes `cyclic`
- **WHEN** `generateTypeScript` runs
- **THEN** the build fails with `Form fragments have cyclic dependencies and cannot be resolved: cyclic -> cyclic`
