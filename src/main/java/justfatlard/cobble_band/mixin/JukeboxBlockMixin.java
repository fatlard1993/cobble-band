package justfatlard.cobble_band.mixin;

import justfatlard.cobble_band.Playback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A redstone pulse into a jukebox holding a signed disc starts the song again. */
@Mixin(JukeboxBlock.class)
public abstract class JukeboxBlockMixin {
	@Inject(method = "neighborChanged", at = @At("TAIL"))
	private void cobbleBand$pulse(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation,
			boolean movedByPiston, CallbackInfo ci) {
		if (level instanceof ServerLevel server) Playback.neighbourChanged(server, pos);
	}
}
