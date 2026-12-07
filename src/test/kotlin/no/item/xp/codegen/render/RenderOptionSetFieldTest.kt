package no.item.xp.codegen.render

import no.item.xp.codegen.model.ObjectField
import no.item.xp.codegen.model.OptionSetField
import no.item.xp.codegen.model.StringField
import no.item.xp.codegen.model.TypeModel
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class RenderOptionSetFieldTest {
  // The parser makes the options of a single-select option set required, and those of a multi-select one optional
  private val options =
    listOf(
      ObjectField("no", "No", false, false, emptyList()),
      ObjectField("yes", "Yes", false, false, listOf(StringField("articleList", "Select articles for the list", true, true))),
    )

  private val multiSelectOptions = options.map { it.copy(isNullable = true) }

  private fun render(
    field: OptionSetField,
    indentUnit: String = DEFAULT_INDENT_UNIT,
  ) = renderTypeModel(TypeModel("my-type", listOf(field)), "../../form-fragments", indentUnit)

  @Test
  fun `render option set field`() {
    val result = render(OptionSetField("myOptionSet", "Select content manually?", false, false, false, options, isSelectionRequired = true))

    assertEquals(
      //language=TypeScript
      """
      #export type MyType = {
      #  /**
      #   * Select content manually?
      #   */
      #  myOptionSet:
      #    | {
      #        /**
      #         * Selected
      #         */
      #        _selected: "no";
      #
      #        /**
      #         * No
      #         */
      #        no: Record<string, never>;
      #      }
      #    | {
      #        /**
      #         * Selected
      #         */
      #        _selected: "yes";
      #
      #        /**
      #         * Yes
      #         */
      #        yes: {
      #          /**
      #           * Select articles for the list
      #           */
      #          articleList?: Array<string> | string;
      #        };
      #      };
      #};
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render multiselect option set field`() {
    val result =
      render(
        OptionSetField("myOptionSet", "Select content manually?", false, false, true, multiSelectOptions, isSelectionRequired = true),
      )

    assertEquals(
      //language=TypeScript
      """
      #export type MyType = {
      #  /**
      #   * Select content manually?
      #   */
      #  myOptionSet: {
      #    /**
      #     * Selected
      #     */
      #    _selected: Array<"no" | "yes"> | "no" | "yes";
      #
      #    /**
      #     * No
      #     */
      #    no?: Record<string, never>;
      #
      #    /**
      #     * Yes
      #     */
      #    yes?: {
      #      /**
      #       * Select articles for the list
      #       */
      #      articleList?: Array<string> | string;
      #    };
      #  };
      #};
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render Array of option set entries`() {
    val result = render(OptionSetField("myOptionSet", "Select content manually?", true, true, false, options, isSelectionRequired = true))

    assertEquals(
      //language=TypeScript
      """
      #type OneOrMany<T> = Array<T> | T;
      #export {};
      #
      #export type MyType = {
      #  /**
      #   * Select content manually?
      #   */
      #  myOptionSet?: OneOrMany<
      #    | {
      #        /**
      #         * Selected
      #         */
      #        _selected: "no";
      #
      #        /**
      #         * No
      #         */
      #        no: Record<string, never>;
      #      }
      #    | {
      #        /**
      #         * Selected
      #         */
      #        _selected: "yes";
      #
      #        /**
      #         * Yes
      #         */
      #        yes: {
      #          /**
      #           * Select articles for the list
      #           */
      #          articleList?: Array<string> | string;
      #        };
      #      }
      #  >;
      #};
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render Array of multiselect option set entries`() {
    val result = render(OptionSetField("myOptionSet", null, true, true, true, multiSelectOptions.take(1), isSelectionRequired = true))

    assertEquals(
      //language=TypeScript
      """
      #type OneOrMany<T> = Array<T> | T;
      #export {};
      #
      #export type MyType = {
      #  myOptionSet?: OneOrMany<{
      #    /**
      #     * Selected
      #     */
      #    _selected: Array<"no"> | "no";
      #
      #    /**
      #     * No
      #     */
      #    no?: Record<string, never>;
      #  }>;
      #};
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render option set field with tabs`() {
    val result = render(OptionSetField("myOptionSet", null, true, true, false, options.take(1), isSelectionRequired = true), "\t")

    assertEquals(
      "type OneOrMany<T> = Array<T> | T;\n" +
        "export {};\n" +
        "\n" +
        "export type MyType = {\n" +
        "\tmyOptionSet?: OneOrMany<\n" +
        "\t\t| {\n" +
        "\t\t\t\t/**\n" +
        "\t\t\t\t * Selected\n" +
        "\t\t\t\t */\n" +
        "\t\t\t\t_selected: \"no\";\n" +
        "\n" +
        "\t\t\t\t/**\n" +
        "\t\t\t\t * No\n" +
        "\t\t\t\t */\n" +
        "\t\t\t\tno: Record<string, never>;\n" +
        "\t\t\t}\n" +
        "\t>;\n" +
        "};\n",
      result,
    )
  }

  @Test
  fun `render no selected option when a selection is not required`() {
    val result = render(OptionSetField("myOptionSet", null, true, false, false, options.take(1), isSelectionRequired = false))

    assertEquals(
      //language=TypeScript
      """
      #export type MyType = {
      #  myOptionSet?:
      #    | {
      #        /**
      #         * Selected
      #         */
      #        _selected: "no";
      #
      #        /**
      #         * No
      #         */
      #        no: Record<string, never>;
      #      }
      #    | Record<string, never>;
      #};
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render no selected option in repeated option set`() {
    val result = render(OptionSetField("myOptionSet", null, true, true, false, options.take(1), isSelectionRequired = false))

    assertEquals(
      //language=TypeScript
      """
      #type OneOrMany<T> = Array<T> | T;
      #export {};
      #
      #export type MyType = {
      #  myOptionSet?: OneOrMany<
      #    | {
      #        /**
      #         * Selected
      #         */
      #        _selected: "no";
      #
      #        /**
      #         * No
      #         */
      #        no: Record<string, never>;
      #      }
      #    | Record<string, never>
      #  >;
      #};
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render optional _selected in multiselect option set when a selection is not required`() {
    val result = render(OptionSetField("myOptionSet", null, true, false, true, multiSelectOptions.take(1), isSelectionRequired = false))

    assertEquals(
      //language=TypeScript
      """
      #export type MyType = {
      #  myOptionSet?: {
      #    /**
      #     * Selected
      #     */
      #    _selected?: Array<"no"> | "no";
      #
      #    /**
      #     * No
      #     */
      #    no?: Record<string, never>;
      #  };
      #};
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render option set without options`() {
    assertEquals(
      "export type MyType = {\n  myOptionSet?: Record<string, never>;\n};\n",
      render(OptionSetField("myOptionSet", null, true, false, false, emptyList(), isSelectionRequired = false)),
    )
    assertEquals(
      "export type MyType = {\n  myOptionSet?: never;\n};\n",
      render(OptionSetField("myOptionSet", null, true, false, false, emptyList(), isSelectionRequired = true)),
    )
  }
}
