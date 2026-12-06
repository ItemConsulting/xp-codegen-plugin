# Enonic XP Codegen plugin

![build-test](https://github.com/ItemConsulting/xp-codegen-plugin/workflows/build-test/badge.svg?branch=main) [![PluginVersion](https://img.shields.io/maven-metadata/v.svg?label=gradle&metadataUrl=https://plugins.gradle.org/m2/no/item/xp/codegen/no.item.xp.codegen.gradle.plugin/maven-metadata.xml)](https://plugins.gradle.org/plugin/no.item.xp.codegen)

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
path.

Every descriptor is validated against the official JSON schemas for Enonic XP 8 (from `com.enonic.xp:core-jsonschema`),
and the build fails if a descriptor is invalid.

## Usage

To get started add the following to your project's *build.gradle* file:

```groovy
plugins {
  id 'com.enonic.xp.app'
  id 'no.item.xp.codegen' version '3.0.0'
}

jar {
  // Add this before your TypeScript build task
  dependsOn += generateTypeScript
}

// Add dependency to npm tasks too
tasks.register('npmBuild', NpmTask) {
  dependsOn npmInstall, generateTypeScript
  ...
}
```

## Setup of *tsconfig.json*

The `initTsConfig` task runs before `generateTypeScript`, and makes sure that *src/main/resources/tsconfig.json* has the
entries TypeScript needs to find the generated types. If the file has no `include`, it gets
`"include": ["**/*", "../../../.xp-codegen/**/*.d.ts"]`, so the files TypeScript included before are still included.
If the file doesn't exist, it is created with those entries and a baseline for XP projects.

```json
{
  "include": ["**/*.ts", "../../../.xp-codegen/**/*.d.ts"],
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

### Maps of descriptors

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
