package justfatlard.cobble_band;

import justfatlard.pandorical.api.ShapedSound;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A song as it is made and kept: so many bars of sixteen steps, a tempo, how far it is heard, and
 * up to eight tracks, each one of the game's sounds with its knobs and the notes it plays.
 *
 * <p>A note starts on a step and a row of the grid, the rows a semitone apart, the middle one the
 * track's own pitch, and is held for one step or more. It plays with its track's knobs unless it has
 * its own.
 */
public final class Song {
	public static final int STEPS_PER_BAR = 16;
	public static final int MAX_TRACKS = 8;
	public static final int MAX_LAYERS = 2;
	/** Two octaves of rows: an octave up from the track's pitch at the top, an octave down at the bottom. */
	public static final int ROWS = 25;
	public static final int MIDDLE_ROW = 12;
	/** As many notes as a song holds in all, which keeps a disc's data small whatever is drawn on it. */
	public static final int MAX_NOTES = 2048;
	public static final int[] RANGES = {16, 32, 48, 64, 96, 128};
	public static final int DEFAULT_RANGE = 64;
	/** Seconds a held note fades over at its end, so it stops without a click. */
	static final float HELD_FADE = 0.05F;

	public final SongLength length;
	public Tempo tempo = Tempo.MODERATO;
	public int range = DEFAULT_RANGE;
	public final Track[] tracks = new Track[MAX_TRACKS];

	public Song(SongLength length) {
		this.length = length;
	}

	public int steps() {
		return length.bars * STEPS_PER_BAR;
	}

	/** How long it plays, in ticks: every step, and one more for the last to ring. */
	public int durationTicks() {
		return (steps() + 1) * tempo.ticks;
	}

	public boolean isBlank() {
		for (Track track : tracks) {
			if (track != null && !track.notes.isEmpty()) return false;
		}
		return true;
	}

	public int noteCount() {
		int count = 0;
		for (Track track : tracks) if (track != null) count += track.notes.size();
		return count;
	}

	/** The semitones a row is above the track's pitch: +12 at the top, -12 at the bottom. */
	public static int semitones(int row) {
		return MIDDLE_ROW - row;
	}

	// --- Knobs ---

	/**
	 * How a sound is played. Kept in whole numbers so the screen steps through them exactly: cents,
	 * percent, a tone from dark to thin, and hundredths of a second.
	 */
	public static final class Knobs {
		public int fine;
		public int volume = 100;
		/** -5 takes the treble away, darkest; +5 takes the bass away, thinnest. */
		public int tone;
		public int start;
		/** 0 for the whole sound. */
		public int length;
		public int attack;
		public int release;
		public Drift drift = Drift.STILL;

		public Knobs copy() {
			Knobs k = new Knobs();
			k.fine = fine;
			k.volume = volume;
			k.tone = tone;
			k.start = start;
			k.length = length;
			k.attack = attack;
			k.release = release;
			k.drift = drift;
			return k;
		}

		public float treble() {
			return tone < 0 ? 1.0F + tone * 0.18F : 1.0F;
		}

		public float bass() {
			return tone > 0 ? 1.0F - tone * 0.18F : 1.0F;
		}

		CompoundTag toTag() {
			CompoundTag tag = new CompoundTag();
			if (fine != 0) tag.putInt("fine", fine);
			if (volume != 100) tag.putInt("volume", volume);
			if (tone != 0) tag.putInt("tone", tone);
			if (start != 0) tag.putInt("start", start);
			if (length != 0) tag.putInt("length", length);
			if (attack != 0) tag.putInt("attack", attack);
			if (release != 0) tag.putInt("release", release);
			if (drift != Drift.STILL) tag.putString("drift", drift.id);
			return tag;
		}

		static Knobs fromTag(CompoundTag tag) {
			Knobs k = new Knobs();
			k.fine = Math.clamp(tag.getIntOr("fine", 0), Knob.FINE.min, Knob.FINE.max);
			k.volume = Math.clamp(tag.getIntOr("volume", 100), Knob.VOLUME.min, Knob.VOLUME.max);
			k.tone = Math.clamp(tag.getIntOr("tone", 0), Knob.TONE.min, Knob.TONE.max);
			k.start = Math.clamp(tag.getIntOr("start", 0), Knob.START.min, Knob.START.max);
			k.length = Math.clamp(tag.getIntOr("length", 0), Knob.LENGTH.min, Knob.LENGTH.max);
			k.attack = Math.clamp(tag.getIntOr("attack", 0), Knob.ATTACK.min, Knob.ATTACK.max);
			k.release = Math.clamp(tag.getIntOr("release", 0), Knob.RELEASE.min, Knob.RELEASE.max);
			k.drift = Drift.byId(tag.getStringOr("drift", ""));
			return k;
		}
	}

