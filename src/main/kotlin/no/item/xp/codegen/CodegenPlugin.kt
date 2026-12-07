package no.item.xp.codegen

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.plugins.BasePlugin
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.language.jvm.tasks.ProcessResources
import org.gradle.plugins.ide.idea.IdeaPlugin
import org.gradle.plugins.ide.idea.model.IdeaModel
import java.io.File

abstract class CodegenPlugin : Plugin<Project> {
  override fun apply(project: Project) {
    project.plugins.withType(JavaPlugin::class.java) {
      val sourceSets = project.extensions.getByType(SourceSetContainer::class.java)
      val projectDirectory = project.layout.projectDirectory
      val outputDirectory = projectDirectory.dir(".xp-codegen")

      val generateTypeScript =
        project.tasks.register("generateTypeScript", GenerateTypeScriptTask::class.java) { task ->
          task.group = BasePlugin.BUILD_GROUP
          task.description = "Generates TypeScript types based on the YAML descriptors of the application"
          task.resourceDirectories.from(sourceSets.named("main").map { it.resources.sourceDirectories })
          task.includedJars.from(project.configurations.matching { it.name == "include" && it.isCanBeResolved })
          // The ".editorconfig" files that ec4j reads for the generated files: in the output directory, the directories
          // under it and its parents. Only the location, because the output would make the task depend on itself.
          val outputLocation = task.outputDirectory.locationOnly
          task.editorConfigFiles.from(
            outputLocation.map { dir ->
              dir.asFile.parentFile
                ?.let(::findEditorConfigFilesAbove)
                .orEmpty()
            },
            outputLocation.map { dir -> dir.asFileTree.matching { it.include("**/.editorconfig") } },
          )
          task.declareGlobals.convention(false)
          task.failOnSchemaViolations.convention(true)
          // Not "providers.gradleProperty", which doesn't see "gradle.properties" of subprojects or "ext.appName"
          task.appName.convention(project.findProperty("appName")?.toString())
          task.outputDirectory.convention(outputDirectory)
        }

      val initTsConfig =
        project.tasks.register("initTsConfig", InitTsConfigTask::class.java) { task ->
          task.group = BasePlugin.BUILD_GROUP
          task.description = "Adds the paths of the generated TypeScript types to src/main/resources/tsconfig.json"
          task.tsConfigFile.convention(projectDirectory.file("src/main/resources/tsconfig.json"))
          task.projectDirectory.convention(projectDirectory)
          // Only the location, because the output of "generateTypeScript" would make this task depend on it
          task.generatedTypesDirectory.convention(generateTypeScript.flatMap { it.outputDirectory.locationOnly })
          task.editorConfigFiles.from(
            task.tsConfigFile.locationOnly.map { file -> findEditorConfigFilesAbove(file.asFile.parentFile).filter { it.isFile } },
          )
          val rootDirectory = project.rootDir
          task.parentTsConfigFiles.from(
            task.tsConfigFile.locationOnly.map { file -> findTsConfigFilesAbove(file.asFile.parentFile, rootDirectory) },
          )
        }

      generateTypeScript.configure { it.dependsOn(initTsConfig) }
      // Generate the types in every build, before the resources are copied and before npm scripts type check or bundle
      // the code
      project.tasks.withType(ProcessResources::class.java).configureEach { it.dependsOn(generateTypeScript) }
      project.plugins.withId("com.github.node-gradle.node") { nodePlugin ->
        nodeRunTaskTypes(nodePlugin.javaClass.classLoader).forEach { type ->
          project.tasks.withType(type).configureEach { task ->
            // The install tasks extend the run tasks, but don't need the types
            if (!task.javaClass.name
                .removeSuffix("_Decorated")
                .endsWith("InstallTask")
            ) {
              task.dependsOn(generateTypeScript)
            }
          }
        }
      }
      // "tsconfig.json" is in the resources, so it must be written before tasks that read them
      project.tasks.withType(ProcessResources::class.java).configureEach { it.mustRunAfter(initTsConfig) }
      val sourcesJarTaskName = sourceSets.named("main").get().sourcesJarTaskName
      project.tasks.named { it == sourcesJarTaskName }.configureEach { it.mustRunAfter(initTsConfig) }

      // IntelliJ IDEA only reads the module of the "idea" plugin when the plugin is applied
      project.pluginManager.apply(IdeaPlugin::class.java)
      // The output directory can be changed in the build script, so it is read after the project is evaluated
      project.afterEvaluate {
        val task = generateTypeScript.get()
        markAsGeneratedSources(project, task.outputDirectory.get().asFile)
      }
    }
  }
}

/**
 * The task types of the "com.github.node-gradle.node" plugin that run scripts or commands. They are loaded by name, so
 * this plugin doesn't depend on that plugin. Types that don't exist in the applied version are skipped.
 */
private val NODE_RUN_TASK_TYPES =
  setOf(
    "com.github.gradle.node.task.NodeTask",
    "com.github.gradle.node.npm.task.NpmTask",
    "com.github.gradle.node.npm.task.NpxTask",
    "com.github.gradle.node.yarn.task.YarnTask",
    "com.github.gradle.node.pnpm.task.PnpmTask",
    "com.github.gradle.node.bun.task.BunTask",
    "com.github.gradle.node.bun.task.BunxTask",
  )

private fun nodeRunTaskTypes(classLoader: ClassLoader): List<Class<out Task>> =
  NODE_RUN_TASK_TYPES.mapNotNull { name ->
    runCatching { classLoader.loadClass(name).asSubclass(Task::class.java) }.getOrNull()
  }

/**
 * Makes IntelliJ IDEA warn that the files in [directory] are generated, and shouldn't be edited
 */
private fun markAsGeneratedSources(
  project: Project,
  directory: File,
) {
  val module = project.extensions.getByType(IdeaModel::class.java).module

  // IDEA ignores generated source directories that aren't source directories too
  module.sourceDirs = module.sourceDirs + directory
  module.generatedSourceDirs = module.generatedSourceDirs + directory
}

/**
 * Returns the ".editorconfig" files in [directory] and its parents, which can affect a file in [directory]
 */
private fun findEditorConfigFilesAbove(directory: File): List<File> =
  generateSequence(directory.absoluteFile) { it.parentFile }.map { File(it, ".editorconfig") }.toList()

/**
 * Returns the "tsconfig.json" files in the parents of [directory], up to and including [rootDirectory], nearest first.
 * They don't need to exist.
 */
private fun findTsConfigFilesAbove(
  directory: File,
  rootDirectory: File,
): List<File> {
  val root = rootDirectory.absoluteFile.toPath()
  return generateSequence(directory.absoluteFile.parentFile) { it.parentFile }
    .takeWhile { it.toPath().startsWith(root) }
    .map { File(it, "tsconfig.json") }
    .toList()
}
