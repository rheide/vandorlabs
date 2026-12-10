package com.vandorlabs;

import com.vandorlabs.compat.BetterBuildersWandsCompat;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class CommonProxy {
    public void coreAppearanceChanged(com.vandorlabs.tiles.TileEntityConstructor tile){}
    public void coreRenderTransferChanged(com.vandorlabs.gear.GearTileEntity tile){}
    public void armPayloadAppearanceChanged(com.vandorlabs.gear.GearTileEntity tile,com.vandorlabs.gear.ArmPayload previous){}
    public void moduleRackUpdated(com.vandorlabs.tiles.TileEntityModuleRack tile,
            int previousMask, long[] previousSequences, boolean initial) { }
    public void moduleRackRemoved(com.vandorlabs.tiles.TileEntityModuleRack tile) { }
    public double segmentedSelectionPose(com.vandorlabs.segmented.SegmentedDoorTile tile){return tile.pose(0);}
    public void segmentedAppearanceChanged(com.vandorlabs.segmented.SegmentedDoorTile tile){}
    public void segmentedGateMasks(com.vandorlabs.segmented.SegmentedDoorTile root,double pose,int[] out){com.vandorlabs.segmented.SegmentedDoorGateRays.masks(root,pose,out);}
    public int segmentedRenderFlags(com.vandorlabs.segmented.SegmentedDoorTile tile){return -1;}
    public boolean canSampleDisplayPower(){return true;}
    public void surfaceAppearanceChanged(com.vandorlabs.tiles.TileEntityTurntableSurface tile){}
    public void canopyAppearanceChanged(com.vandorlabs.tiles.TileEntityCanopy tile){}
    public void glassFrameAppearanceChanged(com.vandorlabs.tiles.TileEntityProgrammableGlass tile){}
    public void glassTileLoaded(com.vandorlabs.tiles.TileEntityProgrammableGlass tile){}
    /** Client: a Corner Glass or Corner Wall tile loaded; it renders as a global tile. */
    public void cornerTileLoaded(net.minecraft.tileentity.TileEntity tile){}
    public void glassLightRefreshNeeded(com.vandorlabs.tiles.TileEntityProgrammableGlass tile){com.vandorlabs.tiles.DeferredTileLoad.schedule(tile,tile::refreshPendingLight);}
    public void portholeGeometryChanged(com.vandorlabs.tiles.TileEntityAnimatedScreenSelector tile){}
    public void portholeAppearanceChanged(com.vandorlabs.tiles.TileEntityAnimatedScreenSelector tile){}
    public void lightAppearanceChanged(com.vandorlabs.tiles.TileEntityProgrammableLight tile){}
    public boolean glassCollectionOnly(com.vandorlabs.tiles.TileEntityProgrammableGlass tile){return false;}
    public int glassPanePass(com.vandorlabs.tiles.TileEntityProgrammableGlass tile,int pass){return -1;}
    public net.minecraft.util.math.AxisAlignedBB glassPaneBounds(com.vandorlabs.tiles.TileEntityProgrammableGlass tile,net.minecraft.util.math.AxisAlignedBB bounds){return bounds;}
    public int portholeRenderPass(com.vandorlabs.tiles.TileEntityAnimatedScreenSelector tile,int pass){return -1;}
    public net.minecraft.util.math.AxisAlignedBB portholeRenderBounds(com.vandorlabs.tiles.TileEntityAnimatedScreenSelector tile,net.minecraft.util.math.AxisAlignedBB bounds){return bounds;}
    /** Physical server and integrated-server light reads use only shared APIs. */
    public int vehicleCombinedLight(World world,BlockPos pos,int minimum){return sharedVehicleCombinedLight(world,pos,minimum);}
    public static int sharedVehicleCombinedLight(World world,BlockPos pos,int minimum){
        int sky=0,block=0;boolean skylight=world.provider.hasSkyLight();
        if(world.isBlockLoaded(pos)){
            if(world.getBlockState(pos).useNeighborBrightness()){
                for(EnumFacing face:EnumFacing.VALUES)if(face!=EnumFacing.DOWN){
                    BlockPos neighbor=pos.offset(face);if(!world.isBlockLoaded(neighbor))continue;
                    if(skylight)sky=Math.max(sky,world.getLightFor(net.minecraft.world.EnumSkyBlock.SKY,neighbor));
                    block=Math.max(block,world.getLightFor(net.minecraft.world.EnumSkyBlock.BLOCK,neighbor));
                }
            }else{
                if(skylight)sky=world.getLightFor(net.minecraft.world.EnumSkyBlock.SKY,pos);
                block=world.getLightFor(net.minecraft.world.EnumSkyBlock.BLOCK,pos);
            }
        }
        return (sky<<20)|(Math.max(block,minimum)<<4);
    }
    public void vehicleArmVisualSupport(com.vandorlabs.vehicle.EntityGroundVehicle craft,java.util.List<BlockPos> roots){}
    public double vehicleBodyVisualClock(){return 0;}
    public com.vandorlabs.physics.RigidTransform[] vehicleBodyVisuals(com.vandorlabs.vehicle.EntityGroundVehicle craft,long layout,java.util.List<BlockPos> roots,java.util.List<BlockPos> carriers,com.vandorlabs.physics.RigidTransform[] bodies,float partial){return null;}
    public void vehicleBuildingVisuals(com.vandorlabs.vehicle.VehicleWorld world){}
    public double cockpitMotion(com.vandorlabs.tiles.TileEntityCockpit tile,boolean screens,float partial){return (screens?tile.screenLift:tile.seatSlide).sample(tile.getWorld().getTotalWorldTime()+partial);}
    public void gearMotion(com.vandorlabs.network.MessageGearMotion packet) { }
    public void turntablePacket(com.vandorlabs.network.MessageTurntableSnapshot packet) { }
    public double materialAspect(int choice){return 1;}
    public boolean vehicleSnapshotPending(java.util.UUID id){return false;}
    public void vehiclePacket(com.vandorlabs.vehicle.VehicleNetwork.Packet packet) { }
    public String customTexture(int choice){return "vandorlabs:blocks/dark_wall_panel";}
    public boolean customDoor(int choice){return false;}
    public void platformMotion(com.vandorlabs.network.MessagePlatformMotion message) { }
    public void preInit(FMLPreInitializationEvent event) { }
    public void spawnThrusterParticle(World world, BlockPos pos, EnumFacing facing,
            int color, int style, float speed) { }
    public void spawnThrusterParticle(World world, double x, double y, double z,
            EnumFacing facing, int color, int style, float speed, float spreadScale) { }
    public void spawnRotatedThrusterParticle(World world, double x, double y, double z,
            EnumFacing facing, int color, int style, float speed, float spreadScale, float yaw) { }
    public void spawnMaxwellExhaust(World world,net.minecraft.util.math.Vec3d point,net.minecraft.util.math.Vec3d axis,int width,com.vandorlabs.vehicle.EntityGroundVehicle craft,net.minecraft.util.math.BlockPos core) { }
    public void spawnPosedThrusterParticle(World world, net.minecraft.util.math.Vec3d center,
            EnumFacing facing, net.minecraft.util.math.Vec3d direction, int color, float speed, float spreadScale) { }

    public void navigationChanged(BlockPos pos) {}
    public void navigationChanged(BlockPos pos,int action) { navigationChanged(pos); }
    public void orbitMapping(com.vandorlabs.network.MessageOrbit message) {}
    public void cruiseTerrain(com.vandorlabs.network.MessageCruiseTerrain image) {}
    public void navigationImage(com.vandorlabs.network.MessageNavigationImage packet) {}
    public void vehicleNavigationImage(com.vandorlabs.network.MessageVehicleNavigationImage packet) {}
    public void navigationChanged(net.minecraft.tileentity.TileEntity tile,int action){navigationChanged(tile.getPos(),action);}
    public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(BetterBuildersWandsCompat.INSTANCE);
        MinecraftForge.EVENT_BUS.register(com.vandorlabs.tiles.OffsetTrapdoorInteractions.INSTANCE);
        MinecraftForge.EVENT_BUS.register(com.vandorlabs.tiles.MovedDoorInteractions.INSTANCE);
    }
}
