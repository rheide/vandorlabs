package com.vandorlabs.client;

import com.vandorlabs.gear.*;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

/** Keep the authenticated dialog open when its clicked section becomes an endpoint payload. */
public final class GearActivationLiveChecks {
    private static final BlockPos ROOT=new BlockPos(8,130,8);
    private static int stage,ticks;
    private static long shortMoveStart;
    private static GuiModularGear screen;
    private static RampAnalogRuntimeChecks.Source source;
    private static void require(boolean value,String message){if(!value)throw new IllegalStateException("arm-activation stage="+stage+" tick="+ticks+": "+message);}
    private static EntityPlayerMP actor(Minecraft mc){return mc.getIntegratedServer().getPlayerList().getPlayers().get(0);}
    public static boolean tick(Minecraft mc)throws Exception{
        if(stage==9)return true;
        require(++ticks<400,"bounded activation and journal completion");
        if(stage==0){mc.getIntegratedServer().callFromMainThread(()->{
            EntityPlayerMP p=actor(mc);WorldServer w=p.getServerWorld();
            for(BlockPos at:BlockPos.getAllInBox(ROOT.add(-4,-2,-4),ROOT.add(4,8,4)))w.setBlockToAir(at);
            w.setBlockState(ROOT.down(),Blocks.STONE.getDefaultState(),3);
            p.setGameType(net.minecraft.world.GameType.CREATIVE);p.capabilities.isFlying=true;p.sendPlayerAbilities();p.inventory.currentItem=0;
            p.connection.setPlayerLocation(ROOT.getX()-2.5,ROOT.getY()+1,ROOT.getZ()-2.5,0,0);
            p.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(GearRegistry.GEAR_EXTENDER,7));
            for(int n=0;n<7;n++)require(p.getHeldItemMainhand().onItemUse(p,w,ROOT.down().up(n),EnumHand.MAIN_HAND,EnumFacing.UP,.5F,.5F,.5F)==EnumActionResult.SUCCESS,"normal supported placement");
            w.setBlockState(ROOT.up(7),Blocks.STONE.getDefaultState(),3);w.setBlockState(ROOT.east(),Blocks.REDSTONE_BLOCK.getDefaultState(),3);
            GearTileEntity arm=(GearTileEntity)w.getTileEntity(ROOT);arm.operator(p);require(arm.rebuild(),"column forms");
            p.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(com.vandorlabs.items.ModItems.CONFIGURIZER));p.inventoryContainer.detectAndSendChanges();return null;
        }).get();stage=1;ticks=0;return false;}
        if(stage==1){if(ticks<20||!(mc.world.getTileEntity(ROOT.up()) instanceof GearTileEntity)||mc.player.getHeldItemMainhand().getItem()!=com.vandorlabs.items.ModItems.CONFIGURIZER||mc.playerController.getCurrentGameType()!=net.minecraft.world.GameType.CREATIVE)return false;
            mc.player.connection.sendPacket(new net.minecraft.network.play.client.CPacketPlayerTryUseItemOnBlock(ROOT.up(),EnumFacing.NORTH,EnumHand.MAIN_HAND,.5F,.5F,.5F));stage=2;ticks=0;return false;
        }
        if(stage==2){if(!(mc.currentScreen instanceof GuiModularGear))return false;screen=(GuiModularGear)mc.currentScreen;
            java.util.List<net.minecraft.client.gui.GuiButton> buttons=net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(net.minecraft.client.gui.GuiScreen.class,screen,"buttonList","field_146292_n");
            net.minecraft.client.gui.GuiButton tab=buttons.stream().filter(b->b.id==21).findFirst().get();screen.mouseClicked(tab.x+4,tab.y+4,0);
            net.minecraft.client.gui.GuiButton activation=buttons.stream().filter(b->b.id==0).findFirst().get();screen.mouseClicked(activation.x+4,activation.y+4,0);stage=3;ticks=0;return false;
        }
        require(mc.currentScreen==screen,"activation closed the original dialog");
        if(stage==3){
            boolean done=mc.getIntegratedServer().callFromMainThread(()->{
                GearTileEntity arm=(GearTileEntity)actor(mc).world.getTileEntity(ROOT);
                return arm!=null&&arm.triggerMode==1&&!arm.analogDeployment()&&arm.progress()==0
                        &&!ArmTransactions.locked(actor(mc).world,ROOT)
                        &&actor(mc).openContainer instanceof com.vandorlabs.container.ContainerModularGear;
            }).get();
            if(!done||ticks<30)return false;
            java.util.List<net.minecraft.client.gui.GuiButton> buttons=net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(net.minecraft.client.gui.GuiScreen.class,screen,"buttonList","field_146292_n");
            net.minecraft.client.gui.GuiButton deployment=buttons.stream().filter(b->b.id==com.vandorlabs.ui.GearDialog.DEPLOYMENT).findFirst().get();
            require(deployment.visible&&deployment.displayString.equals("Deployment: Digital (on/off)"),"digital default");
            screen.mouseClicked(deployment.x+4,deployment.y+4,1);
            require(deployment.displayString.equals("Deployment: Analog (0-15)"),"right click selects analog");
            stage++;ticks=0;return false;
        }
        boolean done=mc.getIntegratedServer().callFromMainThread(()->{
            WorldServer w=actor(mc).getServerWorld();
            GearTileEntity arm=(GearTileEntity)w.getTileEntity(ROOT);
            // A six-block stroke passes exactly through the middle cell at phase 0.5.
            // None of these requested stops is there, including the two strokes across it.
            require(w.getBlockState(ROOT.up(4)).getBlock()==GearRegistry.GEAR_EXTENDER,
                    "crossing a whole block while moving must not publish the payload");
            if(!arm.analogDeployment()||ArmTransactions.locked(w,ROOT))return false;
            if(stage==4){
                source=new RampAnalogRuntimeChecks.Source();
                source.setWorld(w);source.setPos(ROOT.west(4));source.level(6);
                arm.setRedstoneChannel(8190);arm.input();
                require(arm.nextProgress()==0,"local 15 wins over channel 5");
                w.setBlockToAir(ROOT.east());
                return true;
            }
            int expected=stage==5?6:stage==6?5:stage==7?10:0;
            if(arm.progress()!=arm.nextProgress())return false;
            if(Math.abs(arm.pose(arm.progress()).footOffsetY()-expected*2/5D)>1e-7)return false;
            if(stage==5){
                if(ticks<30)return false;
                require(arm.payload()!=null&&!arm.payload().materialized(),"fractional payload belongs to arm");
                shortMoveStart=w.getTotalWorldTime();
                source.level(5);
                arm.input();
                double first=arm.nextProgress();
                require(first==arm.nextProgress(),"previewing movement cannot consume a tick");
                double distance=arm.pose(arm.progress()).footOffsetY()-arm.pose(first).footOffsetY();
                require(distance>0&&distance<0.05,"level 6 to 5 eases in, first step="+distance);
            }else if(stage==6){
                require(w.getTotalWorldTime()-shortMoveStart>=8,"one level takes at least eight ticks");
                if(ticks<20)return false;
                require(w.getBlockState(ROOT.up(5)).getBlock()==Blocks.STONE&&arm.payload().materialized(),"level 5 snaps two blocks into a six-block stroke");
                net.minecraft.nbt.NBTTagCompound saved=arm.writeToNBT(new net.minecraft.nbt.NBTTagCompound());
                arm.readFromNBT(saved);arm.operator(actor(mc));arm.onLoad();
                require(arm.analogDeployment()&&arm.progress()==arm.nextProgress(),"reload retains intermediate stop");
                w.setBlockState(ROOT.up(5),Blocks.GOLD_BLOCK.getDefaultState(),3);
                source.level(10);
            }else if(stage==7){
                if(ticks<30)return false;
                require(w.getBlockState(ROOT.up(3)).getBlock()==Blocks.GOLD_BLOCK&&arm.payload().materialized(),"edited native block follows to level 10");
                require(w.getBlockState(ROOT.up(5)).getBlock()==GearRegistry.GEAR_EXTENDER,"displaced arm section restored");
                source.level(0);
            }else{
                if(w.getBlockState(ROOT.up(7)).getBlock()!=Blocks.GOLD_BLOCK)return false;
                require(!arm.hasStoredSections(),"all sections restored after reversal");
                com.vandorlabs.redstone.RedstoneChannels.unregister(source);
                source=null;
            }
            return true;
        }).get();
        if(!done)return false;
        ticks=0;
        if(++stage!=9)return false;
        mc.player.closeScreen();
        System.out.println("[vandorlabs][reprolab] arm-activation PASS digital-retraction analog-dialog levels-15-6-5-10-0 grid-stop-edit reload reversal native-payload");
        return true;
    }
    /** Also exercised with real joined platforms and both sizes by ArmImprovementsLiveChecks. */
    public static void drive(GearTileEntity arm, int level, boolean inverted){
        if(source==null){
            source=new RampAnalogRuntimeChecks.Source();
            source.setWorld(arm.getWorld());
            source.setPos(arm.getPos().west(4));
        }
        source.level(level);
        net.minecraft.nbt.NBTTagCompound settings=arm.settings();
        settings.setString("Channels","8190");
        settings.setBoolean("AnalogDeployment",true);
        settings.setInteger("Trigger",inverted?2:1);
        arm.configure(settings);
    }
    public static void manualStart(GearTileEntity arm){
        net.minecraft.nbt.NBTTagCompound settings=arm.settings();
        settings.setString("Channels","");
        settings.setBoolean("AnalogDeployment",false);
        settings.setInteger("Trigger",0);
        settings.setBoolean("Deployed",true);
        arm.configure(settings);
        com.vandorlabs.redstone.RedstoneChannels.unregister(source);
        source=null;
    }
    private GearActivationLiveChecks(){}
}
