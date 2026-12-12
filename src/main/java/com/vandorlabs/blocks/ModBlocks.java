package com.vandorlabs.blocks;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vandorlabs.VandorLabs;
import com.vandorlabs.render.DoorLeaf;
import net.minecraft.block.Block;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraft.client.renderer.block.statemap.StateMap;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Mod.EventBusSubscriber(modid = VandorLabs.MODID)
public class ModBlocks {

    public static Block ANIMATED_SCREEN_SELECTOR;
    public static Block PROGRAMMABLE_CONSOLE;
    public static Block PROGRAMMABLE_DISPLAY_ARM;
    public static Block PROGRAMMABLE_WALL;
    public static Block PROGRAMMABLE_BLOCK;
    public static Block PROGRAMMABLE_STORAGE;
    public static Block PROGRAMMABLE_TRAPDOOR;
    public static Block PROGRAMMABLE_DIAGONAL_TRAPDOOR;
    public static Block PROGRAMMABLE_TRIGGER_BLOCK;
    public static Block PROGRAMMABLE_LIGHT;
    public static Block PROGRAMMABLE_LIGHT_FRAME;
    public static Block PROGRAMMABLE_LIGHT_SLAB;
    public static Block PROGRAMMABLE_SLAB;
    public static Block PROGRAMMABLE_STAIRS;
    public static Block PROGRAMMABLE_CHAIR;
    public static Block PILOT_SEAT;
    public static Block VEHICLE_CONTROLLER;
    public static Block PROGRAMMABLE_PORTHOLE_WALL;
    public static Block PROGRAMMABLE_PORTHOLE_BLOCK;
    public static Block PROGRAMMABLE_DIAGONAL_WALL;
    public static Block PROGRAMMABLE_DIAGONAL_GLASS;
    public static Block PROGRAMMABLE_DIAGONAL_SCREEN;
    public static Block PROGRAMMABLE_INPUT;
    public static Block PROGRAMMABLE_HALF_CONSOLE;
    public static Block PROGRAMMABLE_FULL_INPUT;
    public static Block CONTROLLED_RAMP;
    public static Block PROGRAMMABLE_RAMP;
    public static Block PROGRAMMABLE_RAMP_SLAB;
    public static Block AUTOPILOT, WAYPOINT;
    public static final List<Block> BLOCKS = new ArrayList<>();
    /** Ids of every "display" (animated screen) block, sorted. Populated
     * from the generated catalog; drives the selector GUI list and packet
     * validation. */
    public static final List<String> DISPLAY_SCREEN_IDS = new ArrayList<>();
    /** Old static screen ids retained only for seamless world migration. */
    private static final java.util.Set<String> RETIRED_SCREEN_IDS = new java.util.HashSet<>();
    /** Intentionally removed legacy doors; old saves may discard these entries. */
    public static final java.util.Set<String> REMOVED_DOOR_IDS = java.util.Collections.unmodifiableSet(
            new java.util.HashSet<>(java.util.Arrays.asList(
                    "door_airlock_glass", "door_security", "sliding_airlock_glass", "sliding_security_door",
                    "detail_engineering_rotating_single", "detail_engineering_rotating_double",
                    "detail_engineering_sliding_single", "detail_engineering_sliding_double",
                    "detail_observation_rotating_single", "detail_observation_rotating_double",
                    "detail_observation_sliding_single", "detail_observation_sliding_double",
                    "detail_split_rotating_single", "detail_split_rotating_double",
                    "detail_split_sliding_single", "detail_split_sliding_double",
                    "space_observation_rotating_door_bare", "space_observation_rotating_door_framed", "space_observation_sliding_door_bare", "space_observation_sliding_door_framed", "space_airlock_rotating_door_bare", "space_airlock_rotating_door_framed", "space_airlock_sliding_door_bare", "space_airlock_sliding_door_framed", "space_standard_rotating_door_bare", "space_standard_rotating_door_framed", "space_standard_sliding_door_bare", "space_standard_sliding_door_framed", "space_security_rotating_door_bare", "space_security_rotating_door_framed", "space_security_sliding_door_bare", "space_security_sliding_door_framed", "space_reactor_service_rotating_door_bare", "space_reactor_service_rotating_door_framed", "space_reactor_service_sliding_door_bare", "space_reactor_service_sliding_door_framed", "space_rotating_door", "space_sliding_door")));
    /** Subset of display ids using the framed off-border. */
    public static final java.util.Set<String> DISPLAY_FRAMED_IDS = new java.util.HashSet<>();
    /** One entry per screen family: ids carrying a bare_/framed_ segment are
     * paired under a shared key ("analysis_bare_station" +
     * "analysis_framed_station" -> "analysis_station"); lone ids stand alone.
     * Drives the selector GUI's single list + Bare/Framed checkbox. */
    public static final List<ScreenOption> SCREEN_OPTIONS = new ArrayList<>();

    public static class ScreenOption {
        public final String key;
        public final String bareId;
        public final String framedId;

        public ScreenOption(String key, String bareId, String framedId) {
            this.key = key;
            this.bareId = bareId;
            this.framedId = framedId;
        }

        public boolean hasPair() {
            // Lone ids occupy both slots with the same id, so a real pair
            // means two distinct variants.
            return bareId != null && framedId != null && !bareId.equals(framedId);
        }
    }
    private static final java.util.Set<Block> NO_ITEM = new java.util.HashSet<>();

    private static final Map<String,BlockSpaceDoor> DOOR_MOTION_TEMPLATES=new HashMap<>();
    public static BlockSpaceDoor doorMotionTemplate(String id){return DOOR_MOTION_TEMPLATES.get(id);}

