package justfatlard.cobble_band.gametest;

import justfatlard.cobble_band.MixingDeskBlock;
import justfatlard.cobble_band.MixingDeskBlockEntity;
import justfatlard.cobble_band.CobbleBand;
import justfatlard.cobble_band.Discs;
import justfatlard.cobble_band.Drift;
import justfatlard.cobble_band.Playback;
import justfatlard.cobble_band.Song;
import justfatlard.cobble_band.SongLength;
import justfatlard.cobble_band.Tempo;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/**
 * What a song is and does, end to end, with a player in a world.
 *
 * <ul>
 *   <li>A song kept on a disc, signed or unfinished, comes back the same through the item's data
 *       and through saving the item.</li>
 *   <li>A signed disc put in a jukebox plays each note on its step, at the step's tick, and the
 *       comparator reads its length; the song ends itself; taken out, it stops.</li>
 *   <li>A redstone pulse into the jukebox starts the song again from the top.</li>
 *   <li>Copies of a song are numbered in the order they are made.</li>
 *   <li>A mixing desk broken gives back the disc it held: an unfinished song, or a blank disc.</li>
 * </ul>
 *
 * Every check runs and the failures are reported together, so one run says everything that broke.
 */
public final class SongsWork implements FabricClientGameTest {
	private static final Identifier HARP = Identifier.withDefaultNamespace("block.note_block.harp");
	private static final Identifier BELL = Identifier.withDefaultNamespace("block.bell.use");
	private static final Identifier ZOMBIE = Identifier.withDefaultNamespace("entity.zombie.ambient");

	private final List<String> failures = new ArrayList<>();

