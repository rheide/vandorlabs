package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockPropulsionLight;
import com.vandorlabs.gear.GearBlock;
import com.vandorlabs.gear.GearTileEntity;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.tiles.DeferredTileLoad;
import com.vandorlabs.vehicle.EntityGroundVehicle;
import com.vandorlabs.vehicle.TaxiWheelLayout;
import com.vandorlabs.vehicle.VehicleScan;
import com.vandorlabs.vehicle.VehicleStructure;
import com.vandorlabs.vehicle.VehicleTransfer;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;

/**
 * A long tricycle craft (one nose wheel, four main wheels 27 and 31 blocks behind) in a steady Taxi turn. The nose
 * wheel steers and the mains stay straight; the craft turns about its main axle, so the axle centre travels
 * along the heading while the structure centre swings sideways.
 */
final class TaxiWheelLayoutLiveChecks {
    private static final BlockPos ROOT=new BlockPos(150,150,300);
    private static Future<?> pending;
    private static int stage,ticks,sequence=1<<29,samples;
    private static EntityGroundVehicle craft;
    private static BlockPos nose,main;
    private static Vec3d lastAxle,lastCentre;
    private static double axleSlip,centreSlip,axleTravel,centreTravel,turned;
    private static float startYaw;
    private static boolean clientSteer;
    private static boolean checkedMesh;

    private TaxiWheelLayoutLiveChecks(){}

