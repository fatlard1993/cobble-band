package justfatlard.cobble_band;

import justfatlard.pandorical.api.BlockRegistration;
import justfatlard.pandorical.api.ItemRegistration;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;

public class CobbleBand implements ModInitializer {
	public static final String MOD_ID = "cobble-band-justfatlard";
	private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final Identifier MIXING_DESK_ID = Identifier.fromNamespaceAndPath(MOD_ID, "mixing_desk");
	public static final Identifier BLANK_DISC_ID = Identifier.fromNamespaceAndPath(MOD_ID, "blank_disc");
	public static final Identifier UNFINISHED_SONG_ID = Identifier.fromNamespaceAndPath(MOD_ID, "unfinished_song");
	public static final Identifier SONG_DISC_ID = Identifier.fromNamespaceAndPath(MOD_ID, "song_disc");

	/** A note block's own, because the client's stand-in is a note block and a dig must take as long on both sides. */
	private static final float DESK_STRENGTH = 0.8F;

	public static final MixingDeskBlock MIXING_DESK = new MixingDeskBlock(BlockBehaviour.Properties.of()
		.mapColor(MapColor.WOOD)
		.instrument(NoteBlockInstrument.BASS)
		.strength(DESK_STRENGTH)
		.sound(BlockSoundSets.WOOD)
		.noOcclusion()
		.ignitedByLava()
		.setId(ResourceKey.create(Registries.BLOCK, MIXING_DESK_ID)));

	public static final BlockEntityType<MixingDeskBlockEntity> MIXING_DESK_BLOCK_ENTITY =
		new BlockEntityType<>(MixingDeskBlockEntity::new, Set.of(MIXING_DESK));

	public static final Item MIXING_DESK_ITEM = new BlockItem(MIXING_DESK, new Item.Properties()
		.setId(ResourceKey.create(Registries.ITEM, MIXING_DESK_ID))
		.useBlockDescriptionPrefix());

	public static final Item BLANK_DISC = new Item(new Item.Properties()
		.setId(ResourceKey.create(Registries.ITEM, BLANK_DISC_ID))
		.stacksTo(16));

	public static final Item UNFINISHED_SONG = new Item(new Item.Properties()
		.setId(ResourceKey.create(Registries.ITEM, UNFINISHED_SONG_ID))
		.stacksTo(1));

	public static final Item SONG_DISC = new Item(new Item.Properties()
		.setId(ResourceKey.create(Registries.ITEM, SONG_DISC_ID))
		.stacksTo(1)
		.rarity(Rarity.UNCOMMON));

	@Override
	public void onInitialize() {
		PandoricalApi.content().registerBlock(MIXING_DESK_ID.toString(), new BlockRegistration()
			.baseBlock("minecraft:note_block")
			.strength(DESK_STRENGTH)
			.requiresCorrectTool(false)
			.interactive()
			.model(MOD_ID + ":block/mixing_desk"));
		PandoricalApi.content().registerItem(MIXING_DESK_ID.toString(), new ItemRegistration().model(MOD_ID + ":item/mixing_desk"));
		PandoricalApi.content().registerItem(BLANK_DISC_ID.toString(), new ItemRegistration()
			.model(MOD_ID + ":item/blank_disc").maxStackSize(16));
		PandoricalApi.content().registerItem(UNFINISHED_SONG_ID.toString(), new ItemRegistration()
			.model(MOD_ID + ":item/unfinished_song").maxStackSize(1));
		PandoricalApi.content().registerItem(SONG_DISC_ID.toString(), new ItemRegistration()
			.model(MOD_ID + ":item/song_disc").maxStackSize(1));
		PandoricalApi.content().registerModAssets(MOD_ID);

		Registry.register(BuiltInRegistries.BLOCK, MIXING_DESK_ID, MIXING_DESK);
		Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, MIXING_DESK_ID, MIXING_DESK_BLOCK_ENTITY);
		Registry.register(BuiltInRegistries.ITEM, MIXING_DESK_ID, MIXING_DESK_ITEM);
		Registry.register(BuiltInRegistries.ITEM, BLANK_DISC_ID, BLANK_DISC);
		Registry.register(BuiltInRegistries.ITEM, UNFINISHED_SONG_ID, UNFINISHED_SONG);
		Registry.register(BuiltInRegistries.ITEM, SONG_DISC_ID, SONG_DISC);

		// Beside the note block and jukebox, the blocks it makes music with; the blank disc with the discs
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
			.register(output -> output.insertAfter(Items.JUKEBOX, MIXING_DESK_ITEM));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
			.register(output -> output.insertBefore(Items.MUSIC_DISC_13, BLANK_DISC));

		ComposeScreen.register();
		LengthScreen.register();

		ServerTickEvents.END_SERVER_TICK.register(ComposeScreen::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ComposeScreen.forget(handler.getPlayer().getUUID());
			LengthScreen.forget(handler.getPlayer().getUUID());
		});
		// Singleplayer opens the next world in the same JVM: nothing here may outlive this one's server.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			ComposeScreen.forgetAll();
			LengthScreen.forgetAll();
		});

		LOGGER.info("Loaded Cobble Band");
	}
}
