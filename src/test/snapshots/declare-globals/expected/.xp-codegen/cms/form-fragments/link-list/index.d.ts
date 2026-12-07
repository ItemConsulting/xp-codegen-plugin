type OneOrMany<T> = Array<T> | T;
export {};

export type LinkList = {
  /**
   * Links
   */
  links?: OneOrMany<import("../link").Link>;
};
