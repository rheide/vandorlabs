package com.vandorlabs;

import com.vandorlabs.client.TEAnimatedScreenSelector;
import com.vandorlabs.client.TESlidingDoor;
import com.vandorlabs.client.TEControlledRamp;
import com.vandorlabs.client.ReproLab;
import com.vandorlabs.client.RenderChairSeat;
import com.vandorlabs.client.ParticleThrusterStream;
import com.vandorlabs.entity.EntityChairSeat;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntitySlidingDoor;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.client.model.obj.OBJLoader;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class ClientProxy extends CommonProxy {
    @Override public void navigationChanged(net.minecraft.util.math.BlockPos pos,int action){com.vandorlabs.client.NavigationMapRenderer.changed(pos,action);}
    @Override public void navigationChanged(net.minecraft.util.math.BlockPos pos){com.vandorlabs.client.NavigationMapRenderer.changed(pos);}
    @Override public void vehicleNavigationImage(com.vandorlabs.network.MessageVehicleNavigationImage packet){net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(()->com.vandorlabs.client.NavigationMapRenderer.receive(packet));}
    @Override public void navigationChanged(net.minecraft.tileentity.TileEntity tile,int action){com.vandorlabs.client.NavigationMapRenderer.changed(tile,action);}
    @Override public void orbitMapping(com.vandorlabs.network.MessageOrbit message){net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(()->com.vandorlabs.client.OrbitView.accept(message));}
    @Override public void cruiseTerrain(com.vandorlabs.network.MessageCruiseTerrain image){net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(()->com.vandorlabs.client.CruiseSky.receive(image));}
    @Override public void navigationImage(com.vandorlabs.network.MessageNavigationImage packet){net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(()->com.vandorlabs.client.NavigationMapRenderer.receive(packet));}
    @Override public void coreAppearanceChanged(com.vandorlabs.tiles.TileEntityConstructor tile){com.vandorlabs.gear.client.CoreArmHandoff.register(tile);com.vandorlabs.client.constructors.SynthesisTowerRenderer.observe(tile);}
    @Override public void coreRenderTransferChanged(com.vandorlabs.gear.GearTileEntity tile){com.vandorlabs.gear.client.CoreArmHandoff.changed(tile);}
    @Override public void armPayloadAppearanceChanged(com.vandorlabs.gear.GearTileEntity tile,com.vandorlabs.gear.ArmPayload previous){
        net.minecraft.client.Minecraft client=net.minecraft.client.Minecraft.getMinecraft();
        if(!client.isCallingFromMinecraftThread()||tile.getWorld()!=client.world||client.world==null||client.world.getTileEntity(tile.getPos())!=tile)return;
        com.vandorlabs.client.constructors.CoreArmVisualIdentity.changed(tile,previous);
    }
    @Override public void moduleRackUpdated(com.vandorlabs.tiles.TileEntityModuleRack tile,
            int previousMask, long[] previousSequences, boolean initial) {
        com.vandorlabs.client.ModuleRackAnimation.updated(tile, previousMask, previousSequences, initial);
    }
    @Override public void moduleRackRemoved(com.vandorlabs.tiles.TileEntityModuleRack tile) {
        com.vandorlabs.client.ModuleRackAnimation.removed(tile);
    }
    @Override public double segmentedSelectionPose(com.vandorlabs.segmented.SegmentedDoorTile tile){net.minecraft.world.World physical=tile.getWorld();while(physical instanceof com.vandorlabs.vehicle.VehicleWorld)physical=((com.vandorlabs.vehicle.VehicleWorld)physical).parent;return physical.isRemote?com.vandorlabs.client.segmented.SegmentedDoorVisuals.pose(tile,1):super.segmentedSelectionPose(tile);}
    @Override public void segmentedAppearanceChanged(com.vandorlabs.segmented.SegmentedDoorTile tile){com.vandorlabs.client.SegmentedGateContexts.changed(tile);com.vandorlabs.client.segmented.SegmentedDoorChunks.changed(tile);}
    @Override public void segmentedGateMasks(com.vandorlabs.segmented.SegmentedDoorTile root,double pose,int[] out){if(!root.getWorld().isRemote){super.segmentedGateMasks(root,pose,out);return;}com.vandorlabs.client.SegmentedGateContexts.Prepared prepared=com.vandorlabs.client.SegmentedGateContexts.prepare(root);java.util.Arrays.fill(out,0);if(prepared!=null&&prepared.context!=null)com.vandorlabs.segmented.SegmentedDoorGateRays.masks(prepared.context,pose,prepared.leftPose(net.minecraft.client.Minecraft.getMinecraft().getRenderPartialTicks()),prepared.rightPose(net.minecraft.client.Minecraft.getMinecraft().getRenderPartialTicks()),prepared.rotation,out);}
    @Override public int segmentedRenderFlags(com.vandorlabs.segmented.SegmentedDoorTile tile){com.vandorlabs.client.SegmentedGateContexts.Prepared prepared=com.vandorlabs.client.SegmentedGateContexts.prepare(tile);return prepared==null?2:prepared.flags;}
    @Override public boolean canSampleDisplayPower(){return net.minecraft.client.Minecraft.getMinecraft().isCallingFromMinecraftThread();}
    @Override public void surfaceAppearanceChanged(com.vandorlabs.tiles.TileEntityTurntableSurface tile){com.vandorlabs.client.SurfaceArmClients.changed(tile);}
    @Override public void canopyAppearanceChanged(com.vandorlabs.tiles.TileEntityCanopy tile){com.vandorlabs.client.FixedCanopyChunks.changed(tile);}
    @Override public void glassTileLoaded(com.vandorlabs.tiles.TileEntityProgrammableGlass tile){com.vandorlabs.client.CornerGlassRefresh.loaded(tile);}
    @Override public void cornerTileLoaded(net.minecraft.tileentity.TileEntity tile){com.vandorlabs.client.CornerGlassRefresh.loaded(tile);}
    @Override public void glassFrameAppearanceChanged(com.vandorlabs.tiles.TileEntityProgrammableGlass tile){com.vandorlabs.client.GlassFrameChunks.changed(tile);com.vandorlabs.client.GlassPaneTerrain.changed(tile);com.vandorlabs.client.TEAnimatedScreenSelector.portholeChanged(tile);}
    @Override public void glassLightRefreshNeeded(com.vandorlabs.tiles.TileEntityProgrammableGlass tile){if(tile.getWorld()!=null&&tile.getWorld().isRemote)com.vandorlabs.client.GlassLightUpdates.schedule(tile);else super.glassLightRefreshNeeded(tile);}
    @Override public void portholeGeometryChanged(com.vandorlabs.tiles.TileEntityAnimatedScreenSelector tile){com.vandorlabs.client.TEAnimatedScreenSelector.portholeChanged(tile);com.vandorlabs.client.PortholeRetained.changed(tile);}
    @Override public void portholeAppearanceChanged(com.vandorlabs.tiles.TileEntityAnimatedScreenSelector tile){com.vandorlabs.client.PortholeRetained.changed(tile);}
    @Override public void lightAppearanceChanged(com.vandorlabs.tiles.TileEntityProgrammableLight tile){com.vandorlabs.client.LightGroupCache.changed(tile);}
    @Override public boolean glassCollectionOnly(com.vandorlabs.tiles.TileEntityProgrammableGlass tile){return com.vandorlabs.client.ProgrammableGlassPasses.collectionOnly(tile);}
    @Override public int glassPanePass(com.vandorlabs.tiles.TileEntityProgrammableGlass tile,int pass){return com.vandorlabs.client.GlassPaneTerrain.renderPass(tile,pass);}
    @Override public net.minecraft.util.math.AxisAlignedBB glassPaneBounds(com.vandorlabs.tiles.TileEntityProgrammableGlass tile,net.minecraft.util.math.AxisAlignedBB bounds){
        net.minecraft.util.math.AxisAlignedBB frame=com.vandorlabs.client.GlassFrameRetained.bounds(tile);
        return frame==null?bounds:bounds.union(frame);
    }
    @Override public int portholeRenderPass(com.vandorlabs.tiles.TileEntityAnimatedScreenSelector tile,int pass){return com.vandorlabs.client.PortholeRetained.renderPass(tile,pass);}
    @Override public net.minecraft.util.math.AxisAlignedBB portholeRenderBounds(com.vandorlabs.tiles.TileEntityAnimatedScreenSelector tile,net.minecraft.util.math.AxisAlignedBB bounds){net.minecraft.util.math.AxisAlignedBB group=com.vandorlabs.client.PortholeRetained.bounds(tile);return group==null?bounds:bounds.union(group);}
    @Override public int vehicleCombinedLight(World world,BlockPos pos,int minimum){return world.isRemote?world.getCombinedLight(pos,minimum):super.vehicleCombinedLight(world,pos,minimum);}
    @Override public void vehicleArmVisualSupport(com.vandorlabs.vehicle.EntityGroundVehicle craft,java.util.List<net.minecraft.util.math.BlockPos> roots){com.vandorlabs.gear.client.GearRenderer.prepareVisualSupport(craft,roots);}
    @Override public double vehicleBodyVisualClock(){return com.vandorlabs.client.VehicleArmVisualMotion.time();}
    @Override public com.vandorlabs.physics.RigidTransform[] vehicleBodyVisuals(com.vandorlabs.vehicle.EntityGroundVehicle craft,long layout,java.util.List<BlockPos> roots,java.util.List<BlockPos> carriers,com.vandorlabs.physics.RigidTransform[] bodies,float partial){return com.vandorlabs.client.VehicleArmVisualMotion.sample(craft,layout,roots,carriers,bodies,partial);}
    @Override public void vehicleBuildingVisuals(com.vandorlabs.vehicle.VehicleWorld world){com.vandorlabs.client.ForeignBuildingVisuals.prepare(world);}
    @Override public double cockpitMotion(com.vandorlabs.tiles.TileEntityCockpit tile,boolean screens,float partial){return com.vandorlabs.client.CockpitVisualMotion.sample(tile,screens,partial);}
    @Override public void gearMotion(com.vandorlabs.network.MessageGearMotion packet){com.vandorlabs.client.GearMotionClient.receive(packet);}
    @Override public void turntablePacket(com.vandorlabs.network.MessageTurntableSnapshot packet){net.minecraft.client.Minecraft mc=net.minecraft.client.Minecraft.getMinecraft();mc.addScheduledTask(()->{if(mc.world==null)return;net.minecraft.entity.Entity raw=mc.world.getEntityByID(packet.entity);if(raw instanceof com.vandorlabs.turntable.EntityTurntable)try{((com.vandorlabs.turntable.EntityTurntable)raw).receive(packet.total,packet.offset,packet.data);}catch(Exception invalid){com.vandorlabs.VandorLabs.logger.warn("Invalid turntable snapshot",invalid);}});}
    @Override public boolean vehicleSnapshotPending(java.util.UUID id){return com.vandorlabs.client.VehicleClient.snapshotPending(id);}
    @Override public void vehiclePacket(com.vandorlabs.vehicle.VehicleNetwork.Packet packet){com.vandorlabs.client.VehicleClient.receive(packet);}
    @Override public String customTexture(int choice){return com.vandorlabs.client.CustomBlockTextures.texture(choice);}
    @Override public double materialAspect(int choice){return com.vandorlabs.client.UnifiedTextureSprites.aspect(net.minecraft.client.Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(com.vandorlabs.tiles.ScreenHousingTextures.texture(choice)));}
    @Override public boolean customDoor(int choice){return com.vandorlabs.client.CustomBlockTextures.isDoor(choice);}
    @Override public void preInit(FMLPreInitializationEvent event) {
        com.vandorlabs.client.GlassLightUpdates.install();
        com.vandorlabs.client.SharedTextureResources.install();
        com.vandorlabs.client.cockpits.CockpitModels.install();
        MinecraftForge.EVENT_BUS.register(new com.vandorlabs.client.CockpitItemModels());
        com.vandorlabs.client.constructors.UniversalConstructorModelCache.preInit();
        com.vandorlabs.programmer.client.ProgrammerModelCache.INSTANCE.register();
        RenderingRegistry.registerEntityRenderingHandler(com.vandorlabs.vehicle.EntityGroundVehicle.class, com.vandorlabs.client.RenderGroundVehicle::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityChairSeat.class, RenderChairSeat::new);
        RenderingRegistry.registerEntityRenderingHandler(com.vandorlabs.turntable.EntityTurntable.class,com.vandorlabs.client.RenderTurntable::new);
        MinecraftForge.EVENT_BUS.register(new com.vandorlabs.client.DiagonalWallMeshCache.Events());
        MinecraftForge.EVENT_BUS.register(new com.vandorlabs.client.ProgrammableArmorTextures.Events());
        MinecraftForge.EVENT_BUS.register(new com.vandorlabs.client.ProgrammableArmorItemModels());
        MinecraftForge.EVENT_BUS.register(new com.vandorlabs.client.CanopyModels());
        OBJLoader.INSTANCE.addDomain(VandorLabs.MODID);
        net.minecraftforge.client.model.ModelLoaderRegistry.registerLoader(new com.vandorlabs.client.UnifiedItemModels());
        MinecraftForge.EVENT_BUS.register(new com.vandorlabs.client.SpaceDoorTextures());
        MinecraftForge.EVENT_BUS.register(new com.vandorlabs.client.UnifiedTextureSprites());
        MinecraftForge.EVENT_BUS.register(new com.vandorlabs.client.OffsetTrapdoorSelection());
        MinecraftForge.EVENT_BUS.register(new com.vandorlabs.client.DiagonalScreenSelection());
    }

    private final com.vandorlabs.client.ThrusterParticleBudget thrusterParticleBudget = new com.vandorlabs.client.ThrusterParticleBudget();
    private boolean allowThrusterParticle(net.minecraft.client.Minecraft minecraft, World world, double x, double y, double z) {
        if (minecraft.effectRenderer == null || world == null || world != minecraft.world || minecraft.isGamePaused()) return false;
        net.minecraft.entity.Entity camera = minecraft.getRenderViewEntity();
        return camera != null && thrusterParticleBudget.allow(world, world.getTotalWorldTime(),
                minecraft.gameSettings.particleSetting, camera.getDistanceSq(x, y, z));
    }

    @Override public void spawnThrusterParticle(World world, BlockPos pos,
            EnumFacing facing, int color, int style, float speed) {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getMinecraft();
        if (!allowThrusterParticle(minecraft, world, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5)) return;
        minecraft.effectRenderer.addEffect(
                new ParticleThrusterStream(world, pos, facing, color, style, speed));
    }

    @Override public void spawnThrusterParticle(World world, double x, double y, double z,
            EnumFacing facing, int color, int style, float speed, float spreadScale) {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getMinecraft();
        if (!allowThrusterParticle(minecraft, world, x, y, z)) return;
        minecraft.effectRenderer.addEffect(new ParticleThrusterStream(world, x, y, z,
                facing, color, style, speed, spreadScale));
    }

    @Override public void spawnRotatedThrusterParticle(World world, double x, double y, double z,
            EnumFacing facing, int color, int style, float speed, float spreadScale, float yaw) {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getMinecraft();
        if (!allowThrusterParticle(minecraft, world, x, y, z)) return;
        ParticleThrusterStream particle = new ParticleThrusterStream(world, x, y, z,
                facing, color, style, speed, spreadScale);
        particle.rotateAround(x, z, yaw);
        minecraft.effectRenderer.addEffect(particle);
    }

    @Override public void spawnMaxwellExhaust(World world,net.minecraft.util.math.Vec3d point,net.minecraft.util.math.Vec3d axis,int width,com.vandorlabs.vehicle.EntityGroundVehicle craft,net.minecraft.util.math.BlockPos core){
        net.minecraft.client.Minecraft mc=net.minecraft.client.Minecraft.getMinecraft();
        net.minecraft.util.math.Vec3d mouth=craft==null?point:craft.toWorld(point,core);
        if(allowThrusterParticle(mc,world,mouth.x,mouth.y,mouth.z))
            mc.effectRenderer.addEffect(new com.vandorlabs.client.ParticleMaxwellExhaust(world,point,axis,width,craft,core));
    }

    @Override public void spawnPosedThrusterParticle(World world, net.minecraft.util.math.Vec3d center,
            EnumFacing facing, net.minecraft.util.math.Vec3d direction, int color, float speed, float spreadScale) {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getMinecraft();
        if (!allowThrusterParticle(minecraft, world, center.x, center.y, center.z)) return;
        ParticleThrusterStream particle = new ParticleThrusterStream(world, center.x, center.y, center.z,
                facing, color, 0, speed, spreadScale);
        particle.pointAlong(center, facing, direction);
        minecraft.effectRenderer.addEffect(particle);
    }

    @Override public void platformMotion(com.vandorlabs.network.MessagePlatformMotion message) {
        net.minecraft.client.Minecraft client=net.minecraft.client.Minecraft.getMinecraft();
        client.addScheduledTask(()->com.vandorlabs.client.PlatformRiderVisuals.receive(message));
    }

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);
        com.vandorlabs.client.ModuleRackAnimation.registerRenderer();
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new com.vandorlabs.client.CommandGlassProfile());
        MinecraftForge.EVENT_BUS.register(new com.vandorlabs.client.ConnectedFluidRenderer.Installer());
        com.vandorlabs.circuit.CircuitRenderer.installItem();
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.circuit.CircuitTile.class,new com.vandorlabs.circuit.CircuitRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.circuit.MultiplexerTile.class,new com.vandorlabs.client.MultiplexerRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityCockpit.class,new com.vandorlabs.client.TECockpit());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityTurntableSurface.class,new com.vandorlabs.client.TETurntableSurface());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityChipAppliance.class,new com.vandorlabs.client.TEChipAppliance());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.exhibits.PlacedTokenTile.class,new com.vandorlabs.client.PlacedTokenRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityTokenSlot.class,new com.vandorlabs.client.TETokenSlot());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.programmer.ProgrammerTile.class,new com.vandorlabs.programmer.client.ProgrammerRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.gear.GearTileEntity.class,new com.vandorlabs.gear.client.GearRenderer());
        MinecraftForge.EVENT_BUS.register(new com.vandorlabs.client.VehicleClient());
        ((net.minecraft.client.resources.IReloadableResourceManager)net.minecraft.client.Minecraft.getMinecraft().getResourceManager())
                .registerReloadListener(manager->{com.vandorlabs.circuit.CircuitRenderer.clear();com.vandorlabs.client.RenderGroundVehicle.reload();TEAnimatedScreenSelector.clearCache();});
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityCanopy.class,new com.vandorlabs.client.TECanopy());
        net.minecraft.block.Block programmableDoor = net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS
                .getValue(new net.minecraft.util.ResourceLocation(VandorLabs.MODID, "programmable_door"));
        if (programmableDoor != null) {
            net.minecraft.client.Minecraft.getMinecraft().getItemColors().registerItemColorHandler(
                    (stack, tintIndex) -> tintIndex == 0 ? 0xA8A8A8 : 0xFFFFFF,
                    net.minecraft.item.Item.getItemFromBlock(programmableDoor),
                    net.minecraft.item.Item.getItemFromBlock(net.minecraft.block.Block.REGISTRY.getObject(new net.minecraft.util.ResourceLocation("vandorlabs","large_programmable_door"))));
        }
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityLandingGear.class, new com.vandorlabs.client.TELandingGear());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor.class, new com.vandorlabs.client.TEProgrammableTrapdoor());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityProgrammableDiagonalTrapdoor.class,new com.vandorlabs.client.TEProgrammableTrapdoor());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntitySlidingDoor.class, new TESlidingDoor());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntitySpaceDoor.class, new TESlidingDoor());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityProgrammableGlass.class,
                new com.vandorlabs.client.TEProgrammableGlass());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.segmented.SegmentedDoorTile.class,new com.vandorlabs.client.segmented.SegmentedDoorRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityControlledRamp.class, new TEControlledRamp());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityAnimatedScreenSelector.class, new TEAnimatedScreenSelector());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.robot.RobotArmTile.class,new com.vandorlabs.client.RobotArmRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityDisplayArm.class, new TEAnimatedScreenSelector());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityHexTank.class,new com.vandorlabs.client.TEHexTank());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityBattery.class,new com.vandorlabs.client.TEBattery());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityConstructor.class,new com.vandorlabs.client.constructors.TEConstructor());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityNavigationTable.class,new com.vandorlabs.client.TENavigationTable());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityProgrammableTrigger.class,
                new TEAnimatedScreenSelector());
        ClientRegistry.bindTileEntitySpecialRenderer(com.vandorlabs.tiles.TileEntityProgrammableLight.class,
                new TEAnimatedScreenSelector());
        if (System.getProperty("vandorlabs.reprolab") != null) {
            MinecraftForge.EVENT_BUS.register(new ReproLab());
        }
    }
}
