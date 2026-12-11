package justfatlard.cobble_band;

/**
 * How long a song is, chosen as a blank disc goes on the stand: so many bars of sixteen steps.
 * Each length is its own jukebox song to the game, so a comparator beside a jukebox reads it.
 */
public enum SongLength {
	JINGLE(1, "Jingle"),
	DITTY(2, "Ditty"),
	TUNE(4, "Tune"),
	SONG(8, "Song");

	public final int bars;
	public final String label;

	SongLength(int bars, String label) {
		this.bars = bars;
		this.label = label;
	}

	public String id() {
		return "bars_" + bars;
	}

	public String barsText() {
		return bars == 1 ? "1 bar" : bars + " bars";
	}

	public static SongLength ofBars(int bars) {
		for (SongLength length : values()) if (length.bars == bars) return length;
		return null;
	}
}
