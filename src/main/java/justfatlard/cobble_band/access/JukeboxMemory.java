package justfatlard.cobble_band.access;

import justfatlard.cobble_band.Song;
import net.minecraft.world.item.ItemStack;

/**
 * What a jukebox remembers for this mod: whether it was last powered, so a pulse can be told from
 * steady power, and the song on the disc it holds, read once rather than every tick. Neither is
 * saved: power is read again on the first tick after a load, the song on the first look.
 */
public interface JukeboxMemory {
	/** Null until first read. */
	Boolean cobbleBand$powered();

	void cobbleBand$setPowered(boolean powered);

	ItemStack cobbleBand$songOf();

	Song cobbleBand$song();

	void cobbleBand$remember(ItemStack disc, Song song);
}
