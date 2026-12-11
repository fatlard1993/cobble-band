package justfatlard.cobble_band;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxPlayable;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.LinkedHashSet;
import java.util.List;

/**
 * Songs as items. An unfinished one carries its song, to be put back on a stand and carried on
 * with. A signed one carries its song too, with its title, its composer and which copy it is, and
 * plays in any jukebox: to the game it is one of four jukebox songs, one for each length, whose own
 * sound is silence, and this mod plays the notes.
 */
public final class Discs {
	private Discs() {}

	private static final String ROOT = CobbleBand.MOD_ID;

	/**
	 * @param id   the same for a song and every copy of it, so the copies are counted together
	 * @param copy which copy this is, from 1; 0 for the disc signed at the stand
	 */
	public record Signed(Song song, String title, String author, String id, int copy) {
		public Signed copied(int number) {
			return new Signed(song, title, author, id, number);
		}
	}

	public static ItemStack unfinished(Song song) {
		ItemStack stack = new ItemStack(CobbleBand.UNFINISHED_SONG);
		CompoundTag tag = new CompoundTag();
		tag.put("song", song.toTag());
		write(stack, tag);
		stack.set(DataComponents.LORE, new ItemLore(List.of(lengthLine(song.length))));
		return stack;
	}

	public static Song readUnfinished(ItemStack stack) {
		if (!stack.is(CobbleBand.UNFINISHED_SONG)) return null;
		return Song.fromTag(read(stack).getCompoundOrEmpty("song"));
	}

	public static ItemStack signed(Signed disc, HolderLookup.Provider registries) {
		ItemStack stack = new ItemStack(CobbleBand.SONG_DISC);
		CompoundTag tag = new CompoundTag();
		tag.put("song", disc.song().toTag());
		tag.putString("title", disc.title());
		tag.putString("author", disc.author());
		tag.putString("id", disc.id());
		if (disc.copy() > 0) tag.putInt("copy", disc.copy());
		write(stack, tag);
		registries.lookupOrThrow(Registries.JUKEBOX_SONG)
			.get(jukeboxSong(disc.song().length))
			.ifPresent(song -> stack.set(DataComponents.JUKEBOX_PLAYABLE, new JukeboxPlayable(song)));
		// The jukebox song's own line says only which length it is; the lore below says it better
		stack.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(false, false,
			new LinkedHashSet<>(List.of(DataComponents.JUKEBOX_PLAYABLE))));
		stack.set(DataComponents.ITEM_NAME, Component.translatableWithFallback("cobble-band-justfatlard.disc.named",
			"\"%s\" by %s", disc.title(), disc.author()));
		Component length = lengthLine(disc.song().length);
		Component tempo = grey(Component.literal(disc.song().tempo.label + ", " + disc.song().tempo.bpm() + " bpm"));
		stack.set(DataComponents.LORE, new ItemLore(disc.copy() > 0
			? List.of(length, tempo, grey(Component.translatableWithFallback("cobble-band-justfatlard.disc.copy", "Copy #%s", disc.copy())))
			: List.of(length, tempo)));
		return stack;
	}

	public static Signed readSigned(ItemStack stack) {
		if (!stack.is(CobbleBand.SONG_DISC)) return null;
		CompoundTag tag = read(stack);
		Song song = Song.fromTag(tag.getCompoundOrEmpty("song"));
		if (song == null) return null;
		return new Signed(song, tag.getStringOr("title", ""), tag.getStringOr("author", ""), tag.getStringOr("id", ""),
			tag.getIntOr("copy", 0));
	}

	/** The jukebox song a disc of this length plays as. */
	public static ResourceKey<JukeboxSong> jukeboxSong(SongLength length) {
		return ResourceKey.create(Registries.JUKEBOX_SONG, Identifier.fromNamespaceAndPath(CobbleBand.MOD_ID, length.id()));
	}

	private static Component lengthLine(SongLength length) {
		return grey(Component.literal(length.label + ", " + length.barsText()));
	}

	private static Component grey(Component line) {
		return line.copy().withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY));
	}

	private static void write(ItemStack stack, CompoundTag tag) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> root.put(ROOT, tag));
	}

	private static CompoundTag read(ItemStack stack) {
		return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompoundOrEmpty(ROOT);
	}
}
