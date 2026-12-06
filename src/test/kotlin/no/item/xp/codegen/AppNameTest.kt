package no.item.xp.codegen

import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.assertContains

private val CONTENT_TYPE =
  """
  kind: "ContentType"
  title: "Article"
  superType: "base:structured"
  form:
    - type: "TextLine"
      name: "title"
      label: "Title"

  """.trimIndent()

/**
 * The "appName" property is read like "project.findProperty", so subprojects can set their own
 */
class AppNameTest {
  @TempDir
  lateinit var projectDir: File

  @Test
  fun `read appName from gradle properties of a subproject`() {
    File(projectDir, "app/gradle.properties").apply { parentFile.mkdirs() }.writeText("appName=no.item.sub\n")

    assertContains(generateContentTypesIndex(), "\"no.item.sub:article\": Article;")
  }

  @Test
  fun `read appName from an extra property`() {
    assertContains(generateContentTypesIndex("ext.appName = \"no.item.ext\""), "\"no.item.ext:article\": Article;")
  }

  private fun generateContentTypesIndex(buildScript: String = ""): String {
    val appDir = File(projectDir, "app")
    File(projectDir, "settings.gradle").writeText("rootProject.name = \"app-name\"\ninclude \"app\"\n")
    File(appDir, "build.gradle").apply { parentFile.mkdirs() }.writeText(
      """
      plugins {
        id "java"
        id "no.item.xp.codegen"
      }

      """.trimIndent() + "\n" + buildScript,
    )
    File(appDir, "src/main/resources/cms/content-types/article/article.yaml")
      .apply { parentFile.mkdirs() }
      .writeText(CONTENT_TYPE)

    GradleRunner
      .create()
      .withProjectDir(projectDir)
      .withPluginClasspath()
      .withArguments(":app:generateTypeScript", "--configuration-cache")
      .build()

    return File(appDir, ".xp-codegen/cms/content-types/index.d.ts").readText()
  }
}