    static {
        // Block list loaded from the checked-in generated resource catalog.
        Map<String, Block> byId = new HashMap<>();
        JsonArray catalog = loadCatalog();
        for (JsonElement el : catalog) {
            JsonObject e = el.getAsJsonObject();
            String id = e.get("id").getAsString();
            boolean display = e.has("type")
                    && "display".equals(e.get("type").getAsString());
            if (display && !(e.has("retired") && e.get("retired").getAsBoolean())) {
                DISPLAY_SCREEN_IDS.add(id);
                if (e.has("framed") && e.get("framed").getAsBoolean()) {
                    DISPLAY_FRAMED_IDS.add(id);
                }
            }
            if (e.has("retired") && e.get("retired").getAsBoolean()) {
                RETIRED_SCREEN_IDS.add(id);
                continue;
            }
            // Display sequences are data owned by the Programmable blocks,
            // not independently registered blocks/items.
            if (e.has("programmable_only")
                    && e.get("programmable_only").getAsBoolean()) {
                continue;
            }
            String cls = e.get("class").getAsString();
            Block block = create(cls, e, byId);
            if (e.has("hidden") && e.get("hidden").getAsBoolean()) block.setCreativeTab(null);
            byId.put(id, block);
            if(block instanceof BlockSpaceDoor)DOOR_MOTION_TEMPLATES.put(id,(BlockSpaceDoor)block);
            // Paired detailed-door assets retain their authored geometry and
            // motion parameters without registering a redundant block/item.
            if (e.has("internal_model")
                    && e.get("internal_model").getAsBoolean()) {
                continue;
            }
            if (e.has("item") && !e.get("item").getAsBoolean()) {
                addNoItem(block);
            } else {
                add(block);
            }
        }
        java.util.Collections.sort(DISPLAY_SCREEN_IDS);
        Map<String, String> bareByKey = new HashMap<>();
        Map<String, String> framedByKey = new HashMap<>();
        for (String id : DISPLAY_SCREEN_IDS) {
            if (id.contains("_bare_") || id.startsWith("bare_")) {
                bareByKey.put(stripVariant(id), id);
            } else if (id.contains("_framed_") || id.startsWith("framed_")) {
                framedByKey.put(stripVariant(id), id);
            } else {
                bareByKey.put(id, id);
                framedByKey.put(id, id);
            }
        }
        java.util.Set<String> keys = new java.util.TreeSet<>();
        keys.addAll(bareByKey.keySet());
        keys.addAll(framedByKey.keySet());
        for (String key : keys) {
            String bare = bareByKey.get(key);
            String framed = framedByKey.get(key);
            // Lone ids occupy both slots so callers never null-check.
            if (bare == null) {
                bare = framed;
            }
            if (framed == null) {
                framed = bare;
            }
            SCREEN_OPTIONS.add(new ScreenOption(key, bare, framed));
        }
        // Hand-maintained custom blocks with bespoke assets in
        // src/main/resources.
        add(new com.vandorlabs.copier.CopyControllerBlock());
        add(new BlockTurntableController());
        add(new BlockTurntableSurface());
        add(new com.vandorlabs.segmented.SegmentedDoorBlock());
        for(com.vandorlabs.gear.track.TrackBlock track:com.vandorlabs.gear.track.TrackRegistry.BLOCKS)add(track);
        add(com.vandorlabs.gear.GearRegistry.LANDING_PLATE);
        add(com.vandorlabs.gear.GearRegistry.LANDING_SKI);
        add(com.vandorlabs.gear.GearRegistry.GEAR_EXTENDER);
        add(com.vandorlabs.gear.GearRegistry.LARGE_GEAR_EXTENDER);
        add(com.vandorlabs.gear.GearRegistry.GEAR_MOUNT);
        add(com.vandorlabs.gear.GearRegistry.LARGE_GEAR_MOUNT);
        add(com.vandorlabs.gear.GearRegistry.LARGE_GEAR_SWING_ARM);
        add(com.vandorlabs.gear.GearRegistry.LANDING_WHEEL);
        add(com.vandorlabs.gear.GearRegistry.LARGE_LANDING_WHEEL);
        add(com.vandorlabs.gear.GearRegistry.GEAR_SWING_ARM);
        add(new BlockNonWheeledLandingGear("ski_landing_gear",true,false).setCreativeTab(null));
        add(new BlockNonWheeledLandingGear("landing_strut",false,false).setCreativeTab(null));
        add(new BlockNonWheeledLandingGear("angled_landing_strut",false,true).setCreativeTab(null));
        for(FrameMachineDesign spec:FrameMachineDesign.all())add(new BlockConstructorCore(spec));
        add(new BlockNavigationTable("navigation_table_flat",com.vandorlabs.navigation.NavigationLayout.Kind.FLAT));
        add(new BlockNavigationTable("navigation_table_angled",com.vandorlabs.navigation.NavigationLayout.Kind.ANGLED));
        addNoItem(new com.vandorlabs.exhibits.PlacedTokenBlock());
        addNoItem(new BlockConstructorPart());
        add(new com.vandorlabs.circuit.CircuitBlock());
        add(new com.vandorlabs.circuit.MultiplexerBlock());
        add(new BlockBattery());
        add(new BlockAPU());
        add(new BlockHexTank());
        add(new BlockMatterInfuser());
        add(new BlockIndustrialLever());
        add(new BlockCompactLever());
        add(new BlockIndustrialTable());
        ANIMATED_SCREEN_SELECTOR = new BlockAnimatedScreenSelector();
        add(ANIMATED_SCREEN_SELECTOR);
        PROGRAMMABLE_CONSOLE = new BlockProgrammableConsole();
        add(PROGRAMMABLE_CONSOLE);
        PROGRAMMABLE_DISPLAY_ARM = new BlockDisplayArm();
        add(PROGRAMMABLE_DISPLAY_ARM);
        add(new com.vandorlabs.robot.RobotArmBlock());
        PROGRAMMABLE_WALL = add(new BlockProgrammableWall("programmable_wall",
                BlockProgrammableWall.Shape.PLAIN));
        PROGRAMMABLE_BLOCK = add(new BlockProgrammableBlock());
        add(new BlockChipAppliance("printer",false));
        add(new BlockChipAppliance("scanner",true));
        PROGRAMMABLE_STORAGE = add(new BlockProgrammableStorage());
        PROGRAMMABLE_TRAPDOOR = add(new BlockProgrammableTrapdoor());
        PROGRAMMABLE_DIAGONAL_TRAPDOOR = add(new BlockProgrammableDiagonalTrapdoor());
        PROGRAMMABLE_TRIGGER_BLOCK = add(new BlockProgrammableTrigger());
        PROGRAMMABLE_LIGHT = add(new BlockProgrammableLight());
        PROGRAMMABLE_LIGHT_FRAME = add(new BlockProgrammableLightFrame());
        PROGRAMMABLE_LIGHT_SLAB = add(new BlockProgrammableLightSlab());
        PROGRAMMABLE_CHAIR = add(new BlockBridgeChair());
        PILOT_SEAT = add(new BlockPilotSeat());
        add(new BlockWirelessRedstone(true));add(new BlockWirelessRedstone(false));
        add(new BlockTokenSlot("access_card_slot",false));
        add(new BlockTokenSlot("data_chip_slot",true));
        add(new BlockModuleRack());
        for(com.vandorlabs.ports.ResourcePortBlock port:com.vandorlabs.ports.ResourcePorts.BLOCKS)add(port);
        VEHICLE_CONTROLLER = add(new BlockVehicleController());
        for(String id:com.vandorlabs.cockpit.CockpitData.IDS)if(id.equals("yoke_screen"))add(new BlockCockpitPeripheral(id));else add(new BlockCockpit(id));
        addNoItem(new BlockCockpitPart());
        add(new BlockWheel("wheel_small",0));
        add(new BlockWheel("wheel_medium",1));
        add(new BlockWheel("wheel_large",2));
        PROGRAMMABLE_SLAB = add(new BlockProgrammableSlab());
        PROGRAMMABLE_STAIRS = add(new BlockProgrammableStairs());
        PROGRAMMABLE_PORTHOLE_WALL = add(new BlockProgrammableWall("programmable_porthole_wall",
                BlockProgrammableWall.Shape.PORTHOLE));
        PROGRAMMABLE_PORTHOLE_BLOCK = add(new BlockProgrammablePortholeBlock());
        PROGRAMMABLE_DIAGONAL_WALL = add(new BlockProgrammableWall("programmable_diagonal_wall",
                BlockProgrammableWall.Shape.DIAGONAL));
        PROGRAMMABLE_DIAGONAL_GLASS = add(new BlockProgrammableDiagonalGlass());
        add(new BlockProgrammableCornerGlass("programmable_corner_glass",false));
        add(new BlockProgrammableCornerGlass("programmable_diagonal_corner_glass",true));
        add(new BlockProgrammableCornerWall("programmable_corner_wall",false));
        add(new BlockProgrammableCornerWall("programmable_diagonal_corner_wall",true));
        PROGRAMMABLE_DIAGONAL_SCREEN = new BlockProgrammableDiagonalScreen();
        add(PROGRAMMABLE_DIAGONAL_SCREEN);
        PROGRAMMABLE_INPUT = new BlockProgrammableInput();
        add(PROGRAMMABLE_INPUT);
        PROGRAMMABLE_HALF_CONSOLE = new BlockProgrammableHalfConsole();
        add(PROGRAMMABLE_HALF_CONSOLE);
        PROGRAMMABLE_FULL_INPUT = new BlockProgrammableFullInput();
        add(PROGRAMMABLE_FULL_INPUT);
        PROGRAMMABLE_RAMP = add(new BlockRampController());
        PROGRAMMABLE_RAMP_SLAB = add(new BlockRampControllerSlab());
        AUTOPILOT = add(new BlockAutopilot(false));
        WAYPOINT = add(new BlockAutopilot(true));
        CONTROLLED_RAMP = new BlockControlledRamp();
        addNoItem(CONTROLLED_RAMP);
    }

    private static String stripVariant(String id) {
        if (id.contains("_bare_")) {
            return id.replace("_bare_", "_");
        }
        if (id.contains("_framed_")) {
            return id.replace("_framed_", "_");
        }
        if (id.startsWith("bare_")) {
            return id.substring("bare_".length());
        }
        if (id.startsWith("framed_")) {
            return id.substring("framed_".length());
        }
        return id;
    }

    private static JsonArray loadCatalog() {
        String path = "/assets/vandorlabs/data/blocks.json";
        InputStream in = ModBlocks.class.getResourceAsStream(path);
        if (in == null) {
            throw new IllegalStateException(
                    "vandorlabs: missing checked-in generated resource catalog " + path);
        }
        try (InputStreamReader reader = new InputStreamReader(in, "UTF-8")) {
            return new JsonParser().parse(reader).getAsJsonArray();
        } catch (Exception e) {
            throw new IllegalStateException("vandorlabs: cannot parse " + path, e);
        }
    }

