package com.vandorlabs.client;

import com.vandorlabs.cockpit.CockpitData;
import com.vandorlabs.screen.VehicleStatusLayout;
import com.vandorlabs.tiles.TileEntityCockpit;
import com.vandorlabs.vehicle.*;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.*;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;

/** Seated crosshair targeting on the visible right-hand mode panel, including the enclosing cockpit glazing. */
final class CockpitTouchTargetChecks {
    private static UUID id;
    private static Future<?> pending;
    private static int stage,ticks;
    private static int available, taxiFrame=-1;
    private static final BlockPos ORIGIN=new BlockPos(90,122,90), PARKED=ORIGIN.east(28);
    private static void setup(Minecraft mc){
        WorldServer world=mc.getIntegratedServer().getWorld(0);
        EntityPlayerMP actor=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
        actor.dismountRidingEntity();actor.setGameType(GameType.CREATIVE);actor.inventory.currentItem=0;actor.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);
        world.getGameRules().setOrCreateGameRule("doDaylightCycle","false");world.setWorldTime(6000);
        String path=System.getenv("VANDOR_LABS_TEST_COCKPIT_SNAPSHOT");
        try(InputStream in=path==null?CockpitTouchTargetChecks.class.getResourceAsStream("/assets/vandorlabs/fixtures/cockpit-right-panel.nbt"):new FileInputStream(path)){
            NBTTagCompound saved=CompressedStreamTools.readCompressed(in);
            VehicleStructure hull=VehicleStructure.read(saved.hasKey("Entity")?saved.getCompoundTag("Entity").getCompoundTag("Craft"):saved.getCompoundTag("Craft"));
            EntityGroundVehicle vehicle=new EntityGroundVehicle(world);
            vehicle.install(hull);vehicle.hover=true;vehicle.view.hover=true;vehicle.setPosition(ORIGIN.getX(),ORIGIN.getY(),ORIGIN.getZ());vehicle.rotationYaw=-72.964F;
            for(BlockPos floor:BlockPos.getAllInBox(ORIGIN.add(-8,-1,-8),ORIGIN.add(20,-1,20)))world.setBlockState(floor,Blocks.STONE.getDefaultState(),2);
            actor.connection.setPlayerLocation(ORIGIN.getX()+4,ORIGIN.getY()+3,ORIGIN.getZ()+4,0,0);
            require(world.spawnEntity(vehicle),"spawn fixture");id=vehicle.getUniqueID();require(vehicle.board(actor,hull.seat),"board pilot");
        }catch(IOException e){throw new IllegalStateException(e);}
    }
    private static Vec3d point(TileEntityCockpit tile,CockpitData.Surface face,double x,double y){
        return CockpitData.rotate(face.controlPoint(x/128,1-y/64).addVector(0,0,tile.seatSlide(0)),tile.facing()).add(new Vec3d(tile.getPos()));
    }
    private static CockpitData.Surface right(TileEntityCockpit tile){
        for(CockpitData.Surface surface:tile.data().surfaces)if(surface.id.equals("touch_right_keyboard"))return surface;
        throw new IllegalStateException("missing cockpit right touch panel");
    }
    private static void checkFacings(Minecraft mc,EntityGroundVehicle craft,TileEntityCockpit original,Vec3d eye){
        Vec3d seatEye=CockpitData.unrotate(craft.toLocal(eye).subtract(new Vec3d(original.getPos())),original.facing());
        VehicleStructure hull=craft.structure;
        VehicleStatusLayout layout=VehicleStatusLayout.forHeight(64);
        for(int turns=0;turns<4;turns++){
            VehicleWorld view=new VehicleWorld(mc.world,hull);
            TileEntityCockpit tile=(TileEntityCockpit)view.getTileEntity(hull.seat);
            CockpitData.Surface pane=right(tile);
            Vec3d start=CockpitData.rotate(seatEye,tile.facing()).add(new Vec3d(tile.getPos()));
            for(int mode=0;mode<4;mode++)for(double fx:new double[]{.003,.5,.997})for(double fy:new double[]{.003,.5,.997}){
                double px=layout.left(mode)+(layout.right(mode)-layout.left(mode))*fx;
                double py=layout.top(mode)+(layout.bottom(mode)-layout.top(mode))*fy;
                Vec3d target=point(tile,pane,px,py);
                Vec3d end=start.add(target.subtract(start).normalize().scale(5));
                VehicleSelection.Hit hit=VehicleSelection.local(hull,view,start,end,25,hull.seat);
                require(hit!=null&&hit.action==VehicleSelection.Action.COCKPIT&&hit.cell.pos.equals(tile.getPos()),
                        tile.facing()+" mode="+mode+" visible rectangle covered at "+px+","+py+" by "+(hit==null?"none":hit.action+"/"+hit.cell.pos));
                Vec3d localEnd=CockpitData.unrotate(end.subtract(new Vec3d(tile.getPos())),tile.facing());
                double slide=tile.seatSlide(0);
                double[] uv=pane.hit(seatEye.addVector(0,0,-slide),localEnd.addVector(0,0,-slide));
                require(uv!=null&&layout.target(uv[0]*128,(1-uv[1])*64)==mode,
                        tile.facing()+" mode="+mode+" visible button coordinate displaced at "+px+","+py);
            }
            if(turns!=3)hull=VehicleRotation.rotate(hull,view,1);
        }
    }

    private static void placeParked(Minecraft mc){
        WorldServer world=mc.getIntegratedServer().getWorld(0);
        EntityPlayerMP player=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
        player.dismountRidingEntity();
        com.vandorlabs.blocks.BlockCockpit block=(com.vandorlabs.blocks.BlockCockpit)net.minecraft.block.Block.getBlockFromName("vandorlabs:cockpit");
        world.setBlockState(PARKED,block.getDefaultState().withProperty(com.vandorlabs.blocks.BlockPilotSeat.FACING,net.minecraft.util.EnumFacing.WEST),2);
        block.onBlockPlacedBy(world,PARKED,world.getBlockState(PARKED),player,new ItemStack(block));
        TileEntityCockpit tile=(TileEntityCockpit)world.getTileEntity(PARKED);
        tile.setTaxiMode(false);
        TileEntityCockpit.Display panel=tile.display("touch_right_keyboard");
        panel.texture=com.vandorlabs.tiles.TileEntityAnimatedScreenSelector.REDSTONE_SURFACE;
        panel.rows=1;tile.changed();
        com.vandorlabs.entity.EntityChairSeat mount=new com.vandorlabs.entity.EntityChairSeat(world,PARKED,tile.seatHeight());
        player.connection.setPlayerLocation(PARKED.getX(),PARKED.getY()+1,PARKED.getZ(),0,0);
        require(world.spawnEntity(mount)&&player.startRiding(mount,true),"seat pilot at parked cockpit");
    }
    private static boolean parked(Minecraft mc){
        if(!(mc.player.getRidingEntity() instanceof com.vandorlabs.entity.EntityChairSeat))return false;
        net.minecraft.tileentity.TileEntity raw=mc.world.getTileEntity(PARKED);
        if(!(raw instanceof TileEntityCockpit))return false;
        TileEntityCockpit tile=(TileEntityCockpit)raw;
        if(stage==4){
            if(ticks<12||tile.display("touch_right_keyboard").texture!=com.vandorlabs.tiles.TileEntityAnimatedScreenSelector.REDSTONE_SURFACE)return false;
            Vec3d eye=mc.player.getPositionEyes(1);
            Vec3d contact=point(tile,right(tile),110,32),direction=contact.subtract(eye).normalize();
            // Vanilla player picking includes custom selection shapes with no single collision box.
            RayTraceResult ray=mc.world.rayTraceBlocks(eye,eye.add(direction.scale(5)),false,false,true);
            require(ray!=null&&com.vandorlabs.cockpit.CockpitAssembly.root(mc.world,ray.getBlockPos())==tile,"visible parked touch control from "+eye+" to "+contact+", hit="+ray);
            require(tile.control("touch_right_keyboard/0").level==0,"parked control starts off");
            mc.player.connection.sendPacket(new net.minecraft.network.play.client.CPacketPlayer.Rotation(0,-80,false));
            require(mc.playerController.processRightClickBlock(mc.player,mc.world,ray.getBlockPos(),ray.sideHit,ray.hitVec,EnumHand.MAIN_HAND)
                    ==net.minecraft.util.EnumActionResult.SUCCESS,"parked touch sends block-use packet");
            stage=5;ticks=0;return false;
        }
        if(tile.control("touch_right_keyboard/0").level!=15)return false;
        System.out.println("[vandorlabs][reprolab] cockpit-touch PASS four facings, 144 mode button edge/center rays, seated right-click Hover to Taxi, and parked block-use control");
        return true;
    }
    static boolean tick(Minecraft mc,File dir)throws Exception{
        if(mc.world==null || mc.player==null || mc.getIntegratedServer()==null)return false;
        mc.gameSettings.pauseOnLostFocus=false;
        if(stage==3)return true;
        if(++ticks>360)throw new IllegalStateException("right touch stage="+stage+" player="+mc.player.getPosition()+" riding="+mc.player.getRidingEntity());
        if(stage==0){pending=mc.getIntegratedServer().addScheduledTask(()->setup(mc));stage=1;return false;}
        if(pending!=null){if(!pending.isDone())return false;pending.get();pending=null;}
        if(stage>=4)return parked(mc);
        if(!(mc.player.getRidingEntity() instanceof EntityGroundVehicle))return false;
        EntityGroundVehicle craft=(EntityGroundVehicle)mc.player.getRidingEntity();
        if (!craft.getUniqueID().equals(id)||craft.structure==null||craft.view==null)return false;
        if(stage==1 && ticks>60){
            TileEntityCockpit tile=(TileEntityCockpit)craft.view.getTileEntity(craft.structure.seat);
            if(mc.playerController.getCurrentGameType()!=GameType.CREATIVE||mc.player.inventory.currentItem!=0
                    ||!mc.player.getHeldItemMainhand().isEmpty()||mc.currentScreen!=null)return false;
            CockpitData.Surface pane=right(tile);
            VehicleStatusLayout layout=VehicleStatusLayout.forHeight(64);
            Vec3d eye=VehicleInteraction.eyes(mc.player);
            available=VehicleStatus.availableModes(craft.view,tile.getPos(),mc.player);
            require(craft.hover&&(available&(1<<VehicleStatusLayout.TAXI))!=0,"Hover pilot has legal Taxi control; modes="+available+" clearance="+craft.groundClearance());
            checkFacings(mc,craft,tile,eye);
            Vec3d local=point(tile,pane,layout.centerX(VehicleStatusLayout.TAXI),layout.centerY(VehicleStatusLayout.TAXI));
            Vec3d delta=craft.toWorld(local,tile.getPos()).subtract(eye);
            mc.player.rotationYaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
            mc.player.rotationPitch=(float)-Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z)));
            VehicleInteraction.Target selected=VehicleInteraction.pointed(mc.player);
            require(selected!=null&&selected.craft==craft&&selected.hit.action==VehicleSelection.Action.COCKPIT
                    &&selected.hit.cell.pos.equals(tile.getPos()),"seated crosshair selects the mode panel before pressing use");
            // The physical press can arrive in the tick before the ordinary movement update publishes this look.
            mc.player.connection.sendPacket(new net.minecraft.network.play.client.CPacketPlayer.Rotation(mc.player.rotationYaw, -80,false));
            net.minecraftforge.client.event.MouseEvent click=new net.minecraftforge.client.event.MouseEvent();
            java.lang.reflect.Field button=click.getClass().getDeclaredField("button"),pressed=click.getClass().getDeclaredField("buttonstate");
            button.setAccessible(true);pressed.setAccessible(true);button.setInt(click,mc.gameSettings.keyBindUseItem.getKeyCode()+100);pressed.setBoolean(click,true);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(click);
            require(click.isCanceled(),"physical right click sends the carried interaction");
            stage=2;ticks=0;return false;
        }
        if(stage==2){
            if(!craft.hover){
                int frame=mc.getFrameTimer().getIndex();
                if(taxiFrame<0)taxiFrame=frame;
                // Under a shader several client ticks can precede the next completed world draw.
                if(Math.floorMod(frame-taxiFrame,mc.getFrameTimer().getFrames().length)<3)return false;
                javax.imageio.ImageIO.write(net.minecraft.util.ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer()),
                        "png",new File(dir,"cockpit-touch-right-taxi.png"));
                System.out.println("[vandorlabs] cockpit carried click selected Taxi on server and client");
                pending=mc.getIntegratedServer().addScheduledTask(()->placeParked(mc));
                stage=4;ticks=0;return false;
            }
            if(ticks>25)throw new IllegalStateException("same-tick right mouse did not reach Taxi, hover="+craft.hover+" available="+available+" selected slot="+mc.player.inventory.currentItem+" held="+mc.player.getHeldItemMainhand()+" screen="+mc.currentScreen);

        }
        return false;
    }
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("right touch "+message);}
}
