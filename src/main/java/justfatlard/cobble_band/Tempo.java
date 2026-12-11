package justfatlard.cobble_band;

/**
 * How fast a song goes, as whole ticks a step, so every note lands on a tick of the game. A step
 * is a sixteenth note: four steps to the beat.
 */
public enum Tempo {
	PRESTO(2, "Presto"),
	ALLEGRO(3, "Allegro"),
	MODERATO(4, "Moderato"),
	ANDANTE(5, "Andante"),
	ADAGIO(6, "Adagio");

	public final int ticks;
	public final String label;

	Tempo(int ticks, String label) {
		this.ticks = ticks;
		this.label = label;
	}

	/** Beats a minute: twenty ticks a second, four steps a beat. */
	public int bpm() {
		return 20 * 60 / (ticks * 4);
	}

	public Tempo next() {
		return values()[(ordinal() + 1) % values().length];
	}

	public static Tempo ofTicks(int ticks) {
		for (Tempo tempo : values()) if (tempo.ticks == ticks) return tempo;
		return MODERATO;
	}
}
