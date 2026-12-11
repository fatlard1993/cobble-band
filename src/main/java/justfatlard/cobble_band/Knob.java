package justfatlard.cobble_band;

/** The knobs a track has, and a note can have its own of: their range, step, and how they read. */
public enum Knob {
	TRANSPOSE("Pitch", -24, 24, 1),
	FINE("Fine", -50, 50, 10),
	VOLUME("Volume", 0, 100, 10),
	TONE("Tone", -5, 5, 1),
	START("Start", 0, 300, 5),
	LENGTH("Length", 0, 300, 5),
	ATTACK("Swell", 0, 200, 5),
	RELEASE("Fade", 0, 200, 5);

	public final String label;
	public final int min, max, step;

	Knob(String label, int min, int max, int step) {
		this.label = label;
		this.min = min;
		this.max = max;
		this.step = step;
	}

	public String id() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}

	/** Whether a note can have its own: pitch is the row it is drawn on. */
	public boolean perNote() {
		return this != TRANSPOSE;
	}

	public int get(Song.Track track, Song.Knobs knobs) {
		return switch (this) {
			case TRANSPOSE -> track.transpose;
			case FINE -> knobs.fine;
			case VOLUME -> knobs.volume;
			case TONE -> knobs.tone;
			case START -> knobs.start;
			case LENGTH -> knobs.length;
			case ATTACK -> knobs.attack;
			case RELEASE -> knobs.release;
		};
	}

	public void set(Song.Track track, Song.Knobs knobs, int value) {
		int v = Math.clamp(value, min, max);
		switch (this) {
			case TRANSPOSE -> track.transpose = v;
			case FINE -> knobs.fine = v;
			case VOLUME -> knobs.volume = v;
			case TONE -> knobs.tone = v;
			case START -> knobs.start = v;
			case LENGTH -> knobs.length = v;
			case ATTACK -> knobs.attack = v;
			case RELEASE -> knobs.release = v;
		}
	}

	public String format(int value) {
		return switch (this) {
			case TRANSPOSE -> (value > 0 ? "+" : "") + value + " st";
			case FINE -> (value > 0 ? "+" : "") + value + " ¢";
			case VOLUME -> value + "%";
			case TONE -> value == 0 ? "Plain" : value < 0 ? "Dark " + -value : "Thin " + value;
			case LENGTH -> value == 0 ? "Whole" : seconds(value);
			case START, ATTACK, RELEASE -> value == 0 ? "None" : seconds(value);
		};
	}

	public String tip() {
		return switch (this) {
			case TRANSPOSE -> "Moves the whole track up or down, in semitones: 12 is an octave";
			case FINE -> "Tunes between the semitones, in cents";
			case VOLUME -> "How loud it plays";
			case TONE -> "Dark takes the treble away; thin takes the bass away";
			case START -> "Starts partway into the sound, to play just a slice of it";
			case LENGTH -> "Cuts the sound short; Whole plays all of it";
			case ATTACK -> "Swells the sound in instead of starting at full volume";
			case RELEASE -> "Fades the end of a cut sound out (needs a Length)";
		};
	}

	private static String seconds(int hundredths) {
		return String.format(java.util.Locale.ROOT, "%.2f s", hundredths / 100.0);
	}
}
