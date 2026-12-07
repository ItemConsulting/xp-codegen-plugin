# gradle-integration Specification

## Purpose

Makes type generation a normal part of an XP project's Gradle build: one plugin id, a task that runs only when its
inputs change, settings in the build script, and an IDE that knows the files are generated.

## Requirements

### Requirement: generateTypeScript task
When the plugin `no.item.xp.codegen` and the `java` plugin are applied, the plugin SHALL register the task
`generateTypeScript` in the `build` group. Without the `java` plugin, no task SHALL be registered.

#### Scenario: Applied with java
- **GIVEN** a build script with `plugins { id "java"; id "no.item.xp.codegen" }`
- **WHEN** `./gradlew generateTypeScript` runs
- **THEN** the types are generated in `.xp-codegen/`

### Requirement: Runs in every build
`processResources` SHALL depend on `generateTypeScript`, so every build that packages the application generates the
types first, without changes to the build script. When the `com.github.node-gradle.node` plugin is applied, its tasks
that run scripts (`NodeTask`, `NpmTask`, `NpxTask`, `YarnTask`, `PnpmTask`, `BunTask` and `BunxTask`) SHALL depend on
it too, so type checks and bundling see the current types. Its tasks that install packages SHALL NOT depend on it.

#### Scenario: jar
- **GIVEN** a build script that only applies `java` and `no.item.xp.codegen`
- **WHEN** `./gradlew jar` runs
- **THEN** `generateTypeScript` runs first

#### Scenario: npm script
- **GIVEN** the node-gradle plugin and a task `npmBuild` of type `NpmTask`
- **WHEN** `./gradlew npmBuild` runs
- **THEN** `generateTypeScript` runs before `npmBuild`, and `./gradlew npmInstall` alone doesn't run it

### Requirement: Settings
The task SHALL have these settings:
- `outputDirectory`: where the files are written, `.xp-codegen` in the project directory by default
- `declareGlobals`: see the `descriptor-maps` spec, `false` by default
- `failOnSchemaViolations`: see the `descriptor-validation` spec, `true` by default
- `appName`: the project property `appName` by default, read like `project.findProperty`, so the subproject's
  `gradle.properties`, `ext.appName` and `-PappName` all work

#### Scenario: Custom output directory
- **GIVEN** `generateTypeScript { outputDirectory = layout.projectDirectory.dir("generated/types") }`
- **WHEN** `generateTypeScript` runs
- **THEN** the files are written to `generated/types/`

#### Scenario: appName in a subproject
- **GIVEN** a subproject `app` with `appName=no.item.sub` in `app/gradle.properties`
- **WHEN** `:app:generateTypeScript` runs
- **THEN** the content types index has the key `"no.item.sub:article"`

#### Scenario: appName as an extra property
- **GIVEN** `ext.appName = "no.item.ext"` in the build script
- **THEN** the keys start with `no.item.ext:`

### Requirement: Up to date checks
The task's inputs SHALL be the YAML files in the `main` resource directories, the jars in the `include` configuration,
the `.editorconfig` files that apply to the output directory, and the settings above. The task SHALL be up to date when
none of them have changed, and SHALL work with the configuration cache.

#### Scenario: Nothing changed
- **GIVEN** `generateTypeScript` has run
- **WHEN** it runs again without changes
- **THEN** it is up to date

#### Scenario: Descriptor changed
- **GIVEN** `generateTypeScript` has run
- **WHEN** a descriptor is added, changed or removed, and the task runs again
- **THEN** it runs, and the output matches the descriptors

### Requirement: Generated sources in IntelliJ IDEA
The plugin SHALL apply Gradle's `idea` plugin, and add the output directory to the module's source directories and
generated source directories, so IntelliJ IDEA warns against editing the generated files. A custom `outputDirectory`
SHALL be used, since it is read after the build script is evaluated.

#### Scenario: Default output directory
- **WHEN** the project is imported in IntelliJ IDEA
- **THEN** `.xp-codegen` is a generated sources root

#### Scenario: Custom output directory
- **GIVEN** `outputDirectory` is `src/generated/types`
- **THEN** `src/generated/types` is the generated sources root instead
