package justfatlard.cobble_band.mixin;

import justfatlard.cobble_band.Playback;
import justfatlard.cobble_band.Song;
import justfatlard.cobble_band.access.JukeboxMemory;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A jukebox holding a signed disc plays its notes, by the jukebox's own count of ticks. */
@Mixin(JukeboxBlockEntity.class)
public abstract class JukeboxBlockEntityMixin implements JukeboxMemory {
	@Unique private Boolean cobbleBand$powered;
	@Unique private ItemStack cobbleBand$songOf;
	@Unique private Song cobbleBand$song;

	@Inject(method = "tickWithRecord", at = @At("HEAD"))
	private static void cobbleBand$playNotes(Level level, BlockPos pos, BlockState state, JukeboxBlockEntity jukebox, CallbackInfo ci) {
		if (level instanceof ServerLevel server) Playback.tick(server, pos, jukebox);
	}

	@Override
	public Boolean cobbleBand$powered() {
		return cobbleBand$powered;
	}

	@Override
	public void cobbleBand$setPowered(boolean powered) {
		cobbleBand$powered = powered;
	}

	@Override
	public ItemStack cobbleBand$songOf() {
		return cobbleBand$songOf;
	}

	@Override
	public Song cobbleBand$song() {
		return cobbleBand$song;
	}

	@Override
	public void cobbleBand$remember(ItemStack disc, Song song) {
		cobbleBand$songOf = disc;
		cobbleBand$song = song;
	}
}