    private static Block create(String cls, JsonObject e, Map<String, Block> byId) {
        String id = e.get("id").getAsString();
        switch (cls) {
            case "ProgrammerBlock": return new com.vandorlabs.programmer.ProgrammerBlock();
            case "PlateBlock": return new com.vandorlabs.plate.PlateBlock();
            case "BlockCoupler": return new com.vandorlabs.coupler.BlockCoupler();
            case "BlockCouplerSlab": return new com.vandorlabs.coupler.BlockCouplerSlab();
            case "BlockCanopy": return id.equals("regular_canopy_glass")?new BlockFixedCanopyGlass(id):new BlockCanopy(id);
            case "BlockDiagonalPorthole": return new BlockProgrammableWall(id, BlockProgrammableWall.Shape.DIAGONAL_PORTHOLE);
            case "BlockDiagonalHalfConsole": return new BlockDiagonalHalfConsole(id);
            case "BlockConnectedSeat": return new BlockConnectedSeat(id);
            case "BlockLandingGear": return new BlockTelescopicLandingGear(id).setCreativeTab(null);
            case "BlockLargeProgrammableDoor": return new BlockLargeProgrammableDoor(id,(BlockDetailedDoor)byId.get(e.get("paired_model").getAsString()));
            case "BlockConfigurableSpaceDoor":
                return new BlockConfigurableSpaceDoor(id,e.get("sliding").getAsBoolean(),
                        (BlockDetailedDoor)byId.get(e.get("paired_model").getAsString()));
            case "BlockProgrammableGlass":
                return new BlockProgrammableGlass(id);
            case "BlockSpaceDoor":
                return new BlockSpaceDoor(id, e.get("sliding").getAsBoolean(),
                        e.get("framed").getAsBoolean(),
                        (BlockDetailedDoor) byId.get(e.get("paired_model").getAsString()));
            case "BlockVandor":
                return new BlockVandor(id);
            case "BlockGlassWall":
                return new BlockGlassWall(id);
            case "BlockVandorDirectional":
                return new BlockVandorDirectional(id);
            case "BlockVandorConsole":
                return new BlockVandorConsole(id);
            case "BlockDisplaySequenced":
                return new BlockDisplaySequenced(id);
            case "BlockRockerSwitch": return new BlockRockerSwitch(id);
            case "BlockPushButton": return new BlockPushButton(id);
            case "BlockTwinPowerLever": return new BlockTwinPowerLever(id,e.get("large").getAsBoolean());
            case "BlockSignalControl": return new BlockSignalControl(id,e.get("control_kind").getAsString(),e.get("detail").getAsInt());
            case "BlockVandorSwitch":
                return new BlockVandorSwitch(id,
                        e.has("momentary") && e.get("momentary").getAsBoolean());
            case "BlockVandorDoor":
                return new BlockVandorDoor(id,
                        BlockVandorDoor.DoorMotion.fromId(e.get("motion").getAsString()),
                        e.has("cutout") && e.get("cutout").getAsBoolean());
            case "BlockDetailedDoor":
                return new BlockDetailedDoor(id,
                        BlockVandorDoor.DoorMotion.fromId(e.get("motion").getAsString()),
                        e.get("sliding").getAsBoolean(),
                        "double".equals(e.get("door_layout").getAsString()),
                        e.get("split_inside_one_block").getAsBoolean(),
                        e.get("left_pivot").getAsFloat(),
                        e.get("right_pivot").getAsFloat(),
                        e.get("pivot_z").getAsFloat(),
                        e.get("left_angle").getAsFloat(),
                        e.get("right_angle").getAsFloat(),
                        e.get("left_slide").getAsFloat(),
                        e.get("right_slide").getAsFloat());
            case "BlockConnectingDetailedDoor": {
                Block paired = byId.get(e.get("paired_model").getAsString());
                if (!(paired instanceof BlockDetailedDoor)) {
                    throw new IllegalStateException("vandorlabs: paired detailed door missing for "
                            + id + ": " + e.get("paired_model").getAsString());
                }
                return new BlockConnectingDetailedDoor(id,
                        BlockVandorDoor.DoorMotion.fromId(e.get("motion").getAsString()),
                        e.get("sliding").getAsBoolean(),
                        "double".equals(e.get("door_layout").getAsString()),
                        e.get("split_inside_one_block").getAsBoolean(),
                        e.get("left_pivot").getAsFloat(),
                        e.get("right_pivot").getAsFloat(),
                        e.get("pivot_z").getAsFloat(),
                        e.get("left_angle").getAsFloat(),
                        e.get("right_angle").getAsFloat(),
                        e.get("left_slide").getAsFloat(),
                        e.get("right_slide").getAsFloat(),
                        (BlockDetailedDoor) paired);
            }
            case "BlockLamp":
                return new BlockLamp(id);
            case "BlockPropulsionLight":
                if(java.util.Arrays.asList("rocket_thruster_hexagonal","ion_drive_hexagonal","plasma_vent_hexagonal","impulse_engine_hexagonal").contains(id))return new BlockConnectedHexagonalPropulsionLight(id,e.has("depth")?e.get("depth").getAsFloat():1F);
                return new BlockPropulsionLight(id,
                        e.has("points_up") && e.get("points_up").getAsBoolean(),
                        e.has("depth") ? e.get("depth").getAsFloat() : 1.0F);
            case "BlockConnectedPropulsionLight":
                return new BlockConnectedPropulsionLight(id,
                        e.has("points_up") && e.get("points_up").getAsBoolean(),
                        e.has("depth") ? e.get("depth").getAsFloat() : 1.0F,
                        e.has("max_connected_size") ? e.get("max_connected_size").getAsInt()
                                : BlockConnectedPropulsionLight.MAX_CONNECTED_SIZE);
            case "BlockConnectedHoverPropulsionLight":
                return new BlockConnectedHoverPropulsionLight(id,
                        e.has("depth") ? e.get("depth").getAsFloat() : 1.0F);
            case "BlockTrianglePropulsionLight":
                return new BlockTrianglePropulsionLight(id,
                        e.get("triangle_base").getAsString());
            case "BlockLampOff": {
                Block on = byId.get(e.get("pair").getAsString());
                if (on == null) {
                    throw new IllegalStateException("vandorlabs: lamp pair missing for " + id);
                }
                return new BlockLampOff(id, on);
            }
            default:
                throw new IllegalStateException("vandorlabs: unknown block class " + cls + " for " + id);
        }
    }

    private static Block add(Block block) {
        BLOCKS.add(block);
        return block;
    }

    private static Block addNoItem(Block block) {
        BLOCKS.add(block);
        NO_ITEM.add(block);
        return block;
    }

    @SubscribeEvent
    public static void onBlockRegister(RegistryEvent.Register<Block> event) {
        for(Block block:BLOCKS)if(!com.vandorlabs.config.BlockAvailability.enabled(block))block.setCreativeTab(null);
        event.getRegistry().registerAll(BLOCKS.toArray(new Block[0]));
    }

    /** Allow worlds from pre-Programmable builds to load after the 73
     * redundant sequenced blocks/items were intentionally retired. */
    @SubscribeEvent
    public static void onMissingDisplayBlocks(RegistryEvent.MissingMappings<Block> event) {
        for (RegistryEvent.MissingMappings.Mapping<Block> mapping : event.getMappings()) {
            if (!VandorLabs.MODID.equals(mapping.key.getResourceDomain())) continue;
            if(com.vandorlabs.persistence.RenamedBlocks.OLD_MATTER.equals(mapping.key.toString())){
                com.vandorlabs.persistence.RetiredCockpitGlass.remember(mapping.id,com.vandorlabs.persistence.RetiredCockpitGlass.MATTER);
                mapping.ignore();
                continue;
            }
            int retired=com.vandorlabs.persistence.RetiredCockpitGlass.variant(mapping.key.toString());
            if(retired>=0){com.vandorlabs.persistence.RetiredCockpitGlass.remember(mapping.id,retired);mapping.remap(com.vandorlabs.persistence.RetiredCockpitGlass.state(retired).getBlock());continue;}

            // The handheld transmitter retains the old item ID; only the placed
            // block moved to a separate registry name in 2.7.
            String replacement = "redstone_transmitter".equals(mapping.key.getResourcePath())
                    ? "redstone_transmitter_block" : replacementBlockId(mapping.key.getResourcePath());
            if (replacement != null) {
                Block block = Block.REGISTRY.getObject(
                        new ResourceLocation(VandorLabs.MODID, replacement));
                if (block != null) mapping.remap(block);
            } else if (isRetiredScreenId(mapping.key.getResourcePath())
                    || REMOVED_DOOR_IDS.contains(mapping.key.getResourcePath())) mapping.ignore();
        }
    }

