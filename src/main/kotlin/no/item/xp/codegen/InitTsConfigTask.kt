package no.item.xp.codegen

import arrow.core.getOrElse
import no.item.xp.codegen.render.EditorConfigResolver
import no.item.xp.codegen.render.OutputStyle
import no.item.xp.codegen.tsconfig.relativeOutputPath
import no.item.xp.codegen.tsconfig.tsConfigBaseline
import no.item.xp.codegen.tsconfig.tsConfigRequirements
import no.item.xp.codegen.tsconfig.updateTsConfig
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Adds the entries that make TypeScript find the generated types to "tsconfig.json", or creates the file
 */
@DisableCachingByDefault(because = "The file is in the source tree, and is edited in place")
abstract class InitTsConfigTask : DefaultTask() {
  /**
   * The "tsconfig.json" file to create or update, e.g. "src/main/resources/tsconfig.json"
   */
  @get:OutputFile
  abstract val tsConfigFile: RegularFileProperty

  /**
   * The output directory of the generated types
   */
  @get:Internal
  abstract val generatedTypesDirectory: DirectoryProperty

  /**
   * The path from the directory of [tsConfigFile] to [generatedTypesDirectory] that is written in the file
   */
  @get:Input
  val generatedTypesPath: String
    get() = pathFromTsConfig(generatedTypesDirectory.get().asFile)

  /**
   * The project directory, which has the "node_modules" directory that a new file refers to
   */
  @get:Internal
  abstract val projectDirectory: DirectoryProperty

  /**
   * The path from the directory of [tsConfigFile] to [projectDirectory] that is written in a new file
   */
  @get:Input
  val projectPath: String
    get() = pathFromTsConfig(projectDirectory.get().asFile)

  /**
   * Returns the relative path from the directory of [tsConfigFile] to [directory], or its absolute path if there is no
   * relative path
   */
  private fun pathFromTsConfig(directory: File): String =
    relativeOutputPath(
      tsConfigFile
        .get()
        .asFile.parentFile
        .toPath(),
      directory.toPath(),
    )
      ?: directory.absoluteFile.invariantSeparatorsPath

  /**
   * The ".editorconfig" files that decide the indentation of a new file
   */
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.ABSOLUTE)
  abstract val editorConfigFiles: ConfigurableFileCollection

  /**
   * The "tsconfig.json" files in the directories above [tsConfigFile] that TypeScript would use if it doesn't exist. A
   * new file is only created if none of them exist, so a project that has its "tsconfig.json" elsewhere doesn't get a
   * second one.
   */
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.ABSOLUTE)
  abstract val parentTsConfigFiles: ConfigurableFileCollection

  @TaskAction
  fun update() {
    val file = tsConfigFile.get().asFile
    val outputPath = generatedTypesPath

    if (!file.isFile) {
      parentTsConfigFiles.firstOrNull { it.isFile }?.let { parent ->
        logger.warn(
          "Didn't create ${file.toURI()}, because ${parent.toURI()} is used for its directory. Add the generated types " +
            "to ${parent.name} yourself (see the README), or disable this warning with " +
            "tasks.named(\"initTsConfig\") { enabled = false }",
        )
        return
      }
    }

    listOf(generatedTypesDirectory, projectDirectory).forEach { directory ->
      val dir = directory.get().asFile
      if (relativeOutputPath(file.parentFile.toPath(), dir.toPath()) == null) {
        logger.warn("There is no relative path from ${file.toURI()} to ${dir.toURI()}, so the absolute path is used")
      }
    }

    val indentUnit =
      EditorConfigResolver()
        .resolveOutputStyle(file.toPath())
        .getOrElse {
          logger.warn("Can't read .editorconfig for ${file.toURI()}, so the default formatting is used: ${it.message}")
          OutputStyle()
        }.indentUnit

    val content =
      if (file.isFile) {
        readUtf8(file) ?: run {
          logger.warn("Can't add the generated types to ${file.toURI()}, because it is not UTF-8")
          return
        }
      } else {
        null
      }
    val result =
      updateTsConfig(
        content,
        tsConfigRequirements(outputPath),
        tsConfigBaseline(outputPath, projectPath),
        indentUnit,
        file.toURI().toString(),
      )

    result.warnings.forEach { logger.warn(it) }

    result.content?.let {
      file.parentFile.mkdirs()
      file.writeText(it, Charsets.UTF_8)
      logger.lifecycle("${if (content == null) "Created" else "Updated"} ${file.toURI()} with the paths of the generated types")
    }
  }
}

/**
 * Returns the text of [file], or null if it isn't valid UTF-8. Invalid bytes aren't replaced, because the file would
 * then be changed in places that aren't edited.
 */
private fun readUtf8(file: File): String? =
  try {
    Charsets.UTF_8
      .newDecoder()
      .onMalformedInput(CodingErrorAction.REPORT)
      .onUnmappableCharacter(CodingErrorAction.REPORT)
      .decode(ByteBuffer.wrap(file.readBytes()))
      .toString()
  } catch (_: CharacterCodingException) {
    null
  }
