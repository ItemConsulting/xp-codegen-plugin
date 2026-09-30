export type ArticleView = import("./article-view").ArticleView;

export type PartMap = {
  "no.item.example:article-view": ArticleView;
};

declare global {
  interface XpPartMap {
    "no.item.example:article-view": ArticleView;
  }
}
