package no.item.xp.codegen.tsconfig

import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val FILE_NAME = "file:///project/src/main/resources/tsconfig.json"

private val REQUIRED = tsConfigRequirements("../../../.xp-codegen")

private val BASELINE = tsConfigBaseline("../../../.xp-codegen", "../../..")

class UpdateTsConfigTest {
  @Test
  fun `create a missing file`() {
    assertEquals(
      """
      {
        "include": ["**/*", "../../../.xp-codegen/**/*.d.ts"],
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

      """.trimIndent(),
      update(null),
    )
  }

  @Test
  fun `create a missing file with the indentation from editorconfig`() {
    assertEquals(
      """
      {
          "include": ["**/*", "../../../.xp-codegen/**/*.d.ts"],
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

      """.trimIndent(),
      update(null, indentUnit = "    "),
    )
  }

  @Test
  fun `leave a created file unchanged on the next run`() {
    val created = update(null)
    val result = updateTsConfig(created, REQUIRED, BASELINE, "  ", FILE_NAME)

    assertNull(result.content)
    assertEquals(emptyList(), result.warnings)
  }

  @Test
  fun `add no baseline settings to an existing file`() {
    assertEquals(
      """
      {
        "compilerOptions": {
          "strict": true,
          "rootDirs": [".", "../../../.xp-codegen"],
          "paths": {
            "/*": ["./*", "../../../.xp-codegen/*"]
          }
        },
        "include": ["**/*", "../../../.xp-codegen/**/*.d.ts"]
      }
      """.trimIndent(),
      update("{\n  \"compilerOptions\": {\n    \"strict\": true\n  }\n}"),
    )
  }

  @Test
  fun `create a missing include that keeps the default of TypeScript`() {
    // Without "include", TypeScript includes "**/*", which also has ".tsx", ".mts" and ".cts" files
    val options = """"compilerOptions": {"rootDirs": [".", "../../../.xp-codegen"], "paths": {"/*": ["./*", "../../../.xp-codegen/*"]}}"""

    assertEquals("""{$options, "include": ["**/*", "../../../.xp-codegen/**/*.d.ts"]}""", update("{$options}"))
  }

  @Test
  fun `add missing strings to arrays with other values`() {
    assertEquals(
      """
      {
        "include": ["src/**/*.ts", "**/*", "../../../.xp-codegen/**/*.d.ts"],
        "compilerOptions": {
          "rootDirs": [".", "../../../.xp-codegen"],
          "paths": {
            "/*": ["./*", "../../../.xp-codegen/*"]
          }
        }
      }
      """.trimIndent(),
      update(
        """
        {
          "include": ["src/**/*.ts"]
        }
        """.trimIndent(),
      ),
    )
  }

  @Test
  fun `create missing fields and keep the others`() {
    assertEquals(
      """
      {
        "compilerOptions": {
          "strict": true,
          "rootDirs": [".", "../../../.xp-codegen"],
          "paths": {
            "/*": ["./*", "../../../.xp-codegen/*"]
          }
        },
        "include": ["**/*", "../../../.xp-codegen/**/*.d.ts"]
      }
      """.trimIndent(),
      update(
        """
        {
          "compilerOptions": {
            "strict": true
          }
        }
        """.trimIndent(),
      ),
    )
  }

  @Test
  fun `add a path mapping next to other mappings`() {
    assertEquals(
      """
      {
        "include": ["**/*.ts", "../../../.xp-codegen/**/*.d.ts"],
        "compilerOptions": {
          "rootDirs": [".", "../../../.xp-codegen"],
          "paths": { "/lib/*": ["./lib/*"], "/*": ["./*", "../../../.xp-codegen/*"] }
        }
      }
      """.trimIndent(),
      update(
        """
        {
          "include": ["**/*.ts", "../../../.xp-codegen/**/*.d.ts"],
          "compilerOptions": {
            "rootDirs": [".", "../../../.xp-codegen"],
            "paths": { "/lib/*": ["./lib/*"] }
          }
        }
        """.trimIndent(),
      ),
    )
  }

