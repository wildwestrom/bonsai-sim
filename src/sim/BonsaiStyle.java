package sim;

/**
 * Supported procedural bonsai growth styles.
 */
public enum BonsaiStyle {
	CLASSIC("Classic") {
		@Override
		public GrowthStrategy createStrategy() {
			return new ClassicBonsaiStrategy();
		}
	},
	CASCADE("Cascade") {
		@Override
		public GrowthStrategy createStrategy() {
			return new CascadeBonsaiStrategy();
		}
	};

	private final String displayName;

	BonsaiStyle(String displayName) {
		this.displayName = displayName;
	}

	public abstract GrowthStrategy createStrategy();

	public String getDisplayName() {
		return displayName;
	}

	/**
	 * Parses a style name (case-insensitive) from a save file or configuration.
	 *
	 * @throws IllegalArgumentException if the name does not match any supported
	 *                                  style
	 */
	public static BonsaiStyle fromName(String name) {
		if (name == null || name.trim().isEmpty()) {
			throw new IllegalArgumentException("Bonsai style name cannot be empty.");
		}
		String trimmed = name.trim();
		for (BonsaiStyle style : values()) {
			if (style.displayName.equalsIgnoreCase(trimmed) || style.name().equalsIgnoreCase(trimmed)) {
				return style;
			}
		}
		throw new IllegalArgumentException("Unknown bonsai style: \"" + trimmed + "\"");
	}

	@Override
	public String toString() {
		return displayName;
	}
}