	/**
	 * One note. A note one step long rings for as long as its sound does; a longer one is held for
	 * its steps and stops at its end.
	 *
	 * @param own its own knobs, or null for its track's
	 */
	public record Note(int steps, Knobs own) {
		public static final Note PLAIN = new Note(1, null);

		public Note withSteps(int steps) {
			return new Note(steps, own);
		}

		public Note withOwn(Knobs own) {
			return new Note(steps, own);
		}
	}

	/** Another sound stacked into a track's voice, so many semitones from it. */
	public record Layer(Identifier sound, int semitones) {}

	public static final class Track {
		public Identifier sound;
		/** Semitones the whole track is moved by: where its middle row sounds. */
		public int transpose;
		public Knobs knobs = new Knobs();
		public final List<Layer> layers = new ArrayList<>();
		/** Each note by the {@link #key} of the step it starts on. */
		public final java.util.NavigableMap<Integer, Note> notes = new TreeMap<>();

		public Track(Identifier sound) {
			this.sound = sound;
		}

		public static int key(int step, int row) {
			return step * ROWS + row;
		}

		public static int stepOf(int key) {
			return key / ROWS;
		}

		public static int rowOf(int key) {
			return key % ROWS;
		}

		/** The key of the note sounding on this step and row, started there or held over it, or -1 for none. */
		public int noteOver(int step, int row) {
			for (int start = step; start >= 0; start--) {
				Note note = notes.get(key(start, row));
				if (note != null) return start + note.steps() > step ? key(start, row) : -1;
			}
			return -1;
		}

		/** The knobs a note plays with: its own, or its track's. */
		public Knobs knobsAt(int key) {
			Note note = notes.get(key);
			return note != null && note.own() != null ? note.own() : knobs;
		}

		/**
		 * The note at a key as a sound to play. One held past its step is cut at its end, sooner if
		 * its Length knob says so, and fades over its last tick unless it has a Fade of its own.
		 */
		public ShapedSound sound(int key, Tempo tempo) {
			Knobs k = knobsAt(key);
			Note note = notes.getOrDefault(key, Note.PLAIN);
			float length = k.length / 100.0F;
			float release = k.release / 100.0F;
			if (note.steps() > 1) {
				float held = note.steps() * tempo.ticks / 20.0F;
				length = length > 0 ? Math.min(length, held) : held;
				release = release > 0 ? Math.min(release, length) : HELD_FADE;
			}
			float semis = transpose + semitones(rowOf(key)) + k.fine / 100.0F;
			List<ShapedSound.Layer> stacked = new ArrayList<>();
			for (Layer layer : layers) stacked.add(new ShapedSound.Layer(layer.sound(), 1.0F, (float) Math.pow(2, layer.semitones() / 12.0), 0));
			Drift d = k.drift;
			return new ShapedSound(sound, k.volume / 100.0F, (float) Math.pow(2, semis / 12.0), k.treble(), k.bass(),
				k.start / 100.0F, length, k.attack / 100.0F, release,
				d.mx, d.my, d.mz, d.orbit, d.spin, stacked);
		}

		CompoundTag toTag() {
			CompoundTag tag = new CompoundTag();
			tag.putString("sound", sound.toString());
			if (transpose != 0) tag.putInt("transpose", transpose);
			tag.put("knobs", knobs.toTag());
			ListTag stacked = new ListTag();
			for (Layer layer : layers) {
				CompoundTag one = new CompoundTag();
				one.putString("sound", layer.sound().toString());
				one.putInt("semitones", layer.semitones());
				stacked.add(one);
			}
			if (!stacked.isEmpty()) tag.put("layers", stacked);
			// Notes with the track's knobs as a list of keys, and their steps beside them when any is
			// held; notes with knobs of their own each beside theirs
			List<Integer> plain = new ArrayList<>();
			List<Integer> plainSteps = new ArrayList<>();
			ListTag own = new ListTag();
			for (Map.Entry<Integer, Note> note : notes.entrySet()) {
				Note n = note.getValue();
				if (n.own() == null) {
					plain.add(note.getKey());
					plainSteps.add(n.steps());
				} else {
					CompoundTag one = n.own().toTag();
					one.putInt("at", note.getKey());
					if (n.steps() > 1) one.putInt("steps", n.steps());
					own.add(one);
				}
			}
			tag.putIntArray("notes", plain.stream().mapToInt(Integer::intValue).toArray());
			if (plainSteps.stream().anyMatch(steps -> steps > 1)) tag.putIntArray("steps", plainSteps.stream().mapToInt(Integer::intValue).toArray());
			if (!own.isEmpty()) tag.put("own", own);
			return tag;
		}