    @SubscribeEvent
    public static void onMissingGlassRecipes(RegistryEvent.MissingMappings<net.minecraft.item.crafting.IRecipe> event){for(RegistryEvent.MissingMappings.Mapping<net.minecraft.item.crafting.IRecipe> mapping:event.getMappings())if(com.vandorlabs.persistence.RetiredCockpitGlass.variant(mapping.key.toString())>=0||"vandorlabs:programmable_matter_unpack".equals(mapping.key.toString())||com.vandorlabs.persistence.RenamedBlocks.OLD_MATTER.equals(mapping.key.toString()))mapping.ignore();else if(!com.vandorlabs.persistence.RenamedBlocks.canonical(mapping.key.toString()).equals(mapping.key.toString())){net.minecraft.item.crafting.IRecipe recipe=net.minecraftforge.fml.common.registry.ForgeRegistries.RECIPES.getValue(new ResourceLocation(com.vandorlabs.persistence.RenamedBlocks.canonical(mapping.key.toString())));if(recipe!=null)mapping.remap(recipe);}}

    @SubscribeEvent
    public static void onMissingDisplayItems(RegistryEvent.MissingMappings<Item> event) {
        for (RegistryEvent.MissingMappings.Mapping<Item> mapping : event.getMappings()) {
            if (!VandorLabs.MODID.equals(mapping.key.getResourceDomain())) continue;
            if(com.vandorlabs.persistence.RenamedBlocks.OLD_MATTER.equals(mapping.key.toString())){mapping.ignore();continue;}
            int retired=com.vandorlabs.persistence.RetiredCockpitGlass.variant(mapping.key.toString());
            if(retired>=0){mapping.remap(Item.getItemFromBlock(com.vandorlabs.persistence.RetiredCockpitGlass.state(retired).getBlock()));continue;}

            String replacement = replacementBlockId(mapping.key.getResourcePath());
            if (replacement != null) {
                Item item = Item.REGISTRY.getObject(
                        new ResourceLocation(VandorLabs.MODID, replacement));
                if (item != null) mapping.remap(item);
            } else if (isRetiredScreenId(mapping.key.getResourcePath())
                    || REMOVED_DOOR_IDS.contains(mapping.key.getResourcePath())) mapping.ignore();
        }
    }

    private static boolean isRetiredScreenId(String id) {
        return DISPLAY_SCREEN_IDS.contains(id) || RETIRED_SCREEN_IDS.contains(id);
    }

    private static String replacementBlockId(String id) {
        if("survey_dish_core".equals(id))return "standalone_dish_core";
        if("sentinel_array_core".equals(id))return "standalone_antenna_core";
        if("programmable_diagonal_half_console".equals(id))return "programmable_diagonal_half_screen";
        if ("wall_vent".equals(id) || "bolted_wall_plate".equals(id)
                || "vent_grille".equals(id) || "burgundy_carpet".equals(id)
                || "bluegray_carpet".equals(id)) return null;
        for (String finish : com.vandorlabs.tiles.ScreenHousingTextures.IDS)
            if (finish.equals(id)) return "programmable_block";
        if ("plasma_thruster".equals(id)) return "plasma_vent";
        if ("impulse_engine".equals(id)) return "impulse_engine";
        return null;
    }

    @SubscribeEvent
    public static void onItemRegister(RegistryEvent.Register<Item> event) {
        for (Block block : BLOCKS) {
            if (!NO_ITEM.contains(block)) {
                ItemBlock item = block == PROGRAMMABLE_INPUT || block == PROGRAMMABLE_FULL_INPUT
                        ? new ItemProgrammableInput((BlockProgrammableInput) block)
                        : block instanceof com.vandorlabs.circuit.CircuitBlock ? new com.vandorlabs.circuit.CircuitItem(block)
                        : block == PROGRAMMABLE_DISPLAY_ARM ? new com.vandorlabs.items.ItemDisplayArm(block)
                        : block instanceof BlockCockpit || block instanceof BlockCockpitPeripheral ? new com.vandorlabs.items.ItemCockpit(block)
                        : block instanceof com.vandorlabs.programmer.ProgrammerBlock ? new com.vandorlabs.programmer.ProgrammerBlock.BlockItem(block)
                        : block instanceof BlockCanopy ? new BlockCanopy.CanopyItem((BlockCanopy)block)
                        : block == PROGRAMMABLE_HALF_CONSOLE
                        ? new ItemProgrammableHalfConsole((BlockProgrammableHalfConsole) block)
                        : block == PROGRAMMABLE_TRAPDOOR ? new com.vandorlabs.items.ItemProgrammableTrapdoor((BlockProgrammableTrapdoor)block)
                        : block == PROGRAMMABLE_DIAGONAL_TRAPDOOR ? new com.vandorlabs.items.ItemDiagonalTrapdoor((BlockProgrammableDiagonalTrapdoor)block)
                        : block instanceof BlockLargeProgrammableDoor ? new com.vandorlabs.items.ItemLargeProgrammableDoor((BlockLargeProgrammableDoor)block)
                        : block == PROGRAMMABLE_STAIRS ? new com.vandorlabs.items.ItemProgrammableStairs((BlockProgrammableStairs)block)
                        : block == PROGRAMMABLE_SLAB ? new ItemProgrammableSlab(block)
                        : block instanceof BlockProgrammableCornerGlass ? new ItemCornerGlass((BlockProgrammableCornerGlass)block)
                        : block instanceof BlockProgrammableCornerWall ? new ItemCornerWall((BlockProgrammableCornerWall)block)
                        : block instanceof BlockProgrammableWall && ((BlockProgrammableWall) block).isDiagonalShape()
                        ? new ItemDiagonalWall((BlockProgrammableWall) block) : block instanceof com.vandorlabs.gear.LargeGearBlock ? new com.vandorlabs.gear.ItemLargeGear((com.vandorlabs.gear.LargeGearBlock)block) : block instanceof com.vandorlabs.gear.GearBlock ? new com.vandorlabs.gear.ItemArm(block) : block instanceof com.vandorlabs.segmented.SegmentedDoorBlock ? new com.vandorlabs.segmented.SegmentedDoorItem((com.vandorlabs.segmented.SegmentedDoorBlock)block) : new com.vandorlabs.items.ItemCatalogBlock(block);
                event.getRegistry().register(item.setRegistryName(block.getRegistryName()));
            }
        }
    }

    @SubscribeEvent
    @SideOnly(Side.CLIENT)
    public static void onTextureStitch(TextureStitchEvent.Pre event) {
        event.getMap().registerSprite(new ResourceLocation("vandorlabs:blocks/screen_white"));
        event.getMap().registerSprite(new ResourceLocation("vandorlabs:blocks/matter/port"));
        for(int size=0;size<2;size++)for(int tint=0;tint<com.vandorlabs.tiles.GlassTextures.TINT_COUNT;tint++)for(int id=0;id<com.vandorlabs.tiles.GlassTextures.IDS.length;id++)
            event.getMap().registerSprite(new ResourceLocation(com.vandorlabs.tiles.GlassTextures.texture(id,size,tint)));
        for (String face : new String[]{"front","back","left","right","top","bottom"})
            for (String state : new String[]{"on","off"})
                event.getMap().setTextureEntry(new com.vandorlabs.client.ControllerTextureSprite(
                        "vandorlabs:block/ramp_elevator_controller_"+face+"_"+state));
        // Door control panels still use this sprite after the standalone
        // Control Buttons block and its model were retired.
        event.getMap().registerSprite(new ResourceLocation(
                VandorLabs.MODID, "blocks/control_buttons"));
        for (int i = 0; i < com.vandorlabs.tiles.ScreenHousingTextures.IDS.length; i++)
            event.getMap().registerSprite(new ResourceLocation(
                    com.vandorlabs.tiles.ScreenHousingTextures.texture(i)));
        for (int i = 0; i < com.vandorlabs.tiles.ProgrammableLightTextures.IDS.length; i++) {
            event.getMap().registerSprite(new ResourceLocation(
                    com.vandorlabs.tiles.ProgrammableLightTextures.texture(i, true)));
            event.getMap().registerSprite(new ResourceLocation(
                    com.vandorlabs.tiles.ProgrammableLightTextures.texture(i, false)));
        }
    }