  // "**/*.ts" was added by earlier versions of the plugin, and is accepted instead of "**/*"
  @Test
  fun `leave the file unchanged if every entry is present`() {
    val result =
      updateTsConfig(
        """
        {
          "compilerOptions": { "paths": { "/*": ["../../../.xp-codegen/*", "./*"] }, "rootDirs": ["../../../.xp-codegen", "."] },
          "include": ["../../../.xp-codegen/**/*.d.ts", "**/*.ts"]
        }
        """.trimIndent(),
        REQUIRED,
        BASELINE,
        "  ",
        FILE_NAME,
      )

    assertNull(result.content)
    assertEquals(emptyList(), result.warnings)
  }

  @Test
  fun `keep comments and trailing commas`() {
    val result =
      update(
        """
        {
          // Settings
          "compilerOptions": {
            /* strict mode */
            "strict": true, // always
          },
        }
        """.trimIndent(),
      )

    assertEquals(
      """
      {
        // Settings
        "compilerOptions": {
          /* strict mode */
          "strict": true, // always
          "rootDirs": [".", "../../../.xp-codegen"],
          "paths": {
            "/*": ["./*", "../../../.xp-codegen/*"]
          },
        },
        "include": ["**/*", "../../../.xp-codegen/**/*.d.ts"],
      }
      """.trimIndent(),
      result,
    )
    assertTrue(parseJsonc(requireNotNull(result)).isRight())
  }

  @Test
  fun `add values to multi-line arrays on their own lines`() {
    assertEquals(
      """
      {
          "include": [
              "src/**/*.ts", // sources
              "**/*",
              "../../../.xp-codegen/**/*.d.ts"
          ],
          "compilerOptions": {
              "rootDirs": ["."],
              "paths": { "/*": ["./*"] }
          }
      }
      """.trimIndent()
        .replace(
          "[\".\"]",
          "[\".\", \"../../../.xp-codegen\"]",
        ).replace("[\"./*\"]", "[\"./*\", \"../../../.xp-codegen/*\"]"),
      update(
        """
        {
            "include": [
                "src/**/*.ts" // sources
            ],
            "compilerOptions": {
                "rootDirs": ["."],
                "paths": { "/*": ["./*"] }
            }
        }
        """.trimIndent(),
      ),
    )
  }

  @Test
  fun `fill empty containers`() {
    assertEquals(
      """
      {
        "include": ["**/*", "../../../.xp-codegen/**/*.d.ts"],
        "compilerOptions": {
          "rootDirs": [".", "../../../.xp-codegen"],
          "paths": {
            "/*": ["./*", "../../../.xp-codegen/*"]
          }
        }
      }
      """.trimIndent(),
      update(
        """
        {
          "include": [],
          "compilerOptions": { }
        }
        """.trimIndent(),
      ),
    )
  }

  @Test
  fun `fill an empty object on one line when its parent is on one line`() {
    val include = """"include": ["**/*.ts", "../../../.xp-codegen/**/*.d.ts"]"""

    assertEquals(
      """{$include, "compilerOptions": {"paths": {"/*": ["./*", "../../../.xp-codegen/*"]}, "rootDirs": [".", "../../../.xp-codegen"]}}""",
      update("""{$include, "compilerOptions": {"paths": {}}}"""),
    )
  }

  @Test
  fun `keep the spaces in an empty object on one line`() {
    val include = """"include": ["**/*.ts", "../../../.xp-codegen/**/*.d.ts"]"""

    assertEquals(
      """{$include, "compilerOptions": { "rootDirs": [".", "../../../.xp-codegen"], "paths": { "/*": ["./*", "../../../.xp-codegen/*"] } }}""",
      update("""{$include, "compilerOptions": { }}"""),
    )
  }

