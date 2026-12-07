package no.item.xp.codegen

import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * "generateTypeScript" runs in every build, without being added to the build script
 */
class TaskWiringTest {
  @TempDir
  lateinit var projectDir: File

  private fun writeProject(buildScript: String) {
    File(projectDir, "settings.gradle").writeText("rootProject.name = \"task-wiring\"\n")
    File(projectDir, "build.gradle").writeText(buildScript.trimIndent())
    File(projectDir, "src/main/resources/cms/content-types/article").mkdirs()
    File(projectDir, "src/main/resources/cms/content-types/article/article.yaml")
      .writeText("kind: \"ContentType\"\ntitle: \"Article\"\nsuperType: \"base:structured\"\n")
  }

  private fun runner(vararg arguments: String) =
    GradleRunner
      .create()
      .withProjectDir(projectDir)
      .withPluginClasspath()
      .withArguments(*arguments, "--configuration-cache")

  @Test
  fun `generate types when the resources are processed`() {
    writeProject(
      """
      plugins {
        id "java"
        id "no.item.xp.codegen"
      }
      """,
    )

    val result = runner("jar").build()

    assertEquals(TaskOutcome.SUCCESS, result.task(":generateTypeScript")?.outcome)
    assertTrue(File(projectDir, ".xp-codegen/cms/content-types/article/index.d.ts").isFile)
  }

  @Test
  fun `generate types before npm scripts, but not before npm install`() {
    writeProject(
      """
      plugins {
        id "java"
        id "no.item.xp.codegen"
        id "com.github.node-gradle.node" version "7.1.0"
      }

      tasks.register("npmBuild", com.github.gradle.node.npm.task.NpmTask) {
        args = ["run", "build"]
      }
      """,
    )

    // A dry run lists the tasks without running them, so Node.js isn't downloaded
    val output = runner("npmBuild", "npmInstall", "--dry-run").build().output
    val taskOrder = output.lines().filter { it.startsWith(":") }.map { it.substringBefore(" ") }

    assertContains(taskOrder, ":generateTypeScript")
    assertTrue(taskOrder.indexOf(":generateTypeScript") < taskOrder.indexOf(":npmBuild"))

    val npmInstallOnly = runner("npmInstall", "--dry-run").build().output
    assertFalse(npmInstallOnly.contains(":generateTypeScript"))
  }
}
