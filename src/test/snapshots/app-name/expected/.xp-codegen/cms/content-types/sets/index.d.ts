type OneOrMany<T> = Array<T> | T;
export {};

export type Sets = {
  /**
   * Field set title
   */
  fieldSetTitle: string;

  /**
   * Contact
   */
  contact: {
    /**
     * Email
     */
    email?: string;

    /**
     * Phone numbers
     */
    phoneNumbers?: OneOrMany<{
      /**
       * Number
       */
      number: string;
    }>;
  };

  /**
   * Empty item set
   */
  emptyItemSet?: Record<string, never>;

  /**
   * Single select
   */
  singleSelect:
    | {
        /**
         * Selected
         */
        _selected: "none";

        /**
         * None
         */
        none: Record<string, never>;
      }
    | {
        /**
         * Selected
         */
        _selected: "text";

        /**
         * Text
         */
        text: {
          /**
           * Text
           */
          text?: string;
        };
      };

  /**
   * Optional single select
   */
  optionalSingleSelect?:
    | {
        /**
         * Selected
         */
        _selected: "yes";

        /**
         * Yes
         */
        yes: Record<string, never>;
      }
    | {
        /**
         * Selected
         */
        _selected: "no";

        /**
         * No
         */
        no: Record<string, never>;
      }
    | Record<string, never>;

  /**
   * Multi select
   */
  multiSelect?: {
    /**
     * Selected
     */
    _selected?: Array<"first" | "second"> | "first" | "second";

    /**
     * First
     */
    first?: Record<string, never>;

    /**
     * Second
     */
    second?: {
      /**
       * Count
       */
      count?: number;
    };
  };

  /**
   * Option set array
   */
  optionSetArray?: OneOrMany<
    | {
        /**
         * Selected
         */
        _selected: "nested";

        /**
         * Nested
         */
        nested: {
          /**
           * Nested option set
           */
          nestedOptionSet?:
            | {
                /**
                 * Selected
                 */
                _selected: "a";

                /**
                 * A
                 */
                a: Record<string, never>;
              };
        };
      }
  >;
};
