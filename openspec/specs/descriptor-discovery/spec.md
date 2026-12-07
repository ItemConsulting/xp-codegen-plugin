# descriptor-discovery Specification

## Purpose

Finds the YAML descriptors of the application and of the libraries it includes, the same way XP finds them, so types
are generated for exactly the descriptors the application has at runtime.

## Requirements

### Requirement: Descriptor locations
A file in the `main` resource directories SHALL be a descriptor if its relative path is `<dir>/<name>/<name>.yaml` or
`.yml`, where `<dir>` is `cms/content-types`, `cms/form-fragments`, `cms/mixins`, `cms/pages`, `cms/parts`,
`cms/layouts`, `cms/macros`, `tasks`, `admin/tools`, `admin/extensions` or `apis`, like `DescriptorKeyLocator` in XP.
Other YAML files SHALL be ignored.

#### Scenario: Part descriptor
- **GIVEN** `src/main/resources/cms/parts/article-view/article-view.yaml`
- **WHEN** `generateTypeScript` runs
- **THEN** a type is generated for the part `article-view`

#### Scenario: File name differs from the directory
- **GIVEN** `src/main/resources/cms/parts/article-view/other.yaml`
- **WHEN** `generateTypeScript` runs
- **THEN** no type is generated for it

#### Scenario: .yml extension
- **GIVEN** `src/main/resources/cms/content-types/article/article.yml`
- **THEN** it is read like `article.yaml`

### Requirement: Single descriptors
The plugin SHALL also read `cms/cms.yaml` (the site config) and `idprovider/idprovider.yaml`, or the same files with
`.yml`.

#### Scenario: Site config
- **GIVEN** `src/main/resources/cms/cms.yaml`
- **WHEN** `generateTypeScript` runs
- **THEN** the site config type is generated from it

### Requirement: Output paths
The generated file for a descriptor SHALL be `index.d.ts` in the same directory, relative to the output directory, as
the descriptor is relative to the resource directory.

#### Scenario: Paths
- **GIVEN** the descriptors `cms/content-types/article/article.yaml`, `cms/cms.yaml` and `idprovider/idprovider.yaml`
- **THEN** the generated files are `.xp-codegen/cms/content-types/article/index.d.ts`, `.xp-codegen/cms/index.d.ts` and `.xp-codegen/idprovider/index.d.ts`

### Requirement: Descriptors in included jars
The plugin SHALL also read the descriptors in the jars of the `include` configuration, at the same paths relative to the
root of the jar, and generate types for them as if they were in the project.

#### Scenario: Library with a content type
- **GIVEN** a jar in `include` that has `cms/content-types/jar-article/jar-article.yaml`
- **WHEN** `generateTypeScript` runs
- **THEN** `.xp-codegen/cms/content-types/jar-article/index.d.ts` is generated, and `JarArticle` is in the content types index

### Requirement: Precedence
A descriptor in the project SHALL replace a descriptor at the same path in a jar, whether it ends in `.yaml` or `.yml`.
If several jars have a descriptor at the same path, the one in the first jar SHALL be used, like on a classpath, and a
warning SHALL name the path, the jars and the jar that is used, since the order of the jars is hard to see. A project
descriptor that replaces a jar descriptor SHALL NOT give a warning. The same jar file SHALL only be read once.

#### Scenario: Project overrides a jar
- **GIVEN** `cms/content-types/article/article.yaml` both in the project and in an included jar
- **WHEN** `generateTypeScript` runs
- **THEN** the type is generated from the project's descriptor

#### Scenario: Two jars with the same descriptor
- **GIVEN** the jars `first.jar` and `second.jar` in `include` that both have `cms/parts/teaser/teaser.yaml`
- **THEN** the type is generated from the one in `first.jar`, with the warning `"cms/parts/teaser/teaser" is in several included jars (first.jar, second.jar). The one in first.jar is used, because it comes first in the include configuration.`