    @SubscribeEvent
    @SideOnly(Side.CLIENT)
    public static void onModelRegister(ModelRegistryEvent event) {
        ModelLoader.setCustomStateMapper(PROGRAMMABLE_RAMP,new StateMap.Builder().ignore(BlockVandorDirectional.FACING).build());
        ModelLoader.setCustomStateMapper(PROGRAMMABLE_RAMP_SLAB,new StateMap.Builder().ignore(BlockVandorDirectional.FACING).build());
        for (Block block : BLOCKS) {
            if(block instanceof com.vandorlabs.programmer.ProgrammerBlock)ModelLoader.setCustomStateMapper(block,new com.vandorlabs.programmer.client.ProgrammerStateMapper());
            if (!NO_ITEM.contains(block)) {
                Item item = Item.getItemFromBlock(block);
                if (block instanceof BlockTelescopicLandingGear) {
                    String gearName=block.getRegistryName().getResourcePath();
                    for (String size : new String[]{"small","medium","large","extra_large"}) {
                        ModelLoader.registerItemVariants(item, new ResourceLocation(VandorLabs.MODID,gearName+"_"+size));
                        for (String group : (block instanceof BlockNonWheeledLandingGear?new String[]{"fixed","wheel","piston","nose_front","nose_rear"}:new String[]{"fixed", "wheel", "piston"}))
                            ModelLoader.registerItemVariants(item, new ResourceLocation(VandorLabs.MODID,gearName+"_"+size+"_"+group));
                    }
                    ModelLoader.setCustomMeshDefinition(item, stack -> {
                        net.minecraft.nbt.NBTTagCompound tag=stack.getSubCompound("BlockEntityTag");
                        int size=tag==null?0:Math.max(0,Math.min(BlockTelescopicLandingGear.SIZES.length-1,tag.getInteger("GearSize")));
                        return new ModelResourceLocation("vandorlabs:"+gearName+"_"+BlockTelescopicLandingGear.SIZES[Math.min(size,3)],"inventory");
                    });
                    continue;
                }
                if (block instanceof BlockConfigurableSpaceDoor) {
                    registerSpaceDoorModels((BlockConfigurableSpaceDoor)block,item);
                    ModelLoader.setCustomMeshDefinition(item, stack -> doorItemModel(stack));
                    continue;
                }
                if(block instanceof BlockProgrammableCornerWall){
                    ModelLoader.setCustomStateMapper(block,new StateMap.Builder().ignore(BlockProgrammableWall.FACING,
                            BlockProgrammableWall.INVERTED,BlockProgrammableWall.DEPTH).build());
                    ModelLoader.setCustomModelResourceLocation(item,0,new ModelResourceLocation(block.getRegistryName(),"inventory"));
                    continue;
                }
                if(block instanceof BlockProgrammableCornerGlass){
                    ModelLoader.setCustomStateMapper(block,new StateMap.Builder().ignore(BlockProgrammableCornerGlass.TURN,
                            BlockGlassWall.ROTATED,BlockGlassWall.DEPTH,BlockProgrammableGlass.SIZE,BlockGlassWall.TOP,BlockGlassWall.BOTTOM,
                            BlockGlassWall.LEFT,BlockGlassWall.RIGHT,BlockGlassWall.INNER_TL,BlockGlassWall.INNER_TR,
                            BlockGlassWall.INNER_BL,BlockGlassWall.INNER_BR).build());
                    ModelLoader.setCustomModelResourceLocation(item,0,new ModelResourceLocation(block.getRegistryName(),"inventory"));
                    continue;
                }
                if(block instanceof BlockProgrammableDiagonalGlass || block instanceof BlockProgrammableGlass){
                    registerGlassItemModels(block,item);continue;
                }
                if (block == PROGRAMMABLE_STORAGE || block == PROGRAMMABLE_BLOCK || block == PROGRAMMABLE_TRAPDOOR || block == PROGRAMMABLE_DIAGONAL_TRAPDOOR || block == PROGRAMMABLE_TRIGGER_BLOCK
                        || block == PROGRAMMABLE_SLAB
                        || block == PROGRAMMABLE_WALL || block == PROGRAMMABLE_DIAGONAL_WALL
                        || block == PROGRAMMABLE_PORTHOLE_WALL
                        || block == PROGRAMMABLE_PORTHOLE_BLOCK) {
                    if (block == PROGRAMMABLE_SLAB) registerSlabItemModels(item);
                    else registerHousingItemModels(block, item);
                    continue;
                }
                if (block instanceof BlockProgrammableLight) {
                    registerLightItemModels(block,item);
                    continue;
                }
                if (block == PROGRAMMABLE_CHAIR) {
                    registerChairItemModels(item);
                    continue;
                }
                if (block instanceof BlockConnectedPropulsionLight
                        && ((BlockPropulsionLight)block).shape()==0
                        && !((BlockConnectedPropulsionLight) block).familyId().isEmpty()) {
                    String family = ((BlockConnectedPropulsionLight) block).familyId();
                    ResourceLocation[] shapes = {
                            new ResourceLocation(VandorLabs.MODID, family),
                            new ResourceLocation(VandorLabs.MODID, family + "_hexagonal"),
                            new ResourceLocation(VandorLabs.MODID, family + "_wedge")};
                    ModelLoader.registerItemVariants(item, shapes);
                    ModelLoader.setCustomMeshDefinition(item, stack -> {
                        net.minecraft.nbt.NBTTagCompound tag = stack.getSubCompound("BlockEntityTag");
                        int shape = tag == null ? 0 : tag.getInteger("PropulsionShape");
                        return new ModelResourceLocation(shapes[
                                Math.max(0, Math.min(2, shape))], "inventory");
                    });
                    continue;
                }
                ModelLoader.setCustomModelResourceLocation(
                        item,
                        0,
                        new ModelResourceLocation(block.getRegistryName(), "inventory"));
                if (block instanceof BlockDetailedDoor) {
                    ModelLoader.setCustomStateMapper(block,
                            new StateMap.Builder().ignore(BlockVandorDoor.POWERED).build());
                    String id = block.getRegistryName().getResourcePath();
                    ModelLoader.setCustomModelResourceLocation(item, DoorLeaf.LEFT.legacyMetadata,
                            new ModelResourceLocation(VandorLabs.MODID + ":detailed_doors/"
                                    + id + "_"+DoorLeaf.LEFT.modelSuffix, "inventory"));
                    ModelLoader.setCustomModelResourceLocation(item, DoorLeaf.RIGHT.legacyMetadata,
                            new ModelResourceLocation(VandorLabs.MODID + ":detailed_doors/"
                                    + id + "_"+DoorLeaf.RIGHT.modelSuffix, "inventory"));
                    if (block instanceof BlockConnectingDetailedDoor) {
                        String paired = ((BlockConnectingDetailedDoor) block)
                                .getPairedModelId();
                        ModelLoader.setCustomModelResourceLocation(item, 3,
                                new ModelResourceLocation(VandorLabs.MODID
                                        + ":detailed_doors/" + paired
                                        + "_" + DoorLeaf.LEFT.modelSuffix,
                                        "inventory"));
                        ModelLoader.setCustomModelResourceLocation(item, 4,
                                new ModelResourceLocation(VandorLabs.MODID
                                        + ":detailed_doors/" + paired
                                        + "_" + DoorLeaf.RIGHT.modelSuffix,
                                        "inventory"));
                        if (block instanceof BlockSpaceDoor && ((BlockSpaceDoor) block).hasGlass()) {
                            for (int meta = 5; meta <= 8; meta++) {
                                String base = meta >= 7 ? paired : id;
                                String hand = meta % 2 == 1 ? "left" : "right";
                                ModelLoader.setCustomModelResourceLocation(item, meta,
                                        new ModelResourceLocation(VandorLabs.MODID
                                                + ":detailed_doors/" + base + "_" + hand
                                                + "_glass", "inventory"));
                            }
                        }
                    }
                }
            }
        }
    }

