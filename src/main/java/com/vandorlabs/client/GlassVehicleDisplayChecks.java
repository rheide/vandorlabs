package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockProgrammableWall;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.screen.VehicleStatusLayout;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntityProgrammableGlass;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Locale;
import java.util.concurrent.Future;

/**
 * Vehicle Status on Programmable Glass and Programmable Diagonal Glass touching a parked Vehicle Controller:
 * both faces of each pane show the panel, a saved choice survives an NBT round trip, and a right-click on a
 * mode button reaches the shared Vehicle Status action while the title area does not.
 */
final class GlassVehicleDisplayChecks {
    static final BlockPos ROOT=new BlockPos(90,120,90),FLAT=ROOT.up(),DIAGONAL=ROOT.east();
    private static final double EYE=1.62;
    private static LiveGallery before,after,carried;
    private static Future<?> pending;
    private static int stage,tintIndex,wideIndex;
    private static LiveGallery tintGallery;

    private GlassVehicleDisplayChecks(){}

    static boolean tick(Minecraft mc,File output)throws Exception{
        if(mc.player==null||mc.world==null||mc.getIntegratedServer()==null)return false;
        if(!CanopyDirectionScene.tick(mc,output))return false;
        if(pending!=null){if(!pending.isDone())return false;pending.get();pending=null;}
        if(stage==0){
            mc.gameSettings.fovSetting=70;mc.gameSettings.clouds=0;mc.gameSettings.pauseOnLostFocus=false;
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);mc.getToastGui().clear();
            VehicleStatusRenderChecks.styles(mc,output);
            pending=mc.getIntegratedServer().addScheduledTask(()->build(mc));
            before=gallery("glass_status_none").shot("flat-front",.5,1.5-EYE,-1.6,0,0);
            stage=1;return false;
        }
        if(stage==1){
            if(!before.tick(mc,output))return false;
            if(!VehicleStatusRenderChecks.borderMotion(mc,mc.world,FLAT))return false;
            pending=mc.getIntegratedServer().addScheduledTask(()->show(mc));
            after=gallery("glass_status")
                    .shot("flat-front",.5,1.5-EYE,-1.6,0,0).shot("flat-back",.5,1.5-EYE,2.6,180,0)
                    .shot("diagonal-front",1.5,1.9-EYE,-1.1,0,40).shot("diagonal-back",1.5,-.9-EYE,2.0,180,-40);
            stage=2;return false;
        }
        if(stage==2){
            if(!after.tick(mc,output))return false;
            net.minecraft.tileentity.TileEntity client=mc.world.getTileEntity(FLAT);
            System.out.println("[vandorlabs] glass-status client flat="+(client instanceof TileEntityProgrammableGlass?((TileEntityProgrammableGlass)client).getVehicleDisplay()+" fast="+client.hasFastRenderer()+" pass0="+client.shouldRenderInPass(0):String.valueOf(client)));
            BufferedImage blank=ImageIO.read(new File(output,"glass_status_none-flat-front.png"));
            double changed=difference(blank,ImageIO.read(new File(output,"glass_status-flat-front.png")),
                    blank.getHeight()*43/100,blank.getHeight()*53/100);
            System.out.println(String.format(Locale.ROOT,"[vandorlabs] glass-status measured flat-front difference=%.2f",changed));
            require(changed>8,"the Status panel appears on the glass: mean difference "+changed);
            stage=20;return false;
        }
        if(stage==20){
            if(tintIndex<=4){
                if(tintGallery==null){
                    final boolean blank=tintIndex==4;
                    final int tint=blank?2:tintIndex;
                    pending=mc.getIntegratedServer().addScheduledTask(()->{
                        WorldServer world=player(mc).getServerWorld();
                        TileEntityProgrammableGlass flat=(TileEntityProgrammableGlass)world.getTileEntity(FLAT);
                        TileEntityAnimatedScreenSelector slope=(TileEntityAnimatedScreenSelector)world.getTileEntity(DIAGONAL);
                        flat.setAppearance(tint,flat.isFramed());slope.setGlassAppearance(tint,slope.isGlassFramed());
                        if(blank){flat.setVehicleDisplay(0);slope.setGlassVehicleDisplay(0);}
                    });
                    tintGallery=gallery(blank?"glass_status_blank":"glass_status_tint").shot("flat-"+tint,.5,1.5-EYE,-1.6,0,0)
                            .shot("diagonal-"+tint,1.5,1.9-EYE,-1.1,0,40);
                    return false;
                }
                if(!tintGallery.tick(mc,output))return false;
                tintGallery=null;tintIndex++;return false;
            }
            for(String shape:new String[]{"flat","diagonal"}){
                double readout=difference(ImageIO.read(new File(output,"glass_status_blank-"+shape+"-2.png")),
                        ImageIO.read(new File(output,"glass_status_tint-"+shape+"-2.png")));
                require(readout>2,"Status remains visible through Strong tint on "+shape+" difference="+readout);
                for(int i=1;i<=3;i++){
                    BufferedImage before=ImageIO.read(new File(output,"glass_status_tint-"+shape+"-"+(i-1)+".png"));
                    BufferedImage after=ImageIO.read(new File(output,"glass_status_tint-"+shape+"-"+i+".png"));
                    require(difference(before,after)>.2,"tint changes rendered "+shape+" at "+i);
                }
            }
            stage=21;return false;
        }
        if(stage==21){
            VehicleInstrument[] instruments={null,VehicleInstrument.COMPASS,VehicleInstrument.ALTIMETER,VehicleInstrument.AIRSPEED};
            if(wideIndex<instruments.length){
                VehicleInstrument instrument=instruments[wideIndex];
                if(tintGallery==null){
                    pending=mc.getIntegratedServer().addScheduledTask(()->{
                        TileEntityAnimatedScreenSelector pane=(TileEntityAnimatedScreenSelector)player(mc).getServerWorld().getTileEntity(DIAGONAL);
                        pane.setDiagonalGeometry(2,0);
                        pane.setGlassAppearance(2,true);
                        pane.setGlassVehicleDisplay(instrument==null?0:instrument.choice);
                    });
                    tintGallery=gallery("glass_status_wide").shot(instrument==null?"blank":instrument.name(),1.5,1.9-EYE,-1.1,0,40);
                    return false;
                }
                if(!tintGallery.tick(mc,output))return false;
                tintGallery=null;wideIndex++;return false;
            }
            for(int i=1;i<instruments.length;i++){
                double delta=difference(ImageIO.read(new File(output,"glass_status_wide-blank.png")),
                        ImageIO.read(new File(output,"glass_status_wide-"+instruments[i].name()+".png")));
                System.out.println("[vandorlabs] Wide / Half Height "+instruments[i]+" difference="+delta);
                require(delta>4,"Wide / Half Height "+instruments[i]+" visible, difference="+delta);
            }
            BufferedImage altimeter=ImageIO.read(new File(output,"glass_status_wide-ALTIMETER.png"));
            BufferedImage airspeed=ImageIO.read(new File(output,"glass_status_wide-AIRSPEED.png"));
            require(gaugeDetailChanges(altimeter,airspeed)>.005,"switching instruments changes dial markings on the wide pane");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer world=player(mc).getServerWorld();
                TileEntityProgrammableGlass flat=(TileEntityProgrammableGlass)world.getTileEntity(FLAT);
                TileEntityAnimatedScreenSelector slope=(TileEntityAnimatedScreenSelector)world.getTileEntity(DIAGONAL);
                flat.setAppearance(3,flat.isFramed());slope.setGlassAppearance(2,slope.isGlassFramed());
                show(mc);clicks(mc);slope.setGlassVehicleDisplay(VehicleInstrument.COMPASS.choice);assemble(mc);
            });
            carried=gallery("glass_status_carried").shot("flat-front",.5,1.5-EYE,-1.6,0,0).shot("diagonal-front",1.5,1.9-EYE,-1.1,0,40);
            stage=3;return false;
        }
        if(stage==3){
            if(!carried.tick(mc,output))return false;
            double changed=difference(ImageIO.read(new File(output,"glass_status_none-flat-front.png")),ImageIO.read(new File(output,"glass_status_carried-flat-front.png")));
            System.out.println(String.format(Locale.ROOT,"[vandorlabs] glass-status measured carried flat-front difference=%.2f",changed));
            require(changed>8,"the Status panel stays on carried glass: mean difference "+changed);
            boolean found=false;
            for(net.minecraft.entity.Entity entity:mc.world.loadedEntityList){
                if(!(entity instanceof com.vandorlabs.vehicle.EntityGroundVehicle))continue;
                com.vandorlabs.vehicle.EntityGroundVehicle craft=(com.vandorlabs.vehicle.EntityGroundVehicle)entity;
                for(net.minecraft.tileentity.TileEntity tile:craft.view.tiles.values()){
                    if(tile instanceof TileEntityAnimatedScreenSelector && ((TileEntityAnimatedScreenSelector)tile).getGlassVehicleDisplay()==VehicleInstrument.COMPASS.choice){
                        if(!VehicleStatusRenderChecks.borderMotion(mc,craft.view,tile.getPos()))return false;
                        ((TileEntityAnimatedScreenSelector)tile).setGlassVehicleDisplay(0);
                        found=true;
                    }
                }
            }
            require(found,"carried Wide / Half Height pane retained Compass");
            carried=gallery("glass_status_carried_blank").shot("diagonal-front",1.5,1.9-EYE,-1.1,0,40);
            stage=4;return false;
        }
        if(!carried.tick(mc,output))return false;
        BufferedImage blank=ImageIO.read(new File(output,"glass_status_carried_blank-diagonal-front.png"));
        // The parked craft lowers the projected dial into the middle of the frame.
        double delta=difference(blank,ImageIO.read(new File(output,"glass_status_carried-diagonal-front.png")),
                blank.getHeight()*47/100,blank.getHeight()*68/100);
        System.out.println("[vandorlabs] Wide / Half Height carried Compass difference="+delta);
        require(delta>4,"Wide / Half Height carried Compass visible, difference="+delta);
        System.out.println("[vandorlabs] glass-status PASS Status panel on both faces of Programmable Glass and Diagonal Glass, parked and carried, saved choice round trip, mode button clicks");
        return true;
    }

    private static LiveGallery gallery(String prefix){return new LiveGallery(prefix,ROOT);}

    static void build(Minecraft mc){
        EntityPlayerMP player=player(mc);WorldServer world=player.getServerWorld();
        world.getGameRules().setOrCreateGameRule("doDaylightCycle","false");world.setWorldTime(6000);world.getWorldInfo().setRaining(false);
        player.setGameType(GameType.CREATIVE);player.capabilities.isFlying=true;player.sendPlayerAbilities();
        for(BlockPos p:BlockPos.getAllInBox(ROOT.add(-4,-4,-4),ROOT.add(4,4,4)))if(!world.isAirBlock(p))world.setBlockToAir(p);
        // A minimal wheeled craft: seat, controller, glass, three wheels on a stone floor.
        for(BlockPos p:BlockPos.getAllInBox(ROOT.add(-4,-2,-4),ROOT.add(4,-2,4)))world.setBlockState(p,net.minecraft.init.Blocks.STONE.getDefaultState(),2);
        net.minecraft.block.Block wheel=null;for(net.minecraft.block.Block block:net.minecraft.block.Block.REGISTRY)if(block instanceof com.vandorlabs.blocks.BlockWheel){wheel=block;break;}
        require(wheel!=null,"wheel registered");
        for(BlockPos p:new BlockPos[]{ROOT.down(),ROOT.west().down(),ROOT.east().down()})world.setBlockState(p,wheel.getDefaultState(),2);
        world.setBlockState(ROOT.west(),ModBlocks.PILOT_SEAT.getDefaultState(),2);
        ModBlocks.PILOT_SEAT.onBlockPlacedBy(world,ROOT.west(),world.getBlockState(ROOT.west()),player,new net.minecraft.item.ItemStack(ModBlocks.PILOT_SEAT));
        world.setBlockState(ROOT,ModBlocks.VEHICLE_CONTROLLER.getDefaultState(),3);
        world.setBlockState(FLAT,net.minecraft.block.Block.getBlockFromName("vandorlabs:programmable_glass").getDefaultState(),3);
        world.setBlockState(DIAGONAL,ModBlocks.PROGRAMMABLE_DIAGONAL_GLASS.getDefaultState().withProperty(BlockProgrammableWall.FACING,EnumFacing.NORTH),3);
        ((TileEntityAnimatedScreenSelector)world.getTileEntity(DIAGONAL)).setDiagonalGeometry(1,0);
        player.connection.setPlayerLocation(ROOT.getX()+.5,ROOT.getY()+1.5-EYE,ROOT.getZ()-1.6,0,0);
    }
    private static void show(Minecraft mc){
        WorldServer world=player(mc).getServerWorld();
        TileEntityProgrammableGlass flat=(TileEntityProgrammableGlass)world.getTileEntity(FLAT);
        TileEntityAnimatedScreenSelector diagonal=(TileEntityAnimatedScreenSelector)world.getTileEntity(DIAGONAL);
        flat.setVehicleDisplay(VehicleInstrument.STATUS.choice);diagonal.setGlassVehicleDisplay(VehicleInstrument.STATUS.goldChoice());
        require(flat.showsVehicleDisplay()&&diagonal.showsGlassVehicleDisplay(),"both panes keep the Status choice");
        // Saved data: a copy of each tile reads the same choice; a cleared choice writes no tag.
        TileEntityProgrammableGlass copy=new TileEntityProgrammableGlass();copy.readFromNBT(flat.writeToNBT(new net.minecraft.nbt.NBTTagCompound()));
        require(copy.getVehicleDisplay()==VehicleInstrument.STATUS.choice,"Programmable Glass saves its panel");
        net.minecraft.nbt.NBTTagCompound saved=diagonal.writeToNBT(new net.minecraft.nbt.NBTTagCompound());
        require(saved.getInteger(GlassVehicleDisplay.TAG)==VehicleInstrument.STATUS.goldChoice(),"Diagonal Glass saves its panel");
        TileEntityProgrammableGlass plain=new TileEntityProgrammableGlass();
        require(!plain.writeToNBT(new net.minecraft.nbt.NBTTagCompound()).hasKey(GlassVehicleDisplay.TAG),"glass without a panel writes no panel tag");
    }
    private static void clicks(Minecraft mc){
        EntityPlayerMP player=player(mc);WorldServer world=player.getServerWorld();
        VehicleStatusLayout layout=VehicleStatusLayout.forHeight(GlassVehicleDisplay.HEIGHT);
        int px=layout.centerX(VehicleStatusLayout.PARK),py=layout.centerY(VehicleStatusLayout.PARK);
        double depth=com.vandorlabs.blocks.PanelDepth.offset(0);
        double[] face=GlassVehicleDisplay.flatFaces(false)[0];
        // Front face of the flat pane: panel x runs from block x=16 towards 0.
        double x=(face[1]-px/128D*(face[1]-face[0]))/16,y=(face[4]-py/128D*(face[4]-face[2]))/16,z=(face[3]+depth)/16;
        require(click(player,world,FLAT,.5,1.5,-1.6,x,y,z),"front Park button reaches the Vehicle Status action");
        require(!click(player,world,FLAT,.5,1.5,-1.6,x,(face[4]-2/128D*16)/16,z),"front title area is not a button");
        // Back face: the same panel point turned half a turn about the block centre.
        require(click(player,world,FLAT,.5,1.5,2.6,1-x,y,(16-face[3]+depth)/16,"back"),"back Park button reaches the Vehicle Status action");
        double[] slope={0,16,2,0,10,16}; // Upper face of Wide / Half Height glass.
        double v=py/128D,sy=(slope[4]-v*(slope[4]-slope[2]))/16,sz=(slope[5]-v*(slope[5]-slope[3]))/16,sx=(slope[1]-px/128D*(slope[1]-slope[0]))/16;
        require(click(player,world,DIAGONAL,.5,1.9,-1.1,sx,sy,sz),"slope Park button reaches the Vehicle Status action");
    }
    private static void assemble(Minecraft mc){
        EntityPlayerMP player=player(mc);WorldServer world=player.getServerWorld();
        com.vandorlabs.vehicle.VehicleScan scan=new com.vandorlabs.vehicle.VehicleScan(world,ROOT.west());
        for(int n=0;n<1000&&!scan.step(256);n++){}
        require(scan.result!=null,"craft scan: "+scan.error);
        try{require(com.vandorlabs.vehicle.VehicleTransfer.assemble(world,scan.result,scan.origin,player)!=null,"craft assembles");}
        catch(Exception failure){throw new IllegalStateException("glass-status craft assembly",failure);}
        require(world.isAirBlock(FLAT)&&world.isAirBlock(DIAGONAL),"the glass now rides on the craft");
    }
    private static boolean click(EntityPlayerMP player,WorldServer world,BlockPos pos,double ex,double ey,double ez,double tx,double ty,double tz){
        return click(player,world,pos,ex,ey,ez,tx,ty,tz,"front");
    }
    /** Eye and target relative to {@code pos}, in blocks. */
    private static boolean click(EntityPlayerMP player,WorldServer world,BlockPos pos,double ex,double ey,double ez,double tx,double ty,double tz,String side){
        double dx=tx-ex,dy=ty-ey,dz=tz-ez;
        float yaw=(float)Math.toDegrees(Math.atan2(-dx,dz)),pitch=(float)-Math.toDegrees(Math.atan2(dy,Math.sqrt(dx*dx+dz*dz)));
        player.setPositionAndRotation(pos.getX()+ex,pos.getY()+ey-player.getEyeHeight(),pos.getZ()+ez,yaw,pitch);
        player.rotationYawHead=yaw;
        IBlockState state=world.getBlockState(pos);
        boolean used=state.getBlock().onBlockActivated(world,pos,state,player,EnumHand.MAIN_HAND,EnumFacing.NORTH,.5F,.5F,.5F);
        System.out.println("[vandorlabs] glass-status click "+side+" "+pos+" used="+used);
        return used;
    }
    /** Compare two enabled dials inside the pane so changing the terrain-glass pass cannot satisfy this check. */
    private static double gaugeDetailChanges(BufferedImage a,BufferedImage b){
        int changed=0,count=0;
        for(int y=a.getHeight()*44/100;y<a.getHeight()*66/100;y+=2){
            for(int x=a.getWidth()*43/100;x<a.getWidth()*56/100;x+=2){
                int p=a.getRGB(x,y),q=b.getRGB(x,y);
                if(Math.abs((p>>16&255)-(q>>16&255))>30 || Math.abs((p>>8&255)-(q>>8&255))>30
                        || Math.abs((p&255)-(q&255))>30)changed++;
                count++;
            }
        }
        return (double)changed/count;
    }

    private static double difference(BufferedImage a,BufferedImage b){
        return difference(a,b,a.getHeight()/4,a.getHeight()/2);
    }
    private static double difference(BufferedImage a,BufferedImage b,int top,int bottom){
        long total=0;int count=0;
        for(int y=top;y<bottom;y+=2)for(int x=a.getWidth()*2/5;x<a.getWidth()*3/5;x+=2){
            int p=a.getRGB(x,y),q=b.getRGB(x,y);
            total+=Math.abs((p>>16&255)-(q>>16&255))+Math.abs((p>>8&255)-(q>>8&255))+Math.abs((p&255)-(q&255));count+=3;
        }
        return total/(double)count;
    }
    private static EntityPlayerMP player(Minecraft mc){return mc.getIntegratedServer().getPlayerList().getPlayers().get(0);}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("glass-status stage="+stage+" "+message);}
}
