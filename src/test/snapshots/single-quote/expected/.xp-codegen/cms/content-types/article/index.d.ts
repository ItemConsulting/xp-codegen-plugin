export type Article = {
  /**
   * Title
   */
  title: string;

  /**
   * Category
   */
  category?: 'news' | 'sports';

  /**
   * Hyphenated field
   */
  'my-hyphenated-field'?: string;

  /**
   * Tone *\/ with "quotes" and don't
   */
  tone?: 'don\'t' | 'say "hi"' | 'back\\slash';
};
