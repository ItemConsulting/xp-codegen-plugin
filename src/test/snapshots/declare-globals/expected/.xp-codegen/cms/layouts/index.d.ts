export type TwoColumns = import("./two-columns").TwoColumns;

export type LayoutMap = {
  "no.item.example:two-columns": TwoColumns;
};

declare global {
  interface XpLayoutMap {
    "no.item.example:two-columns": TwoColumns;
  }
}