		static Track fromTag(CompoundTag tag, int steps) {
			Identifier sound = Identifier.tryParse(tag.getStringOr("sound", ""));
			if (sound == null) return null;
			Track track = new Track(sound);
			track.transpose = Math.clamp(tag.getIntOr("transpose", 0), Knob.TRANSPOSE.min, Knob.TRANSPOSE.max);
			track.knobs = Knobs.fromTag(tag.getCompoundOrEmpty("knobs"));
			for (Tag each : tag.getListOrEmpty("layers")) {
				if (!(each instanceof CompoundTag one) || track.layers.size() >= MAX_LAYERS) continue;
				Identifier layered = Identifier.tryParse(one.getStringOr("sound", ""));
				if (layered != null) track.layers.add(new Layer(layered, Math.clamp(one.getIntOr("semitones", 0), -24, 24)));
			}
			int limit = steps * ROWS;
			int[] keys = tag.getIntArray("notes").orElse(new int[0]);
			int[] held = tag.getIntArray("steps").orElse(new int[0]);
			for (int i = 0; i < keys.length; i++) {
				if (keys[i] >= 0 && keys[i] < limit) track.notes.put(keys[i], new Note(i < held.length ? held[i] : 1, null));
			}
			for (Tag each : tag.getListOrEmpty("own")) {
				if (!(each instanceof CompoundTag one)) continue;
				int key = one.getIntOr("at", -1);
				if (key >= 0 && key < limit) track.notes.put(key, new Note(one.getIntOr("steps", 1), Knobs.fromTag(one)));
			}
			track.unoverlap(steps);
			return track;
		}

		/**
		 * Every note held to at least one step, within the song, and short of the next note on its
		 * row: what a screen can draw, whatever was kept.
		 */
		void unoverlap(int songSteps) {
			for (Map.Entry<Integer, Note> entry : notes.entrySet()) {
				int start = stepOf(entry.getKey());
				int row = rowOf(entry.getKey());
				int room = songSteps - start;
				for (int step = start + 1; step < songSteps; step++) {
					if (notes.containsKey(key(step, row))) {
						room = step - start;
						break;
					}
				}
				int steps = Math.clamp(entry.getValue().steps(), 1, room);
				if (steps != entry.getValue().steps()) entry.setValue(entry.getValue().withSteps(steps));
			}
		}
	}

	// --- Kept ---

	public CompoundTag toTag() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("bars", length.bars);
		tag.putInt("tempo", tempo.ticks);
		tag.putInt("range", range);
		ListTag list = new ListTag();
		for (int i = 0; i < MAX_TRACKS; i++) {
			if (tracks[i] == null) continue;
			CompoundTag one = tracks[i].toTag();
			one.putInt("slot", i);
			list.add(one);
		}
		tag.put("tracks", list);
		return tag;
	}

	/** A song as kept, or null for none: anything out of range is held to what the screen allows. */
	public static Song fromTag(CompoundTag tag) {
		SongLength length = SongLength.ofBars(tag.getIntOr("bars", 0));
		if (length == null) return null;
		Song song = new Song(length);
		song.tempo = Tempo.ofTicks(tag.getIntOr("tempo", Tempo.MODERATO.ticks));
		song.range = Math.clamp(tag.getIntOr("range", DEFAULT_RANGE), RANGES[0], RANGES[RANGES.length - 1]);
		int notes = 0;
		for (Tag each : tag.getListOrEmpty("tracks")) {
			if (!(each instanceof CompoundTag one)) continue;
			int slot = one.getIntOr("slot", -1);
			if (slot < 0 || slot >= MAX_TRACKS || song.tracks[slot] != null) continue;
			Track track = Track.fromTag(one, song.steps());
			if (track == null) continue;
			notes += track.notes.size();
			if (notes > MAX_NOTES) break;
			song.tracks[slot] = track;
		}
		return song;
	}

	public Song copy() {
		return fromTag(toTag());
	}
}
