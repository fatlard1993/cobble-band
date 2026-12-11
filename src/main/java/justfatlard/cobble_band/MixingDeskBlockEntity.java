package justfatlard.cobble_band;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * What a mixing desk holds: the disc on it, and the song on the disc. A blank disc is a song with no
 * tracks yet; the song is made in place and kept here until it is signed or the desk is broken.
 */
public class MixingDeskBlockEntity extends BlockEntity {
	private Song song;

	public MixingDeskBlockEntity(BlockPos pos, BlockState state) {
		super(CobbleBand.MIXING_DESK_BLOCK_ENTITY, pos, state);
	}

	public boolean hasDisc() {
		return song != null;
	}

	/** The song on the desk, edited in place: call {@link #setChanged} after. */
	public Song song() {
		return song;
	}

	/** A disc nothing has been chosen for yet: as good as the blank disc it went on as. */
	public boolean isUntouched() {
		if (song == null) return false;
		for (Song.Track track : song.tracks) if (track != null) return false;
		return true;
	}

	public void load(Song song) {
		this.song = song;
		setChanged();
		showDisc(true);
	}

	/** Take the disc off: as an unfinished song if anything was put on it, or back to a blank disc. */
	public ItemStack takeDisc() {
		if (song == null) return ItemStack.EMPTY;
		ItemStack taken = isUntouched() ? new ItemStack(CobbleBand.BLANK_DISC) : Discs.unfinished(song);
		clear();
		return taken;
	}

	/** Take the disc off and give nothing back: it has been signed or copied onto already. */
	public void clear() {
		song = null;
		setChanged();
		showDisc(false);
	}

	private void showDisc(boolean disc) {
		if (level == null || level.isClientSide()) return;
		BlockState state = getBlockState();
		if (state.hasProperty(MixingDeskBlock.DISC) && state.getValue(MixingDeskBlock.DISC) != disc) {
			level.setBlock(worldPosition, state.setValue(MixingDeskBlock.DISC, disc), Block.UPDATE_ALL);
		}
	}

	/** A finished disc comes off the desk toward whoever is in front of it. */
	public void popOff(ServerLevel level, ItemStack disc) {
		Block.popResourceFromFace(level, worldPosition, getBlockState().getValue(MixingDeskBlock.FACING), disc);
		level.playSound(null, worldPosition, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.BLOCKS, 1.0F, 1.2F);
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		if (!(level instanceof ServerLevel server)) return;
		ComposeScreen.deskGone(server, pos);
		if (song == null) return;
		// Not takeDisc: the desk is going, and must not be set again while it goes
		ItemStack disc = isUntouched() ? new ItemStack(CobbleBand.BLANK_DISC) : Discs.unfinished(song);
		song = null;
		Block.popResource(server, pos, disc);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (song != null) output.store("song", CompoundTag.CODEC, song.toTag());
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		song = input.read("song", CompoundTag.CODEC).map(Song::fromTag).orElse(null);
	}
}
