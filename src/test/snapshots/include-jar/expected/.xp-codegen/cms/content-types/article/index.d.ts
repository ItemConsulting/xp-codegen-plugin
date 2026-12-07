type OneOrMany<T> = Array<T> | T;
export {};

export type Article = {
  /**
   * Title
   */
  title?: string;

  /**
   * Links
   */
  links?: OneOrMany<import("../../form-fragments/jar-link").JarLink>;
};
