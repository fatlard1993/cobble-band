package justfatlard.cobble_band;

import justfatlard.cobble_band.access.JukeboxMemory;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ShapedSound;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.JukeboxSongPlayer;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.function.Consumer;

/**
 * A signed disc playing in a jukebox. The jukebox does what it does for any disc - takes it from a
 * hopper, gives a comparator its length, powers what is beside it while it plays, stops when the
 * disc is taken out - and counts the ticks since the song began, which is the clock this plays the
 * notes by. Each tick that lands on a step, every note on that step is played at the jukebox, to
 * everyone within the song's range: shaped on a Pandorical client, plainly on any other.
 *
 * <p>A redstone pulse into a jukebox holding one starts it again from the top, so a pressure plate
 * can set a song off.
 */
public final class Playback {
	private Playback() {}

	/** Players this far off are told what is playing, as far as the game's own "Now Playing" reaches. */
	private static final double NOW_PLAYING_REACH = 64.0;

	/** One note played from a jukebox: for the tests, which listen to what the server sent. */
	public record Played(long gameTime, BlockPos jukebox, int step, ShapedSound sound) {}

	/** Told every note a jukebox plays; null outside the tests. */
	public static volatile Consumer<Played> listener;

	/** Every sound on one step of the song, track by track. */
	public static void playStep(Song song, int step, Consumer<ShapedSound> play) {
		if (step < 0 || step >= song.steps()) return;
		for (Song.Track track : song.tracks) {
			if (track == null) continue;
			for (Map.Entry<Integer, Song.Note> note : track.notes.subMap(Song.Track.key(step, 0), Song.Track.key(step + 1, 0)).entrySet()) {
				play.accept(track.sound(note.getKey(), song.tempo));
			}
		}
	}

	/** The jukebox's tick, before its own: plays the step it is on, and ends the song once it is through. */
	public static void tick(ServerLevel level, BlockPos pos, JukeboxBlockEntity jukebox) {
		Song song = songIn(jukebox);
		if (song == null) return;
		JukeboxMemory memory = (JukeboxMemory) jukebox;
		if (memory.cobbleBand$powered() == null) memory.cobbleBand$setPowered(level.hasNeighborSignal(pos));
		JukeboxSongPlayer player = jukebox.getSongPlayer();
		if (!player.isPlaying()) return;
		long ticks = player.getTicksSinceSongStarted();
		if (ticks >= song.durationTicks()) {
			player.stop(level, jukebox.getBlockState());
			return;
		}
		if (ticks == 0) nowPlaying(level, pos, jukebox.getTheItem());
		if (ticks % song.tempo.ticks != 0) return;
		int step = (int) (ticks / song.tempo.ticks);
		Vec3 at = Vec3.atCenterOf(pos).add(0, 0.6, 0);
		Consumer<Played> told = listener;
		long now = level.getGameTime();
		playStep(song, step, sound -> {
			PandoricalApi.playShaped(level, at, sound, song.range);
			if (told != null) told.accept(new Played(now, pos.immutable(), step, sound));
		});
	}

	/**
	 * The jukebox's neighbours changed: a rising edge of redstone power starts its song again from
	 * the top, whether it was playing or had finished. Its own power, fed back to it by dust beside
	 * it as it starts, is no edge.
	 */
	public static void neighbourChanged(ServerLevel level, BlockPos pos) {
		if (!(level.getBlockEntity(pos) instanceof JukeboxBlockEntity jukebox)) return;
		JukeboxMemory memory = (JukeboxMemory) jukebox;
		boolean powered = level.hasNeighborSignal(pos);
		Boolean was = memory.cobbleBand$powered();
		memory.cobbleBand$setPowered(powered);
		if (was == null || was || !powered) return;
		if (songIn(jukebox) == null) return;
		JukeboxSongPlayer player = jukebox.getSongPlayer();
		if (player.isPlaying() && player.getTicksSinceSongStarted() < 2) return;
		JukeboxSong.fromStack(jukebox.getTheItem()).ifPresent(song -> player.play(level, song));
	}

	/** The song on the disc in a jukebox, read once per disc put in. */
	private static Song songIn(JukeboxBlockEntity jukebox) {
		ItemStack item = jukebox.getTheItem();
		if (!item.is(CobbleBand.SONG_DISC)) return null;
		JukeboxMemory memory = (JukeboxMemory) jukebox;
		if (memory.cobbleBand$songOf() != item) {
			Discs.Signed signed = Discs.readSigned(item);
			memory.cobbleBand$remember(item, signed == null ? null : signed.song());
		}
		return memory.cobbleBand$song();
	}

	/**
	 * The game says "Now Playing" with the jukebox song's own name, which for these is only a
	 * length; said again straight after with the song's title and composer, the second is what shows.
	 */
	private static void nowPlaying(ServerLevel level, BlockPos pos, ItemStack disc) {
		Discs.Signed signed = Discs.readSigned(disc);
		if (signed == null) return;
		Component line = Component.translatable("record.nowPlaying", Component.translatableWithFallback(
			"cobble-band-justfatlard.disc.named", "\"%s\" by %s", signed.title(), signed.author()));
		Vec3 at = Vec3.atCenterOf(pos);
		for (ServerPlayer player : level.players()) {
			if (player.position().distanceToSqr(at) <= NOW_PLAYING_REACH * NOW_PLAYING_REACH) player.sendOverlayMessage(line);
		}
	}
}
