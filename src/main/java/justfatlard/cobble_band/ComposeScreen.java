package justfatlard.cobble_band;

import justfatlard.pandorical.api.ComponentBuilder;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.ComponentUpdateBuilder;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.PixelCanvas;
import justfatlard.pandorical.api.ScreenApi;
import justfatlard.pandorical.api.ScreenBuilder;
import justfatlard.pandorical.api.ShapedSound;
import justfatlard.pandorical.protocol.ComponentUpdate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Composing at a mixing desk. Down the left, the eight tracks and how the song plays; in the
 * middle, the selected track's notes, steps across and semitones up; on the right, its knobs, or
 * one note's own. Choosing a sound swaps the middle and right for a list of every sound in the game.
 *
 * <p>The grid is a {@link ComponentType#PIXEL_CANVAS}: the client paints the moment the hand moves,
 * and this reads each stroke as what it means for the song, then sends the grid as it now is. In
 * Draw, a stroke keeps to its row: begun on a note it takes that note away, and begun on an empty
 * step it draws one note from there to wherever the hand is, held as long as that. In Erase, every
 * note the stroke touches goes.
 */
public final class ComposeScreen {
	private ComposeScreen() {}

	public static final String TYPE = "cobble-band-justfatlard:compose";

	// --- Layout ---
	private static final int WIDTH = 440;
	private static final int HEIGHT = 238;
	private static final int LEFT_X = 6;
	private static final int LEFT_W = 68;
	private static final int MID_X = 80;
	private static final int MID_W = 224;
	private static final int RIGHT_X = 310;
	private static final int RIGHT_W = 124;
	private static final int TOP = 4;
	private static final int GRID_Y = 14;
	private static final int GRID_H = 175;
	private static final int ROW_STEP = 15;
	private static final int KNOBS_Y = 30;
	private static final int BROWSE_W = RIGHT_X + RIGHT_W - MID_X;
	private static final int RESULT_ROWS = 11;
	private static final int MAX_COLUMNS = 32;
	private static final int MAX_TITLE = 32;
	private static final double REACH = 8.0;

	private static final String TEXT_COLOR = "#FF404040";
	private static final String ERROR_COLOR = "#FFB02E26";
	private static final String EMPTY_CELL = "#FF1C1C24";
	private static final String[] TRACK_COLORS = {
		"#FFE05A5A", "#FFE09A40", "#FFE0D040", "#FF60C060", "#FF40C0C0", "#FF5A8AE0", "#FFA070E0", "#FFE070B0"};
	private static final String[] OWN_COLORS = {
		"#FFF5B5B5", "#FFF5D2A5", "#FFF5EDA5", "#FFB8E8B8", "#FFA8EDED", "#FFB5CCF5", "#FFD8C2F5", "#FFF5BEDE"};

	// --- Ids ---
	private static final String MIDDLE = "middle";
	private static final String KNOBS = "knobs";
	private static final String FORM = "form";
	private static final String BROWSER = "browser";
	private static final String GRID = "grid";
	private static final String PLAYHEAD = "playhead";
	private static final String PAGE_TEXT = "page_text";
	private static final String PAGE_PREV = "page_prev";
	private static final String PAGE_NEXT = "page_next";
	private static final String DRAW = "draw";
	private static final String ERASE = "erase";
	private static final String PLAY = "play";
	private static final String TEMPO = "tempo";
	private static final String RANGE = "range";
	private static final String KNOB_TITLE = "knob_title";
	private static final String SOUND = "sound";
	private static final String DRIFT = "drift";
	private static final String TRACK_CLEAR = "track_clear";
	private static final String NOTE_DONE = "note_done";
	private static final String NOTE_RESET = "note_reset";
	private static final String LEAVE = "leave";
	private static final String SIGN = "sign";
	private static final String TITLE = "title";
	private static final String ERROR = "error";
	private static final String BACK = "back";
	private static final String CONFIRM = "confirm";
	private static final String BROWSE_TITLE = "browse_title";
	private static final String SEARCH = "search";
	private static final String RES_PREV = "res_prev";
	private static final String RES_NEXT = "res_next";
	private static final String RES_TEXT = "res_text";
	private static final String BROWSE_CANCEL = "browse_cancel";
	private static final String BROWSE_NONE = "browse_none";

	private enum Mode { KNOBS, FORM, BROWSE }

	private static final class Session {
		final ServerLevel level;
		final BlockPos desk;
		final String screenId;
		int track;
		int page;
		boolean erasing;
		/** The note whose own knobs are shown, by its key in the track, or -1 for the track's. */
		int note = -1;
		Mode mode = Mode.KNOBS;
		/** What a sound chosen in the browser is for: -1 the track, 0 and up a layer. */
		int browsingFor = -1;
		String query = "";
		SoundCatalog.Category category = SoundCatalog.Category.NOTES;
		List<Identifier> results = List.of();
		int resultPage;
		String title = "";
		boolean confirmClear;
		boolean playing;
		int previewTick;
		/** The stroke being drawn, for the reports after its first; null before any. */
		Stroke stroke;

		Session(ServerLevel level, BlockPos desk, String screenId) {
			this.level = level;
			this.desk = desk;
			this.screenId = screenId;
		}
	}

	/**
	 * A stroke in Draw, on the track and page it began on, and the step and row it began on. One
	 * begun on a note took it away and draws nothing; any other draws a note from there, and keeps
	 * the one it has drawn so far.
	 */
	private static final class Stroke {
		final int track;
		final int page;
		final int row;
		final int from;
		final boolean draws;
		int drawn = -1;

		Stroke(Session session, int row, int from, boolean draws) {
			this.track = session.track;
			this.page = session.page;
			this.row = row;
			this.from = from;
			this.draws = draws;
		}

		boolean continues(Session session) {
			return track == session.track && page == session.page;
		}
	}

	private static final Map<UUID, Session> sessions = new HashMap<>();

	public static void register() {
		ScreenApi screens = PandoricalApi.screens();
		screens.onAction(TYPE, GRID, ComposeScreen::onGrid);
		for (int t = 0; t < Song.MAX_TRACKS; t++) {
			int track = t;
			screens.onAction(TYPE, trackId(t), (player, data) -> selectTrack(player, track));
		}
		screens.onAction(TYPE, PAGE_PREV, (player, data) -> turnPage(player, -1));
		screens.onAction(TYPE, PAGE_NEXT, (player, data) -> turnPage(player, 1));
		screens.onAction(TYPE, DRAW, (player, data) -> setErasing(player, false));
		screens.onAction(TYPE, ERASE, (player, data) -> setErasing(player, true));
		screens.onAction(TYPE, PLAY, (player, data) -> togglePlay(player));
		screens.onAction(TYPE, TEMPO, (player, data) -> cycleTempo(player));
		screens.onAction(TYPE, RANGE, (player, data) -> cycleRange(player));
		for (Knob knob : Knob.values()) {
			screens.onAction(TYPE, knobId(knob) + "_less", (player, data) -> turnKnob(player, knob, -1));
			screens.onAction(TYPE, knobId(knob) + "_more", (player, data) -> turnKnob(player, knob, 1));
		}
		screens.onAction(TYPE, DRIFT, (player, data) -> cycleDrift(player));
		screens.onAction(TYPE, SOUND, (player, data) -> showBrowser(player, -1));
		for (int l = 0; l < Song.MAX_LAYERS; l++) {
			int layer = l;
			screens.onAction(TYPE, layerId(l), (player, data) -> showBrowser(player, layer));
			screens.onAction(TYPE, layerId(l) + "_x", (player, data) -> removeLayer(player, layer));
		}
		screens.onAction(TYPE, TRACK_CLEAR, (player, data) -> clearTrack(player));
		screens.onAction(TYPE, NOTE_DONE, (player, data) -> editNote(player, -1));
		screens.onAction(TYPE, NOTE_RESET, (player, data) -> resetNote(player));
		screens.onAction(TYPE, LEAVE, (player, data) -> close(player));
		screens.onAction(TYPE, SIGN, (player, data) -> showForm(player, true));
		screens.onAction(TYPE, BACK, (player, data) -> showForm(player, false));
		screens.onAction(TYPE, TITLE, ComposeScreen::onTitle);
		screens.onAction(TYPE, CONFIRM, (player, data) -> sign(player));
		screens.onAction(TYPE, SEARCH, ComposeScreen::onSearch);
		for (SoundCatalog.Category category : SoundCatalog.Category.values()) {
			screens.onAction(TYPE, categoryId(category), (player, data) -> chooseCategory(player, category));
		}
		for (int r = 0; r < RESULT_ROWS; r++) {
			int row = r;
			screens.onAction(TYPE, resultId(r), (player, data) -> chooseSound(player, row));
			screens.onAction(TYPE, hearId(r), (player, data) -> hear(player, row));
		}
		screens.onAction(TYPE, RES_PREV, (player, data) -> turnResults(player, -1));
		screens.onAction(TYPE, RES_NEXT, (player, data) -> turnResults(player, 1));
		screens.onAction(TYPE, BROWSE_CANCEL, (player, data) -> hideBrowser(player));
		screens.onAction(TYPE, BROWSE_NONE, (player, data) -> chooseNone(player));
		screens.onClose(TYPE, player -> sessions.remove(player.getUUID()));
	}

	public static void forget(UUID player) {
		sessions.remove(player);
	}

	public static void forgetAll() {
		sessions.clear();
	}

	// --- Opening ---

	public static void open(ServerPlayer player, ServerLevel level, BlockPos pos, MixingDeskBlockEntity desk) {
		ServerPlayer composer = composerAt(level, pos);
		if (composer != null && composer != player) {
			player.sendOverlayMessage(Component.translatableWithFallback("cobble-band-justfatlard.desk.busy",
				"%s is composing at this desk.", composer.getDisplayName()));
			return;
		}
		Song song = desk.song();
		// Heard over nothing: the previews go to the composer alone (playShapedTo), which the hush lets through
		ScreenBuilder screen = new ScreenBuilder(TYPE).size(WIDTH, HEIGHT).title("Mixing Desk").hushOtherSounds();
		Session session = new Session(level, pos.immutable(), screen.screenId());
		for (int t = 0; t < Song.MAX_TRACKS; t++) {
			if (song.tracks[t] != null) {
				session.track = t;
				break;
			}
		}
		screen.panel("frame", 0, 0, WIDTH, HEIGHT, Map.of());
		left(screen, song, session);
		screen.component(middle(song, session));
		screen.component(knobs(song, session));
		screen.component(form(player));
		screen.component(browser());

		sessions.put(player.getUUID(), session);
		PandoricalApi.screens().open(player, screen.build());
		// The knob panel and page buttons as the song has them: built blank, filled by the same
		// updates every later change sends
		List<ComponentUpdate> updates = new ArrayList<>(knobUpdates(song, session));
		updates.addAll(gridUpdates(song, session));
		send(player, session, updates);
		if (song.tracks[session.track] == null) showBrowser(player, -1);
	}

	private static void left(ScreenBuilder screen, Song song, Session session) {
		screen.component(text("tracks_label", LEFT_X, TOP + 2, Component.translatableWithFallback("cobble-band-justfatlard.screen.tracks", "Tracks")));
		for (int t = 0; t < Song.MAX_TRACKS; t++) {
			screen.component(new ComponentBuilder(trackId(t), ComponentType.BUTTON).bounds(LEFT_X, 16 + t * 18, LEFT_W, 16)
				.props(trackProps(song, session, t)));
		}
		screen.component(new ComponentBuilder(TEMPO, ComponentType.BUTTON).bounds(LEFT_X, 166, LEFT_W, 16).props(tempoProps(song)));
		screen.component(new ComponentBuilder(RANGE, ComponentType.BUTTON).bounds(LEFT_X, 186, LEFT_W, 16).props(rangeProps(song)));
		screen.component(new ComponentBuilder(PLAY, ComponentType.BUTTON).bounds(LEFT_X, 212, LEFT_W, 20).props(playProps(session)));
	}

	private static ComponentBuilder middle(Song song, Session session) {
		ComponentBuilder middle = group(MIDDLE, MID_X, MID_W, true);
		int columns = columns(song);
		int cell = cellSize(song);
		int gridLeft = (MID_W - cell * columns) / 2;
		middle.child(new ComponentBuilder(PAGE_PREV, ComponentType.BUTTON).bounds(gridLeft, -2, 14, 13).prop(ComponentType.PROP_LABEL, "<"));
		middle.child(new ComponentBuilder(PAGE_TEXT, ComponentType.TEXT).bounds(gridLeft + 16, 1, cell * columns - 32, 10)
			.prop(ComponentType.PROP_ALIGN, "center").prop(ComponentType.PROP_COLOR, TEXT_COLOR).prop(ComponentType.PROP_TEXT, pageText(song, session)));
		middle.child(new ComponentBuilder(PAGE_NEXT, ComponentType.BUTTON).bounds(gridLeft + cell * columns - 14, -2, 14, 13).prop(ComponentType.PROP_LABEL, ">"));
		middle.child(new ComponentBuilder(GRID, ComponentType.PIXEL_CANVAS)
			.bounds(0, GRID_Y - TOP, MID_W, GRID_H)
			.prop(ComponentType.PROP_CANVAS_COLUMNS, String.valueOf(columns))
			.prop(ComponentType.PROP_CANVAS_ROWS, String.valueOf(Song.ROWS))
			.prop(ComponentType.PROP_CANVAS_PALETTE, palette(session.track))
			.prop(ComponentType.PROP_CANVAS_PIXELS, PixelCanvas.encode(cells(song, session)))
			.prop(ComponentType.PROP_CANVAS_INK, String.valueOf(ink(song, session)))
			.prop(ComponentType.PROP_CANVAS_STROKE, strokeAlong(session))
			.prop(ComponentType.PROP_CANVAS_BRUSH, "1")
			.prop(ComponentType.PROP_CANVAS_ACK, "0"));
		// Faint lines over the grid: one at every beat, brighter at each bar, and a band along the
		// track's own pitch. Panels take no clicks, so the grid under them still draws.
		int top = GRID_Y - TOP + (GRID_H - cell * Song.ROWS) / 2;
		for (int c = 4; c < columns; c += 4) {
			middle.child(new ComponentBuilder("beat_" + c, ComponentType.PANEL).bounds(gridLeft + c * cell, top, 1, cell * Song.ROWS)
				.prop(ComponentType.PROP_BACKGROUND, c % Song.STEPS_PER_BAR == 0 ? "#60FFFFFF" : "#28FFFFFF")
				.prop(ComponentType.PROP_BORDER, "none"));
		}
		for (int row : new int[] {0, Song.MIDDLE_ROW, Song.ROWS - 1}) {
			middle.child(new ComponentBuilder("row_band_" + row, ComponentType.PANEL).bounds(gridLeft, top + row * cell, cell * columns, cell)
				.prop(ComponentType.PROP_BACKGROUND, row == Song.MIDDLE_ROW ? "#1EFFFFFF" : "#10FFFFFF")
				.prop(ComponentType.PROP_BORDER, "none"));
		}
		middle.child(new ComponentBuilder(PLAYHEAD, ComponentType.PANEL).bounds(gridLeft, top, cell, cell * Song.ROWS)
			.prop(ComponentType.PROP_BACKGROUND, "#50FFFFFF")
			.prop(ComponentType.PROP_BORDER, "none")
			.prop(ComponentType.PROP_VISIBLE, "false"));
		int below = GRID_Y - TOP + GRID_H + 4;
		middle.child(new ComponentBuilder(DRAW, ComponentType.BUTTON).bounds(0, below, 50, 16).props(penProps(session, false)));
		middle.child(new ComponentBuilder(ERASE, ComponentType.BUTTON).bounds(54, below, 50, 16).props(penProps(session, true)));
		middle.child(new ComponentBuilder("hint", ComponentType.TEXT).pos(110, below)
			.prop(ComponentType.PROP_TEXT, Component.translatableWithFallback("cobble-band-justfatlard.screen.hint",
				"Drag across to draw a note as long as you like. Click a note to take it away, right-click it for knobs of its own.").getString())
			.prop(ComponentType.PROP_COLOR, "#FF606060")
			.prop(ComponentType.PROP_WRAP_WIDTH, String.valueOf(MID_W - 110)));
		return middle;
	}

	/** The selected track's sound and knobs, or one note's own; every row built at open and shown or hidden. */
	private static ComponentBuilder knobs(Song song, Session session) {
		ComponentBuilder knobs = group(KNOBS, RIGHT_X, RIGHT_W, true);
		knobs.child(new ComponentBuilder(KNOB_TITLE, ComponentType.TEXT).pos(0, 2).prop(ComponentType.PROP_COLOR, TEXT_COLOR).prop(ComponentType.PROP_TEXT, ""));
		knobs.child(new ComponentBuilder(SOUND, ComponentType.BUTTON).bounds(0, 12, RIGHT_W, 14));
		Knob[] all = Knob.values();
		for (int i = 0; i < all.length; i++) {
			Knob knob = all[i];
			int y = KNOBS_Y + i * ROW_STEP;
			String id = knobId(knob);
			knobs.child(new ComponentBuilder(id + "_label", ComponentType.TEXT).pos(0, y + 3)
				.prop(ComponentType.PROP_TEXT, knob.label).prop(ComponentType.PROP_COLOR, TEXT_COLOR));
			knobs.child(new ComponentBuilder(id + "_less", ComponentType.BUTTON).bounds(42, y, 13, 13).prop(ComponentType.PROP_LABEL, "-")
				.prop(ComponentType.PROP_TOOLTIP, knob.tip()));
			knobs.child(new ComponentBuilder(id + "_value", ComponentType.TEXT).bounds(56, y + 3, 52, 10)
				.prop(ComponentType.PROP_ALIGN, "center").prop(ComponentType.PROP_COLOR, TEXT_COLOR).prop(ComponentType.PROP_TEXT, ""));
			knobs.child(new ComponentBuilder(id + "_more", ComponentType.BUTTON).bounds(110, y, 13, 13).prop(ComponentType.PROP_LABEL, "+")
				.prop(ComponentType.PROP_TOOLTIP, knob.tip()));
		}
		int y = KNOBS_Y + all.length * ROW_STEP;
		knobs.child(new ComponentBuilder(DRIFT, ComponentType.BUTTON).bounds(0, y, RIGHT_W, 14)
			.prop(ComponentType.PROP_TOOLTIP, Component.translatableWithFallback("cobble-band-justfatlard.screen.drift.tip",
				"How the sound moves while it plays").getString()));
		for (int l = 0; l < Song.MAX_LAYERS; l++) {
			int ly = y + 16 + l * 15;
			knobs.child(new ComponentBuilder(layerId(l), ComponentType.BUTTON).bounds(0, ly, RIGHT_W - 16, 14)
				.prop(ComponentType.PROP_TOOLTIP, Component.translatableWithFallback("cobble-band-justfatlard.screen.layer.tip",
					"Another sound played with this one, as one voice").getString()));
			knobs.child(new ComponentBuilder(layerId(l) + "_x", ComponentType.BUTTON).bounds(RIGHT_W - 14, ly, 14, 14)
				.prop(ComponentType.PROP_LABEL, "x")
				.prop(ComponentType.PROP_TOOLTIP, Component.translatableWithFallback("cobble-band-justfatlard.screen.layer.remove", "Take this layer off").getString()));
		}
		int actions = y + 16 + Song.MAX_LAYERS * 15 + 2;
		knobs.child(new ComponentBuilder(TRACK_CLEAR, ComponentType.BUTTON).bounds(0, actions, RIGHT_W, 14));
		knobs.child(new ComponentBuilder(NOTE_DONE, ComponentType.BUTTON).bounds(0, actions, 60, 14)
			.prop(ComponentType.PROP_LABEL, Component.translatableWithFallback("cobble-band-justfatlard.screen.note.done", "Done").getString())
			.prop(ComponentType.PROP_TOOLTIP, Component.translatableWithFallback("cobble-band-justfatlard.screen.note.done.tip",
				"Back to the track's knobs").getString()));
		knobs.child(new ComponentBuilder(NOTE_RESET, ComponentType.BUTTON).bounds(64, actions, 60, 14)
			.prop(ComponentType.PROP_LABEL, Component.translatableWithFallback("cobble-band-justfatlard.screen.note.reset", "Reset").getString())
			.prop(ComponentType.PROP_TOOLTIP, Component.translatableWithFallback("cobble-band-justfatlard.screen.note.reset.tip",
				"Play this note with the track's knobs again").getString()));
		knobs.child(new ComponentBuilder(LEAVE, ComponentType.BUTTON).bounds(0, HEIGHT - TOP - 22, 60, 18)
			.prop(ComponentType.PROP_LABEL, Component.translatableWithFallback("cobble-band-justfatlard.screen.leave", "Leave").getString())
			.prop(ComponentType.PROP_TOOLTIP, Component.translatableWithFallback("cobble-band-justfatlard.screen.leave.tip",
				"Leave the disc on the desk to come back to").getString()));
		knobs.child(new ComponentBuilder(SIGN, ComponentType.BUTTON).bounds(64, HEIGHT - TOP - 22, 60, 18)
			.prop(ComponentType.PROP_LABEL, Component.translatableWithFallback("cobble-band-justfatlard.screen.sign", "Sign").getString())
			.prop(ComponentType.PROP_TOOLTIP, Component.translatableWithFallback("cobble-band-justfatlard.screen.sign.tip",
				"Name it, sign it, and take the disc off the desk").getString()));
		return knobs;
	}

	private static ComponentBuilder form(ServerPlayer player) {
		ComponentBuilder form = group(FORM, RIGHT_X, RIGHT_W, false);
		form.child(text("title_label", 0, 2, Component.translatableWithFallback("cobble-band-justfatlard.screen.title", "Title")));
		form.child(new ComponentBuilder(TITLE, ComponentType.TEXT_INPUT).bounds(0, 14, RIGHT_W, 18)
			.prop(ComponentType.PROP_MAX_LENGTH, String.valueOf(MAX_TITLE))
			.prop(ComponentType.PROP_PLACEHOLDER, Component.translatableWithFallback("cobble-band-justfatlard.screen.title.placeholder",
				"Name your song").getString()));
		form.child(text("signature", 0, 40, Component.translatableWithFallback("cobble-band-justfatlard.screen.signature",
			"Signed by %s", player.getName().getString())));
		form.child(new ComponentBuilder(ERROR, ComponentType.TEXT).pos(0, 58)
			.prop(ComponentType.PROP_TEXT, "")
			.prop(ComponentType.PROP_COLOR, ERROR_COLOR)
			.prop(ComponentType.PROP_WRAP_WIDTH, String.valueOf(RIGHT_W)));
		form.child(new ComponentBuilder(BACK, ComponentType.BUTTON).bounds(0, HEIGHT - TOP - 22, 60, 18)
			.prop(ComponentType.PROP_LABEL, Component.translatableWithFallback("cobble-band-justfatlard.screen.back", "Back").getString()));
		form.child(new ComponentBuilder(CONFIRM, ComponentType.BUTTON).bounds(64, HEIGHT - TOP - 22, 60, 18)
			.prop(ComponentType.PROP_LABEL, Component.translatableWithFallback("cobble-band-justfatlard.screen.sign", "Sign").getString()));
		return form;
	}

	/** Every sound in the game: a search, the groups, and a page of them at a time, each to hear or choose. */
	private static ComponentBuilder browser() {
		ComponentBuilder browser = group(BROWSER, MID_X, BROWSE_W, false);
		browser.child(new ComponentBuilder(BROWSE_TITLE, ComponentType.TEXT).pos(0, 2).prop(ComponentType.PROP_COLOR, TEXT_COLOR).prop(ComponentType.PROP_TEXT, ""));
		browser.child(new ComponentBuilder(SEARCH, ComponentType.TEXT_INPUT).bounds(0, 13, 220, 16)
			.prop(ComponentType.PROP_MAX_LENGTH, "40")
			.prop(ComponentType.PROP_PLACEHOLDER, Component.translatableWithFallback("cobble-band-justfatlard.browse.search",
				"Search: bell, zombie, chime...").getString()));
		browser.child(new ComponentBuilder(BROWSE_NONE, ComponentType.BUTTON).bounds(BROWSE_W - 70, 13, 70, 16));
		SoundCatalog.Category[] categories = SoundCatalog.Category.values();
		for (int i = 0; i < categories.length; i++) {
			browser.child(new ComponentBuilder(categoryId(categories[i]), ComponentType.BUTTON).bounds(i * 44, 32, 42, 14)
				.prop(ComponentType.PROP_LABEL, categories[i].label));
		}
		for (int r = 0; r < RESULT_ROWS; r++) {
			int y = 50 + r * 14;
			browser.child(new ComponentBuilder(hearId(r), ComponentType.BUTTON).bounds(0, y, 14, 13).prop(ComponentType.PROP_LABEL, "▶")
				.prop(ComponentType.PROP_TOOLTIP, Component.translatableWithFallback("cobble-band-justfatlard.browse.hear", "Hear it").getString()));
			browser.child(new ComponentBuilder(resultId(r), ComponentType.BUTTON).bounds(16, y, BROWSE_W - 16, 13));
		}
		int bottom = HEIGHT - TOP - 22;
		browser.child(new ComponentBuilder(RES_PREV, ComponentType.BUTTON).bounds(0, bottom + 2, 14, 14).prop(ComponentType.PROP_LABEL, "<"));
		browser.child(new ComponentBuilder(RES_TEXT, ComponentType.TEXT).bounds(16, bottom + 5, 120, 10)
			.prop(ComponentType.PROP_ALIGN, "center").prop(ComponentType.PROP_COLOR, TEXT_COLOR).prop(ComponentType.PROP_TEXT, ""));
		browser.child(new ComponentBuilder(RES_NEXT, ComponentType.BUTTON).bounds(138, bottom + 2, 14, 14).prop(ComponentType.PROP_LABEL, ">"));
		browser.child(new ComponentBuilder(BROWSE_CANCEL, ComponentType.BUTTON).bounds(BROWSE_W - 60, bottom, 60, 18)
			.prop(ComponentType.PROP_LABEL, Component.translatableWithFallback("cobble-band-justfatlard.screen.back", "Back").getString()));
		return browser;
	}

	private static ComponentBuilder group(String id, int x, int width, boolean visible) {
		return new ComponentBuilder(id, ComponentType.PANEL).bounds(x, TOP, width, HEIGHT - TOP * 2)
			.prop(ComponentType.PROP_BACKGROUND, "#00000000")
			.prop(ComponentType.PROP_BORDER, "none")
			.prop(ComponentType.PROP_VISIBLE, String.valueOf(visible));
	}

	private static ComponentBuilder text(String id, int x, int y, Component text) {
		return new ComponentBuilder(id, ComponentType.TEXT).pos(x, y)
			.prop(ComponentType.PROP_TEXT, text.getString())
			.prop(ComponentType.PROP_COLOR, TEXT_COLOR);
	}

	// --- Ids and looks ---

	private static String trackId(int track) {
		return "track_" + track;
	}

	private static String knobId(Knob knob) {
		return "k_" + knob.id();
	}

	private static String layerId(int layer) {
		return "layer_" + layer;
	}

	private static String categoryId(SoundCatalog.Category category) {
		return "cat_" + category.id();
	}

	private static String resultId(int row) {
		return "result_" + row;
	}

	private static String hearId(int row) {
		return "hear_" + row;
	}

	private static int columns(Song song) {
		return Math.min(MAX_COLUMNS, song.steps());
	}

	private static int pages(Song song) {
		return song.steps() / columns(song);
	}

	private static int cellSize(Song song) {
		return Math.max(1, Math.min(MID_W / columns(song), GRID_H / Song.ROWS));
	}

	/** Empty, then a note's first step, with its track's knobs and its own, then the steps it is held over, dimmer. */
	private static String palette(int track) {
		return String.join(",", EMPTY_CELL, TRACK_COLORS[track], OWN_COLORS[track], held(TRACK_COLORS[track]), held(OWN_COLORS[track]));
	}

	/** A colour two thirds of the way from the empty cell's to this one. */
	private static String held(String color) {
		int to = (int) Long.parseLong(color.substring(1), 16);
		int from = (int) Long.parseLong(EMPTY_CELL.substring(1), 16);
		int mixed = 0xFF000000;
		for (int shift = 0; shift < 24; shift += 8) {
			int a = (from >> shift) & 0xFF;
			int b = (to >> shift) & 0xFF;
			mixed |= (a + (b - a) * 2 / 3) << shift;
		}
		return String.format("#%08X", mixed);
	}

	private static int ink(Song song, Session session) {
		if (song.tracks[session.track] == null) return -1;
		return session.erasing ? 0 : 1;
	}

	/** Drawing keeps to a row, a note being one pitch; erasing goes where the hand does. */
	private static String strokeAlong(Session session) {
		return session.erasing ? ComponentType.CANVAS_STROKE_FREE : ComponentType.CANVAS_STROKE_ROW;
	}

	/** The page of the selected track's notes the grid shows, in {@link #palette}'s colours. */
	private static byte[] cells(Song song, Session session) {
		int columns = columns(song);
		byte[] cells = new byte[columns * Song.ROWS];
		Song.Track track = song.tracks[session.track];
		if (track == null) return cells;
		int first = session.page * columns;
		int last = first + columns;
		for (var note : track.notes.headMap(Song.Track.key(last, 0)).entrySet()) {
			int start = Song.Track.stepOf(note.getKey());
			int row = Song.Track.rowOf(note.getKey());
			boolean own = note.getValue().own() != null;
			for (int step = Math.max(start, first); step < Math.min(start + note.getValue().steps(), last); step++) {
				cells[step - first + row * columns] = (byte) (step == start ? (own ? 2 : 1) : (own ? 4 : 3));
			}
		}
		return cells;
	}

	private static String pageText(Song song, Session session) {
		int barsPerPage = columns(song) / Song.STEPS_PER_BAR;
		int firstBar = session.page * barsPerPage + 1;
		String bars = barsPerPage == 1 ? "Bar " + firstBar : "Bars " + firstBar + "-" + (firstBar + barsPerPage - 1);
		return bars + " of " + song.length.bars;
	}

	private static Map<String, String> trackProps(Song song, Session session, int t) {
		Song.Track track = song.tracks[t];
		String label = track == null ? "+ Track" : SoundCatalog.shortName(track.sound, 10);
		String tip = track == null
			? Component.translatableWithFallback("cobble-band-justfatlard.screen.track.empty", "Track %s: choose a sound for it", t + 1).getString()
			: Component.translatableWithFallback("cobble-band-justfatlard.screen.track.tip", "Track %s: %s, %s notes",
				t + 1, SoundCatalog.name(track.sound), track.notes.size()).getString();
		return Map.of(
			ComponentType.PROP_LABEL, label,
			ComponentType.PROP_TOOLTIP, tip,
			ComponentType.PROP_STYLE, session.track == t ? "pressed" : "default",
			ComponentType.PROP_COLOR, TRACK_COLORS[t]);
	}

	private static Map<String, String> tempoProps(Song song) {
		return Map.of(ComponentType.PROP_LABEL, song.tempo.label,
			ComponentType.PROP_TOOLTIP, Component.translatableWithFallback("cobble-band-justfatlard.screen.tempo.tip",
				"Tempo: %s beats a minute, %s ticks a step. Click for the next.", song.tempo.bpm(), song.tempo.ticks).getString());
	}

	private static Map<String, String> rangeProps(Song song) {
		return Map.of(ComponentType.PROP_LABEL, "Heard " + song.range + "m",
			ComponentType.PROP_TOOLTIP, Component.translatableWithFallback("cobble-band-justfatlard.screen.range.tip",
				"How far from the jukebox the song can be heard: %s blocks. Click for the next.", song.range).getString());
	}

	private static Map<String, String> playProps(Session session) {
		return Map.of(ComponentType.PROP_LABEL, session.playing ? "■ Stop" : "▶ Play",
			ComponentType.PROP_TOOLTIP, Component.translatableWithFallback("cobble-band-justfatlard.screen.play.tip",
				"Hear the song from the start; only you hear it").getString());
	}

	private static Map<String, String> penProps(Session session, boolean erase) {
		return Map.of(ComponentType.PROP_LABEL, erase ? "Erase" : "Draw",
			ComponentType.PROP_STYLE, session.erasing == erase ? "pressed" : "default");
	}

	/** The knob panel as it should be: the track's, or the note's own. */
	private static List<ComponentUpdate> knobUpdates(Song song, Session session) {
		List<ComponentUpdate> updates = new ArrayList<>();
		Song.Track track = song.tracks[session.track];
		boolean has = track != null;
		boolean noteMode = has && session.note >= 0 && track.notes.containsKey(session.note);
		if (!noteMode) session.note = -1;
		String title;
		if (!has) title = "Track " + (session.track + 1) + ": empty";
		else if (noteMode) {
			int step = Song.Track.stepOf(session.note) + 1;
			int semis = Song.semitones(Song.Track.rowOf(session.note));
			title = "Note at step " + step + ", " + (semis > 0 ? "+" : "") + semis;
		} else title = "Track " + (session.track + 1);
		updates.add(new ComponentUpdateBuilder(KNOB_TITLE).prop(ComponentType.PROP_TEXT, title).build());
		updates.add(new ComponentUpdateBuilder(SOUND)
			.prop(ComponentType.PROP_LABEL, has ? SoundCatalog.shortName(track.sound, 20) : "Choose a sound")
			.prop(ComponentType.PROP_TOOLTIP, has ? track.sound + ": click to choose another" : "Choose this track's sound")
			.prop(ComponentType.PROP_VISIBLE, String.valueOf(!noteMode))
			.build());
		Song.Knobs knobs = has ? (noteMode ? track.knobsAt(session.note) : track.knobs) : new Song.Knobs();
		for (Knob knob : Knob.values()) {
			boolean shown = has && (!noteMode || knob.perNote());
			String id = knobId(knob);
			for (String part : new String[] {"_label", "_less", "_value", "_more"}) {
				ComponentUpdateBuilder update = new ComponentUpdateBuilder(id + part).prop(ComponentType.PROP_VISIBLE, String.valueOf(shown));
				if (part.equals("_value") && has) update.prop(ComponentType.PROP_TEXT, knob.format(knob.get(track, knobs)));
				updates.add(update.build());
			}
		}
		updates.add(new ComponentUpdateBuilder(DRIFT).prop(ComponentType.PROP_VISIBLE, String.valueOf(has))
			.prop(ComponentType.PROP_LABEL, "Motion: " + knobs.drift.label).build());
		for (int l = 0; l < Song.MAX_LAYERS; l++) {
			boolean exists = has && l < track.layers.size();
			boolean offered = has && !noteMode && l <= track.layers.size();
			updates.add(new ComponentUpdateBuilder(layerId(l)).prop(ComponentType.PROP_VISIBLE, String.valueOf(offered))
				.prop(ComponentType.PROP_LABEL, exists ? "+ " + SoundCatalog.shortName(track.layers.get(l).sound(), 16) : "+ Layer a sound").build());
			updates.add(new ComponentUpdateBuilder(layerId(l) + "_x").prop(ComponentType.PROP_VISIBLE, String.valueOf(exists && !noteMode)).build());
		}
		updates.add(new ComponentUpdateBuilder(TRACK_CLEAR).prop(ComponentType.PROP_VISIBLE, String.valueOf(has && !noteMode))
			.prop(ComponentType.PROP_LABEL, session.confirmClear ? "Click again to remove" : "Remove track").build());
		updates.add(new ComponentUpdateBuilder(NOTE_DONE).prop(ComponentType.PROP_VISIBLE, String.valueOf(noteMode)).build());
		updates.add(new ComponentUpdateBuilder(NOTE_RESET).prop(ComponentType.PROP_VISIBLE, String.valueOf(noteMode)).build());
		return updates;
	}

	/** The grid for the selected track and page: its notes, colours, ink and page. */
	private static List<ComponentUpdate> gridUpdates(Song song, Session session) {
		List<ComponentUpdate> updates = new ArrayList<>();
		updates.add(new ComponentUpdateBuilder(GRID)
			.prop(ComponentType.PROP_CANVAS_PALETTE, palette(session.track))
			.prop(ComponentType.PROP_CANVAS_PIXELS, PixelCanvas.encode(cells(song, session)))
			.prop(ComponentType.PROP_CANVAS_INK, String.valueOf(ink(song, session))).build());
		updates.add(new ComponentUpdateBuilder(PAGE_TEXT).prop(ComponentType.PROP_TEXT, pageText(song, session)).build());
		updates.add(new ComponentUpdateBuilder(PAGE_PREV).prop(ComponentType.PROP_ENABLED, String.valueOf(session.page > 0)).build());
		updates.add(new ComponentUpdateBuilder(PAGE_NEXT).prop(ComponentType.PROP_ENABLED, String.valueOf(session.page < pages(song) - 1)).build());
		return updates;
	}

	private static List<ComponentUpdate> trackUpdates(Song song, Session session) {
		List<ComponentUpdate> updates = new ArrayList<>();
		for (int t = 0; t < Song.MAX_TRACKS; t++) updates.add(new ComponentUpdateBuilder(trackId(t)).props(trackProps(song, session, t)).build());
		return updates;
	}

	// --- Answering ---

	/** The player's session, while its desk is still there with a disc on it and within reach; closed otherwise. */
	private static Session session(ServerPlayer player) {
		Session session = sessions.get(player.getUUID());
		if (session == null) return null;
		if (player.level() == session.level && desk(session) != null
			&& player.distanceToSqr(Vec3.atCenterOf(session.desk)) <= REACH * REACH) {
			return session;
		}
		close(player);
		return null;
	}

	private static MixingDeskBlockEntity desk(Session session) {
		if (!session.level.hasChunkAt(session.desk)) return null;
		return session.level.getBlockEntity(session.desk) instanceof MixingDeskBlockEntity desk && desk.hasDisc() ? desk : null;
	}

	private static void send(ServerPlayer player, Session session, List<ComponentUpdate> updates) {
		PandoricalApi.screens().update(player, session.screenId, updates);
	}

	private static void onGrid(ServerPlayer player, Map<String, String> data) {
		Session session = session(player);
		if (session == null) return;
		MixingDeskBlockEntity desk = desk(session);
		Song song = desk.song();
		Song.Track track = song.tracks[session.track];
		int columns = columns(song);
		int first = session.page * columns;

		if (data.containsKey(PixelCanvas.ACTION_PICK)) {
			int[] at = parsePair(data.get(PixelCanvas.ACTION_AT));
			if (track == null || at == null || !onPage(at[0], at[1], columns)) return;
			int key = track.noteOver(first + at[0], at[1]);
			if (key >= 0) editNote(player, key);
			return;
		}

		PixelCanvas.Stroke stroke = PixelCanvas.Stroke.fromAction(data);
		if (stroke == null) return;
		int[] anchors = stroke.anchors();
		boolean honest = track != null && (stroke.ink() == 0 || stroke.ink() == 1) && stroke.brush() == 1 && anchors.length >= 2;
		for (int a = 0; honest && a + 1 < anchors.length; a += 2) honest = onPage(anchors[a], anchors[a + 1], columns);
		int heard = -1;
		boolean full = false;
		if (honest && stroke.ink() == 0) {
			for (int a = 0; a + 1 < anchors.length; a += 2) {
				int key = track.noteOver(first + anchors[a], anchors[a + 1]);
				if (key >= 0) remove(track, session, key);
			}
			desk.setChanged();
		} else if (honest) {
			Stroke drawing = session.stroke;
			if (stroke.begins() || drawing == null || !drawing.continues(session)) {
				int step = first + anchors[0];
				int row = anchors[1];
				int over = track.noteOver(step, row);
				if (over >= 0) remove(track, session, over);
				full = over < 0 && song.noteCount() >= Song.MAX_NOTES;
				drawing = new Stroke(session, row, step, over < 0 && !full);
				session.stroke = drawing;
			}
			if (drawing.draws) {
				boolean fresh = drawing.drawn < 0;
				hold(track, drawing, first + anchors[anchors.length - 2], first, first + columns - 1);
				if (fresh) heard = drawing.drawn;
			}
			desk.setChanged();
		}
		// What the client painted is only where the hand went: the grid as the song now has it
		ComponentUpdateBuilder grid = new ComponentUpdateBuilder(GRID).prop(ComponentType.PROP_CANVAS_ACK, String.valueOf(stroke.seq()))
			.prop(ComponentType.PROP_CANVAS_PIXELS, PixelCanvas.encode(cells(song, session)));
		List<ComponentUpdate> updates = new ArrayList<>();
		updates.add(grid.build());
		if (honest) {
			updates.add(new ComponentUpdateBuilder(trackId(session.track)).props(trackProps(song, session, session.track)).build());
			if (session.note < 0) updates.addAll(knobUpdates(song, session));
		}
		send(player, session, updates);
		// Hear each note as it goes down, so drawing is playing
		if (heard >= 0 && !session.playing) play(player, session, track.sound(heard, song.tempo), song.range);
		if (full) {
			player.sendOverlayMessage(Component.translatableWithFallback("cobble-band-justfatlard.screen.full",
				"A song holds %s notes at most.", Song.MAX_NOTES));
		}
	}

	private static boolean onPage(int column, int row, int columns) {
		return column >= 0 && column < columns && row >= 0 && row < Song.ROWS;
	}

	private static void remove(Song.Track track, Session session, int key) {
		track.notes.remove(key);
		if (key == session.note) session.note = -1;
	}

	/**
	 * The stroke's note, drawn again from where it began to where the hand is now, either way along
	 * its row: within the page, and short of the notes before and after it there.
	 */
	private static void hold(Song.Track track, Stroke drawing, int hand, int pageFirst, int pageLast) {
		if (drawing.drawn >= 0) track.notes.remove(drawing.drawn);
		int lo = pageFirst;
		for (int step = drawing.from - 1; step >= 0; step--) {
			Song.Note before = track.notes.get(Song.Track.key(step, drawing.row));
			if (before != null) {
				lo = Math.max(lo, step + before.steps());
				break;
			}
		}
		int hi = pageLast;
		for (int step = drawing.from + 1; step <= pageLast; step++) {
			if (track.notes.containsKey(Song.Track.key(step, drawing.row))) {
				hi = step - 1;
				break;
			}
		}
		int from = Math.max(lo, Math.min(drawing.from, hand));
		int to = Math.min(hi, Math.max(drawing.from, hand));
		drawing.drawn = Song.Track.key(from, drawing.row);
		track.notes.put(drawing.drawn, new Song.Note(to - from + 1, null));
	}

	private static int[] parsePair(String text) {
		if (text == null) return null;
		int comma = text.indexOf(',');
		if (comma < 0) return null;
		try {
			return new int[] {Integer.parseInt(text.substring(0, comma).trim()), Integer.parseInt(text.substring(comma + 1).trim())};
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static void selectTrack(ServerPlayer player, int track) {
		Session session = session(player);
		if (session == null || session.mode == Mode.BROWSE) return;
		Song song = desk(session).song();
		session.track = track;
		session.note = -1;
		session.confirmClear = false;
		List<ComponentUpdate> updates = new ArrayList<>(trackUpdates(song, session));
		updates.addAll(gridUpdates(song, session));
		updates.addAll(knobUpdates(song, session));
		send(player, session, updates);
		if (song.tracks[track] == null) showBrowser(player, -1);
	}

	private static void turnPage(ServerPlayer player, int by) {
		Session session = session(player);
		if (session == null) return;
		Song song = desk(session).song();
		int page = Math.clamp(session.page + by, 0, pages(song) - 1);
		if (page == session.page) return;
		session.page = page;
		send(player, session, gridUpdates(song, session));
	}

	private static void setErasing(ServerPlayer player, boolean erasing) {
		Session session = session(player);
		if (session == null) return;
		Song song = desk(session).song();
		session.erasing = erasing;
		send(player, session, List.of(
			new ComponentUpdateBuilder(GRID).prop(ComponentType.PROP_CANVAS_INK, String.valueOf(ink(song, session)))
				.prop(ComponentType.PROP_CANVAS_STROKE, strokeAlong(session)).build(),
			new ComponentUpdateBuilder(DRAW).props(penProps(session, false)).build(),
			new ComponentUpdateBuilder(ERASE).props(penProps(session, true)).build()));
	}

	private static void cycleTempo(ServerPlayer player) {
		Session session = session(player);
		if (session == null) return;
		MixingDeskBlockEntity desk = desk(session);
		desk.song().tempo = desk.song().tempo.next();
		desk.setChanged();
		send(player, session, List.of(new ComponentUpdateBuilder(TEMPO).props(tempoProps(desk.song())).build()));
	}

	private static void cycleRange(ServerPlayer player) {
		Session session = session(player);
		if (session == null) return;
		MixingDeskBlockEntity desk = desk(session);
		Song song = desk.song();
		int next = Song.RANGES[0];
		for (int range : Song.RANGES) {
			if (range > song.range) {
				next = range;
				break;
			}
		}
		song.range = next;
		desk.setChanged();
		send(player, session, List.of(new ComponentUpdateBuilder(RANGE).props(rangeProps(song)).build()));
	}

	/** The knobs the panel is turning: the note's own, made from the track's on first turn, or the track's. */
	private static Song.Knobs turning(Song.Track track, Session session) {
		if (session.note < 0) return track.knobs;
		Song.Note note = track.notes.get(session.note);
		if (note.own() != null) return note.own();
		Song.Knobs own = track.knobs.copy();
		track.notes.put(session.note, note.withOwn(own));
		return own;
	}

	private static void turnKnob(ServerPlayer player, Knob knob, int direction) {
		Session session = session(player);
		if (session == null) return;
		MixingDeskBlockEntity desk = desk(session);
		Song song = desk.song();
		Song.Track track = song.tracks[session.track];
		if (track == null || (session.note >= 0 && !knob.perNote())) return;
		boolean madeOwn = session.note >= 0 && track.notes.get(session.note).own() == null;
		Song.Knobs knobs = turning(track, session);
		knob.set(track, knobs, knob.get(track, knobs) + direction * knob.step);
		desk.setChanged();
		List<ComponentUpdate> updates = new ArrayList<>(knobUpdates(song, session));
		if (madeOwn) updates.addAll(gridUpdates(song, session));
		send(player, session, updates);
		audition(player, session, song, track);
	}

	private static void cycleDrift(ServerPlayer player) {
		Session session = session(player);
		if (session == null) return;
		MixingDeskBlockEntity desk = desk(session);
		Song song = desk.song();
		Song.Track track = song.tracks[session.track];
		if (track == null) return;
		boolean madeOwn = session.note >= 0 && track.notes.get(session.note).own() == null;
		Song.Knobs knobs = turning(track, session);
		knobs.drift = knobs.drift.next();
		desk.setChanged();
		List<ComponentUpdate> updates = new ArrayList<>(knobUpdates(song, session));
		if (madeOwn) updates.addAll(gridUpdates(song, session));
		send(player, session, updates);
		audition(player, session, song, track);
	}

	/** Hear what the panel is set to: the note being edited, or the track at its own pitch. */
	private static void audition(ServerPlayer player, Session session, Song song, Song.Track track) {
		int key = session.note >= 0 ? session.note : Song.Track.key(0, Song.MIDDLE_ROW);
		if (!session.playing) play(player, session, track.sound(key, song.tempo), song.range);
	}

	private static void editNote(ServerPlayer player, int key) {
		Session session = session(player);
		if (session == null) return;
		Song song = desk(session).song();
		session.note = key;
		session.confirmClear = false;
		send(player, session, knobUpdates(song, session));
		Song.Track track = song.tracks[session.track];
		if (key >= 0 && track != null && !session.playing) play(player, session, track.sound(key, song.tempo), song.range);
	}

	private static void resetNote(ServerPlayer player) {
		Session session = session(player);
		if (session == null) return;
		MixingDeskBlockEntity desk = desk(session);
		Song song = desk.song();
		Song.Track track = song.tracks[session.track];
		if (track != null && session.note >= 0 && track.notes.containsKey(session.note)) {
			track.notes.put(session.note, track.notes.get(session.note).withOwn(null));
			desk.setChanged();
		}
		List<ComponentUpdate> updates = new ArrayList<>(knobUpdates(song, session));
		updates.addAll(gridUpdates(song, session));
		send(player, session, updates);
	}

	private static void removeLayer(ServerPlayer player, int layer) {
		Session session = session(player);
		if (session == null) return;
		MixingDeskBlockEntity desk = desk(session);
		Song.Track track = desk.song().tracks[session.track];
		if (track == null || layer >= track.layers.size()) return;
		track.layers.remove(layer);
		desk.setChanged();
		send(player, session, knobUpdates(desk.song(), session));
	}

	private static void clearTrack(ServerPlayer player) {
		Session session = session(player);
		if (session == null) return;
		MixingDeskBlockEntity desk = desk(session);
		Song song = desk.song();
		if (song.tracks[session.track] == null) return;
		if (!session.confirmClear) {
			session.confirmClear = true;
			send(player, session, knobUpdates(song, session));
			return;
		}
		session.confirmClear = false;
		song.tracks[session.track] = null;
		session.note = -1;
		desk.setChanged();
		List<ComponentUpdate> updates = new ArrayList<>(trackUpdates(song, session));
		updates.addAll(gridUpdates(song, session));
		updates.addAll(knobUpdates(song, session));
		send(player, session, updates);
	}

	// --- Preview ---

	private static void togglePlay(ServerPlayer player) {
		Session session = session(player);
		if (session == null) return;
		session.playing = !session.playing;
		session.previewTick = 0;
		List<ComponentUpdate> updates = new ArrayList<>();
		updates.add(new ComponentUpdateBuilder(PLAY).props(playProps(session)).build());
		if (!session.playing) updates.add(new ComponentUpdateBuilder(PLAYHEAD).prop(ComponentType.PROP_VISIBLE, "false").build());
		send(player, session, updates);
	}

	/** Every tick: each preview playing steps on, and its playhead with it, turning the page as it goes. */
	public static void tick(MinecraftServer server) {
		for (Map.Entry<UUID, Session> entry : new ArrayList<>(sessions.entrySet())) {
			Session session = entry.getValue();
			if (!session.playing) continue;
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			MixingDeskBlockEntity desk = desk(session);
			if (player == null || desk == null) {
				session.playing = false;
				continue;
			}
			Song song = desk.song();
			int tick = session.previewTick++;
			if (tick % song.tempo.ticks != 0) continue;
			int step = tick / song.tempo.ticks;
			if (step >= song.steps()) {
				togglePlay(player);
				continue;
			}
			Playback.playStep(song, step, sound -> play(player, session, sound, song.range));
			List<ComponentUpdate> updates = new ArrayList<>();
			int columns = columns(song);
			if (step / columns != session.page) {
				session.page = step / columns;
				updates.addAll(gridUpdates(song, session));
			}
			int cell = cellSize(song);
			int gridLeft = (MID_W - cell * columns) / 2;
			int top = GRID_Y - TOP + (GRID_H - cell * Song.ROWS) / 2;
			updates.add(new ComponentUpdateBuilder(PLAYHEAD).pos(gridLeft + (step % columns) * cell, top)
				.prop(ComponentType.PROP_VISIBLE, "true").build());
			send(player, session, updates);
		}
	}

	/** To the composer only, from the desk. */
	private static void play(ServerPlayer player, Session session, ShapedSound sound, int range) {
		PandoricalApi.playShapedTo(player, Vec3.atCenterOf(session.desk).add(0, 0.6, 0), sound, range);
	}

	// --- Choosing a sound ---

	private static void showBrowser(ServerPlayer player, int forWhat) {
		Session session = session(player);
		if (session == null) return;
		Song song = desk(session).song();
		Song.Track track = song.tracks[session.track];
		if (forWhat >= 0 && (track == null || forWhat > track.layers.size())) return;
		session.mode = Mode.BROWSE;
		session.browsingFor = forWhat;
		session.playing = false;
		session.results = SoundCatalog.find(session.query, session.category);
		session.resultPage = Math.min(session.resultPage, lastResultPage(session));
		String title = forWhat < 0
			? (track == null ? "Choose a sound for track " : "Change the sound of track ") + (session.track + 1)
			: "Layer a sound onto track " + (session.track + 1);
		List<ComponentUpdate> updates = new ArrayList<>();
		updates.add(new ComponentUpdateBuilder(MIDDLE).prop(ComponentType.PROP_VISIBLE, "false").build());
		updates.add(new ComponentUpdateBuilder(KNOBS).prop(ComponentType.PROP_VISIBLE, "false").build());
		updates.add(new ComponentUpdateBuilder(FORM).prop(ComponentType.PROP_VISIBLE, "false").build());
		updates.add(new ComponentUpdateBuilder(BROWSER).prop(ComponentType.PROP_VISIBLE, "true").build());
		updates.add(new ComponentUpdateBuilder(PLAY).props(playProps(session)).build());
		updates.add(new ComponentUpdateBuilder(PLAYHEAD).prop(ComponentType.PROP_VISIBLE, "false").build());
		updates.add(new ComponentUpdateBuilder(BROWSE_TITLE).prop(ComponentType.PROP_TEXT, title).build());
		updates.add(new ComponentUpdateBuilder(SEARCH).prop(ComponentType.PROP_FOCUSED, "true").build());
		// Taking the sound away is for a layer; a track is removed from its knobs
		boolean removable = forWhat >= 0 && forWhat < track.layers.size();
		updates.add(new ComponentUpdateBuilder(BROWSE_NONE).prop(ComponentType.PROP_VISIBLE, String.valueOf(removable))
			.prop(ComponentType.PROP_LABEL, "No layer").build());
		updates.addAll(resultUpdates(song, session));
		send(player, session, updates);
	}

	private static int lastResultPage(Session session) {
		return Math.max(0, (session.results.size() - 1) / RESULT_ROWS);
	}

	private static Identifier current(Song song, Session session) {
		Song.Track track = song.tracks[session.track];
		if (track == null) return null;
		if (session.browsingFor < 0) return track.sound;
		return session.browsingFor < track.layers.size() ? track.layers.get(session.browsingFor).sound() : null;
	}

	private static List<ComponentUpdate> resultUpdates(Song song, Session session) {
		List<ComponentUpdate> updates = new ArrayList<>();
		Identifier current = current(song, session);
		for (SoundCatalog.Category category : SoundCatalog.Category.values()) {
			updates.add(new ComponentUpdateBuilder(categoryId(category))
				.prop(ComponentType.PROP_STYLE, session.category == category ? "pressed" : "default").build());
		}
		for (int r = 0; r < RESULT_ROWS; r++) {
			int index = session.resultPage * RESULT_ROWS + r;
			boolean shown = index < session.results.size();
			Identifier sound = shown ? session.results.get(index) : null;
			updates.add(new ComponentUpdateBuilder(resultId(r)).prop(ComponentType.PROP_VISIBLE, String.valueOf(shown))
				.prop(ComponentType.PROP_LABEL, shown ? SoundCatalog.name(sound) : "")
				.prop(ComponentType.PROP_TOOLTIP, shown ? sound.toString() : "")
				.prop(ComponentType.PROP_STYLE, shown && sound.equals(current) ? "pressed" : "default").build());
			updates.add(new ComponentUpdateBuilder(hearId(r)).prop(ComponentType.PROP_VISIBLE, String.valueOf(shown)).build());
		}
		String count = session.results.isEmpty() ? "No sounds found"
			: "Page " + (session.resultPage + 1) + " of " + (lastResultPage(session) + 1);
		updates.add(new ComponentUpdateBuilder(RES_TEXT).prop(ComponentType.PROP_TEXT, count).build());
		updates.add(new ComponentUpdateBuilder(RES_PREV).prop(ComponentType.PROP_ENABLED, String.valueOf(session.resultPage > 0)).build());
		updates.add(new ComponentUpdateBuilder(RES_NEXT).prop(ComponentType.PROP_ENABLED, String.valueOf(session.resultPage < lastResultPage(session))).build());
		return updates;
	}

	private static void onSearch(ServerPlayer player, Map<String, String> data) {
		Session session = session(player);
		if (session == null || session.mode != Mode.BROWSE) return;
		String text = data.getOrDefault("text", "");
		session.query = text.length() > 40 ? text.substring(0, 40) : text;
		// A search starting from the instruments is a search for something else: look everywhere
		if (session.category == SoundCatalog.Category.NOTES && !session.query.isBlank()) session.category = SoundCatalog.Category.ALL;
		session.results = SoundCatalog.find(session.query, session.category);
		session.resultPage = 0;
		send(player, session, resultUpdates(desk(session).song(), session));
	}

	private static void chooseCategory(ServerPlayer player, SoundCatalog.Category category) {
		Session session = session(player);
		if (session == null || session.mode != Mode.BROWSE) return;
		session.category = category;
		session.results = SoundCatalog.find(session.query, session.category);
		session.resultPage = 0;
		send(player, session, resultUpdates(desk(session).song(), session));
	}

	private static void turnResults(ServerPlayer player, int by) {
		Session session = session(player);
		if (session == null || session.mode != Mode.BROWSE) return;
		session.resultPage = Math.clamp(session.resultPage + by, 0, lastResultPage(session));
		send(player, session, resultUpdates(desk(session).song(), session));
	}

	private static Identifier resultAt(Session session, int row) {
		int index = session.resultPage * RESULT_ROWS + row;
		return index < session.results.size() ? session.results.get(index) : null;
	}

	/** Played to the composer at their own ear, as it was recorded. */
	private static void hear(ServerPlayer player, int row) {
		Session session = session(player);
		if (session == null || session.mode != Mode.BROWSE) return;
		Identifier sound = resultAt(session, row);
		if (sound != null) PandoricalApi.playShapedTo(player, player.getEyePosition(), ShapedSound.of(sound), 16);
	}

	private static void chooseSound(ServerPlayer player, int row) {
		Session session = session(player);
		if (session == null || session.mode != Mode.BROWSE) return;
		Identifier sound = resultAt(session, row);
		if (sound == null) return;
		MixingDeskBlockEntity desk = desk(session);
		Song song = desk.song();
		Song.Track track = song.tracks[session.track];
		if (session.browsingFor < 0) {
			if (track == null) song.tracks[session.track] = track = new Song.Track(sound);
			else track.sound = sound;
		} else if (track != null) {
			Song.Layer layer = new Song.Layer(sound, 0);
			if (session.browsingFor < track.layers.size()) track.layers.set(session.browsingFor, layer);
			else if (track.layers.size() < Song.MAX_LAYERS) track.layers.add(layer);
		}
		desk.setChanged();
		hideBrowser(player);
		if (track != null) play(player, session, track.sound(Song.Track.key(0, Song.MIDDLE_ROW), song.tempo), song.range);
	}

	private static void chooseNone(ServerPlayer player) {
		Session session = session(player);
		if (session == null || session.mode != Mode.BROWSE || session.browsingFor < 0) return;
		removeLayer(player, session.browsingFor);
		hideBrowser(player);
	}

	private static void hideBrowser(ServerPlayer player) {
		Session session = session(player);
		if (session == null) return;
		Song song = desk(session).song();
		session.mode = Mode.KNOBS;
		List<ComponentUpdate> updates = new ArrayList<>();
		updates.add(new ComponentUpdateBuilder(BROWSER).prop(ComponentType.PROP_VISIBLE, "false").build());
		updates.add(new ComponentUpdateBuilder(MIDDLE).prop(ComponentType.PROP_VISIBLE, "true").build());
		updates.add(new ComponentUpdateBuilder(KNOBS).prop(ComponentType.PROP_VISIBLE, "true").build());
		updates.addAll(trackUpdates(song, session));
		updates.addAll(gridUpdates(song, session));
		updates.addAll(knobUpdates(song, session));
		send(player, session, updates);
	}

	// --- Signing ---

	private static void showForm(ServerPlayer player, boolean show) {
		Session session = session(player);
		if (session == null) return;
		session.mode = show ? Mode.FORM : Mode.KNOBS;
		send(player, session, List.of(
			new ComponentUpdateBuilder(KNOBS).prop(ComponentType.PROP_VISIBLE, String.valueOf(!show)).build(),
			new ComponentUpdateBuilder(FORM).prop(ComponentType.PROP_VISIBLE, String.valueOf(show)).build(),
			new ComponentUpdateBuilder(TITLE).prop(ComponentType.PROP_FOCUSED, String.valueOf(show)).build(),
			new ComponentUpdateBuilder(ERROR).prop(ComponentType.PROP_TEXT, "").build()));
	}

	private static void onTitle(ServerPlayer player, Map<String, String> data) {
		Session session = sessions.get(player.getUUID());
		if (session == null) return;
		String text = data.getOrDefault("text", "").strip();
		session.title = text.length() > MAX_TITLE ? text.substring(0, MAX_TITLE) : text;
	}

	private static void sign(ServerPlayer player) {
		Session session = session(player);
		if (session == null) return;
		MixingDeskBlockEntity desk = desk(session);
		Song song = desk.song();
		if (session.title.isEmpty()) {
			formError(player, session, Component.translatableWithFallback("cobble-band-justfatlard.sign.untitled", "Give your song a title first."));
			return;
		}
		if (song.isBlank()) {
			formError(player, session, Component.translatableWithFallback("cobble-band-justfatlard.sign.blank", "Put some notes in it before you sign it."));
			return;
		}
		Discs.Signed disc = new Discs.Signed(song.copy(), session.title, player.getName().getString(), UUID.randomUUID().toString(), 0);
		desk.clear();
		desk.popOff(session.level, Discs.signed(disc, session.level.registryAccess()));
		close(player);
	}

	private static void formError(ServerPlayer player, Session session, Component message) {
		send(player, session, List.of(new ComponentUpdateBuilder(ERROR).prop(ComponentType.PROP_TEXT, message.getString()).build()));
	}

	private static void close(ServerPlayer player) {
		Session session = sessions.remove(player.getUUID());
		if (session != null) PandoricalApi.screens().close(player, session.screenId);
	}

	// --- The desk, from outside ---

	public static ServerPlayer composerAt(ServerLevel level, BlockPos pos) {
		for (Map.Entry<UUID, Session> entry : sessions.entrySet()) {
			Session session = entry.getValue();
			if (session.level == level && session.desk.equals(pos)) {
				ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
				if (player != null) return player;
			}
		}
		return null;
	}

	/** The desk is being broken: whoever is composing at it stops. */
	public static void deskGone(ServerLevel level, BlockPos pos) {
		ServerPlayer player = composerAt(level, pos);
		if (player != null) close(player);
	}
}