    static boolean tick(Minecraft mc,File output)throws Exception{
        if(mc.player==null||mc.world==null||mc.getIntegratedServer()==null)return false;
        if(mc.currentScreen!=null)mc.displayGuiScreen(null);
        mc.gameSettings.pauseOnLostFocus=false;
        if(pending!=null){if(!pending.isDone())return false;pending.get();pending=null;}
        require(++ticks<2400,"fixture completes");
        if(stage==0){pending=mc.getIntegratedServer().addScheduledTask(()->build(mc));stage=1;return false;}
        if(stage==1){
            if(ticks<40)return false;
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                EntityPlayerMP actor=player(mc);
                require(craft.board(actor),"pilot boards");
                require(craft.taxiWheelRole(nose)!=null&&craft.taxiWheelRole(nose)==TaxiWheelLayout.STEER,"nose wheel steers: "+craft.taxiWheelRole(nose));
                require(craft.taxiWheelRole(main)!=null&&craft.taxiWheelRole(main)==TaxiWheelLayout.FIXED,"main wheels stay straight: "+craft.taxiWheelRole(main));
                require(!Double.isNaN(craft.taxiPivotForward()),"the craft turns about an axle");
                startYaw=craft.rotationYaw;
            });
            stage=2;ticks=0;return false;
        }
        if(stage==2){
            // Hold forward and right; sample the main axle centre and structure centre on the server each tick.
            pending=mc.getIntegratedServer().addScheduledTask(()->drive(mc));
            for(net.minecraft.entity.Entity entity:mc.world.loadedEntityList)if(entity instanceof EntityGroundVehicle){
                EntityGroundVehicle client=(EntityGroundVehicle)entity;
                if(Math.abs(client.steering)>.5)clientSteer|=VehicleWheelMotion.steer(client,nose)!=0&&VehicleWheelMotion.steer(client,main)==0;
                if(!checkedMesh && client.view!=null && client.taxiWheelAngle()>18 && clientSteer){
                    GearTileEntity wheel=(GearTileEntity)client.view.getTileEntity(nose);
                    ModularWheelVisualChecks.checkLock(mc,client,wheel.loadedController(),output);
                    checkedMesh=true;
                }
            }
            if(ticks<200)return false;
            pending=mc.getIntegratedServer().addScheduledTask(()->craft.input(player(mc),++sequence,(byte)0,(byte)0,true));
            stage=3;return false;
        }
        double axleRatio=axleSlip/Math.max(1e-6,axleTravel),centreRatio=centreSlip/Math.max(1e-6,centreTravel);
        System.out.println(String.format(Locale.ROOT,"[vandorlabs] taxi-wheels measured turned=%.1f deg axle slip=%.3f of %.2f (%.3f) centre slip=%.3f of %.2f (%.3f) samples=%d clientSteer=%s",
                turned,axleSlip,axleTravel,axleRatio,centreSlip,centreTravel,centreRatio,samples,clientSteer));
        require(turned>10 && turned<85,"the craft turns in Taxi: "+turned);
        require(axleTravel>3,"the craft rolls forward: "+axleTravel);
        require(axleRatio<.12,"the main axle centre follows the heading: sideways "+axleRatio);
        require(centreRatio>axleRatio+.15,"the structure centre swings around the main axle: "+centreRatio+" vs "+axleRatio);
        require(clientSteer&&checkedMesh,"client draws the nose wheel steered and the main wheels straight");
        System.out.println("[vandorlabs] taxi-wheels PASS tricycle: nose steers, mains fixed, turns about the main axle");
        return true;
    }

    private static void drive(Minecraft mc){
        EntityPlayerMP actor=player(mc);
        craft.input(actor,++sequence,(byte)(craft.driveSpeed<.085?1:0),(byte)1,false);
        double px=craft.structure.bounds.maxX/2,pz=craft.structure.bounds.maxZ/2,pivot=craft.taxiPivotForward();
        Vec3d axle=craft.toWorld(new Vec3d(px,0,pivot)),centre=craft.toWorld(new Vec3d(px,0,pz));
        if(lastAxle!=null&&ticks>60&&craft.onGround){
            double angle=Math.toRadians(craft.rotationYaw),c=Math.cos(angle),s=Math.sin(angle);
            EnumFacing front=craft.structure.facing;
            double fx=front.getFrontOffsetX()*c-front.getFrontOffsetZ()*s,fz=front.getFrontOffsetX()*s+front.getFrontOffsetZ()*c;
            double ax=axle.x-lastAxle.x,az=axle.z-lastAxle.z,cx=centre.x-lastCentre.x,cz=centre.z-lastCentre.z;
            axleSlip+=Math.abs(ax*fz-az*fx);axleTravel+=Math.hypot(ax,az);
            centreSlip+=Math.abs(cx*fz-cz*fx);centreTravel+=Math.hypot(cx,cz);samples++;
        }
        lastAxle=axle;lastCentre=centre;
        turned=Math.abs(craft.rotationYaw-startYaw);
    }

    private static void build(Minecraft mc){
        EntityPlayerMP actor=player(mc);WorldServer world=actor.getServerWorld();
        actor.setGameType(GameType.CREATIVE);actor.capabilities.isFlying=true;actor.sendPlayerAbilities();
        world.getGameRules().setOrCreateGameRule("doDaylightCycle","false");world.setWorldTime(6000);
        for(BlockPos at:BlockPos.getAllInBox(ROOT.add(-50,-5,-50),ROOT.add(50,6,50)))if(!world.isAirBlock(at))world.setBlockToAir(at);
        for(BlockPos at:BlockPos.getAllInBox(ROOT.add(-50,-5,-50),ROOT.add(50,-5,50)))world.setBlockState(at,Blocks.CONCRETE.getDefaultState(),2);
        // Large-wheel tricycle with four mains, matching a heavy aircraft's longitudinal spacing.
        for(int x=0;x<=6;x++)for(int z=0;z<=31;z++)world.setBlockState(ROOT.add(x,-1,z),Blocks.STONE.getDefaultState(),2);
        for(BlockPos at:new BlockPos[]{ROOT.add(3,-2,0),ROOT.add(0,-2,27),ROOT.add(6,-2,27),
                ROOT.add(0,-2,31),ROOT.add(6,-2,31)})
            ModularWheelRuntimeChecks.build(world,actor,at,true,false,EnumFacing.NORTH,1);
        world.setBlockState(ROOT.add(1,0,2),ModBlocks.PILOT_SEAT.getDefaultState(),2);
        ModBlocks.PILOT_SEAT.onBlockPlacedBy(world,ROOT.add(1,0,2),world.getBlockState(ROOT.add(1,0,2)),actor,new ItemStack(ModBlocks.PILOT_SEAT));
        world.setBlockState(ROOT.add(2,0,2),ModBlocks.VEHICLE_CONTROLLER.getDefaultState(),2);
        Block engine=Block.getBlockFromName("vandorlabs:impulse_engine");
        for(int x=0;x<=2;x+=2)world.setBlockState(ROOT.add(x,0,9),engine.getDefaultState().withProperty(BlockPropulsionLight.FACING,EnumFacing.SOUTH),2);
        DeferredTileLoad.flush(world);
        VehicleScan scan=new VehicleScan(world,ROOT.add(1,0,2));
        for(int n=0;n<1000&&!scan.step(256);n++){}
        require(scan.result!=null,"scan "+scan.error);
        try{craft=VehicleTransfer.assemble(world,scan.result,scan.origin,actor);}catch(Exception failure){throw new IllegalStateException("taxi-wheels assembly",failure);}
        require(craft!=null,"craft assembles");
        // Local positions of the nose wheel and one main wheel.
        List<VehicleStructure.Cell> wheels=new ArrayList<>();
        for(VehicleStructure.Cell cell:craft.structure.cells)if(cell.state.getBlock() instanceof GearBlock){
            GearBlock block=(GearBlock)cell.state.getBlock();
            if(block.kind()==GearBlock.Kind.WHEEL&&block.componentRoot(craft.view,cell.pos,cell.state).equals(cell.pos))wheels.add(cell);
        }
        require(wheels.size()==5,"five wheels on the craft: "+wheels.size());
        wheels.sort((a,b)->Integer.compare(a.pos.getZ(),b.pos.getZ()));
        nose=wheels.get(0).pos;main=wheels.get(2).pos;
        actor.connection.setPlayerLocation(ROOT.getX()+1.5,ROOT.getY()+1,ROOT.getZ()+2.5,0,0);
    }
    private static EntityPlayerMP player(Minecraft mc){return mc.getIntegratedServer().getPlayerList().getPlayers().get(0);}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("taxi-wheels stage="+stage+" ticks="+ticks+" "+message);}
}
