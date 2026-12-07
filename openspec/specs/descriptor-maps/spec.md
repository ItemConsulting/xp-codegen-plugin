# descriptor-maps Specification

## Purpose

Gives each kind of descriptor an index file to import from, and maps from descriptor key to type, so code that is
generic over content types, components or mixins (and `@enonic-types/core`) can look up the right type by key.

## Requirements

### Requirement: Index files
For content types, parts, pages, layouts, form fragments, mixins, macros, tasks, admin tools, admin extensions and APIs,
the plugin SHALL write `index.d.ts` in the kind's directory (e.g. `.xp-codegen/cms/parts/index.d.ts`), which re-exports the type of every descriptor of that kind, sorted
by name. No index file SHALL be written for a kind without descriptors.

#### Scenario: Parts index
- **GIVEN** the part `article-view`
- **WHEN** `generateTypeScript` runs
- **THEN** `.xp-codegen/cms/parts/index.d.ts` contains `export type ArticleView = import("./article-view").ArticleView;`

#### Scenario: APIs index
- **GIVEN** the API `search`
- **WHEN** `generateTypeScript` runs
- **THEN** `.xp-codegen/apis/index.d.ts` is `export type Search = import("./search").Search;`

### Requirement: Type name collisions
Two descriptors of a kind with an index file can get the same type name, e.g. `my-part` and `myPart` both get
`MyPart`. If at least one of them is in the project, the build SHALL fail with an error naming the descriptors, since it
can be renamed. If all of them are in included jars, the first one SHALL be exported from the index file, the others
SHALL be left out of the exports with a warning, and the maps SHALL refer to them with an `import()` of their own file.

#### Scenario: Collision in the project
- **GIVEN** the parts `my-part` and `myPart` in the project
- **WHEN** `generateTypeScript` runs
- **THEN** the build fails with `Descriptors "cms/parts/my-part/my-part.yaml" and "cms/parts/myPart/myPart.yaml" both get the type name "MyPart". Rename one of them.`

#### Scenario: Collision in jars
- **GIVEN** the parts `my-part` and `myPart` in an included jar, and `appName=com.example`
- **WHEN** `generateTypeScript` runs
- **THEN** `cms/parts/index.d.ts` exports `MyPart` from `./my-part`, `PartMap` has `"com.example:myPart": import("./myPart").MyPart`, and a warning is shown

### Requirement: Descriptor keys from appName
The keys of the maps SHALL be `<appName>:<descriptor name>`, where `appName` is the project property of that name. When
the project has no `appName`, the maps and the global declarations SHALL be left out, and the index files only have the
exports.

#### Scenario: No appName
- **GIVEN** a project without `appName`
- **WHEN** `generateTypeScript` runs
- **THEN** the index files only re-export the types

### Requirement: Content types in XP.ContentTypes
The content types index SHALL add every content type to the global `XP.ContentTypes` interface.

#### Scenario: Content type map
- **GIVEN** `appName=no.item.example` and the content type `sets`
- **THEN** `cms/content-types/index.d.ts` declares `declare global { namespace XP { interface ContentTypes { "no.item.example:sets": Sets; } } }`

### Requirement: Component maps
The index files of parts, pages and layouts SHALL export the maps `PartMap`, `PageMap` and `LayoutMap`, from descriptor
key to type.

#### Scenario: Part map
- **GIVEN** `appName=no.item.example` and the part `article-view`
- **THEN** `cms/parts/index.d.ts` contains `export type PartMap = { "no.item.example:article-view": ArticleView; };`

### Requirement: Mixin map
The mixins index SHALL export `MixinMap`, which groups the mixins under an optional key named after the application,
with the dots in `appName` replaced by `-`, like `Content.x`. Each mixin SHALL be an optional property named after the
mixin.

#### Scenario: Mixin map
- **GIVEN** `appName=no.item.example` and the mixins `menu-item` and `seo`
- **THEN** `MixinMap` is `{ "no-item-example"?: { "menu-item"?: MenuItem; seo?: Seo; }; }`

### Requirement: Global component and mixin interfaces
When `declareGlobals` is `true`, the parts, pages, layouts and mixins SHALL also be added to the global interfaces
`XpPartMap`, `XpPageMap`, `XpLayoutMap` and `XpMixin`. The default is `false`, since `@enonic-types/core` 8 declares
these as type aliases that can't be extended.

#### Scenario: declareGlobals
- **GIVEN** `generateTypeScript { declareGlobals = true }`, `appName=no.item.example` and the part `article-view`
- **THEN** `cms/parts/index.d.ts` also contains `declare global { interface XpPartMap { "no.item.example:article-view": ArticleView; } }`

### Requirement: Site config
The form of `cms/cms.yaml` SHALL be generated as the global `XP.SiteConfig` interface in `.xp-codegen/cms/index.d.ts`,
together with `export type SiteConfig = XP.SiteConfig;`. A `cms.yaml` without form fields SHALL declare an empty
interface. This does not depend on `appName`.

#### Scenario: Site config
- **GIVEN** `cms/cms.yaml` with a TextLine `googleAnalyticsId`
- **THEN** `cms/index.d.ts` declares `interface SiteConfig { googleAnalyticsId?: string; }` in `namespace XP`
