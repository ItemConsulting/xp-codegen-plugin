package no.item.xp.codegen

import no.item.xp.codegen.descriptor.DescriptorKind
import no.item.xp.codegen.descriptor.FileDescriptorSource
import no.item.xp.codegen.descriptor.JarDescriptorSource
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

// "unknownProperty" isn't allowed by the JSON schema
private const val INVALID_CONTENT_TYPE =
  """
  kind: "ContentType"
  title: "Article"
  superType: "base:structured"
  unknownProperty: true
  form:
    - type: "TextLine"
      name: "title"
      label: "Title"
  """

class GeneratorTest {
  @TempDir
  lateinit var tempDir: File

  private val settings = GenerationSettings(appName = null, declareGlobals = false)

  @Test
  fun `report errors in form fragments together with errors in other descriptors`() {
    val sources =
      listOf(
        source(
          "cms/content-types/article/article.yaml",
          // language=YAML
          """
          kind: "ContentType"
          title: "Article"
          superType: "base:structured"
          form:
            - type: "TextLine"
              name: "title"
              label: "Title"
            - type: "TextArea"
              name: "title"
              label: "Title"
            - include: "cyclic"
          """,
        ),
        source(
          "cms/form-fragments/cyclic/cyclic.yaml",
          // language=YAML
          """
          kind: "FormFragment"
          title: "Cyclic"
          form:
            - include: "cyclic"
          """,
        ),
        source(
          "cms/form-fragments/intro/intro.yaml",
          // language=YAML
          """
          kind: "FormFragment"
          title: "Intro"
          form:
            - type: "TextLine"
              name: "intro"
              label: "Intro"
            - type: "TextArea"
              name: "intro"
              label: "Intro"
          """,
        ),
      )

    assertEquals(
      listOf<CodegenError>(
        CyclicFormFragments(listOf("cyclic", "cyclic")),
        DuplicateFieldNames(listOf("intro"), "cms/form-fragments/intro/intro.yaml"),
        DuplicateFieldNames(listOf("title"), "cms/content-types/article/article.yaml"),
      ),
      generate(sources, settings).leftOrNull()?.toList(),
    )
  }

  @Test
  fun `report errors in valid descriptors together with invalid descriptors`() {
    val sources = listOf(invalidContentType(), duplicateFieldContentType())

    val errors = generate(sources, settings).leftOrNull()?.toList().orEmpty()

    assertEquals(2, errors.size)
    assertIs<SchemaViolation>(errors[0])
    assertEquals(DuplicateFieldNames(listOf("title"), "cms/content-types/news/news.yaml"), errors[1])
  }

  @Test
  fun `generate invalid descriptors with a warning when schema violations don't fail`() {
    val generation = generate(listOf(invalidContentType()), settings.copy(failOnSchemaViolations = false)).getOrNull()

    assertNotNull(generation)
    assertContains(generation.files.map { it.path }, "cms/content-types/article/index.d.ts")
    assertContains(generation.warnings.single(), "\"cms/content-types/article/article.yaml\" is not a valid descriptor")
  }

  @Test
  fun `warn about schema violations in jars`() {
    val path = "cms/content-types/article/article.yaml"
    val jar =
      File(tempDir, "lib.jar").apply {
        JarOutputStream(outputStream()).use { out ->
          out.putNextEntry(JarEntry(path))
          out.write(INVALID_CONTENT_TYPE.trimIndent().toByteArray())
          out.closeEntry()
        }
      }

    val generation = generate(listOf(JarDescriptorSource(path, DescriptorKind.CONTENT_TYPE, jar)), settings).getOrNull()

    assertNotNull(generation)
    assertContains(generation.files.map { it.path }, "cms/content-types/article/index.d.ts")
    assertContains(generation.warnings.single(), "is not a valid descriptor")
  }

  private fun invalidContentType() = source("cms/content-types/article/article.yaml", INVALID_CONTENT_TYPE)

  private fun duplicateFieldContentType() =
    source(
      "cms/content-types/news/news.yaml",
      // language=YAML
      """
      kind: "ContentType"
      title: "News"
      superType: "base:structured"
      form:
        - type: "TextLine"
          name: "title"
          label: "Title"
        - type: "TextArea"
          name: "title"
          label: "Title"
      """,
    )

  private fun source(
    path: String,
    yaml: String,
  ) = FileDescriptorSource(
    path,
    requireNotNull(DescriptorKind.of(path)),
    File(tempDir, path).apply {
      parentFile.mkdirs()
      writeText(yaml.trimIndent())
    },
  )
}
