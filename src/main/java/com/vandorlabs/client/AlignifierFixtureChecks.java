package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockBridgeChair;
import com.vandorlabs.blocks.BlockIndustrialLever;
import com.vandorlabs.blocks.BlockVandorSwitch;
import com.vandorlabs.items.ItemAlignifier;
import com.vandorlabs.items.ModItems;
import com.vandorlabs.tiles.TileEntityPilotSeat;
import com.vandorlabs.tiles.TileEntityProgrammableChair;
import com.vandorlabs.tiles.TileEntityRedstoneChannel;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import static com.vandorlabs.display.AlignifierMotion.AIM;
import static com.vandorlabs.display.AlignifierMotion.DEPTH_ROLL;
import static com.vandorlabs.display.AlignifierMotion.POSITION;

/** Ordinary synchronized right-clicks and held ticks on representative Forge fixtures. */
final class AlignifierFixtureChecks {
    private enum Sample {
        CHAIR_HEIGHT("programmable_chair",POSITION,true,2,0,0),
        CHAIR_TURN("programmable_chair",AIM,true,1,2,0),
        CONNECTED("luxury_seat",POSITION,false,2,0,0),
        PILOT("pilot_seat",POSITION,true,3,0,0),
        ADVANCED("chair_siderests",POSITION,false,3,0,0),
        LEVER("industrial_power_lever",POSITION,false,3,0,0),
        ROCKER("rocker_switch",AIM,false,0,2,1),
        SLIDER("wall_slider",AIM,false,0,2,1),
        READER("access_card_slot",POSITION,false,3,0,0),
        WRONG_MODE("rocker_switch",DEPTH_ROLL,false,0,0,0),
        CONTROLLER("vehicle_controller",POSITION,false,0,0,0),
        STRUCTURE("minecraft:stone",POSITION,false,0,0,0);

        final String id;
        final int mode,height,tilt,direction;
        final boolean upper;
        Sample(String id,int mode,boolean upper,int height,int tilt,int direction){
            this.id=id.contains(":")?id:"vandorlabs:"+id;
            this.mode=mode;
            this.upper=upper;
            this.height=height;
            this.tilt=tilt;
            this.direction=direction;
        }
        boolean active(){return this!=WRONG_MODE&&this!=CONTROLLER&&this!=STRUCTURE;}
    }
    private static final Sample[] SAMPLES=Sample.values();
    private static int index,stage,ticks;
    private static volatile boolean ready;
    private static volatile Throwable failure;
    private static volatile Vec3d eye;

    private AlignifierFixtureChecks(){}

    static boolean tick(Minecraft mc){
        if(failure!=null)throw new IllegalStateException("alignifier fixtures "+SAMPLES[index]+" stage "+stage,failure);
        if(index==SAMPLES.length)return true;
        Sample sample=SAMPLES[index];
        BlockPos pos=new BlockPos(8+index%4*5,100,24+index/4*5);
        if(++ticks>100)throw new IllegalStateException("alignifier fixtures timed out at "+sample+" stage "+stage
                +" mode="+mc.playerController.getCurrentGameType()+" held="+mc.player.getHeldItemMainhand()
                +" slot="+mc.player.inventory.currentItem+" expected eye="+eye+" actual="+mc.player.getPositionEyes(1));
        switch(stage){
            case 0:
                server(mc,(world,player)->prepare(world,player,pos,sample));
                next(1);
                return false;
            case 1:
                if(!ready||mc.playerController.getCurrentGameType()!=GameType.CREATIVE
                        ||mc.player.inventory.currentItem!=0||mc.player.getHeldItemMainhand().getItem()!=ModItems.ALIGNIFIER
                        ||ItemAlignifier.mode(mc.player.getHeldItemMainhand())!=sample.mode
                        ||mc.player.getPositionEyes(1).squareDistanceTo(eye)>.001
                        ||mc.world.getBlockState(pos).getBlock()!=Block.getBlockFromName(sample.id))return false;
                RayTraceResult hit=mc.player.rayTrace(5,1);
                if(hit==null||!hit.getBlockPos().equals(sample.upper?pos.up():pos))return false;
                EnumActionResult result=mc.playerController.processRightClickBlock(mc.player,mc.world,
                        hit.getBlockPos(),hit.sideHit,hit.hitVec,EnumHand.MAIN_HAND);
                require(!sample.active()||result==EnumActionResult.SUCCESS,sample+" consumes ordinary right-click");
                require(mc.player.isHandActive()==sample.active(),sample+" client held use matches eligibility");
                if(sample.active())use(mc,true);
                next(2);
                return false;
            case 2:
                if(ticks<8)return false;
                server(mc,(world,player)->{
                    require(player.isHandActive()==sample.active(),sample+" server held use matches eligibility");
                    float yaw=sample.mode==AIM?45:0;
                    float pitch=sample.mode==AIM?-15:-24;
                    player.connection.setPlayerLocation(player.posX,player.posY,player.posZ,yaw,pitch);
                });
                next(3);
                return false;
            case 3:
                if(!ready||ticks<8)return false;
                server(mc,(world,player)->{
                    require(pose(world,pos,sample),sample+" authoritative pose and ordinary state");
                    if(sample.active())require(player.getRidingEntity()==null,sample+" tool does not board");
                });
                next(4);
                return false;
            case 4:
                if(!ready||!pose(mc.world,pos,sample))return false;
                if(sample.active()){
                    use(mc,false);
                    mc.playerController.onStoppedUsingItem(mc.player);
                }
                System.out.println("[vandorlabs][reprolab] alignifier-fixture PASS "+sample);
                index++;
                next(0);
                return index==SAMPLES.length;
            default: throw new IllegalStateException("Invalid Alignifier fixture stage "+stage);
        }
    }