  @Test
  fun `keep windows line endings`() {
    val result =
      update(
        """
        {
          "include": ["src/**/*.ts"]
        }

        """.trimIndent().replace("\n", "\r\n"),
      )

    assertEquals(
      """
      {
        "include": ["src/**/*.ts", "**/*", "../../../.xp-codegen/**/*.d.ts"],
        "compilerOptions": {
          "rootDirs": [".", "../../../.xp-codegen"],
          "paths": {
            "/*": ["./*", "../../../.xp-codegen/*"]
          }
        }
      }

      """.trimIndent().replace("\n", "\r\n"),
      result,
    )
  }

  @Test
  fun `use the indentation of the file for new objects`() {
    assertEquals(
      "{\n\t\"include\": [\"**/*.ts\", \"../../../.xp-codegen/**/*.d.ts\"],\n\t\"compilerOptions\": {\n\t\t\"rootDirs\": " +
        "[\".\", \"../../../.xp-codegen\"],\n\t\t\"paths\": {\n\t\t\t\"/*\": [\"./*\", \"../../../.xp-codegen/*\"]\n\t\t}\n\t}\n}",
      update("{\n\t\"include\": [\"**/*.ts\", \"../../../.xp-codegen/**/*.d.ts\"]\n}"),
    )
  }

  @Test
  fun `ignore comments when detecting the indentation of the file`() {
    assertEquals(
      """
      /**
       * Header
       */
      {
        "include": ["**/*.ts", "../../../.xp-codegen/**/*.d.ts"],
        "compilerOptions": {
          "rootDirs": [".", "../../../.xp-codegen"],
          "paths": {
            "/*": ["./*", "../../../.xp-codegen/*"]
          }
        }
      }
      """.trimIndent(),
      update(
        """
        /**
         * Header
         */
        {
          "include": ["**/*.ts", "../../../.xp-codegen/**/*.d.ts"],
          "compilerOptions": {}
        }
        """.trimIndent(),
      ),
    )
  }

  @Test
  fun `detect the indentation of a nested object`() {
    assertEquals(
      "{\"include\": [\"**/*.ts\", \"../../../.xp-codegen/**/*.d.ts\"], \"compilerOptions\": {\n    \"strict\": true,\n    " +
        "\"rootDirs\": [\".\", \"../../../.xp-codegen\"],\n    \"paths\": {\n        \"/*\": [\"./*\", \"../../../.xp-codegen/*\"]\n    }\n}}",
      update("{\"include\": [\"**/*.ts\", \"../../../.xp-codegen/**/*.d.ts\"], \"compilerOptions\": {\n    \"strict\": true\n}}"),
    )
  }

  @Test
  fun `leave an invalid file unchanged with a warning`() {
    val result = updateTsConfig("{\n  \"include\": [\"src\"\n}", REQUIRED, BASELINE, "  ", FILE_NAME)

    assertNull(result.content)
    assertContains(result.warnings.single(), FILE_NAME)
    assertContains(result.warnings.single(), "line 3, column 1")
  }

  @Test
  fun `skip a field of the wrong type with a warning`() {
    val result =
      updateTsConfig(
        """
        {
          "include": "src"
        }
        """.trimIndent(),
        REQUIRED,
        BASELINE,
        "  ",
        FILE_NAME,
      )

    assertEquals(
      """
      {
        "include": "src",
        "compilerOptions": {
          "rootDirs": [".", "../../../.xp-codegen"],
          "paths": {
            "/*": ["./*", "../../../.xp-codegen/*"]
          }
        }
      }
      """.trimIndent(),
      result.content,
    )
    assertEquals(
      listOf("Can't add the generated types to \"include\" in $FILE_NAME, because it is not an array"),
      result.warnings,
    )
  }

