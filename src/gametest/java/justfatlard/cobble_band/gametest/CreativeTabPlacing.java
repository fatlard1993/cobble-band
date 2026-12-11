package justfatlard.cobble_band.gametest;

import justfatlard.cobble_band.CobbleBand;
import justfatlard.pandorical.gametest.CreativePlacing;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;

/** The mixing desk sits in Functional Blocks straight after the jukebox; the blank disc just before the first music disc. */
public final class CreativeTabPlacing implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, CobbleBand.MOD_ID, session -> CreativePlacing.check(session, CobbleBand.MOD_ID)
			.after(CreativeModeTabs.FUNCTIONAL_BLOCKS, Items.JUKEBOX, CobbleBand.MIXING_DESK_ITEM)
			.after(CreativeModeTabs.TOOLS_AND_UTILITIES, CobbleBand.BLANK_DISC, Items.MUSIC_DISC_13)
			.verify());
	}
}
