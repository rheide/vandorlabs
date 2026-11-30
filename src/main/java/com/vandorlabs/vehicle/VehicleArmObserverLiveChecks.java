package com.vandorlabs.vehicle;

import com.vandorlabs.blocks.BlockConstructorCore;
import com.vandorlabs.blocks.BlockVandorDirectional;
import com.vandorlabs.blocks.BlockVandorSwitch;
import com.vandorlabs.blocks.BlockWheel;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.gear.GearRegistry;
import com.vandorlabs.gear.GearTileEntity;
import com.vandorlabs.gear.core.ArmResource;
import com.vandorlabs.machines.CoreLayout;
import com.vandorlabs.ports.PowerPortTile;
import com.vandorlabs.ports.ResourcePorts;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.RedstoneChannels;
import com.vandorlabs.redstone.RedstoneFixtureTransmitters;
import com.vandorlabs.tiles.DeferredTileLoad;
import com.vandorlabs.tiles.TileEntityConstructor;
import com.vandorlabs.tiles.TileEntityRedstoneChannel;
import java.lang.reflect.Method;
import java.util.concurrent.Future;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketHeldItemChange;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Follow the same powered Dish from a deployed hull cell into the moving Arm's payload. */
@SideOnly(Side.CLIENT)
public final class VehicleArmObserverLiveChecks {
    private static final BlockPos ROOT=new BlockPos(149,130,149);
    private static final BlockPos ARM=ROOT.add(3,1,3), ARM_DISH=ARM.up(2).north().west();
    private static final BlockPos HULL_DISH=ROOT.add(6,1,2), POWER=ROOT.add(2,0,0), MOTION=ROOT.add(4,0,0);
    private static final int POWER_CHANNEL=781, MOTION_CHANNEL=782;
    private static final Method RIGHT_CLICK=ReflectionHelper.findMethod(Minecraft.class,"rightClickMouse","func_147121_ag");
    private static volatile EntityGroundVehicle craft;
    private static volatile BlockPos origin, target;
    private static volatile Vec3d feet;
    private static volatile boolean ready, clientArm, clientHull, clientCaptured, clicked;
    private static volatile GearTileEntity clientArmTile, clickedArm;
    private static volatile VehicleWorld clientArmView, clickedArmView;
    private static Future<Boolean> pending;
    private static int stage, ticks;
    private static String state="";
    private static Exception failure;

    public static boolean tick(Minecraft mc)throws Exception{
        mc.gameSettings.pauseOnLostFocus=false;
        if(mc.currentScreen!=null)mc.displayGuiScreen(null);
        if(pending!=null){
            if(!pending.isDone())return false;
            if(pending.get())return true;
            pending=null;
        }
        sampleClient(mc);
        pending=mc.getIntegratedServer().callFromMainThread(()->advance(mc.getIntegratedServer().getWorld(0),
            mc.getIntegratedServer().getPlayerList().getPlayers().get(0)));
        return false;
    }

    private static void sampleClient(Minecraft mc)throws Exception{
        if(craft==null)return;
        Entity raw=mc.world.getEntityByID(craft.getEntityId());
        if(!(raw instanceof EntityGroundVehicle)||((EntityGroundVehicle)raw).view==null)return;
        EntityGroundVehicle copy=(EntityGroundVehicle)raw;
        GearTileEntity arm=arm(copy);
        clientCaptured=arm.payload()!=null&&!arm.payload().materialized();
        clientArmTile=arm;
        clientArmView=clientCaptured?arm.payload().view(arm):null;
        TileEntityConstructor monitor=dish(copy,true);
        clientArm=monitor!=null&&monitor.observerScanning();
        TileEntityConstructor hull=dish(copy,false);
        clientHull=hull!=null&&hull.observerScanning();
        if(!ready||clicked||mc.playerController.getCurrentGameType()!=GameType.CREATIVE
                ||mc.player.inventory.currentItem!=0||!mc.player.getHeldItemMainhand().isEmpty()
                ||mc.player.getDistanceSq(feet.x,feet.y,feet.z)>.02)return;
        VehicleInteraction.Target hit=VehicleInteraction.pointed(mc.player);
        if(hit==null||hit.craft!=copy||!hit.hit.cell.pos.equals(target)||!VehicleInteraction.supported(mc.player,hit))return;
        mc.objectMouseOver=new RayTraceResult(RayTraceResult.Type.MISS,mc.player.getPositionEyes(1),EnumFacing.UP,BlockPos.ORIGIN);
        clickedArm=arm;clickedArmView=clientArmView;
        RIGHT_CLICK.invoke(mc);
        clicked=true;
    }

