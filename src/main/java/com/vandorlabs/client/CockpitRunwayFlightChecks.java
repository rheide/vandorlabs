package com.vandorlabs.client;

import com.vandorlabs.vehicle.EntityGroundVehicle;
import com.vandorlabs.vehicle.VehicleRotation;
import com.vandorlabs.vehicle.VehicleStructure;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;

/** Flies a Hover craft to the runway with the same key states used by the pilot. */
final class CockpitRunwayFlightChecks {
    static final boolean ENABLED="1".equals(System.getenv("VANDOR_LABS_TEST_COCKPIT_RETURN_RUNWAY"));
    private static final BlockPos PAD=new BlockPos(-153,72,-12);
    private enum Leg {FLY,BRAKE,ALIGN,DESCEND,SETTLE}
    private static Leg leg=Leg.FLY;
    private static int ticks,quietTicks,samples;
    private static double maxXZ,maxY,serverTravel;
    private static Vec3d start;
    private static Future<Vec3d> serverPosition;
    private static Vec3d clientSample;
    private static VehicleRotation.Plan parked;
    private static boolean turned,advanced,descended,braked;

    static void prepare(WorldServer world){
        for(BlockPos pos:BlockPos.getAllInBox(PAD.add(-12,0,-12),PAD.add(12,0,12)))
            world.setBlockState(pos,Blocks.CONCRETE.getDefaultState(),2);
    }
    private static void key(KeyBinding binding,boolean down){KeyBinding.setKeyBindState(binding.getKeyCode(),down);}
    private static void pilot(Minecraft mc,int turn,boolean forward,boolean brake,boolean descend){
        key(mc.gameSettings.keyBindLeft,turn<0);key(mc.gameSettings.keyBindRight,turn>0);
        key(mc.gameSettings.keyBindForward,forward);key(mc.gameSettings.keyBindJump,brake);
        // Holding both vertical keys brakes horizontal travel without commanding a climb.
        key(mc.gameSettings.keyBindSneak,brake||descend);
        turned|=turn!=0;advanced|=forward;descended|=descend;braked|=brake;
    }
    private static void compare(Minecraft mc,EntityGroundVehicle client)throws Exception{
        if(serverPosition!=null&&serverPosition.isDone()){
            Vec3d at=serverPosition.get();serverPosition=null;samples++;
            serverTravel=Math.max(serverTravel,Math.hypot(at.x-start.x,at.z-start.z));
            maxXZ=Math.max(maxXZ,Math.hypot(at.x-clientSample.x,at.z-clientSample.z));
            maxY=Math.max(maxY,Math.abs(at.y-clientSample.y));
            // Samples straddle client interpolation and the next server tick.
            require(maxXZ<8&&maxY<4,"client/server diverged by "+maxXZ+" horizontally, "+maxY+" vertically");
        }
        if(ticks%6==0&&serverPosition==null){
            clientSample=client.getPositionVector();
            serverPosition=mc.getIntegratedServer().callFromMainThread(()->{
                Entity riding=mc.getIntegratedServer().getPlayerList().getPlayers().get(0).getRidingEntity();
                require(riding instanceof EntityGroundVehicle&&riding.getUniqueID().equals(client.getUniqueID()),"server lost the pilot during the return");
                return riding.getPositionVector();
            });
        }
    }
    static boolean fly(Minecraft mc)throws Exception{
        require(mc.player.getRidingEntity() instanceof EntityGroundVehicle&&mc.currentScreen==null,"pilot lost helm on "+leg);
        EntityGroundVehicle craft=(EntityGroundVehicle)mc.player.getRidingEntity();
        Vec3d pos=craft.getPositionVector();
        if(start==null)start=pos;
        ticks++;compare(mc,craft);
        double dx=PAD.getX()+.5-(pos.x+craft.structure.bounds.maxX/2);
        double dz=PAD.getZ()+.5-(pos.z+craft.structure.bounds.maxZ/2);
        double distance=Math.hypot(dx,dz),speed=craft.cruiseGroundSpeed();
        double heading=Math.toDegrees(Math.atan2(dz,dx)-Math.atan2(craft.structure.facing.getFrontOffsetZ(),craft.structure.facing.getFrontOffsetX()));
        double error=MathHelper.wrapDegrees(heading-craft.rotationYaw);
        require(ticks<1800,"timeout "+leg+" position="+pos+" yaw="+craft.rotationYaw+" distance="+distance+" speed="+speed+" clearance="+craft.groundClearance());
        switch(leg){
            case FLY:
                if(distance<4+speed*speed/.09){
                    leg=Leg.BRAKE;pilot(mc,0,false,true,false);
                }else{
                    // Release early to let the steering actuator coast to the requested bearing.
                    double remaining=error-4*craft.steering;
                    pilot(mc,remaining>3?1:remaining< -3?-1:0,Math.abs(error)<15,false,false);
                }
                break;
            case BRAKE:
                pilot(mc,0,false,true,false);
                if(speed<.009&&++quietTicks>=5){leg=distance<5.5?Leg.ALIGN:Leg.FLY;quietTicks=0;}
                break;
            case ALIGN:
                double cardinal=MathHelper.wrapDegrees(Math.round(craft.rotationYaw/90)*90D-craft.rotationYaw);
                double remaining=cardinal-4*craft.steering;
                int turn=remaining>3?1:remaining< -3?-1:0;
                pilot(mc,turn,false,false,false);
                if(turn==0&&Math.abs(craft.steering)<.03&&Math.abs(cardinal)<9){leg=Leg.DESCEND;quietTicks=0;}
                break;
            case DESCEND:
                pilot(mc,0,false,false,true);
                // Descend onto the physical landing surface and let collision stop the craft.
                if(craft.groundClearance()<=3&&Math.abs(craft.posY-craft.prevPosY)<.005){
                    if(++quietTicks>=10){leg=Leg.SETTLE;quietTicks=0;}
                }else quietTicks=0;
                break;
            case SETTLE:
                pilot(mc,0,false,false,false);
                if(++quietTicks>=15){
                    require(turned&&advanced&&descended&&braked&&serverTravel>100&&samples>=20,"incomplete real-control flight");
                    System.out.println("[vandorlabs][reprolab] runway return position="+pos+" yaw="+craft.rotationYaw+" clearance="+craft.groundClearance()
                            +" server travel="+serverTravel+" samples="+samples+" maximum client/server displacement="+maxXZ+" horizontal / "+maxY+" vertical");
                    return true;
                }
                break;
        }
        return false;
    }
    static BlockPos checkLanding(EntityPlayerMP pilot){
        require(pilot.getRidingEntity() instanceof EntityGroundVehicle,"server lost mount at runway");
        EntityGroundVehicle craft=(EntityGroundVehicle)pilot.getRidingEntity();
        double cx=craft.posX+craft.structure.bounds.maxX/2,cz=craft.posZ+craft.structure.bounds.maxZ/2;
        require(Math.hypot(cx-PAD.getX()-.5,cz-PAD.getZ()-.5)<7&&craft.hover&&craft.stopped()&&craft.groundClearance()<=3,
                "server landing position="+craft.getPositionVector()+" clearance="+craft.groundClearance());
        parked=VehicleRotation.plan(craft);return parked.origin.add(parked.structure.seat);
    }
    static void checkBlocks(WorldServer world){
        int count=0;
        for(VehicleStructure.Cell cell:parked.structure.cells)if(parked.structure.isActive(cell.pos)){
            BlockPos at=parked.origin.add(cell.pos);
            require(world.getBlockState(at).getBlock()==cell.state.getBlock(),"wrong parked block at "+at);count++;
        }
        System.out.println("[vandorlabs][reprolab] runway physical Park restored "+count+" blocks at "+parked.origin);
    }
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("cockpit return "+message);}
}
