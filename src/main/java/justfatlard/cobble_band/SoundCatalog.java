package justfatlard.cobble_band;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Every sound the game has, mods' included, grouped the way the sound ids already are: blocks,
 * mobs, items, the weather and the world around, music, and the rest. Found by words, all of which
 * must be in a sound's name.
 */
public final class SoundCatalog {
	private SoundCatalog() {}

	public enum Category {
		NOTES("Notes"),
		ALL("All"),
		BLOCKS("Blocks"),
		MOBS("Mobs"),
		ITEMS("Items"),
		WORLD("World"),
		MUSIC("Music"),
		OTHER("Other");

		public final String label;

		Category(String label) {
			this.label = label;
		}

		public String id() {
			return name().toLowerCase(Locale.ROOT);
		}

		boolean holds(Identifier sound) {
			String path = sound.getPath();
			return switch (this) {
				case NOTES -> path.startsWith(NOTE_BLOCK);
				case ALL -> true;
				case BLOCKS -> path.startsWith("block.");
				case MOBS -> path.startsWith("entity.");
				case ITEMS -> path.startsWith("item.");
				case WORLD -> path.startsWith("ambient.") || path.startsWith("weather.");
				case MUSIC -> path.startsWith("music.") || path.startsWith("music_disc.");
				case OTHER -> !BLOCKS.holds(sound) && !MOBS.holds(sound) && !ITEMS.holds(sound)
					&& !WORLD.holds(sound) && !MUSIC.holds(sound);
			};
		}
	}

	/** The note block's instruments: what a mixing desk opens on, and named for the instrument alone. */
	private static final String NOTE_BLOCK = "block.note_block.";

	private static List<Identifier> all;

	/** Every sound, in order by name: read once, after every mod has registered its own. */
	public static List<Identifier> all() {
		if (all == null) {
			List<Identifier> sounds = new ArrayList<>();
			for (Identifier id : BuiltInRegistries.SOUND_EVENT.keySet()) {
				if (!id.getPath().equals("intentionally_empty")) sounds.add(id);
			}
			sounds.sort((a, b) -> a.getPath().equals(b.getPath()) ? a.compareTo(b) : a.getPath().compareTo(b.getPath()));
			all = List.copyOf(sounds);
		}
		return all;
	}

	public static List<Identifier> find(String query, Category category) {
		String[] words = query.toLowerCase(Locale.ROOT).trim().split("\\s+");
		List<Identifier> found = new ArrayList<>();
		for (Identifier sound : all()) {
			if (!category.holds(sound)) continue;
			String said = sound.getNamespace() + " " + sound.getPath().replace('.', ' ').replace('_', ' ');
			boolean matches = true;
			for (String word : words) {
				if (!word.isEmpty() && !said.contains(word)) {
					matches = false;
					break;
				}
			}
			if (matches) found.add(sound);
		}
		return found;
	}

	public static boolean exists(Identifier sound) {
		return BuiltInRegistries.SOUND_EVENT.containsKey(sound);
	}

	/**
	 * A sound's name as a player would say it: its id without the group it is in, in words.
	 * {@code entity.zombie.ambient} is "Zombie ambient", a note block's instrument is the
	 * instrument ("Harp"), and a mod's sound has its mod after it.
	 */
	public static String name(Identifier sound) {
		if (sound == null) return "";
		String path = sound.getPath();
		int dot = path.indexOf('.');
		String rest = path.startsWith(NOTE_BLOCK) && path.length() > NOTE_BLOCK.length() ? path.substring(NOTE_BLOCK.length())
			: dot > 0 && dot < path.length() - 1 ? path.substring(dot + 1) : path;
		String words = rest.replace('.', ' ').replace('_', ' ');
		String named = words.isEmpty() ? path : Character.toUpperCase(words.charAt(0)) + words.substring(1);
		return sound.getNamespace().equals("minecraft") ? named : named + " (" + sound.getNamespace() + ")";
	}

	/** Short enough for a track's button. */
	public static String shortName(Identifier sound, int most) {
		String named = name(sound);
		return named.length() <= most ? named : named.substring(0, most - 1) + "…";
	}
}