    private static boolean advance(WorldServer world,EntityPlayerMP player)throws Exception{
        if(failure!=null)throw failure;
        need(++ticks<160,"live state converges, "+state);
        if(stage==0){build(world,player);next();return false;}
        if(stage==1){
            if(ticks<8)return false;
            VehicleScan scan=new VehicleScan(world,ROOT);
            scan.holdSource();
            for(int i=0;i<300&&!scan.step(128);i++){}
            need(scan.result!=null,"scan includes deployed Arm and both Dishes: "+scan.error);
            origin=scan.origin;
            need(scan.result.at(ARM_DISH.subtract(origin))!=null&&scan.result.at(HULL_DISH.subtract(origin))!=null,"both source Dishes are real hull cells");
            VehicleTransfer.submit(world,()->{craft=VehicleTransfer.assemble(world,scan.result,origin,player);scan.releaseSource();},
                error->{scan.releaseSource();failure=error;});
            next();
            return false;
        }
        if(craft==null||VehicleTransfer.busy(world))return false;
        GearTileEntity arm=arm(craft);
        TileEntityConstructor attached=dish(craft,true), hull=dish(craft,false);
        boolean power=RedstoneChannels.level(world,new BlockPos(craft),POWER_CHANNEL)>0;
        boolean motion=RedstoneChannels.level(world,new BlockPos(craft),MOTION_CHANNEL)>0;
        boolean scan=attached!=null&&attached.observerScanning(), hullScan=hull!=null&&hull.observerScanning();
        boolean captured=arm.payload()!=null&&!arm.payload().materialized();
        if(attached!=null){
            state="stage="+stage+" power="+power+" motion="+motion+" arm="+arm.progress()+"/"+arm.target()
                +" captured="+captured+" dish="+attached.observerScanEnabled()+"/"+attached.observerPowered()+"/"+scan
                +" hull="+hullScan+" client="+clientCaptured+"/"+clientArm+"/"+clientHull+" target="+target+" clicked="+clicked
                +" mode="+player.interactionManager.getGameType()+" slot="+player.inventory.currentItem+" hand="+player.getHeldItemMainhand();
        }
        if(stage==2){
            if(!arm.target()||arm.progress()!=1||captured||!motion||ticks<15)return false;
            click(player,POWER);
            if(power&&scan&&hullScan&&clientArm&&clientHull){need(clicked,"first power came from the onboard switch");next();}
            return false;
        }
        if(stage==3){
            click(player,POWER);
            if(clicked&&!power&&!scan&&!hullScan&&!clientArm&&!clientHull)next();
            return false;
        }
        if(stage==4){
            click(player,MOTION);
            if(clicked&&!motion&&arm.progress()==0&&captured&&clientCaptured)next();
            return false;
        }
        if(stage==5){
            click(player,MOTION);
            if(clicked&&motion&&arm.progress()==1&&captured&&clientCaptured)next();
            return false;
        }
        if(stage==6||stage==8||stage==10){
            click(player,POWER);
            if(!clicked||!power||!hullScan||!clientHull)return false;
            if(ticks>85){
                NBTTagCompound published=craft.structure.at(arm.getPos()).tileData();
                need(scan&&clientArm,"Arm-owned Dish resumes scanning on the same live power switch as the hull Dish, "+state
                    +" snapshotStatus="+arm.payload().blocks.at(attached.getPos()).tileBoolean("CarriedObserverScanning")
                    +" rootPublished="+published.getCompoundTag("ArmPayload").equals(arm.payload().write()));
            }
            if(scan&&clientArm){
                if(stage==8)need(clientArmTile==clickedArm&&clientArmView==clickedArmView,
                    "steady-state observer telemetry updates the existing client Arm and nested view");
                if(stage==10){
                    System.out.println("[vandorlabs] vehicle-arm-observer PASS wired hull/Arm ownership/real switch cycles/live client/reload");
                    return true;
                }
                next();
            }
            return false;
        }
        if(stage==7||stage==9){
            click(player,POWER);
            if(!clicked||power||scan||hullScan||clientArm||clientHull)return false;
            if(stage==9){
                NBTTagCompound saved=craft.writeToNBT(new NBTTagCompound());
                EntityGroundVehicle old=craft;
                EntityGroundVehicle restored=new EntityGroundVehicle(world);
                restored.readFromNBT(saved);
                need(restored.view!=null&&arm(restored).payload()!=null&&dish(restored,true).observerScanEnabled(),
                    "save/load keeps exact Arm ownership and manual scanning mode");
                world.removeEntityDangerously(old);
                need(world.spawnEntity(restored),"spawn the saved vehicle and reacquire live routes");
                craft=restored;
            }
            next();
        }
        return false;
    }