    @SideOnly(Side.CLIENT)
    private static void registerGlassItemModels(Block block,Item item){
        boolean diagonal=block instanceof BlockProgrammableDiagonalGlass;
        int count=com.vandorlabs.tiles.GlassTextures.IDS.length;
        ResourceLocation[] variants=new ResourceLocation[count*(diagonal?1:2)*8];
        for(int size=0;size<(diagonal?1:2);size++)for(int shade=0;shade<count;shade++)
            for(int tint=0;tint<com.vandorlabs.tiles.GlassTextures.TINT_COUNT;tint++)for(int frame=0;frame<2;frame++) {
                int index=((size*count+shade)*com.vandorlabs.tiles.GlassTextures.TINT_COUNT+tint)*2+frame;
                variants[index]=new ResourceLocation(VandorLabs.MODID,"configured/glass_"+(diagonal?"diagonal":"regular")+"_"+size+"_"+com.vandorlabs.tiles.GlassTextures.IDS[shade]+"_t"+tint+"_f"+frame);
            }
        ModelLoader.registerItemVariants(item,variants);
        ModelLoader.setCustomMeshDefinition(item,stack->{
            net.minecraft.nbt.NBTTagCompound tag=stack.getSubCompound(diagonal?"BlockEntityTag":"ProgrammableGlassSettings");
            int shade=tag==null?0:com.vandorlabs.tiles.GlassTextures.clamp(tag.getInteger(diagonal?"GlassShade":"Shade"));
            int size=diagonal?0:tag==null?1:Math.max(0,Math.min(1,tag.getInteger("Size")));
            String tintKey=diagonal?"GlassTint":"Tint",frameKey=diagonal?"GlassFramed":"Framed";
            int tint=tag==null||!tag.hasKey(tintKey,3)?1:com.vandorlabs.tiles.GlassTextures.clampTint(tag.getInteger(tintKey));
            boolean frame=tag==null||!tag.hasKey(frameKey)||tag.getBoolean(frameKey);
            return new ModelResourceLocation(variants[((size*count+shade)*com.vandorlabs.tiles.GlassTextures.TINT_COUNT+tint)*2+(frame?1:0)],"inventory");
        });
    }

    @SideOnly(Side.CLIENT)
    private static void registerHousingItemModels(Block block, Item item) {
        String id = block.getRegistryName().getResourcePath();
        ResourceLocation[] variants = new ResourceLocation[
                com.vandorlabs.tiles.ScreenHousingTextures.IDS.length];
        for (int i = 0; i < variants.length; i++)
            variants[i] = new ResourceLocation(VandorLabs.MODID,
                    "configured/" + id + "_"
                            + com.vandorlabs.tiles.ScreenHousingTextures.IDS[i]);
        ModelLoader.registerItemVariants(item, variants);
        if(block==PROGRAMMABLE_BLOCK)registerAppliancePresets(item,false);
        ModelLoader.setCustomMeshDefinition(item, stack -> {
            int preset=com.vandorlabs.items.AppliancePresets.matching(stack);if(preset>=0)return new ModelResourceLocation("vandorlabs:appliances/"+com.vandorlabs.appliance.ApplianceCatalog.IDS[preset],"inventory");
            net.minecraft.nbt.NBTTagCompound tag = stack.getSubCompound("BlockEntityTag");
            int choice = tag == null || !tag.hasKey(com.vandorlabs.persistence.SaveSchema.Screen.HOUSING_TEXTURE,3)
                    ? (block instanceof BlockProgrammableStorage ? com.vandorlabs.tiles.ScreenHousingTextures.DEFAULT_STORAGE : block instanceof BlockProgrammableTrapdoor ? com.vandorlabs.tiles.ScreenHousingTextures.DEFAULT_TRAPDOOR : block == PROGRAMMABLE_BLOCK ? com.vandorlabs.tiles.ScreenHousingTextures.DEFAULT_PROGRAMMABLE_BLOCK : 0)
                    : com.vandorlabs.tiles.ScreenHousingTextures.clamp(tag.getInteger(com.vandorlabs.persistence.SaveSchema.Screen.HOUSING_TEXTURE));
            return new ModelResourceLocation(variants[com.vandorlabs.tiles.ScreenHousingTextures.localIndex(choice)], "inventory");
        });
    }

    @SideOnly(Side.CLIENT)
    private static void registerSlabItemModels(Item item) {
        ResourceLocation[] variants = new ResourceLocation[
                com.vandorlabs.tiles.ScreenHousingTextures.IDS.length * 2];
        for (int i = 0; i < com.vandorlabs.tiles.ScreenHousingTextures.IDS.length; i++) {
            String id = com.vandorlabs.tiles.ScreenHousingTextures.IDS[i];
            variants[i * 2] = new ResourceLocation(VandorLabs.MODID,
                    "configured/programmable_slab_" + id + "_fit");
            variants[i * 2 + 1] = new ResourceLocation(VandorLabs.MODID,
                    "configured/programmable_slab_" + id + "_tile");
        }
        ModelLoader.registerItemVariants(item, variants);
        registerAppliancePresets(item,true);
        ModelLoader.setCustomMeshDefinition(item, stack -> {
            int preset=com.vandorlabs.items.AppliancePresets.matching(stack);if(preset>=0)return new ModelResourceLocation("vandorlabs:appliances/"+com.vandorlabs.appliance.ApplianceCatalog.IDS[preset],"inventory");
            net.minecraft.nbt.NBTTagCompound tag = stack.getSubCompound("BlockEntityTag");
            int choice = tag == null ? 0 : com.vandorlabs.tiles.ScreenHousingTextures.clamp(
                    tag.getInteger(com.vandorlabs.persistence.SaveSchema.Screen.HOUSING_TEXTURE));
            boolean tileSides = tag == null || !tag.hasKey("SlabTileSides", 1)
                    || tag.getBoolean("SlabTileSides");
            return new ModelResourceLocation(variants[com.vandorlabs.tiles.ScreenHousingTextures.localIndex(choice) * 2 + (tileSides ? 1 : 0)],
                    "inventory");
        });
    }

    @SideOnly(Side.CLIENT)
    private static void registerAppliancePresets(Item item,boolean slab){java.util.List<ResourceLocation> names=new java.util.ArrayList<>();for(int i=0;i<4;i++)if(com.vandorlabs.appliance.ApplianceCatalog.slab(i)==slab)names.add(new ResourceLocation("vandorlabs","appliances/"+com.vandorlabs.appliance.ApplianceCatalog.IDS[i]));ModelLoader.registerItemVariants(item,names.toArray(new ResourceLocation[0]));}

    @SideOnly(Side.CLIENT)
    private static void registerLightItemModels(Block block,Item item) {
        String blockId=block.getRegistryName().getResourcePath();
        ResourceLocation[] variants = new ResourceLocation[
                com.vandorlabs.tiles.ProgrammableLightTextures.IDS.length * 2];
        for (int i = 0; i < com.vandorlabs.tiles.ProgrammableLightTextures.IDS.length; i++) {
            String id = com.vandorlabs.tiles.ProgrammableLightTextures.IDS[i];
            variants[i * 2] = new ResourceLocation(VandorLabs.MODID,
                    "configured/"+blockId+"_" + id + "_off");
            variants[i * 2 + 1] = new ResourceLocation(VandorLabs.MODID,
                    "configured/"+blockId+"_" + id + "_on");
        }
        ModelLoader.registerItemVariants(item, variants);
        ModelLoader.setCustomMeshDefinition(item, stack -> {
            net.minecraft.nbt.NBTTagCompound tag = stack.getSubCompound("BlockEntityTag");
            int choice = tag == null ? 0
                    : com.vandorlabs.tiles.ProgrammableLightTextures.clamp(
                            tag.getInteger("LightTexture"));
            boolean lit = tag == null || ((!tag.hasKey("LightOn")
                    || tag.getBoolean("LightOn"))
                    && (!tag.hasKey("LightLevel", 3) || tag.getInteger("LightLevel") > 0));
            return new ModelResourceLocation(variants[com.vandorlabs.tiles.ScreenHousingTextures.localIndex(choice) * 2 + (lit ? 1 : 0)],
                    "inventory");
        });
    }