    private static void next(int value){stage=value;ticks=0;}
    private static void use(Minecraft mc,boolean held){KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(),held);}

    private interface ServerStep { void run(WorldServer world,EntityPlayerMP player); }
    private static void server(Minecraft mc,ServerStep step){
        ready=false;
        mc.getIntegratedServer().addScheduledTask(()->{
            try{
                step.run(mc.getIntegratedServer().getWorld(0),mc.getIntegratedServer().getPlayerList().getPlayers().get(0));
                ready=true;
            }catch(RuntimeException|LinkageError error){failure=error;}
        });
    }

    private static void prepare(WorldServer world,EntityPlayerMP player,BlockPos pos,Sample sample){
        player.setGameType(GameType.CREATIVE);
        player.capabilities.isFlying=true;
        player.sendPlayerAbilities();
        player.rotationYaw=0;
        player.rotationPitch=0;
        player.setSneaking(false);
        Block block=Block.getBlockFromName(sample.id);
        boolean wall=block instanceof BlockIndustrialLever||block instanceof BlockVandorSwitch;
        BlockPos support=wall?pos.south():pos.down();
        for(BlockPos clear:BlockPos.getAllInBox(pos.add(-1,0,-3),pos.add(1,2,1)))world.setBlockToAir(clear);
        world.setBlockState(support,Blocks.QUARTZ_BLOCK.getDefaultState(),3);
        require(LiveGallery.place(world,player,new ItemStack(block),support,wall?EnumFacing.NORTH:EnumFacing.UP,.5F,.5F,.5F),
                sample+" real item placement");
        require(world.getBlockState(pos).getBlock()==block,sample+" correct placed target");
        if(sample==Sample.CHAIR_HEIGHT||sample==Sample.CHAIR_TURN)
            ((TileEntityProgrammableChair)world.getTileEntity(pos)).setStyle(1);
        BlockPos hitPos=sample.upper?pos.up():pos;
        double distance=2;
        eye=null;
        for(double y:new double[]{.25,.375,.5,.625,.125}){
            Vec3d start=new Vec3d(hitPos).addVector(.5,y,-distance);
            RayTraceResult hit=world.rayTraceBlocks(start,start.addVector(0,0,5),false,false,false);
            if(hit!=null&&hit.getBlockPos().equals(hitPos)){eye=start;break;}
        }
        require(eye!=null,sample+" unobstructed actual target ray");
        ItemStack tool=new ItemStack(ModItems.ALIGNIFIER);
        tool.setTagInfo("AlignmentMode",new NBTTagInt(sample.mode));
        player.inventory.currentItem=0;
        player.setHeldItem(EnumHand.MAIN_HAND,tool);
        player.inventoryContainer.detectAndSendChanges();
        player.connection.setPlayerLocation(eye.x,eye.y-player.getEyeHeight(),eye.z,0,0);
    }

    private static boolean pose(World world,BlockPos pos,Sample sample){
        if(sample==Sample.STRUCTURE)return world.getBlockState(pos).getBlock()==Blocks.STONE;
        TileEntity tile=world.getTileEntity(pos);
        if(tile==null)return false;
        NBTTagCompound pose=tile.writeToNBT(new NBTTagCompound());
        if(tile instanceof TileEntityProgrammableChair){
            return pose.getInteger("ChairHeight")==sample.height&&pose.getInteger("ChairAngle")==sample.tilt
                    &&(!(world.getBlockState(pos).getBlock() instanceof BlockBridgeChair)||pose.getInteger("ChairStyle")==1);
        }
        if(tile instanceof TileEntityPilotSeat)return pose.getInteger("PilotHeight")==sample.height;
        if(tile instanceof TileEntityRedstoneChannel){
            if(pose.getInteger("BaseHeight")!=sample.height||pose.getInteger("BaseTilt")!=sample.tilt
                    ||pose.getInteger("TiltDirection")!=sample.direction)return false;
            return world.getBlockState(pos).getBlock() instanceof BlockIndustrialLever
                    ? !world.getBlockState(pos).getValue(BlockIndustrialLever.POWERED)
                    : !world.getBlockState(pos).getValue(BlockVandorSwitch.ON);
        }
        return false;
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new IllegalStateException("alignifier fixtures "+message);
    }
}
