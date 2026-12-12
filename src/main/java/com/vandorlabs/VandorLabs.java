package com.vandorlabs;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraft.util.ResourceLocation;
import com.vandorlabs.entity.EntityChairSeat;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntitySlidingDoor;
import org.apache.logging.log4j.Logger;

@Mod(modid = VandorLabs.MODID, name = VandorLabs.NAME, version = VandorLabs.VERSION, acceptedMinecraftVersions = "[1.12.2]")
public class VandorLabs {

    public static final String MODID = "vandorlabs";
    public static final String NAME = "Vandor Labs";
    public static final String VERSION = "3.2.0";
    /** Bump on every test build so logs identify the exact binary. */
    public static final String BUILD_ID = "release-3.2.0";

    @Mod.Instance(MODID)
    public static VandorLabs instance;

    public static final CreativeTabs VANDOR_LABS_TAB = new VandorLabsTab();

    public static Logger logger;

    @SidedProxy(clientSide = "com.vandorlabs.ClientProxy", serverSide = "com.vandorlabs.CommonProxy")
    public static CommonProxy proxy;

    @EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        logger = event.getModLog();
        com.vandorlabs.orbit.OrbitPlanet.register(event.getModConfigurationDirectory());
        com.vandorlabs.persistence.RetiredCockpitGlass.install();
        com.vandorlabs.config.BlockAvailability.initialize(event.getModConfigurationDirectory());
        com.vandorlabs.tiles.FilesystemTextures.initialize(event.getModConfigurationDirectory().toPath().resolve("vandorlabs/textures"));
        proxy.preInit(event);
        com.vandorlabs.tiles.DeferredTileLoad.install();
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityTurntableController.class,"vandorlabs:turntable_controller");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityTurntableSurface.class,"vandorlabs:turntable_surface");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityWirelessRedstone.class,"vandorlabs:wireless_redstone");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityChipAppliance.class,"vandorlabs:chip_appliance");
        GameRegistry.registerTileEntity(com.vandorlabs.exhibits.PlacedTokenTile.class,new ResourceLocation(MODID,"placed_design_token"));
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityTokenSlot.class,"vandorlabs:token_slot");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityModuleRack.class,"vandorlabs:module_rack");
        com.vandorlabs.ports.ResourcePorts.registerTiles();
        GameRegistry.registerTileEntity(com.vandorlabs.programmer.ProgrammerTile.class,"vandorlabs:data_chip_programmer");
        GameRegistry.registerTileEntity(com.vandorlabs.plate.PlateTile.class,"vandorlabs:programmable_pressure_plate");
        GameRegistry.registerTileEntity(com.vandorlabs.coupler.TileCoupler.class,new net.minecraft.util.ResourceLocation(MODID,"square_coupler"));
        GameRegistry.registerTileEntity(com.vandorlabs.copier.CopyControllerTile.class,"vandorlabs:copy_controller");
        GameRegistry.registerTileEntity(com.vandorlabs.gear.GearTileEntity.class,"vandorlabs:modular_gear");
        GameRegistry.registerTileEntity(com.vandorlabs.gear.track.TrackTile.class,"vandorlabs:track");
        EntityRegistry.registerModEntity(new ResourceLocation(MODID,"turntable_display"),com.vandorlabs.turntable.EntityTurntable.class,"turntable_display",3,instance,128,1,false);
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityAutopilot.class,"vandorlabs:autopilot");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityWaypoint.class,"vandorlabs:waypoint");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityPilotSeat.class,"vandorlabs:pilot_seat");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityVehicleController.class,"vandorlabs:vehicle_controller");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityCockpit.class,"vandorlabs:cockpit");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityCockpitPart.class,"vandorlabs:cockpit_part");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityLandingGear.class, "vandorlabs:landing_gear");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor.class, "vandorlabs:programmable_trapdoor");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityProgrammableDiagonalTrapdoor.class,"vandorlabs:programmable_diagonal_trapdoor");
        GameRegistry.registerTileEntity(TileEntitySlidingDoor.class, "vandorlabs:sliding_door");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityProgrammableGlass.class, "vandorlabs:programmable_glass");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityLargeProgrammableDoor.class,"vandorlabs:large_programmable_door");
        GameRegistry.registerTileEntity(com.vandorlabs.segmented.SegmentedDoorTile.class,"vandorlabs:segmented_door");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntitySpaceDoor.class, "vandorlabs:programmable_door");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityRampController.class, "vandorlabs:programmable_ramp");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityControlledRamp.class, "vandorlabs:controlled_ramp");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityProgrammableStorage.class, "vandorlabs:programmable_storage");
        GameRegistry.registerTileEntity(TileEntityAnimatedScreenSelector.class, "vandorlabs:programmable_viewscreen");
        GameRegistry.registerTileEntity(com.vandorlabs.robot.RobotArmTile.class,new ResourceLocation(MODID,"robot_arm"));
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityDisplayArm.class, "vandorlabs:programmable_display_arm");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityProgrammableTrigger.class,
                "vandorlabs:programmable_trigger_block");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityProgrammableLight.class, "vandorlabs:programmable_light");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityProgrammableChair.class, "vandorlabs:programmable_chair");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityConnectedSeat.class, "vandorlabs:connected_seat");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntitySignalControl.class, "vandorlabs:signal_control");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityRedstoneChannel.class, "vandorlabs:redstone_channel");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityRedstoneLight.class, "vandorlabs:redstone_light");
        EntityRegistry.registerModEntity(new ResourceLocation(MODID, "chair_seat"),
                EntityChairSeat.class, "chair_seat", 1, this, 32, 10, false);
        EntityRegistry.registerModEntity(new ResourceLocation(MODID, "ground_vehicle"),
                com.vandorlabs.vehicle.EntityGroundVehicle.class, "ground_vehicle", 2, this, 128, 2, true);
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityCanopy.class,"vandorlabs:canopy");
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new com.vandorlabs.canopy.CanopyInteractions());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.vandorlabs.world.NextTick.class);
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityMatterInfuser.class,"vandorlabs:programmable_matter_infuser");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityBattery.class,"vandorlabs:battery");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityAPU.class,"vandorlabs:apu");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityHexTank.class,"vandorlabs:hex_tank");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityConstructor.class,"vandorlabs:constructor");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityNavigationTable.class,"vandorlabs:navigation_table");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntityConstructorPart.class,"vandorlabs:constructor_part");
        GameRegistry.registerTileEntity(com.vandorlabs.tiles.TileEntitySkiLandingGear.class,"vandorlabs:ski_landing_gear");
        GameRegistry.registerTileEntity(com.vandorlabs.circuit.CircuitTile.class,new ResourceLocation(MODID,"circuit"));
        GameRegistry.registerTileEntity(com.vandorlabs.circuit.MultiplexerTile.class,new ResourceLocation(MODID,"multiplexer"));
        PacketHandler.register();
        logger.info("Vandor Labs pre-initialization: engaging warp drive...");
    }

    @EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        com.vandorlabs.compat.WorldEditRotationCompat.install();
    }

    @EventHandler
    public void serverAboutToStart(net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent event){com.vandorlabs.persistence.RetiredCockpitGlass.begin(event.getServer());}

    @EventHandler
    public void serverStarted(net.minecraftforge.fml.common.event.FMLServerStartedEvent event){
        if(Boolean.getBoolean("vandorlabs.armMachineChecks"))com.vandorlabs.vehicle.MachineBlockChecks.run(net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(0));
        if(!System.getProperty("vandorlabs.blockRenameCheck","").isEmpty())try{com.vandorlabs.persistence.BlockRenameChecks.run(net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(0),System.getProperty("vandorlabs.blockRenameCheck"));}catch(Exception failure){throw new IllegalStateException("Block rename migration checks",failure);}
        if(!System.getProperty("vandorlabs.retiredGlassCheck","").isEmpty())try{com.vandorlabs.persistence.RetiredGlassChecks.run(net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(0),System.getProperty("vandorlabs.retiredGlassCheck"));}catch(Exception failure){throw new IllegalStateException("Retired glass migration checks",failure);}
        if(Boolean.getBoolean("vandorlabs.reactorGlassChecks")){
            net.minecraft.world.WorldServer world=net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(0);
            try{com.vandorlabs.vehicle.MekanismReactorGlassChecks.run(world,net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world));}catch(Exception failure){throw new IllegalStateException("Reactor glass checks",failure);}
        }
        if(Boolean.getBoolean("vandorlabs.foreignBuildingChecks")){
            net.minecraft.world.WorldServer world=net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(0);
            com.vandorlabs.vehicle.ForeignBuildingChecks.run(world,net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world));
        }
        if(Boolean.getBoolean("vandorlabs.forgeMatrixChecks"))
            com.vandorlabs.vehicle.VehicleWorldRuntimeChecks.verifyForgeHooks();
        if(Boolean.getBoolean("vandorlabs.vehicleWorldCompatibilityChecks"))
            com.vandorlabs.vehicle.VehicleWorldRuntimeChecks.run(net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(0));
        if(Boolean.getBoolean("vandorlabs.programmablePlateChecks")){
            net.minecraft.world.WorldServer world=net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(0);
            com.vandorlabs.construction.FrameMachineRuntimeChecks.runPlate(world);
        }
        if(Boolean.getBoolean("vandorlabs.machineFrameChecks")){
            net.minecraft.world.WorldServer world=net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(0);
            net.minecraft.entity.player.EntityPlayerMP player=net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world);player.capabilities.isCreativeMode=true;
            com.vandorlabs.construction.FrameMachineRuntimeChecks.run(world,player);
        }
    }

    @EventHandler
    public void init(FMLInitializationEvent event) {
        NetworkRegistry.INSTANCE.registerGuiHandler(instance, new GuiHandler());
        proxy.init(event);
        logger.info("Vandor Labs initialized. Boldly going... build " + BUILD_ID);
    }
}
