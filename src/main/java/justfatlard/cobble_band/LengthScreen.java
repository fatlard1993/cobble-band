package justfatlard.cobble_band;

import justfatlard.pandorical.api.ComponentBuilder;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ScreenApi;
import justfatlard.pandorical.api.ScreenBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * How long a song will be, chosen as its blank disc goes on the desk: every length at once, each
 * drawn as its bars, one press to choose. The disc is only taken once a length is chosen, so
 * backing out costs nothing.
 */
public final class LengthScreen {
	private LengthScreen() {}

	public static final String TYPE = "cobble-band-justfatlard:length";

	private static final int PAD = 8;
	private static final int BUTTON_WIDTH = 64;
	private static final int BUTTON_HEIGHT = 44;
	private static final int GAP = 6;
	private static final int TOP = 20;
	private static final int COUNT = SongLength.values().length;
	private static final int WIDTH = PAD * 2 + COUNT * BUTTON_WIDTH + (COUNT - 1) * GAP;
	private static final int HEIGHT = TOP + BUTTON_HEIGHT + PAD + 12;
	private static final double REACH = 8.0;

	private record Pending(ServerLevel level, BlockPos desk, InteractionHand hand, String screenId) {}

	private static final Map<UUID, Pending> pending = new HashMap<>();

	public static void register() {
		ScreenApi screens = PandoricalApi.screens();
		for (SongLength length : SongLength.values()) {
			screens.onAction(TYPE, length.id(), (player, data) -> choose(player, length));
		}
		screens.onClose(TYPE, player -> pending.remove(player.getUUID()));
	}

	public static void forget(UUID player) {
		pending.remove(player);
	}

	public static void forgetAll() {
		pending.clear();
	}

	public static void open(ServerPlayer player, ServerLevel level, BlockPos desk, InteractionHand hand) {
		ScreenBuilder screen = new ScreenBuilder(TYPE).size(WIDTH, HEIGHT).title("Blank Disc").hushOtherSounds();
		screen.panel("frame", 0, 0, WIDTH, HEIGHT, Map.of());
		screen.text("heading", PAD, PAD, Map.of(
			ComponentType.PROP_TEXT, Component.translatableWithFallback("cobble-band-justfatlard.length.heading",
				"How long will your song be?").getString(),
			ComponentType.PROP_COLOR, "#404040"));

		SongLength[] lengths = SongLength.values();
		for (int i = 0; i < lengths.length; i++) {
			SongLength length = lengths[i];
			int x = PAD + i * (BUTTON_WIDTH + GAP);
			ComponentBuilder button = new ComponentBuilder(length.id(), ComponentType.BUTTON).bounds(x, TOP, BUTTON_WIDTH, BUTTON_HEIGHT)
				.prop(ComponentType.PROP_TOOLTIP, Component.translatableWithFallback("cobble-band-justfatlard.length.tip",
					"%s steps: %s to %s seconds, by tempo", length.bars * Song.STEPS_PER_BAR,
					seconds(length, Tempo.PRESTO), seconds(length, Tempo.ADAGIO)).getString());
			// A little bar for every bar, so the lengths can be told apart at a glance
			int barWidth = 6, barGap = 1;
			int barsWidth = length.bars * barWidth + (length.bars - 1) * barGap;
			for (int b = 0; b < length.bars; b++) {
				button.child(new ComponentBuilder(length.id() + "_bar" + b, ComponentType.PANEL)
					.bounds((BUTTON_WIDTH - barsWidth) / 2 + b * (barWidth + barGap), 6, barWidth, 10)
					.prop(ComponentType.PROP_BACKGROUND, "#FFE8D9A0")
					.prop(ComponentType.PROP_BORDER, "flat")
					.prop(ComponentType.PROP_BORDER_COLOR, "#FF5A4A2A"));
			}
			button.child(new ComponentBuilder(length.id() + "_label", ComponentType.TEXT)
				.bounds(0, 20, BUTTON_WIDTH, 10)
				.prop(ComponentType.PROP_TEXT, length.label)
				.prop(ComponentType.PROP_ALIGN, "center")
				.prop(ComponentType.PROP_SHADOW, "true"));
			button.child(new ComponentBuilder(length.id() + "_bars", ComponentType.TEXT)
				.bounds(0, 31, BUTTON_WIDTH, 10)
				.prop(ComponentType.PROP_TEXT, length.barsText())
				.prop(ComponentType.PROP_ALIGN, "center")
				.prop(ComponentType.PROP_COLOR, "#FFC0C0C0"));
			screen.component(button);
		}
		screen.text("hint", PAD, TOP + BUTTON_HEIGHT + 5, Map.of(
			ComponentType.PROP_TEXT, Component.translatableWithFallback("cobble-band-justfatlard.length.hint",
				"A bar is sixteen steps.").getString(),
			ComponentType.PROP_COLOR, "#606060"));

		pending.put(player.getUUID(), new Pending(level, desk.immutable(), hand, screen.screenId()));
		PandoricalApi.screens().open(player, screen.build());
	}

	private static String seconds(SongLength length, Tempo tempo) {
		return String.valueOf(Math.round(length.bars * Song.STEPS_PER_BAR * tempo.ticks / 20.0));
	}

	private static void choose(ServerPlayer player, SongLength length) {
		Pending asked = pending.remove(player.getUUID());
		if (asked == null) return;
		PandoricalApi.screens().close(player, asked.screenId());
		if (player.level() != asked.level() || player.distanceToSqr(Vec3.atCenterOf(asked.desk())) > REACH * REACH) return;
		if (!(asked.level().getBlockEntity(asked.desk()) instanceof MixingDeskBlockEntity desk)) return;
		if (desk.hasDisc()) {
			player.sendOverlayMessage(Component.translatableWithFallback("cobble-band-justfatlard.desk.occupied",
				"This desk already holds a disc. Sneak and right-click with an empty hand to take it off."));
			return;
		}
		ItemStack disc = discIn(player, asked.hand());
		if (disc == null) {
			player.sendOverlayMessage(Component.translatableWithFallback("cobble-band-justfatlard.length.no_disc",
				"You need a blank disc in hand to put on the desk."));
			return;
		}
		disc.consume(1, player);
		desk.load(new Song(length));
		asked.level().playSound(null, asked.desk(), SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0F, 1.0F);
		player.sendOverlayMessage(Component.translatableWithFallback("cobble-band-justfatlard.length.loaded",
			"Disc on the desk. Right-click it with an empty hand to compose."));
	}

	/** The disc the player clicked with, or any other they are still holding. */
	private static ItemStack discIn(ServerPlayer player, InteractionHand hand) {
		ItemStack held = player.getItemInHand(hand);
		if (held.is(CobbleBand.BLANK_DISC)) return held;
		for (InteractionHand other : InteractionHand.values()) {
			if (player.getItemInHand(other).is(CobbleBand.BLANK_DISC)) return player.getItemInHand(other);
		}
		return null;
	}
}
