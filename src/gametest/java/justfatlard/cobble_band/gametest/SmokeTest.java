package justfatlard.cobble_band.gametest;

import justfatlard.cobble_band.CobbleBand;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * This mod loads, its mixins bind, and a world comes up with it installed: its jukebox songs parse,
 * its recipes load, and the jukebox it reaches into still has the methods it hooks.
 */
public final class SmokeTest implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, CobbleBand.MOD_ID);
	}
}