    @SideOnly(Side.CLIENT)
    private static ModelResourceLocation doorItemModel(net.minecraft.item.ItemStack stack) {
        net.minecraft.nbt.NBTTagCompound tag = stack.getSubCompound("SpaceDoorSettings");
        if(tag==null && stack.getItem() instanceof com.vandorlabs.items.ItemLargeProgrammableDoor){
            tag=new net.minecraft.nbt.NBTTagCompound();
            tag.setInteger("SpaceDesign",com.vandorlabs.tiles.TileEntitySpaceDoor.DEFAULT_LARGE_DESIGN);
        }
        com.vandorlabs.persistence.SpaceDoorData data =
                com.vandorlabs.persistence.SpaceDoorData.read(
                        new com.vandorlabs.persistence.NbtPrimitiveData(
                                tag == null ? new net.minecraft.nbt.NBTTagCompound() : tag));
        return new ModelResourceLocation(VandorLabs.MODID + ":"
                + com.vandorlabs.render.SpaceDoorModels.itemModel(data,
                        stack.getItem() instanceof com.vandorlabs.items.ItemLargeProgrammableDoor), "inventory");
    }

    @SubscribeEvent
    @SideOnly(Side.CLIENT)
    public static void onModelBake(ModelBakeEvent event) {
        com.vandorlabs.client.GlassFrameChunks.reload();
        com.vandorlabs.client.DoorRenderModels.clear();
        com.vandorlabs.client.DiagonalWallMeshCache.clear();
        com.vandorlabs.client.CornerWallMeshes.clear();
        String[] shapes={"programmable_storage","programmable_block","programmable_trapdoor","programmable_diagonal_trapdoor",
                "programmable_trigger_block","programmable_wall","programmable_diagonal_wall",
                "programmable_porthole_wall","programmable_porthole_block","programmable_slab"};
        for(String shape:shapes)for(String suffix:shape.equals("programmable_slab")?new String[]{"_fit","_tile"}:new String[]{""}) {
            ModelResourceLocation source=new ModelResourceLocation("vandorlabs:configured/"+shape+"_dark_wall_panel"+suffix,"inventory");
            net.minecraft.client.renderer.block.model.IBakedModel base=event.getModelRegistry().getObject(source);
            if(base==null)continue;
            for(int i=com.vandorlabs.tiles.ScreenHousingTextures.LEGACY_COUNT;i<com.vandorlabs.tiles.ScreenHousingTextures.IDS.length;i++) {
                ModelResourceLocation target=new ModelResourceLocation("vandorlabs:configured/"+shape+"_"+com.vandorlabs.tiles.ScreenHousingTextures.IDS[i]+suffix,"inventory");
                event.getModelRegistry().putObject(target,shape.equals("programmable_storage") ? new com.vandorlabs.client.RetexturedItemModel(base,i) : new com.vandorlabs.client.RetexturedItemModel(base,
                    net.minecraft.client.Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(com.vandorlabs.tiles.ScreenHousingTextures.texture(i))));
            }
        }

        for(ModelResourceLocation location:new java.util.ArrayList<>(event.getModelRegistry().getKeys())) {
            if(VandorLabs.MODID.equals(location.getResourceDomain())&&(location.getResourcePath().equals("programmable_chair")||location.getResourcePath().startsWith("configured/programmable_chair_")))
                event.getModelRegistry().putObject(location,new com.vandorlabs.client.ChairAngleModel(event.getModelRegistry().getObject(location)));
            if(VandorLabs.MODID.equals(location.getResourceDomain()) && (location.getResourcePath().equals("luxury_seat")||location.getResourcePath().equals("military_seat")))
                event.getModelRegistry().putObject(location,new com.vandorlabs.client.ConnectedSeatModel(event.getModelRegistry().getObject(location)));
        }
        for(ModelResourceLocation location:new java.util.ArrayList<>(event.getModelRegistry().getKeys())) {
            Block control=Block.REGISTRY.getObject(new net.minecraft.util.ResourceLocation(location.getResourceDomain(),location.getResourcePath()));
            if(control instanceof BlockSignalControl && ((BlockSignalControl)control).hasAdjustableBase())
                event.getModelRegistry().putObject(location,new com.vandorlabs.client.SignalControlModel(event.getModelRegistry().getObject(location),(BlockSignalControl)control));
        }
        net.minecraft.client.renderer.block.model.IBakedModel[] throttles=new net.minecraft.client.renderer.block.model.IBakedModel[3];
        for(int i=0;i<3;i++)throttles[i]=event.getModelRegistry().getObject(new ModelResourceLocation("vandorlabs:"+BlockSignalControl.TYPES[i],"inventory"));
        if(throttles[0]!=null && throttles[1]!=null && throttles[2]!=null)event.getModelRegistry().putObject(new ModelResourceLocation("vandorlabs:thruster_lever","inventory"),new com.vandorlabs.client.ThrottleItemModel(throttles));
        // Snapshot both lever families before wrapping either legacy size ID.
        java.util.Map<ModelResourceLocation,net.minecraft.client.renderer.block.model.IBakedModel> powerModels=new java.util.HashMap<>();
        for(ModelResourceLocation location:event.getModelRegistry().getKeys())if(location.getResourceDomain().equals(VandorLabs.MODID) && (location.getResourcePath().equals("small_power_lever") || location.getResourcePath().equals("large_power_lever") || location.getResourcePath().equals("compact_power_lever") || location.getResourcePath().equals("industrial_power_lever")))powerModels.put(location,event.getModelRegistry().getObject(location));
        for(ModelResourceLocation location:powerModels.keySet()){
            boolean twin=location.getResourcePath().equals("small_power_lever") || location.getResourcePath().equals("large_power_lever");
            String smallId=twin?"small_power_lever":"compact_power_lever",largeId=twin?"large_power_lever":"industrial_power_lever";
            net.minecraft.client.renderer.block.model.IBakedModel small=powerModels.get(new ModelResourceLocation("vandorlabs:"+smallId,location.getVariant()));
            net.minecraft.client.renderer.block.model.IBakedModel large=powerModels.get(new ModelResourceLocation("vandorlabs:"+largeId,location.getVariant()));
            if(small!=null && large!=null)event.getModelRegistry().putObject(location,new com.vandorlabs.client.PowerLeverModel(small,large,location.getResourcePath().equals(largeId)?1:0));
        }
        for(ModelResourceLocation location:new java.util.ArrayList<>(event.getModelRegistry().getKeys())){
            Block binary=Block.REGISTRY.getObject(new ResourceLocation(location.getResourceDomain(),location.getResourcePath()));
            if(binary instanceof BlockIndustrialLever || binary instanceof BlockMountedSwitch)event.getModelRegistry().putObject(location,new com.vandorlabs.client.MountedBinaryControlModel(event.getModelRegistry().getObject(location),binary));
        }
        com.vandorlabs.client.ProgrammableHousingModel cube = null, slab = null;
        com.vandorlabs.client.ProgrammableStairsModel.Bake stairBake = new com.vandorlabs.client.ProgrammableStairsModel.Bake();
        for (ModelResourceLocation location : new java.util.ArrayList<>(
                event.getModelRegistry().getKeys())) {
            if (!VandorLabs.MODID.equals(location.getResourceDomain())
                    || "inventory".equals(location.getVariant())) continue;
            String path = location.getResourcePath();
            if ("programmable_glass".equals(path)) {
                event.getModelRegistry().putObject(location,new com.vandorlabs.client.GlassFrameModel(event.getModelRegistry().getObject(location)));
                continue;
            }
            if (Block.REGISTRY.getObject(new ResourceLocation(location.getResourceDomain(),path)) instanceof BlockConfigurableSpaceDoor) {
                event.getModelRegistry().putObject(location,new com.vandorlabs.client.DoorChunkModel(
                        event.getModelRegistry().getObject(location)));
                continue;
            }
            if ("programmable_wall".equals(path)) {
                event.getModelRegistry().putObject(location,new com.vandorlabs.client.WallChunkModel(
                        event.getModelRegistry().getObject(location)));
                continue;
            }
            if ("programmable_diagonal_wall".equals(path) || "programmable_diagonal_glass".equals(path)) {
                event.getModelRegistry().putObject(location,new com.vandorlabs.client.DiagonalWallModel(
                        event.getModelRegistry().getObject(location)));
                continue;
            }
            if ("programmable_stairs".equals(path)) {
                event.getModelRegistry().putObject(location,stairBake.wrap(
                        event.getModelRegistry().getObject(location)));
                continue;
            }
            if ("programmable_storage".equals(path)) {
                event.getModelRegistry().putObject(location, new com.vandorlabs.client.ProgrammableHousingModel(
                        event.getModelRegistry().getObject(location), false, true));
                continue;
            }
            if (!"programmable_block".equals(path) && !"programmable_slab".equals(path)) continue;
            net.minecraft.client.renderer.block.model.IBakedModel original =
                    event.getModelRegistry().getObject(location);
            if (original == null) continue;
            if ("programmable_block".equals(path)) {
                if (cube == null) cube = new com.vandorlabs.client.ProgrammableHousingModel(original,false);
                event.getModelRegistry().putObject(location,cube);
            } else {
                if (slab == null) slab = new com.vandorlabs.client.ProgrammableHousingModel(original,true);
                event.getModelRegistry().putObject(location,slab);
            }
        }
        for (ModelResourceLocation location : new java.util.ArrayList<>(
                event.getModelRegistry().getKeys())) {
            if (!VandorLabs.MODID.equals(location.getResourceDomain())) continue;
            String path = location.getResourcePath();
            if (!(path.startsWith("rocket_thruster") || path.startsWith("ion_drive")
                    || path.startsWith("plasma_vent") || path.startsWith("impulse_engine")
                    || path.startsWith("antigravity_plate") || path.startsWith("repulsor_array")
                    || path.startsWith("vertical_hover_thruster")))
                continue;
            net.minecraft.client.renderer.block.model.IBakedModel model =
                    event.getModelRegistry().getObject(location);
            if (model != null) event.getModelRegistry().putObject(location,
                    new com.vandorlabs.client.PropulsionSideModel(model));
        }
        for(ModelResourceLocation location:new java.util.ArrayList<>(event.getModelRegistry().getKeys())) {
            String path=location.getResourcePath();
            if("vandorlabs".equals(location.getResourceDomain()) && "inventory".equals(location.getVariant()) && path.startsWith("configured/programmable_") && !path.startsWith("configured/programmable_chair")) {
                net.minecraft.client.renderer.block.model.IBakedModel base=event.getModelRegistry().getObject(location);
                if(base!=null)event.getModelRegistry().putObject(location,new com.vandorlabs.client.ConfiguredMaterialItemModel(base,path.startsWith("configured/programmable_light")));
            }
        }
        ModelResourceLocation diagonalScreenItem=new ModelResourceLocation("vandorlabs:programmable_diagonal_screen","inventory");
        ModelResourceLocation displayArmItem=new ModelResourceLocation("vandorlabs:programmable_display_arm","inventory");
        if(event.getModelRegistry().getObject(displayArmItem)!=null)
            event.getModelRegistry().putObject(displayArmItem,new com.vandorlabs.client.DisplayArmItemModel(event.getModelRegistry().getObject(displayArmItem)));
        if(event.getModelRegistry().getObject(diagonalScreenItem)!=null)
            event.getModelRegistry().putObject(diagonalScreenItem,new com.vandorlabs.client.DiagonalScreenItemModel(event.getModelRegistry().getObject(diagonalScreenItem)));
        ModelResourceLocation stairItem=new ModelResourceLocation("vandorlabs:programmable_stairs","inventory");
        if (event.getModelRegistry().getObject(stairItem)!=null)
            event.getModelRegistry().putObject(stairItem,stairBake.wrap(event.getModelRegistry().getObject(stairItem)));
        for (int design = 0; design < com.vandorlabs.tiles.TileEntitySpaceDoor.DESIGNS.length;
                design++) for (String detail : com.vandorlabs.tiles.TileEntitySpaceDoor.DETAILS)
            for (boolean framed : new boolean[]{false, true})
                for (boolean sliding : new boolean[]{false, true})
                    for (boolean hinges : new boolean[]{false, true}) {
                        if (sliding && !hinges) continue;
                        String model = com.vandorlabs.tiles.TileEntitySpaceDoor.modelId(
                                design, sliding, framed) + "_left_leaf"
                                + (!sliding && !hinges ? "_no_hinges" : "");
                        ModelResourceLocation location = new ModelResourceLocation(
                                VandorLabs.MODID + ":detailed_doors/" + detail + "/" + model,
                                "inventory");
                        net.minecraft.client.renderer.block.model.IBakedModel baked =
                                event.getModelRegistry().getObject(location);
                        if (baked != null) event.getModelRegistry().putObject(location,
                                new com.vandorlabs.client.ScaledDoorItemModel(baked,design==29));
                    }
        com.vandorlabs.client.ConfiguredPickItemModels.install(event);
    }