  @Test
  fun `name nested fields of the wrong type`() {
    val result = updateTsConfig("""{"include": [], "compilerOptions": {"paths": {"/*": "x"}}}""", REQUIRED, BASELINE, "  ", FILE_NAME)

    assertContains(result.warnings.single(), "\"compilerOptions.paths[\"/*\"]\"")
  }

  @Test
  fun `add no entries that would replace the values of an extended file`() {
    val content =
      """
      {
        "extends": "../../../tsconfig.base.json",
        "compilerOptions": {
          "strict": true
        }
      }
      """.trimIndent()

    val result = updateTsConfig(content, REQUIRED, BASELINE, "  ", FILE_NAME)

    assertNull(result.content)
    assertEquals(
      listOf(
        "Can't add \"include\" to $FILE_NAME, because it would replace the value in the file it extends. " +
          "Add [\"**/*\", \"../../../.xp-codegen/**/*.d.ts\"] to \"include\" yourself, together with the values from that file.",
        "Can't add \"compilerOptions.rootDirs\" to $FILE_NAME, because it would replace the value in the file it extends. " +
          "Add [\".\", \"../../../.xp-codegen\"] to \"compilerOptions.rootDirs\" yourself, together with the values from that file.",
        "Can't add \"compilerOptions.paths\" to $FILE_NAME, because it would replace the value in the file it extends. " +
          "Add {\"/*\": [\"./*\", \"../../../.xp-codegen/*\"]} to \"compilerOptions.paths\" yourself, together with the values from that file.",
      ),
      result.warnings,
    )
  }

  @Test
  fun `add no compiler options to a file that extends another without them`() {
    val result = updateTsConfig("""{"extends": "./base.json", "include": ["**/*.ts"]}""", REQUIRED, BASELINE, "  ", FILE_NAME)

    assertEquals("""{"extends": "./base.json", "include": ["**/*.ts", "../../../.xp-codegen/**/*.d.ts"]}""", result.content)
    assertEquals(2, result.warnings.size)
  }

  @Test
  fun `update the entries that a file that extends another has`() {
    val content =
      """
      {
        "extends": "./base.json",
        "include": ["**/*.ts"],
        "compilerOptions": {
          "rootDirs": ["."],
          "paths": {
            "/lib/xp/*": ["../../../node_modules/@enonic-types/lib-*"]
          }
        }
      }
      """.trimIndent()

    val result = updateTsConfig(content, REQUIRED, BASELINE, "  ", FILE_NAME)

    assertEquals(
      """
      {
        "extends": "./base.json",
        "include": ["**/*.ts", "../../../.xp-codegen/**/*.d.ts"],
        "compilerOptions": {
          "rootDirs": [".", "../../../.xp-codegen"],
          "paths": {
            "/lib/xp/*": ["../../../node_modules/@enonic-types/lib-*"],
            "/*": ["./*", "../../../.xp-codegen/*"]
          }
        }
      }
      """.trimIndent(),
      result.content,
    )
    assertEquals(emptyList(), result.warnings)
  }

  @Test
  fun `compute the relative path to the output directory`() {
    val resources = Path.of("/project/src/main/resources")

    assertEquals("../../../.xp-codegen", relativeOutputPath(resources, Path.of("/project/.xp-codegen")))
    assertEquals("../../../generated/types", relativeOutputPath(resources, Path.of("/project/generated/types")))
    assertEquals("generated", relativeOutputPath(resources, Path.of("/project/src/main/resources/generated")))
  }

  @Test
  fun `leave a file unchanged that was created or completed in an earlier run`() {
    listOf(null, "{}", """{"compilerOptions": {"strict": true}}""").forEach { content ->
      val updated = requireNotNull(update(content))
      assertNull(update(updated), "Changed again: $updated")
    }
  }

  private fun update(
    content: String?,
    indentUnit: String = "  ",
  ): String? {
    val result = updateTsConfig(content, REQUIRED, BASELINE, indentUnit, FILE_NAME)
    assertEquals(emptyList(), result.warnings)
    return result.content
  }
}