	private void check(boolean ok, String failure) {
		if (!ok) failures.add(failure);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, CobbleBand.MOD_ID, session -> {
			roundTrips(session);
			jukeboxPlays(session);
			copiesNumber(session);
			desksGiveBack(session);
		});
		if (!failures.isEmpty()) throw new AssertionError("Cobble Band:\n  " + String.join("\n  ", failures));
	}

	/**
	 * A short song: a harp on step 0, and held two steps from step 3 an octave up, a bell layered on
	 * it, and a zombie held three steps from step 5 with its own knobs.
	 */
	static Song song() {
		Song song = new Song(SongLength.JINGLE);
		song.tempo = Tempo.PRESTO;
		song.range = 32;
		Song.Track harp = new Song.Track(HARP);
		harp.transpose = 2;
		harp.knobs.volume = 80;
		harp.knobs.tone = -3;
		harp.knobs.length = 40;
		harp.knobs.release = 20;
		harp.layers.add(new Song.Layer(BELL, -12));
		harp.notes.put(Song.Track.key(0, Song.MIDDLE_ROW), Song.Note.PLAIN);
		harp.notes.put(Song.Track.key(3, 0), new Song.Note(2, null));
		song.tracks[0] = harp;
		Song.Track zombie = new Song.Track(ZOMBIE);
		Song.Knobs own = zombie.knobs.copy();
		own.fine = 30;
		own.drift = Drift.CIRCLE;
		own.start = 15;
		zombie.notes.put(Song.Track.key(5, 20), new Song.Note(3, own));
		song.tracks[3] = zombie;
		return song;
	}

	/**
	 * Every fact {@link #song} wrote, read back field by field: comparing a song's tag with the tag
	 * it was saved from would pass a save that drops the same thing both times.
	 */
	private static boolean sameAsWritten(Song song) {
		if (song.length != SongLength.JINGLE || song.tempo != Tempo.PRESTO || song.range != 32) return false;
		Song.Track harp = song.tracks[0], zombie = song.tracks[3];
		if (harp == null || zombie == null || song.tracks[1] != null) return false;
		if (!harp.sound.equals(HARP) || harp.transpose != 2 || harp.knobs.volume != 80 || harp.knobs.tone != -3
			|| harp.knobs.length != 40 || harp.knobs.release != 20) return false;
		if (harp.layers.size() != 1 || !harp.layers.get(0).sound().equals(BELL) || harp.layers.get(0).semitones() != -12) return false;
		if (!harp.notes.keySet().equals(java.util.Set.of(Song.Track.key(0, Song.MIDDLE_ROW), Song.Track.key(3, 0)))) return false;
		if (harp.notes.values().stream().anyMatch(note -> note.own() != null)) return false;
		if (harp.notes.get(Song.Track.key(0, Song.MIDDLE_ROW)).steps() != 1 || harp.notes.get(Song.Track.key(3, 0)).steps() != 2) return false;
		Song.Note note = zombie.notes.get(Song.Track.key(5, 20));
		Song.Knobs own = note == null ? null : note.own();
		return zombie.notes.size() == 1 && note.steps() == 3 && own != null && own.fine == 30 && own.drift == Drift.CIRCLE && own.start == 15;
	}

	private void roundTrips(Smoke.Session session) {
		AtomicReference<String> problem = new AtomicReference<>();
		session.onServer(server -> {
			ServerLevel level = server.overworld();
			Song song = song();
			Tag kept = song.toTag();
			var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);

			ItemStack disc = Discs.signed(new Discs.Signed(song, "Round Trip", "Tester", "round", 0), level.registryAccess());
			Discs.Signed read = Discs.readSigned(disc);
			if (read == null || !read.song().toTag().equals(kept)) problem.set("a song read off its signed disc is not the song signed");
			else if (!sameAsWritten(read.song())) problem.set("a song read off its signed disc lost some of what was written: " + read.song().toTag());
			else if (!read.title().equals("Round Trip") || !read.author().equals("Tester")) problem.set("a signed disc lost its title or composer");
			else if (!disc.has(net.minecraft.core.component.DataComponents.JUKEBOX_PLAYABLE)) problem.set("a signed disc is not a jukebox disc");
			if (problem.get() != null) return;

			Tag saved = ItemStack.CODEC.encodeStart(ops, disc).getOrThrow();
			ItemStack loaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();
			Discs.Signed reloaded = Discs.readSigned(loaded);
			if (reloaded == null || !reloaded.song().toTag().equals(kept) || !sameAsWritten(reloaded.song())) {
				problem.set("a signed disc saved and loaded again plays a different song: " + (reloaded == null ? "none" : reloaded.song().toTag()) + " for " + kept);
				return;
			}

			ItemStack unfinished = Discs.unfinished(song);
			Song back = Discs.readUnfinished(ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, unfinished).getOrThrow()).getOrThrow());
			if (back == null || !back.toTag().equals(kept) || !sameAsWritten(back)) problem.set("an unfinished song saved and loaded again is not the song it was");
		});
		check(problem.get() == null, String.valueOf(problem.get()));
	}

	private void jukeboxPlays(Smoke.Session session) {
		List<Playback.Played> played = new CopyOnWriteArrayList<>();
		Playback.listener = played::add;
		try {
			AtomicReference<BlockPos> at = new AtomicReference<>();
			AtomicReference<Long> started = new AtomicReference<>();
			AtomicReference<Integer> comparator = new AtomicReference<>();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				BlockPos pos = session.player().blockPosition().offset(4, 0, 0);
				at.set(pos);
				level.setBlockAndUpdate(pos.west(), Blocks.AIR.defaultBlockState());
				level.setBlockAndUpdate(pos, Blocks.JUKEBOX.defaultBlockState());
				JukeboxBlockEntity jukebox = (JukeboxBlockEntity) level.getBlockEntity(pos);
				jukebox.setTheItem(Discs.signed(new Discs.Signed(song(), "Jukebox", "Tester", "jukebox", 0), level.registryAccess()));
				started.set(level.getGameTime());
				comparator.set(jukebox.getComparatorOutput());
			});
			check(comparator.get() == SongLength.JINGLE.bars, "a one-bar song's disc gives a comparator " + comparator.get());
			session.waitTicks(20);
			Playback.Played first = find(played, 0), octave = find(played, 3), zombie = find(played, 5);
			check(first != null && octave != null && zombie != null, "a song in a jukebox played steps " + steps(played) + ", not 0, 3 and 5");
			if (first != null && octave != null && zombie != null) {
				long lead = first.gameTime() - started.get();
				check(lead >= 1 && lead <= 2, "the first note came " + lead + " ticks after the disc went in");
				check(octave.gameTime() - first.gameTime() == 3 * Tempo.PRESTO.ticks, "step 3 came " + (octave.gameTime() - first.gameTime()) + " ticks after step 0 at two ticks a step");
				check(zombie.gameTime() - first.gameTime() == 5 * Tempo.PRESTO.ticks, "step 5 came " + (zombie.gameTime() - first.gameTime()) + " ticks after step 0");
				check(first.sound().sound().equals(HARP) && zombie.sound().sound().equals(ZOMBIE), "the jukebox played the wrong sounds: " + first.sound().sound() + ", " + zombie.sound().sound());
				// Two semitones up, then an octave above that
				check(Math.abs(first.sound().pitch() - Math.pow(2, 2 / 12.0)) < 0.001, "the harp transposed up two played at pitch " + first.sound().pitch());
				check(Math.abs(octave.sound().pitch() - Math.pow(2, 14 / 12.0)) < 0.001, "the top row, an octave up, played at pitch " + octave.sound().pitch());
				check(first.sound().layers().size() == 1 && first.sound().layers().get(0).sound().equals(BELL), "the harp's layered bell did not come with it");
				check(zombie.sound().orbit() > 0 && Math.abs(zombie.sound().start() - 0.15F) < 0.001, "the zombie note's own knobs were not played: " + zombie.sound());
				// A note of one step keeps its Length; a held one stops at its end, or sooner by its Length
				check(Math.abs(first.sound().length() - 0.4F) < 0.001, "a one-step harp note with a Length of 0.4s lasted " + first.sound().length());
				check(Math.abs(octave.sound().length() - 0.2F) < 0.001, "a harp note held two steps at two ticks a step lasted " + octave.sound().length() + "s, not 0.2");
				check(Math.abs(zombie.sound().length() - 0.3F) < 0.001 && zombie.sound().release() > 0, "a zombie held three steps lasted " + zombie.sound().length() + "s, fading over " + zombie.sound().release());
			}
			check(played.size() == 3, "a song of three notes played " + played.size() + " in its first second");

			// It ends by itself once every step has played
			session.waitTicks((Song.STEPS_PER_BAR + 1) * Tempo.PRESTO.ticks);
			AtomicReference<Boolean> playing = new AtomicReference<>();
			session.onServer(server -> playing.set(jukebox(server, at.get()).getSongPlayer().isPlaying()));
			check(!playing.get(), "a finished song is still playing");

			// A pulse starts it again
			played.clear();
			session.onServer(server -> server.overworld().setBlockAndUpdate(at.get().west(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			session.waitTicks(10);
			check(find(played, 0) != null && find(played, 3) != null, "a redstone pulse into a finished song's jukebox played steps " + steps(played));
			// Held on, it is not a second pulse; let go and pressed again, it is
			session.onServer(server -> server.overworld().setBlockAndUpdate(at.get().west(), Blocks.AIR.defaultBlockState()));
			session.waitTicks(2);
			played.clear();
			session.onServer(server -> server.overworld().setBlockAndUpdate(at.get().west(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			session.waitTicks(3);
			check(find(played, 0) != null, "a second pulse mid-song did not start it again from the top: " + steps(played));

			// Taken out, it stops
			session.onServer(server -> {
				server.overworld().setBlockAndUpdate(at.get().west(), Blocks.AIR.defaultBlockState());
				jukebox(server, at.get()).popOutTheItem();
			});
			played.clear();
			session.waitTicks(20);
			check(played.isEmpty(), "a song taken out of its jukebox played on: " + steps(played));
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				level.setBlockAndUpdate(at.get(), Blocks.AIR.defaultBlockState());
				level.getEntitiesOfClass(ItemEntity.class, new AABB(at.get()).inflate(3)).forEach(ItemEntity::discard);
			});
		} finally {
			Playback.listener = null;
		}
	}

	private static JukeboxBlockEntity jukebox(net.minecraft.server.MinecraftServer server, BlockPos pos) {
		return (JukeboxBlockEntity) server.overworld().getBlockEntity(pos);
	}

	private static Playback.Played find(List<Playback.Played> played, int step) {
		for (Playback.Played one : played) if (one.step() == step) return one;
		return null;
	}

	private static List<Integer> steps(List<Playback.Played> played) {
		return played.stream().map(Playback.Played::step).toList();
	}

	private void copiesNumber(Smoke.Session session) {
		AtomicReference<List<Integer>> numbers = new AtomicReference<>(new ArrayList<>());
		session.onServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos pos = session.player().blockPosition().offset(0, 0, 4);
			level.setBlockAndUpdate(pos, CobbleBand.MIXING_DESK.defaultBlockState());
			MixingDeskBlockEntity desk = (MixingDeskBlockEntity) level.getBlockEntity(pos);
			Discs.Signed original = new Discs.Signed(song(), "Copied", "Tester", "copied-" + level.getGameTime(), 0);
			for (int i = 0; i < 3; i++) {
				desk.load(new Song(SongLength.SONG));
				MixingDeskBlock.copy(session.player(), level, desk, original);
			}
			for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3))) {
				Discs.Signed copy = Discs.readSigned(item.getItem());
				if (copy != null) numbers.get().add(copy.copy());
				item.discard();
			}
			// A copy of a copy is counted with the rest
			desk.load(new Song(SongLength.JINGLE));
			MixingDeskBlock.copy(session.player(), level, desk, original.copied(2));
			for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3))) {
				Discs.Signed copy = Discs.readSigned(item.getItem());
				if (copy != null) numbers.get().add(copy.copy());
				item.discard();
			}
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		});
		List<Integer> sorted = new ArrayList<>(numbers.get());
		sorted.sort(null);
		check(sorted.equals(List.of(1, 2, 3, 4)), "four copies of one song were numbered " + numbers.get() + ", not 1 to 4");
	}

	private void desksGiveBack(Smoke.Session session) {
		AtomicReference<String> problem = new AtomicReference<>();
		session.onServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos pos = session.player().blockPosition().offset(-4, 0, 0);
			Song song = song();

			level.setBlockAndUpdate(pos, CobbleBand.MIXING_DESK.defaultBlockState());
			((MixingDeskBlockEntity) level.getBlockEntity(pos)).load(song.copy());
			level.destroyBlock(pos, true);
			Song back = null;
			boolean deskBack = false;
			for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2))) {
				if (item.getItem().is(CobbleBand.UNFINISHED_SONG)) back = Discs.readUnfinished(item.getItem());
				if (item.getItem().is(CobbleBand.MIXING_DESK_ITEM)) deskBack = true;
				item.discard();
			}
			if (back == null || !back.toTag().equals(song.toTag())) problem.set("a desk broken with a song on it did not give back that song as an unfinished one");
			else if (!deskBack) problem.set("a broken mixing desk did not drop itself");
			if (problem.get() != null) return;

			level.setBlockAndUpdate(pos, CobbleBand.MIXING_DESK.defaultBlockState());
			((MixingDeskBlockEntity) level.getBlockEntity(pos)).load(new Song(SongLength.TUNE));
			level.destroyBlock(pos, true);
			boolean blank = false;
			for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2))) {
				if (item.getItem().is(CobbleBand.BLANK_DISC)) blank = true;
				if (item.getItem().is(CobbleBand.UNFINISHED_SONG)) problem.set("a desk broken with a disc nothing was put on gave back an unfinished song");
				item.discard();
			}
			if (!blank && problem.get() == null) problem.set("a desk broken with a blank disc on it did not give the blank disc back");
		});
		check(problem.get() == null, String.valueOf(problem.get()));
	}
}
