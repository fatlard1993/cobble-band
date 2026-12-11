package justfatlard.cobble_band;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.HashMap;
import java.util.Map;

/**
 * How many copies have been made of each song, so every copy knows which it is. Counted by the id
 * the song was given when it was signed, which every copy keeps, so a copy of a copy is numbered
 * with the rest. Kept on the overworld: one count, whichever dimension a copy is made in.
 */
public final class CopyCounts extends SavedData {
	private static final Codec<CopyCounts> CODEC = Codec.unboundedMap(Codec.STRING, Codec.INT)
		.xmap(CopyCounts::new, counts -> counts.counts);
	private static final SavedDataType<CopyCounts> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(CobbleBand.MOD_ID, "copies"), CopyCounts::new, CODEC, DataFixTypes.LEVEL);

	private final Map<String, Integer> counts;

	private CopyCounts() {
		this(Map.of());
	}

	private CopyCounts(Map<String, Integer> saved) {
		counts = new HashMap<>(saved);
	}

	/** Count one more copy of this song, and say which it is: the first copy is 1. */
	public static int next(MinecraftServer server, Discs.Signed disc) {
		CopyCounts copies = server.overworld().getDataStorage().computeIfAbsent(TYPE);
		int number = copies.counts.merge(disc.id(), 1, Integer::sum);
		copies.setDirty();
		return number;
	}
}
