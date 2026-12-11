package justfatlard.cobble_band;

/** How a note moves while it plays: still, drifting one way at three blocks a second, or circling. */
public enum Drift {
	STILL("still", "Still", 0, 0, 0, 0, 0),
	RISE("rise", "Rises", 0, 3, 0, 0, 0),
	SINK("sink", "Sinks", 0, -3, 0, 0, 0),
	EAST("east", "Drifts east", 3, 0, 0, 0, 0),
	WEST("west", "Drifts west", -3, 0, 0, 0, 0),
	NORTH("north", "Drifts north", 0, 0, -3, 0, 0),
	SOUTH("south", "Drifts south", 0, 0, 3, 0, 0),
	CIRCLE("circle", "Circles", 0, 0, 0, 2.5F, 0.5F);

	public final String id;
	public final String label;
	public final float mx, my, mz, orbit, spin;

	Drift(String id, String label, float mx, float my, float mz, float orbit, float spin) {
		this.id = id;
		this.label = label;
		this.mx = mx;
		this.my = my;
		this.mz = mz;
		this.orbit = orbit;
		this.spin = spin;
	}

	public Drift next() {
		return values()[(ordinal() + 1) % values().length];
	}

	public static Drift byId(String id) {
		for (Drift drift : values()) if (drift.id.equals(id)) return drift;
		return STILL;
	}
}
