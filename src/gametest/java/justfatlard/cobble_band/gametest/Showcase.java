package justfatlard.cobble_band.gametest;

import justfatlard.cobble_band.BandStandBlock;
import justfatlard.cobble_band.BandStandBlockEntity;
import justfatlard.cobble_band.CobbleBand;
import justfatlard.cobble_band.ComposeScreen;
import justfatlard.cobble_band.Drift;
import justfatlard.cobble_band.Song;
import justfatlard.cobble_band.SongLength;
import justfatlard.cobble_band.Tempo;
import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The pictures for the readme: a band stand beside a jukebox, the composing screen with a tune on
 * it, and the sound browser a new track opens on.
 */
public final class Showcase implements FabricClientGameTest {
	private static final long SEED = 20261210L;

	@Override
	public void runTest(ClientGameTestContext context) {
		// Only a picture comes of this, so without -Ppictures its world is not built at all.
		if (!Pictures.wanted()) return;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			Pictures.stage(context, server, Pictures.MORNING);

			// Level open ground, so the stand, the note block and the jukebox all stand in view
			BlockPos stand = server.computeOnServer(s -> {
				BlockPos spawn = connection.getServerPlayer().blockPosition();
				BlockPos flat = Pictures.flattest(s.overworld(), spawn, "minecraft:plains", 320, 16);
				BlockPos at = flat == null ? spawn : flat;
				return Pictures.dryGround(s.overworld(), at.getX(), at.getZ(), 8);
			});
			if (stand == null) throw new AssertionError("no dry ground near spawn");
			Pictures.look(server, Vec3.atBottomCenterOf(stand).add(0, 3, 6), Vec3.atCenterOf(stand));
			Pictures.settle(context, connection);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Pictures.clearAround(level, stand, 6, 5);
				level.setBlockAndUpdate(stand, CobbleBand.BAND_STAND.defaultBlockState().setValue(BandStandBlock.FACING, Direction.SOUTH));
				level.setBlockAndUpdate(stand.east(2), Blocks.JUKEBOX.defaultBlockState());
				level.setBlockAndUpdate(stand.west(2), Blocks.NOTE_BLOCK.defaultBlockState());
				((BandStandBlockEntity) level.getBlockEntity(stand)).load(tune());
			});
			// Off the stand's front corner, a little above it: the music stand, the note block and the jukebox in one view
			Vec3 subject = Vec3.atCenterOf(stand).add(0, 0.1, 0);
			Vec3 camera = server.computeOnServer(s -> Pictures.vantage(s.overworld(), subject, 4.6, -0.4, -15));
			if (camera == null) throw new AssertionError("nowhere near the band stand can see it");
			Pictures.look(server, camera, subject);
			Pictures.shoot(context, connection, "band-stand");

			server.runCommand("gamemode creative @a");
			Pictures.look(server, Vec3.atBottomCenterOf(stand).add(0, 0, 2.5), Vec3.atCenterOf(stand));
			Pictures.settle(context, connection);
			server.runOnServer(s -> ComposeScreen.open(connection.getServerPlayer(), s.overworld(), stand,
				(BandStandBlockEntity) s.overworld().getBlockEntity(stand)));
			context.waitFor(client -> client.gui.screen() != null);
			context.waitTicks(10);
			Pictures.shootScreen(context, connection, "composing");

			// A disc with nothing on it opens on the sounds, to choose the first track's
			context.runOnClient(client -> client.gui.setScreen(null));
			context.waitTicks(5);
			server.runOnServer(s -> {
				BandStandBlockEntity be = (BandStandBlockEntity) s.overworld().getBlockEntity(stand);
				be.clear();
				be.load(new Song(SongLength.TUNE));
				ComposeScreen.open(connection.getServerPlayer(), s.overworld(), stand, be);
			});
			context.waitFor(client -> client.gui.screen() != null);
			context.waitTicks(10);
			Pictures.shootScreen(context, connection, "sound-browser");
		}
	}

	/** The start of Ode to Joy on a harp with a bell under it, a bass line, and a beat. */
	private static Song tune() {
		Song song = new Song(SongLength.DITTY);
		song.tempo = Tempo.ALLEGRO;
		Song.Track harp = new Song.Track(Identifier.withDefaultNamespace("block.note_block.harp"));
		harp.transpose = -6;
		harp.layers.add(new Song.Layer(Identifier.withDefaultNamespace("block.note_block.bell"), 0));
		int[] melody = {4, 4, 5, 7, 7, 5, 4, 2, 0, 0, 2, 4, 4, 2, 2};
		for (int i = 0; i < melody.length; i++) harp.notes.put(Song.Track.key(i * 2, Song.MIDDLE_ROW - melody[i]), null);
		Song.Knobs held = harp.knobs.copy();
		held.release = 40;
		held.length = 60;
		held.drift = Drift.CIRCLE;
		harp.notes.put(Song.Track.key(28, Song.MIDDLE_ROW - 2), held);
		song.tracks[0] = harp;

		Song.Track bass = new Song.Track(Identifier.withDefaultNamespace("block.note_block.bass"));
		bass.transpose = -6;
		int[] line = {0, -5, 0, -5};
		for (int i = 0; i < line.length; i++) bass.notes.put(Song.Track.key(i * 8, Song.MIDDLE_ROW - line[i]), null);
		song.tracks[1] = bass;

		Song.Track drum = new Song.Track(Identifier.withDefaultNamespace("block.note_block.basedrum"));
		for (int s = 0; s < 32; s += 4) drum.notes.put(Song.Track.key(s, Song.MIDDLE_ROW), null);
		song.tracks[2] = drum;
		Song.Track hat = new Song.Track(Identifier.withDefaultNamespace("block.note_block.hat"));
		hat.knobs.volume = 60;
		for (int s = 2; s < 32; s += 4) hat.notes.put(Song.Track.key(s, Song.MIDDLE_ROW), null);
		song.tracks[3] = hat;
		Song.Track creeper = new Song.Track(Identifier.withDefaultNamespace("entity.creeper.primed"));
		creeper.knobs.tone = -2;
		creeper.notes.put(Song.Track.key(31, Song.MIDDLE_ROW), null);
		song.tracks[5] = creeper;
		return song;
	}
}