    private static void click(EntityPlayerMP player,BlockPos at){
        if(ready||clicked)return;
        target=at.subtract(origin);
        Vec3d point=craft.toWorld(new Vec3d(target).addVector(.5,.03,.5),target);
        for(EnumFacing side:EnumFacing.HORIZONTALS){
            Vec3d eye=point.add(new Vec3d(side.getDirectionVec()).scale(2.7)).addVector(0,1.25,0);
            Vec3d pos=eye.subtract(0,player.getEyeHeight(),0), ray=point.subtract(eye);
            AxisAlignedBB body=player.getEntityBoundingBox().offset(pos.x-player.posX,pos.y-player.posY,pos.z-player.posZ);
            if(!player.world.getCollisionBoxes(player,body).isEmpty())continue;
            float yaw=(float)Math.toDegrees(Math.atan2(-ray.x,ray.z)), pitch=(float)-Math.toDegrees(Math.atan2(ray.y,Math.hypot(ray.x,ray.z)));
            player.connection.setPlayerLocation(pos.x,pos.y,pos.z,yaw,pitch);
            player.rotationYaw=yaw;player.rotationPitch=pitch;
            VehicleInteraction.Target found=VehicleInteraction.pointed(player);
            if(found!=null&&found.craft==craft&&found.hit.cell.pos.equals(target)){
                feet=pos;ready=true;return;
            }
        }
        need(false,"reachable ordinary switch at "+at);
    }

