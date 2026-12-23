package justfatlard.cobble_band.gametest;

import justfatlard.pandorical.gametest.Curios;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.trading.MerchantOffer;

/** A wandering trader's curio can be a blank disc. */
public final class TraderCurio implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			String wrong = world.getServer().computeOnServer(s -> wrong(s.overworld(), world.getConnection().getServerPlayer().blockPosition()));
			if (!wrong.isEmpty()) throw new AssertionError(wrong);
		}
		System.out.println("[cobble-band test] PASSED TraderCurio");
	}

	private static String wrong(ServerLevel level, BlockPos at) {
		MerchantOffer offer = Curios.offers(level, at, "cobble-band-justfatlard:curio", 1).getFirst();
		String gives = offer.getResult().getCount() + " " + offer.getResult().getItem();
		if (!gives.equals("1 cobble-band-justfatlard:blank_disc")) return "a trader gives " + gives;
		return offer.getBaseCostA().getCount() == 3 ? "" : "a trader asks " + offer.getBaseCostA().getCount() + " emeralds";
	}
}
