# descriptor-validation Specification

## Purpose

Catches broken descriptors at build time, with messages that name the file, and reports every problem in one build
instead of one at a time.

## Requirements

### Requirement: Readable YAML
A descriptor that can't be read or parsed as YAML SHALL fail the build with `Can't read "<path>": <cause>`.

#### Scenario: Invalid YAML
- **GIVEN** a descriptor with a YAML syntax error
- **WHEN** `generateTypeScript` runs
- **THEN** the build fails, and the message names the descriptor and the parse error

### Requirement: Schema validation
Every descriptor SHALL be validated against the JSON schema of its kind from `com.enonic.xp:core-jsonschema`, bundled
in the plugin for the XP version it was built with. A violation SHALL be reported as `"<path>" is not a valid
descriptor:` followed by one line per problem.

#### Scenario: Unknown property
- **GIVEN** a content type with a property that isn't in the schema, e.g. `unknownProperty: true`
- **WHEN** `generateTypeScript` runs
- **THEN** the build fails with `"cms/content-types/article/article.yaml" is not a valid descriptor:` and the problem

### Requirement: Schema violations as warnings
Schema violations in descriptors from jars in the `include` configuration SHALL be warnings, since they can't be fixed
in the project. When `failOnSchemaViolations` is `false`, violations in the project's descriptors SHALL be warnings too.
The default is `true`. A descriptor with a violation that is a warning SHALL still get its type.

#### Scenario: Violation in a jar
- **GIVEN** a jar in `include` with a content type that violates the schema
- **WHEN** `generateTypeScript` runs
- **THEN** the violation is logged as a warning, the build succeeds, and the type is generated

#### Scenario: Violations don't fail the build
- **GIVEN** `generateTypeScript { failOnSchemaViolations = false }` and a project descriptor that violates the schema
- **WHEN** `generateTypeScript` runs
- **THEN** the violation is logged as a warning, the build succeeds, and the type is generated

### Requirement: All errors in one build
One invalid descriptor SHALL NOT stop the others from being checked. The build SHALL fail with all errors at once:
unreadable YAML, schema violations, errors in form fragments and duplicate field names. When the build fails, the
previously generated files SHALL be left as they were.

#### Scenario: Errors in several descriptors
- **GIVEN** a content type that violates the schema, and another content type with a duplicate field name
- **WHEN** `generateTypeScript` runs
- **THEN** the build fails with both errors

#### Scenario: Several invalid descriptors
- **GIVEN** an invalid content type and an invalid part
- **WHEN** `generateTypeScript` runs
- **THEN** the message names both `"cms/content-types/article/article.yaml"` and `"cms/parts/article-view/article-view.yaml"`

### Requirement: Other problems in jars are warnings
Problems in a descriptor from a jar in the `include` configuration SHALL be warnings, since they can't be fixed in the
project, and the descriptor SHALL be left out: it gets no type file, and isn't in the index files or the maps. This
covers YAML that can't be read, duplicate field or option names, and cycles between form fragments that are all in
jars.

#### Scenario: Invalid YAML in a jar
- **GIVEN** a jar in `include` with `cms/content-types/broken/broken.yaml` that isn't valid YAML
- **WHEN** `generateTypeScript` runs
- **THEN** the build succeeds with a warning that ends with `It is in an included jar, so no types are generated for it.`, and no type is generated for `broken`

### Requirement: Form fragments left out of jars
A project descriptor that includes a form fragment from a jar that was left out SHALL treat it as missing. A cycle that
includes a project form fragment SHALL still fail the build.

#### Scenario: Cycle with a project form fragment
- **GIVEN** a project form fragment `a` that includes `b`, and a form fragment `b` in a jar that includes `a`
- **WHEN** `generateTypeScript` runs
- **THEN** the build fails with the cycle

#### Scenario: Cycle in a jar
- **GIVEN** the form fragments `a` and `b` in a jar, which include each other, and a project content type that includes `a`
- **WHEN** `generateTypeScript` runs
- **THEN** the cycle is a warning, and the content type is generated with the warning `Missing form fragment "a" is ignored`
