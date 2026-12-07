package no.item.xp.codegen.render

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class RenderIndexTest {
  @Test
  fun `render content type index with app name`() {
    val result = renderContentTypeIndex(IndexNames(listOf("article", "jar-article")), "com.example")

    assertEquals(
      //language=TypeScript
      """
      #export type Article = import("./article").Article;
      #export type JarArticle = import("./jar-article").JarArticle;
      #
      #declare global {
      #  namespace XP {
      #    interface ContentTypes {
      #      "com.example:article": Article;
      #      "com.example:jar-article": JarArticle;
      #    }
      #  }
      #}
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render content type index without app name`() {
    val result = renderContentTypeIndex(IndexNames(listOf("article")), null)

    assertEquals("export type Article = import(\"./article\").Article;\n", result)
  }

  @Test
  fun `render component index with app name`() {
    val result = renderComponentIndex(IndexNames(listOf("article-view")), "com.example", "PartMap", "XpPartMap", false)

    assertEquals(
      //language=TypeScript
      """
      #export type ArticleView = import("./article-view").ArticleView;
      #
      #export type PartMap = {
      #  "com.example:article-view": ArticleView;
      #};
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render component index with global declarations`() {
    val result = renderComponentIndex(IndexNames(listOf("default")), "com.example", "PageMap", "XpPageMap", true)

    assertEquals(
      //language=TypeScript
      """
      #export type Default = import("./default").Default;
      #
      #export type PageMap = {
      #  "com.example:default": Default;
      #};
      #
      #declare global {
      #  interface XpPageMap {
      #    "com.example:default": Default;
      #  }
      #}
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render component index without app name`() {
    val result = renderComponentIndex(IndexNames(listOf("default")), null, "PageMap", "XpPageMap", true)

    assertEquals("export type Default = import(\"./default\").Default;\n", result)
  }

  @Test
  fun `render mixin index with global declarations`() {
    val result = renderMixinIndex(IndexNames(listOf("menu-item", "seo")), "no.item.example", true)

    assertEquals(
      //language=TypeScript
      """
      #export type MenuItem = import("./menu-item").MenuItem;
      #export type Seo = import("./seo").Seo;
      #
      #export type MixinMap = {
      #  "no-item-example"?: {
      #    "menu-item"?: MenuItem;
      #    seo?: Seo;
      #  };
      #};
      #
      #declare global {
      #  interface XpMixin {
      #    "no-item-example"?: {
      #      "menu-item"?: MenuItem;
      #      seo?: Seo;
      #    };
      #  }
      #}
      #""".trimMargin("#"),
      result,
    )
  }

  @Test
  fun `render index with tabs`() {
    val result = renderComponentIndex(IndexNames(listOf("default")), "app", "PageMap", "XpPageMap", false, "\t")

    assertEquals(
      "export type Default = import(\"./default\").Default;\n\nexport type PageMap = {\n\t\"app:default\": Default;\n};\n",
      result,
    )
  }

  @Test
  fun `leave names that aren't exported out of the exports, and import them in the maps`() {
    val result = renderMixinIndex(IndexNames(listOf("my-mixin", "myMixin"), setOf("myMixin")), "app", false)

    assertEquals(
      """
      |export type MyMixin = import("./my-mixin").MyMixin;
      |
      |export type MixinMap = {
      |  "app"?: {
      |    "my-mixin"?: MyMixin;
      |    myMixin?: import("./myMixin").MyMixin;
      |  };
      |};
      |
      """.trimMargin(),
      result,
    )
  }
}
