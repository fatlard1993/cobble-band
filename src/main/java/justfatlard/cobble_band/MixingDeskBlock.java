package justfatlard.cobble_band;

import justfatlard.pandorical.api.Capabilities;
import justfatlard.pandorical.api.PandoricalApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/**
 * A mixing desk: faders and knobs on a sloped panel, facing whoever placed it. It holds one disc.
 *
 * <ul>
 *   <li>Blank disc: onto an empty desk, at a length chosen from a screen.</li>
 *   <li>Unfinished song: onto an empty desk, to carry on with.</li>
 *   <li>Signed disc: copied onto the blank disc the desk holds.</li>
 *   <li>Empty hand: compose. Sneaking, take the disc off.</li>
 * </ul>
 */
public class MixingDeskBlock extends Block implements EntityBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final BooleanProperty DISC = BooleanProperty.create("disc");

	/** Facing north: the desk low at the front, its meters and disc slot standing up along the back. */
	private static final Map<Direction, VoxelShape> SHAPES =
		Shapes.rotateHorizontal(Shapes.or(Block.box(0, 0, 0, 16, 9, 16), Block.box(0, 9, 12, 16, 16, 16)));

	public MixingDeskBlock(Properties properties) {
		super(properties);
		registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH).setValue(DISC, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, DISC);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPES.get(state.getValue(FACING));
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new MixingDeskBlockEntity(pos, state);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
			InteractionHand hand, BlockHitResult hit) {
		boolean handled = stack.is(CobbleBand.BLANK_DISC) || stack.is(CobbleBand.UNFINISHED_SONG) || stack.is(CobbleBand.SONG_DISC);
		if (!handled) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer composer)) return InteractionResult.SUCCESS;
		if (!(server.getBlockEntity(pos) instanceof MixingDeskBlockEntity desk)) return InteractionResult.PASS;

		if (stack.is(CobbleBand.SONG_DISC)) {
			copy(composer, server, desk, Discs.readSigned(stack));
			return InteractionResult.CONSUME;
		}
		if (desk.hasDisc()) {
			composer.sendOverlayMessage(Component.translatableWithFallback("cobble-band-justfatlard.desk.occupied",
				"This desk already holds a disc. Sneak and right-click with an empty hand to take it off."));
			return InteractionResult.CONSUME;
		}
		Song unfinished = Discs.readUnfinished(stack);
		if (unfinished != null) {
			desk.load(unfinished);
			stack.consume(1, player);
			server.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0F, 1.0F);
			return InteractionResult.SUCCESS_SERVER;
		}
		if (stack.is(CobbleBand.BLANK_DISC)) {
			if (!needsPandorical(composer)) LengthScreen.open(composer, server, pos, hand);
			return InteractionResult.SUCCESS_SERVER;
		}
		return InteractionResult.PASS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
		if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer composer)) return InteractionResult.SUCCESS;
		if (!(server.getBlockEntity(pos) instanceof MixingDeskBlockEntity desk)) return InteractionResult.PASS;
		if (!desk.hasDisc()) {
			composer.sendOverlayMessage(Component.translatableWithFallback("cobble-band-justfatlard.desk.empty",
				"Put a blank disc on the desk first."));
			return InteractionResult.SUCCESS_SERVER;
		}
		if (player.isSecondaryUseActive()) {
			if (ComposeScreen.composerAt(server, pos) != null) {
				composer.sendOverlayMessage(Component.translatableWithFallback("cobble-band-justfatlard.desk.busy_take",
					"Somebody is composing on this disc."));
				return InteractionResult.SUCCESS_SERVER;
			}
			ItemStack disc = desk.takeDisc();
			if (!player.getInventory().add(disc)) player.drop(disc, false, net.minecraft.util.Prediction.SERVER_ONLY);
			server.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0F, 0.8F);
			return InteractionResult.SUCCESS_SERVER;
		}
		if (!needsPandorical(composer)) ComposeScreen.open(composer, server, pos, desk);
		return InteractionResult.SUCCESS_SERVER;
	}

	/**
	 * A signed disc held to a blank one is copied onto it: the blank disc is spent, whatever length
	 * it was given, and the copy comes off the desk numbered among the song's copies. The disc held
	 * is kept.
	 */
	public static void copy(ServerPlayer player, ServerLevel level, MixingDeskBlockEntity desk, Discs.Signed original) {
		if (original == null) return;
		if (!desk.hasDisc()) {
			player.sendOverlayMessage(Component.translatableWithFallback("cobble-band-justfatlard.copy.no_disc",
				"Put a blank disc on the desk to copy this song onto."));
		} else if (!desk.isUntouched()) {
			player.sendOverlayMessage(Component.translatableWithFallback("cobble-band-justfatlard.copy.not_blank",
				"A copy needs a blank disc."));
		} else {
			desk.clear();
			int number = CopyCounts.next(level.getServer(), original);
			desk.popOff(level, Discs.signed(original.copied(number), level.registryAccess()));
			player.sendOverlayMessage(Component.translatableWithFallback("cobble-band-justfatlard.copy.made",
				"Copy #%s of \"%s\".", number, original.title()));
		}
	}

	/** Tell a player without the Pandorical client why nothing opened; true when they lack it. */
	private static boolean needsPandorical(ServerPlayer player) {
		if (PandoricalApi.hasCapability(player, Capabilities.SCREENS)) return false;
		player.sendOverlayMessage(Component.translatableWithFallback("cobble-band-justfatlard.needs_pandorical",
			"Composing needs the Pandorical mod on your client. Songs play for everyone."));
		return true;
	}
}
