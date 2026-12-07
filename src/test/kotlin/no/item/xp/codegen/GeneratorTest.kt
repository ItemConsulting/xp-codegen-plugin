package no.item.xp.codegen

import no.item.xp.codegen.descriptor.DescriptorKind
import no.item.xp.codegen.descriptor.FileDescriptorSource
import no.item.xp.codegen.descriptor.JarDescriptorSource
import no.item.xp.codegen.descriptor.collectDescriptorSources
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

private const val PART =
  """
  kind: "Part"
  title: "Part"
  """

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

private const val DUPLICATE_FIELD_CONTENT_TYPE =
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

  @Test
  fun `fail when descriptors in the project get the same type name`() {
    val sources = listOf(part("my-part"), part("myPart"))

    val errors = generate(sources, settings).leftOrNull()?.toList().orEmpty()

    assertEquals(
      listOf(DuplicateTypeNames("MyPart", listOf("cms/parts/my-part/my-part.yaml", "cms/parts/myPart/myPart.yaml"))),
      errors,
    )
  }

  @Test
  fun `export the first of descriptors in jars that get the same type name`() {
    val paths = listOf("cms/parts/my-part/my-part.yaml", "cms/parts/myPart/myPart.yaml")
    val jar =
      File(tempDir, "lib.jar").apply {
        JarOutputStream(outputStream()).use { out ->
          paths.forEach { path ->
            out.putNextEntry(JarEntry(path))
            out.write(PART.trimIndent().toByteArray())
            out.closeEntry()
          }
        }
      }
    val sources = paths.map { JarDescriptorSource(it, DescriptorKind.PART, jar) }

    val generation = generate(sources, settings.copy(appName = "com.example")).getOrNull()

    assertNotNull(generation)
    assertContains(generation.warnings.single(), "both get the type name \"MyPart\"")
    assertEquals(
      """
      |export type MyPart = import("./my-part").MyPart;
      |
      |export type PartMap = {
      |  "com.example:my-part": MyPart;
      |  "com.example:myPart": import("./myPart").MyPart;
      |};
      |
      """.trimMargin(),
      generation.files.single { it.path == "cms/parts/index.d.ts" }.render("  "),
    )
  }

  @Test
  fun `warn about invalid YAML in jars and leave the descriptor out`() {
    val jar = jar("cms/content-types/broken/broken.yaml" to "kind: [", "cms/content-types/ok/ok.yaml" to CONTENT_TYPE)

    val generation = generate(jarSources(jar), settings).getOrNull()

    assertNotNull(generation)
    assertEquals(listOf("cms/content-types/ok/index.d.ts", "cms/content-types/index.d.ts"), generation.files.map { it.path })
    assertContains(generation.warnings.single(), "Can't read \"cms/content-types/broken/broken.yaml\"")
    assertContains(generation.warnings.single(), "It is in an included jar, so no types are generated for it.")
  }

  @Test
  fun `warn about duplicate field names in jars`() {
    val jar = jar("cms/content-types/news/news.yaml" to DUPLICATE_FIELD_CONTENT_TYPE)

    val generation = generate(jarSources(jar), settings).getOrNull()

    assertNotNull(generation)
    assertEquals(emptyList(), generation.files.map { it.path })
    assertContains(generation.warnings.single(), "Duplicate field name \"title\" in \"cms/content-types/news/news.yaml\"")
  }

  @Test
  fun `warn about cyclic form fragments in jars, and ignore them in the project`() {
    val jar =
      jar(
        "cms/form-fragments/a/a.yaml" to fragment("b"),
        "cms/form-fragments/b/b.yaml" to fragment("a"),
      )
    val article =
      source(
        "cms/content-types/article/article.yaml",
        CONTENT_TYPE + "\n  - include: \"a\"",
      )

    val generation = generate(listOf(article) + jarSources(jar), settings).getOrNull()

    assertNotNull(generation)
    assertEquals(listOf("cms/content-types/article/index.d.ts", "cms/content-types/index.d.ts"), generation.files.map { it.path })
    assertEquals(
      listOf(
        "Form fragments have cyclic dependencies and cannot be resolved: a -> b -> a\n" +
          "It is in an included jar, so no types are generated for it.",
        "Missing form fragment \"a\" is ignored in \"cms/content-types/article/article.yaml\"",
      ),
      generation.warnings,
    )
  }

  @Test
  fun `fail on cycles between form fragments in the project and in jars`() {
    val jar = jar("cms/form-fragments/b/b.yaml" to fragment("a"))
    val a = source("cms/form-fragments/a/a.yaml", fragment("b"))

    val errors = generate(listOf(a) + jarSources(jar), settings).leftOrNull()?.toList().orEmpty()

    assertIs<CyclicFormFragments>(errors.single())
  }

  private fun fragment(include: String) =
    """
    kind: "FormFragment"
    title: "Fragment"
    form:
      - include: "$include"
    """

  private fun jar(vararg entries: Pair<String, String>): File =
    File(tempDir, "lib.jar").apply {
      JarOutputStream(outputStream()).use { out ->
        entries.forEach { (path, yaml) ->
          out.putNextEntry(JarEntry(path))
          out.write(yaml.trimIndent().toByteArray())
          out.closeEntry()
        }
      }
    }

  private fun jarSources(jar: File) = collectDescriptorSources(emptyMap(), listOf(jar)).sources

  private fun part(name: String) = source("cms/parts/$name/$name.yaml", PART)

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
