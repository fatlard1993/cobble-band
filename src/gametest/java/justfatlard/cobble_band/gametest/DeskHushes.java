package justfatlard.cobble_band.gametest;

import justfatlard.cobble_band.CobbleBand;
import justfatlard.cobble_band.ComposeScreen;
import justfatlard.cobble_band.LengthScreen;
import justfatlard.cobble_band.MixingDeskBlockEntity;
import justfatlard.cobble_band.Song;
import justfatlard.cobble_band.SongLength;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Sitting at the mixing desk hushes everything else, so the notes being written are heard over
 * nothing: the desk's screen and the blank disc's length prompt both ask for the hush, and it lifts
 * when they close.
 */
public final class DeskHushes implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		Smoke.run(context, CobbleBand.MOD_ID, session -> {
			List<String> failures = new ArrayList<>();
			BlockPos[] at = new BlockPos[1];
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				BlockPos pos = session.player().blockPosition().offset(2, 0, 0);
				level.setBlockAndUpdate(pos, CobbleBand.MIXING_DESK.defaultBlockState());
				((MixingDeskBlockEntity) level.getBlockEntity(pos)).load(new Song(SongLength.JINGLE));
				at[0] = pos;
			});

			check(session, failures, "the mixing desk", server -> {
				ServerLevel level = server.overworld();
				ComposeScreen.open(session.player(), level, at[0], (MixingDeskBlockEntity) level.getBlockEntity(at[0]));
			});
			check(session, failures, "the blank disc's length prompt", server ->
				LengthScreen.open(session.player(), server.overworld(), at[0], InteractionHand.MAIN_HAND));

			session.onServer(server -> server.overworld().setBlockAndUpdate(at[0], Blocks.AIR.defaultBlockState()));
			if (!failures.isEmpty()) throw new AssertionError("Cobble Band:\n  " + String.join("\n  ", failures));
		});
	}

	private static void check(Smoke.Session session, List<String> failures, String what,
	                          Consumer<net.minecraft.server.MinecraftServer> open) {
		session.onServer(open);
		boolean shown = false;
		for (int i = 0; i < 40 && !shown; i++) {
			session.waitTicks(1);
			shown = session.context().computeOnClient(client -> client.gui.screen() != null
				&& client.gui.screen().getClass().getName().equals("justfatlard.pandorical.client.screen.PandoricalScreen"));
		}
		session.waitTicks(3);
		if (!shown) {
			failures.add(what + " never opened");
			return;
		}
		if (!hushing(session)) failures.add(what + " does not hush other sounds");
		session.context().runOnClient(client -> client.gui.screen().onClose());
		session.waitTicks(3);
		if (hushing(session)) failures.add(what + " left other sounds hushed after it closed");
	}

	/** Pandorical's client side, which this test's classpath does not compile against: asked by name. */
	private static boolean hushing(Smoke.Session session) {
		return session.context().computeOnClient(client -> {
			try {
				return (Boolean) Class.forName("justfatlard.pandorical.client.ambience.ScreenHush").getMethod("hushing").invoke(null);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("Pandorical's client has no ScreenHush.hushing(): build against a Pandorical with hushOtherSounds", e);
			}
		});
	}
}