    @SideOnly(Side.CLIENT)
    private static void registerChairItemModels(Item item) {
        ResourceLocation[] variants = new ResourceLocation[
                BlockBridgeChair.Style.values().length * BlockBridgeChair.Height.values().length];
        for (int style = 0; style < BlockBridgeChair.Style.values().length; style++)
            for (int height = 0; height < BlockBridgeChair.Height.values().length; height++) {
                String name = "configured/programmable_chair_"
                        + BlockBridgeChair.Style.byIndex(style).id;
                if (height != 1)
                    name += "_" + BlockBridgeChair.Height.byIndex(height).getName();
                variants[style * 3 + height] = new ResourceLocation(VandorLabs.MODID, name);
            }
        ModelLoader.registerItemVariants(item, variants);
        ModelLoader.setCustomMeshDefinition(item, stack -> {
            net.minecraft.nbt.NBTTagCompound tag = stack.getSubCompound("BlockEntityTag");
            int style = tag == null ? 0 : tag.getInteger("ChairStyle");
            int height = tag == null || !tag.hasKey("ChairHeight", 3)
                    ? 1 : tag.getInteger("ChairHeight");
            return new ModelResourceLocation(variants[BlockBridgeChair.Style.byIndex(style)
                    .ordinal() * 3 + BlockBridgeChair.Height.byIndex(height).ordinal()], "inventory");
        });
    }

    @SideOnly(Side.CLIENT)
    private static void registerSpaceDoorModels(BlockConfigurableSpaceDoor block,Item item) {
        ModelLoader.setCustomStateMapper(block,new StateMap.Builder().ignore(BlockVandorDoor.POWERED).build());
        String[] details=com.vandorlabs.tiles.TileEntitySpaceDoor.DETAILS;
        if(block instanceof BlockLargeProgrammableDoor){
            for(int design=0;design<com.vandorlabs.tiles.TileEntitySpaceDoor.DESIGNS.length;design++)
                for(String detail:details)for(boolean sliding:new boolean[]{false,true})for(boolean framed:new boolean[]{false,true})
                    for(boolean hinges:new boolean[]{false,true}){
                        if(sliding && !hinges)continue;
                        String model="large_"+com.vandorlabs.tiles.TileEntitySpaceDoor.modelId(design,sliding,framed)+"_left_leaf"+(!sliding && !hinges?"_no_hinges":"");
                        ModelLoader.registerItemVariants(item,new ResourceLocation(VandorLabs.MODID+":detailed_doors/"+detail+"/"+model));
                    }
        }
        for (boolean sliding:new boolean[]{false,true}) {
        for (int d=0;d<com.vandorlabs.tiles.TileEntitySpaceDoor.DESIGNS.length;d++) for (int l=0;l<3;l++)
            for (boolean framed:new boolean[]{false,true}) for (boolean paired:new boolean[]{false,true})
                for (boolean right:new boolean[]{false,true}) for (int part=0;part<3;part++) {
                    if (part==2 && !com.vandorlabs.tiles.TileEntitySpaceDoor.hasGlassDesign(d)) continue;
                    String name=com.vandorlabs.tiles.TileEntitySpaceDoor.modelId(d,sliding,framed)
                            +(paired?"_paired":"")+(right?"_right_":"_left_")
                            +(part==0?"fixed":part==1?"leaf":"glass");
                    int meta=com.vandorlabs.tiles.TileEntitySpaceDoor.metadata(d,l,framed,paired,right,part,sliding);
                    ModelLoader.setCustomModelResourceLocation(item,meta,new ModelResourceLocation(
                            VandorLabs.MODID+":detailed_doors/"+details[Math.min(l,1)]+"/"+name,"inventory"));
                    if (!sliding) ModelLoader.setCustomModelResourceLocation(item,meta+2160,new ModelResourceLocation(
                            VandorLabs.MODID+":detailed_doors/"+details[Math.min(l,1)]+"/"+name+(part==2?"":"_no_hinges"),"inventory"));
                }
        }
    }
}
