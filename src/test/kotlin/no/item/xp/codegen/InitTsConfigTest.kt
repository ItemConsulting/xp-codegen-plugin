package no.item.xp.codegen

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

private val BUILD_SCRIPT =
  """
  plugins {
    id "java"
    id "no.item.xp.codegen"
  }

  """.trimIndent() + "\n"

private val EXPECTED_TSCONFIG =
  """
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

  """.trimIndent()

/**
 * The "initTsConfig" task adds the paths of the generated types to "src/main/resources/tsconfig.json"
 */
class InitTsConfigTest {
  @TempDir
  lateinit var projectDir: File

  private val tsConfigFile: File
    get() = File(projectDir, "src/main/resources/tsconfig.json")

  @Test
  fun `create tsconfig json when generating types`() {
    val result = run("generateTypeScript")

    assertEquals(TaskOutcome.SUCCESS, result.task(":initTsConfig")?.outcome)
    assertEquals(EXPECTED_TSCONFIG, tsConfigFile.readText())
  }

  @Test
  fun `be up to date when nothing has changed`() {
    run("generateTypeScript")
    val result = run("generateTypeScript")

    assertEquals(TaskOutcome.UP_TO_DATE, result.task(":initTsConfig")?.outcome)
  }

  @Test
  fun `add entries again when the file is edited after a run`() {
    run("generateTypeScript")
    tsConfigFile.writeText(tsConfigFile.readText().replace("\"**/*.ts\", ", ""))

    val result = run("generateTypeScript")

    assertEquals(TaskOutcome.SUCCESS, result.task(":initTsConfig")?.outcome)
    assertEquals(
      EXPECTED_TSCONFIG.replace(
        "[\"**/*.ts\", \"../../../.xp-codegen/**/*.d.ts\"]",
        "[\"../../../.xp-codegen/**/*.d.ts\", \"**/*.ts\"]",
      ),
      tsConfigFile.readText(),
    )
  }

  @Test
  fun `do nothing when the task is disabled`() {
    val result =
      run(
        "generateTypeScript",
        buildScript =
          """
          tasks.named("initTsConfig") { enabled = false }
          """.trimIndent(),
      )

    assertEquals(TaskOutcome.SKIPPED, result.task(":initTsConfig")?.outcome)
    assertEquals(TaskOutcome.SUCCESS, result.task(":generateTypeScript")?.outcome)
    assertFalse(tsConfigFile.exists())
  }

  @Test
  fun `use a custom output directory`() {
    run(
      "generateTypeScript",
      buildScript =
        """
        generateTypeScript {
          outputDirectory = layout.projectDirectory.dir("generated/types")
        }
        """.trimIndent(),
    )

    assertEquals(EXPECTED_TSCONFIG.replace(".xp-codegen", "generated/types"), tsConfigFile.readText())
  }

  @Test
  fun `use the indentation from editorconfig`() {
    File(projectDir, ".editorconfig").writeText("root = true\n\n[*.json]\nindent_style = space\nindent_size = 4\n")

    run("generateTypeScript")

    assertEquals(EXPECTED_TSCONFIG.replace("  ", "    "), tsConfigFile.readText())
  }

  @Test
  fun `run before the resources are processed`() {
    // As in the README
    val result = run("build", buildScript = "jar { dependsOn generateTypeScript }")

    assertEquals(TaskOutcome.SUCCESS, result.task(":initTsConfig")?.outcome)
    assertEquals(TaskOutcome.SUCCESS, result.task(":processResources")?.outcome)
    assertEquals(EXPECTED_TSCONFIG, File(projectDir, "build/resources/main/tsconfig.json").readText())
  }

  @Test
  fun `run before the sources jar is built`() {
    val result =
      run(
        "build",
        buildScript =
          """
          java { withSourcesJar() }
          jar { dependsOn generateTypeScript }
          """.trimIndent(),
      )

    assertEquals(TaskOutcome.SUCCESS, result.task(":initTsConfig")?.outcome)
    assertEquals(TaskOutcome.SUCCESS, result.task(":sourcesJar")?.outcome)
  }

  @Test
  fun `create no file when the project has a tsconfig json`() {
    File(projectDir, "tsconfig.json").writeText("{}\n")

    val result = run("generateTypeScript")

    assertEquals(TaskOutcome.SUCCESS, result.task(":generateTypeScript")?.outcome)
    assertFalse(tsConfigFile.exists())
    assertContains(result.output, "Didn't create ${tsConfigFile.toURI()}, because ${File(projectDir, "tsconfig.json").toURI()}")
  }

  @Test
  fun `create the file when the tsconfig json of the project is removed`() {
    File(projectDir, "tsconfig.json").writeText("{}\n")
    run("generateTypeScript")
    File(projectDir, "tsconfig.json").delete()

    val result = run("generateTypeScript")

    assertEquals(TaskOutcome.SUCCESS, result.task(":initTsConfig")?.outcome)
    assertEquals(EXPECTED_TSCONFIG, tsConfigFile.readText())
  }

  @Test
  fun `leave a file that isn't UTF-8 unchanged`() {
    val bytes = "// P\u00e5ske\n{}\n".toByteArray(Charsets.ISO_8859_1)
    tsConfigFile.parentFile.mkdirs()
    tsConfigFile.writeBytes(bytes)

    val result = run("generateTypeScript")

    assertEquals(TaskOutcome.SUCCESS, result.task(":generateTypeScript")?.outcome)
    assertContentEquals(bytes, tsConfigFile.readBytes())
    assertContains(result.output, "Can't add the generated types to ${tsConfigFile.toURI()}, because it is not UTF-8")
  }

  private fun run(
    task: String,
    buildScript: String = "",
  ): BuildResult {
    File(projectDir, "settings.gradle").writeText("rootProject.name = \"init-tsconfig\"\n")
    File(projectDir, "build.gradle").writeText(BUILD_SCRIPT + buildScript)

    return GradleRunner
      .create()
      .withProjectDir(projectDir)
      .withPluginClasspath()
      .withArguments(task, "--configuration-cache")
      .build()
  }
}
