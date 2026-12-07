# Enonic XP Codegen plugin

[![build-test](https://github.com/ItemConsulting/xp-codegen-plugin/actions/workflows/build-test.yml/badge.svg?branch=main)](https://github.com/ItemConsulting/xp-codegen-plugin/actions/workflows/build-test.yml) [![PluginVersion](https://img.shields.io/maven-metadata/v.svg?label=gradle&metadataUrl=https://plugins.gradle.org/m2/no/item/xp/codegen/no.item.xp.codegen.gradle.plugin/maven-metadata.xml)](https://plugins.gradle.org/plugin/no.item.xp.codegen)

This is a Gradle plugin for *Enonic XP 8 projects*. It requires at least **Gradle 9** running on **Java 25**.

> **Note**
> Version 3 of the plugin only supports Enonic XP 8. Use version 2 of the plugin for Enonic XP 7 projects.

The plugin parses the YAML descriptors of the project, and generates **TypeScript types** that can be used in your
server- or client-side code.

This creates a **tight coupling** between your configuration and your code. If you change a YAML file, the TypeScript
files will be regenerated, and it will not compile until you have fixed your code.

This plugin can create types for:

 - Content types (`cms/content-types`)
 - Form fragments (`cms/form-fragments`)
 - Mixins (`cms/mixins`)
 - Pages (`cms/pages`)
 - Parts (`cms/parts`)
 - Layouts (`cms/layouts`)
 - Macros (`cms/macros`)
 - Site config (`cms/cms.yaml`)
 - Tasks (`tasks`)
 - Id provider (`idprovider/idprovider.yaml`)
 - Admin tools (`admin/tools`)
 - Admin extensions (`admin/extensions`)
 - APIs (`apis`)

Descriptors in jars in the `include` configuration are also used, unless the project has a descriptor with the same
path. If several jars have a descriptor with the same path, the one in the jar that comes first in the `include`
configuration is used, and you get a warning that names the jars.

The type names come from the descriptor names, e.g. `my-part` gets `MyPart`. If two descriptors of the same kind get the
same type name, like `my-part` and `myPart`, the build fails and asks you to rename one of them. If both are in jars, the
first one is exported from the index file, and you get a warning.

Every descriptor is validated against the official JSON schemas for Enonic XP 8 (from `com.enonic.xp:core-jsonschema`),
and the build fails if a descriptor is invalid. Problems in descriptors in jars can't be fixed in the project, so they
are warnings: a descriptor that violates the schema still gets its type, and a descriptor with other problems (invalid
YAML, duplicate field names, cyclic form fragments) is left out.

## Usage

To get started add the following to your project's *build.gradle* file:

```groovy
plugins {
  id 'com.enonic.xp.app'
  id 'no.item.xp.codegen' version '3.0.0'
}
```

The `generateTypeScript` task then runs automatically in every build, before:

 - `processResources`, so `build`, `jar`, `deploy` and `enonic project build` always use up-to-date types
 - tasks that run npm, npx, Node.js, Yarn, pnpm or Bun scripts with the
   [node-gradle](https://github.com/node-gradle/gradle-node-plugin) plugin (e.g. a `npmBuild` task of type `NpmTask`),
   so type checks and bundling see the current types. The tasks that install packages don't wait for it.

You can also run it on its own with `./gradlew generateTypeScript`. It is up to date when no descriptor has changed.

If a task runs TypeScript in another way, e.g. an `Exec` task, make it depend on the types yourself:

```groovy
tasks.named('typeCheck') {
  dependsOn generateTypeScript
}
```

## Setup of *tsconfig.json*

The `initTsConfig` task runs before `generateTypeScript`, and makes sure that *src/main/resources/tsconfig.json* has the
entries TypeScript needs to find the generated types. `include` gets `"**/*"`, which TypeScript uses when there is no
`include`, so `.tsx` files are included too. An existing `"**/*.ts"` is accepted instead.
If the file doesn't exist, it is created with those entries and a baseline for XP projects.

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

The file isn't created if a *tsconfig.json* in a directory above it (up to the root project) already applies to
*src/main/resources*, e.g. one in the project directory. Then a warning tells you to add the entries to that file
yourself.

If the file has `extends`, the plugin doesn't add `include`, `compilerOptions.rootDirs` or `compilerOptions.paths` when
they are missing, because TypeScript would then ignore the values in the extended file. A warning shows what to add, so
you can add it together with the values from the extended file. Entries that are already in the file are updated as
usual.

To turn the task off, and manage *tsconfig.json* yourself:

```groovy
tasks.named("initTsConfig") { enabled = false }
```

## Examples

### Generating TypeScript types

Here is an example of how a YAML file is used to create a TypeScript type.

We have created a content type for `Article` in the file **cms/content-types/article/article.yaml**:

```yaml
kind: "ContentType"
title: "Article"
superType: "base:structured"
form:
  - type: "TextLine"
    name: "title"
    label: "Title of the article"
    occurrences:
      min: 1
      max: 1

  - type: "HtmlArea"
    name: "body"
    label: "Main text body"
```

We can then run the `./gradlew generateTypeScript` task, which will generate a new file in
**.xp-codegen/cms/content-types/article/index.d.ts** with the following content:

```typescript
export type Article = {
  /**
   * Title of the article
   */
  title: string;

  /**
   * Main text body
   */
  body?: string;
};
```

### Repeated fields

XP stores a single value as the value itself, not as an array with one value. A field that can have several values
therefore accepts both: `Array<string> | string` for inputs, and `OneOrMany<...>` for item sets, option sets and form
fragments. `OneOrMany` is declared at the top of the files that use it, so the object type is only written once.

```typescript
type OneOrMany<T> = Array<T> | T;
export {};

export type Article = {
  /**
   * Tags
   */
  tags?: Array<string> | string;

  /**
   * Links
   */
  links?: OneOrMany<{
    /**
     * Url
     */
    url?: string;
  }>;
};
```

Use a helper like `forceArray(value: T | Array<T> | undefined): Array<T>` to always get an array.

### Option sets

A single-select option set is a union with one object per option, where `_selected` tells you which option is
selected. Only the selected options are stored, so in a multi-select option set the property of every option is
optional, and `_selected` is a single string when only one option is selected. Unless `selection.min` is 1 or more, an
option set can be stored with no option selected, as an empty object: a single-select option set then also accepts
`Record<string, never>`, and the `_selected` of a multi-select option set is optional.

```typescript
export type Article = {
  /**
   * Link
   */
  link?:
    | {
        /**
         * Selected
         */
        _selected: "internal";

        /**
         * Internal
         */
        internal: {
          /**
           * Content
           */
          content?: string;
        };
      }
    | {
        /**
         * Selected
         */
        _selected: "none";

        /**
         * None
         */
        none: Record<string, never>;
      }
    | Record<string, never>;
};
```

### Configuration options

The following configuration options can be used:

  * *declareGlobals* (`boolean`) – If `true` the parts, pages, layouts and mixins are added to the global interfaces
    `XpPartMap`, `XpPageMap`, `XpLayoutMap` and `XpMixin`. The default is `false`, since `@enonic-types/core` 8 declares
    these as type aliases that can't be extended.
  * *failOnSchemaViolations* (`boolean`) – If `false`, descriptors in the project that don't match the JSON schemas of
    XP are reported as warnings, and types are generated for them anyway. The default is `true`, so they fail the
    build. Descriptors in jars in the `include` configuration are always warnings, since they can't be fixed in the
    project.

```groovy
generateTypeScript {
  declareGlobals = true
  failOnSchemaViolations = false
}
```

The `appName` property of the project (usually set in *gradle.properties*) is used as the key in the maps of content
types, parts, pages, layouts and mixins.

### Indentation and quotes

The generated files are indented according to the `indent_style` and `indent_size` in the
[.editorconfig](https://editorconfig.org/) files of the project. Without an *.editorconfig* file, two spaces are used.

If `quote_type` is `single`, the string literals in the generated files use `'` instead of `"`.

```ini
[*.ts]
indent_style = tab
quote_type = single
```

### IntelliJ IDEA

The plugin applies Gradle's `idea` plugin, and marks the output directory as a *generated sources root*. IntelliJ IDEA
then warns that the changes will be lost if you try to edit one of the generated files.

### Index files and maps of descriptors

Each kind of descriptor gets an index file that re-exports the types of all the descriptors of that kind, e.g.
*.xp-codegen/cms/parts/index.d.ts* or *.xp-codegen/apis/index.d.ts*, so you can import them from one place.

If the project has an `appName`, the index files of parts, pages, layouts and mixins export a map of the descriptors
(`PartMap`, `PageMap`, `LayoutMap` and `MixinMap`), and the content types are added to the global
`XP.ContentTypes` interface.

```typescript
// .xp-codegen/cms/parts/index.d.ts
export type ArticleView = import("./article-view").ArticleView;

export type PartMap = {
  "com.myproject:article-view": ArticleView;
};
```

### Using the generated types

Here we can see an example of using the generated types in a part specified in
**"./cms/parts/article-view/article-view.yaml"**.

```typescript
// We can import the generated Article type from "./cms/content-types/index.d.ts"
import type { Article } from "../../content-types";
// We can import the shape of the part config from "./index.d.ts"
import type { ArticleView } from ".";
// imports from XP libraries:
import { getContent, getComponent } from "/lib/xp/portal";
import type { Content, PartComponent, Request, Response } from "@enonic-types/core";

type PartArticleView = PartComponent<"com.myproject:article-view", ArticleView>;

export function GET(req: Request): Response {
  const content = getContent<Content<Article, "com.myproject:article">>();
  const part = getComponent<PartArticleView>();

  assertIsDefined(content);
  assertIsDefined(part);

  return {
    status: 200,
    body: `<h1>${content.data.title}</h1>`,
  };
}

function assertIsDefined<T>(value: T): asserts value is NonNullable<T> {
  if (value === undefined || value === null) {
    throw new Error(`${value} is not defined`);
  }
}
```

## Development

### Local manual testing

To test this plugin locally you can run the following task to publish the plugin locally on your machine.

```bash
./gradlew publishToMavenLocal
```

Then – in your Enonic-project – you can add the following to the top of your settings.gradle file to use the plugin:

```groovy
pluginManagement {
  repositories {
    mavenLocal()
    gradlePluginPortal()
  }
}
```

To use the plugin your can just run the following task:

```bash
./gradlew generateTypeScript
```

### Running tests

To run the unit tests, linting and plugin verification in the project you can run:

```bash
./gradlew test
./gradlew ktlintFormat
./gradlew validatePlugins
```

You should always run `./gradlew ktlintFormat` before committing code to git!

### Snapshot tests

The snapshot tests in *src/test/kotlin/no/item/xp/codegen/snapshots* run the plugin with Gradle TestKit on the projects
in *src/test/snapshots/&lt;name&gt;/input*, and compare every generated file with the files in
*src/test/snapshots/&lt;name&gt;/expected*. If *src/test/snapshots/&lt;name&gt;/jar* exists, it is added to the project as a jar
in the `include` configuration.

When you change the generated code on purpose, you can replace the expected files with the current output, and review
the changes with `git diff`:

```bash
./gradlew test -PupdateSnapshots=true
```

### JSON schemas

The JSON schemas for the descriptors are extracted from `com.enonic.xp:core-jsonschema` and bundled in the plugin. To
use the schemas from a newer version of Enonic XP, update `xpVersion` in *build.gradle.kts*.

### Publishing to plugin portal

To publish to the plugin portal, you first need to set up your local api-keys. Instructions can be found in the
[plugin documentation](https://plugins.gradle.org/docs/submit).

Then you can run the following to submit the plugin to the plugin portal:

```bash
./gradlew publishPlugins
```
