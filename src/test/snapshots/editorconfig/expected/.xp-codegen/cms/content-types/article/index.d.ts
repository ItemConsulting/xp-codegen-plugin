export type Article = {
	/**
	 * Title
	 */
	title: string;

	/**
	 * Author
	 */
	author?: {
		/**
		 * Name
		 */
		name?: string;
	};

	/**
	 * Layout
	 */
	layout?:
		| {
				/**
				 * Selected
				 */
				_selected: "wide";

				/**
				 * Wide
				 */
				wide: Record<string, never>;
			}
		| {
				/**
				 * Selected
				 */
				_selected: "columns";

				/**
				 * Columns
				 */
				columns: {
					/**
					 * Count
					 */
					count?: number;
				};
			};
};
