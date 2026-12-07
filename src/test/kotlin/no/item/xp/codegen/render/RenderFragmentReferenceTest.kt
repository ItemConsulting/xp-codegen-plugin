package no.item.xp.codegen.render

import no.item.xp.codegen.model.ObjectField
import no.item.xp.codegen.model.OptionSetField
import no.item.xp.codegen.model.StringField
import no.item.xp.codegen.model.TypeModel
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class RenderFragmentReferenceTest {
  private val fragmentFields = listOf(StringField("url", "Url", false, false))

  private val options =
    listOf(
      ObjectField("none", "None", false, false, emptyList()),
      ObjectField("internal", "Internal", false, false, fragmentFields, listOf("link-internal")),
    )

  private val multiSelectOptions = options.map { it.copy(isNullable = true) }

  @Test
  fun `render item set with only a form fragment`() {
    val result =
      renderTypeModel(
        TypeModel(
          "my-type",
          listOf(
            ObjectField("links", "Links", true, true, fragmentFields, listOf("link")),
            ObjectField("mainLink", "Main link", false, false, fragmentFields, listOf("link")),
          ),
        ),
        "../../form-fragments",
      )

    assertEquals(
      //language=TypeScript
      """
      #type OneOrMany<T> = Array<T> | T;
      #export {};
      #
      #export type MyType = {
      #  /**
      #   * Links
      #   */
      #  links?: OneOrMany<import("../../form-fragments/link").Link>;
      #
      #  /**
      #   * Main link
      #   */
      #  mainLink: import("../../form-fragments/link").Link;
      #};
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render item set with only form fragments as an intersection`() {
    val result =
      renderTypeModel(
        TypeModel(
          "my-type",
          listOf(
            ObjectField("blocks", "Blocks", true, true, fragmentFields, listOf("blocks-accordion", "_blocks-color")),
            ObjectField("block", "Block", false, false, fragmentFields, listOf("blocks-accordion", "_blocks-color")),
          ),
        ),
        "../../form-fragments",
      )

    assertEquals(
      //language=TypeScript
      """
      #type OneOrMany<T> = Array<T> | T;
      #export {};
      #
      #export type MyType = {
      #  /**
      #   * Blocks
      #   */
      #  blocks?: OneOrMany<import("../../form-fragments/blocks-accordion").BlocksAccordion & import("../../form-fragments/_blocks-color")._BlocksColor>;
      #
      #  /**
      #   * Block
      #   */
      #  block: import("../../form-fragments/blocks-accordion").BlocksAccordion & import("../../form-fragments/_blocks-color")._BlocksColor;
      #};
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render option set with an option with only a form fragment`() {
    val result =
      renderTypeModel(
        TypeModel("my-type", listOf(OptionSetField("myLink", "Link", false, false, false, options, isSelectionRequired = true))),
        "../../form-fragments",
      )

    assertEquals(
      //language=TypeScript
      """
      #export type MyType = {
      #  /**
      #   * Link
      #   */
      #  myLink:
      #    | {
      #        /**
      #         * Selected
      #         */
      #        _selected: "none";
      #
      #        /**
      #         * None
      #         */
      #        none: Record<string, never>;
      #      }
      #    | {
      #        /**
      #         * Selected
      #         */
      #        _selected: "internal";
      #
      #        /**
      #         * Internal
      #         */
      #        internal: import("../../form-fragments/link-internal").LinkInternal;
      #      };
      #};
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render multiselect option set with an option with only a form fragment`() {
    val result =
      renderTypeModel(
        TypeModel(
          "my-type",
          listOf(OptionSetField("myLinks", "Links", false, false, true, multiSelectOptions, isSelectionRequired = true)),
        ),
        "..",
      )

    assertEquals(
      //language=TypeScript
      """
      #export type MyType = {
      #  /**
      #   * Links
      #   */
      #  myLinks: {
      #    /**
      #     * Selected
      #     */
      #    _selected: Array<"none" | "internal"> | "none" | "internal";
      #
      #    /**
      #     * None
      #     */
      #    none?: Record<string, never>;
      #
      #    /**
      #     * Internal
      #     */
      #    internal?: import("../link-internal").LinkInternal;
      #  };
      #};
      #""".trimMargin("#"),
      result,
    )
  }
}
