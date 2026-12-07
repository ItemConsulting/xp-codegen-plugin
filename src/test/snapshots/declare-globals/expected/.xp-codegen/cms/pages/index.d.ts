export type Default = import("./default").Default;

export type PageMap = {
  "no.item.example:default": Default;
};

declare global {
  interface XpPageMap {
    "no.item.example:default": Default;
  }
}