    private static void build(WorldServer world,EntityPlayerMP player){
        player.setGameType(GameType.CREATIVE);
        player.capabilities.isFlying=true;player.sendPlayerAbilities();
        player.connection.setPlayerLocation(ROOT.getX()-.5,ROOT.getY()+5,ROOT.getZ()-2,0,0);
        for(BlockPos at:BlockPos.getAllInBox(ROOT.add(-5,-3,-5),ROOT.add(14,9,12))){
            world.getChunkFromBlockCoords(at);
            world.setBlockState(at,at.getY()==ROOT.getY()-3?Blocks.STONE.getDefaultState():Blocks.AIR.getDefaultState(),2);
        }
        for(int x=0;x<=9;x++)for(int z=0;z<=6;z++)world.setBlockState(ROOT.add(x,-1,z),Blocks.STONE.getDefaultState(),2);
        Block wheel=null;for(Block block:Block.REGISTRY)if(block instanceof BlockWheel){wheel=block;break;}
        need(wheel!=null,"supported Taxi fixture");
        for(BlockPos at:new BlockPos[]{ROOT.down(2),ROOT.add(9,-2,0),ROOT.add(9,-2,6)})world.setBlockState(at,wheel.getDefaultState(),2);
        world.setBlockState(ROOT,ModBlocks.PILOT_SEAT.getDefaultState(),2);
        ModBlocks.PILOT_SEAT.onBlockPlacedBy(world,ROOT,world.getBlockState(ROOT),player,new ItemStack(ModBlocks.PILOT_SEAT));
        world.setBlockState(ROOT.east(),ModBlocks.VEHICLE_CONTROLLER.getDefaultState(),2);
        placeSwitch(world,POWER,POWER_CHANNEL,false);
        placeSwitch(world,MOTION,MOTION_CHANNEL,true);
        placePort(world,ARM.down());
        player.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(GearRegistry.GEAR_EXTENDER,2));
        for(BlockPos support:new BlockPos[]{ARM.down(),ARM})need(player.getHeldItemMainhand().onItemUse(player,world,support,
            EnumHand.MAIN_HAND,EnumFacing.UP,.5F,.5F,.5F)==EnumActionResult.SUCCESS,"supported Arm item placement");
        GearTileEntity arm=(GearTileEntity)world.getTileEntity(ARM);
        need(arm.rebuild(),"formed two-section Extender");
        NBTTagCompound settings=arm.settings();
        settings.setInteger(ArmResource.CHOICE,ArmResource.POWER.ordinal());
        settings.setInteger("Trigger",2);settings.setString("Channels",Integer.toString(MOTION_CHANNEL));settings.setDouble("ActiveExtension",1);
        arm.operator(player);arm.configure(settings);
        TileEntityConstructor attached=placeDish(world,ARM_DISH,player);
        need(attached.observerPowerPort().equals(ARM.up(2)),"center port physically touches the top of the deployed Arm");
        TileEntityConstructor direct=placeDish(world,HULL_DISH,player);
        placePort(world,direct.observerPowerPort().down());
        player.inventory.currentItem=0;player.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);
        player.setHeldItem(EnumHand.OFF_HAND,ItemStack.EMPTY);player.inventoryContainer.detectAndSendChanges();
        player.connection.sendPacket(new SPacketHeldItemChange(0));player.connection.sendPacket(new SPacketSetSlot(-2,0,ItemStack.EMPTY));
        DeferredTileLoad.flush(world);
    }

    private static TileEntityConstructor placeDish(WorldServer world,BlockPos at,EntityPlayerMP player){
        BlockConstructorCore block=(BlockConstructorCore)Block.getBlockFromName("vandorlabs:standalone_dish_core");
        world.setBlockState(at,block.getDefaultState().withProperty(BlockVandorDirectional.FACING,EnumFacing.NORTH),2);
        CoreLayout cells=new CoreLayout(3,3,3,EnumFacing.NORTH.getIndex(),0,0);
        for(int x=0;x<3;x++)for(int y=0;y<3;y++)for(int z=0;z<3;z++){
            BlockPos cell=at.add(cells.x(x,z),y,cells.z(x,z));
            if(!at.equals(cell)&&cells.frame(x,y,z))world.setBlockState(cell,ModBlocks.PROGRAMMABLE_BLOCK.getDefaultState(),2);
        }
        player.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);
        TileEntityConstructor dish=(TileEntityConstructor)world.getTileEntity(at);
        need(block.onBlockActivated(world,at,world.getBlockState(at),player,EnumHand.MAIN_HAND,EnumFacing.NORTH,.5F,.5F,.5F)
            &&dish.formed(),"Survey Dish formed through ordinary activation");
        return dish;
    }

    private static void placePort(WorldServer world,BlockPos at){
        world.setBlockState(at,ResourcePorts.POWER.getDefaultState(),2);
        PowerPortTile port=(PowerPortTile)world.getTileEntity(at);
        port.place(EnumFacing.DOWN);DeferredTileLoad.flush(world);
        need(port.getCapability(CapabilityEnergy.ENERGY,EnumFacing.DOWN).receiveEnergy(16000,false)==16000,"charged installed supply");
        port.configure(port.settings(),1,ChannelList.of(POWER_CHANNEL));
    }

    private static void placeSwitch(WorldServer world,BlockPos at,int channel,boolean on){
        for(Block block:Block.REGISTRY)if(block instanceof BlockVandorSwitch&&!((BlockVandorSwitch)block).isMomentary()){
            world.setBlockState(at,block.getDefaultState().withProperty(BlockVandorSwitch.FACING,EnumFacing.UP),2);
            TileEntityRedstoneChannel tile=(TileEntityRedstoneChannel)world.getTileEntity(at);
            tile.setRedstoneChannels(ChannelList.of(channel));RedstoneFixtureTransmitters.equip(tile);
            tile.setLocalOn(on);RedstoneChannels.latchChanged(tile,on);
            return;
        }
        need(false,"wireless switch installed");
    }

    private static GearTileEntity arm(EntityGroundVehicle vehicle){return (GearTileEntity)vehicle.view.getTileEntity(ARM.subtract(origin));}
    private static TileEntityConstructor dish(EntityGroundVehicle vehicle,boolean attached){
        if(attached){
            GearTileEntity arm=arm(vehicle);
            if(arm.payload()!=null&&!arm.payload().materialized())for(TileEntity tile:arm.payload().view(arm).tiles.values())
                if(tile instanceof TileEntityConstructor)return (TileEntityConstructor)tile;
        }
        TileEntity tile=vehicle.view.getTileEntity((attached?ARM_DISH:HULL_DISH).subtract(origin));
        return tile instanceof TileEntityConstructor?(TileEntityConstructor)tile:null;
    }
    private static void next(){System.out.println("[vandorlabs] vehicle-arm-observer reached "+stage+" "+state);stage++;ticks=0;ready=false;clicked=false;}
    private static void need(boolean test,String detail){if(!test)throw new IllegalStateException("Vehicle Arm observer stage="+stage+" tick="+ticks+": "+detail);}
    private VehicleArmObserverLiveChecks(){}
}
