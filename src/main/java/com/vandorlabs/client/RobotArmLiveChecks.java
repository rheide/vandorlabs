package com.vandorlabs.client;

import com.vandorlabs.display.DisplayArmGeometry.Vec;
import com.vandorlabs.display.RobotArmPose;
import com.vandorlabs.copier.CopyMaterials;
import com.vandorlabs.items.ModItems;
import com.vandorlabs.robot.*;
import static com.vandorlabs.robot.RobotArmContainer.*;
import com.vandorlabs.ui.RobotArmDialog;
import com.vandorlabs.vehicle.VehicleStructure;
import com.vandorlabs.vehicle.VehicleTileData;
import com.vandorlabs.vehicle.VehicleWorld;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import java.io.File;
import java.util.Collections;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;

/** The stock controller sends the block-use and Alignifier packets for the posed tip. */
final class RobotArmLiveChecks {
    private static final BlockPos AT=new BlockPos(20,175,20);
    private static final String NAME="Assembly payload";
    private static volatile boolean ready;
    private static volatile Throwable failure;
    private static int stage,ticks,delay;
    private static Vec before;
    private static int[] expectedAngles;
    private static LiveGallery gallery;
    private interface Step{void run(WorldServer world,EntityPlayerMP p);}
    private static void server(Minecraft mc,Step step){
        ready=false;
        mc.getIntegratedServer().addScheduledTask(()->{
            try{
                EntityPlayerMP p=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
                step.run(p.getServerWorld(),p);ready=true;
            }catch(RuntimeException|AssertionError e){failure=e;}
        });
    }
    private static void need(boolean value,String msg){if(!value)throw new IllegalStateException("robot-arm "+msg);}
    private static void hand(EntityPlayerMP p,ItemStack stack){
        p.inventory.currentItem=0;p.setHeldItem(EnumHand.MAIN_HAND,stack);
        p.inventoryContainer.detectAndSendChanges();
    }
    private static void aim(EntityPlayerMP p,Vec tip){
        p.connection.setPlayerLocation(AT.getX()-2,AT.getY()+tip.y/16-p.getEyeHeight(),AT.getZ()+tip.z/16,-90,0);
    }
    private static void setup(WorldServer w,EntityPlayerMP p){
        geometryChecks();
        w.setWorldTime(6000);w.getGameRules().setOrCreateGameRule("doDaylightCycle","false");
        for(BlockPos pos:BlockPos.getAllInBox(AT.add(-5,-2,-5),AT.add(5,3,5)))
            w.setBlockState(pos,pos.getY()==AT.getY()-2?Blocks.STONE.getDefaultState():Blocks.AIR.getDefaultState(),2);
        for(EnumFacing face:EnumFacing.values()){
            RobotArmPose home=new RobotArmPose(face.getIndex(),RobotArmPose.home(face.getIndex()));
            for(Vec test:new Vec[]{home.shoulder,home.tip,new Vec(-77,98,32)}){
                RobotArmPose pose=new RobotArmPose(face.getIndex(),test);
                need(Math.abs(pose.shoulder.subtract(pose.elbow).length()-10)<1e-8
                        &&Math.abs(pose.elbow.subtract(pose.wrist).length()-10)<1e-8,"rigid links "+face);
                need(pose.tip.subtract(new RobotArmPose(face.getIndex(),pose.tip).tip).length()<1e-8,"stable saved target "+face);
            }
        }
        w.setBlockState(AT.down(),Blocks.IRON_BLOCK.getDefaultState());
        p.setGameType(GameType.SURVIVAL);p.capabilities.allowFlying=true;p.capabilities.isFlying=true;p.sendPlayerAbilities();
        p.connection.setPlayerLocation(AT.getX()-2,AT.getY(),AT.getZ()+1,-90,0);
        Block block=Block.getBlockFromName("vandorlabs:robot_arm");
        need(LiveGallery.place(w,p,new ItemStack(block),AT.down(),EnumFacing.UP,.5f,1,.5f),"place on pedestal");
        RobotArmTile arm=(RobotArmTile)w.getTileEntity(AT);aim(p,arm.pose().tip);
        ItemStack chest=new ItemStack(Blocks.CHEST);chest.setStackDisplayName(NAME);
        byte[] attachmentData=new byte[32768];
        new java.util.Random(75317L).nextBytes(attachmentData);
        chest.setTagInfo("AssemblyArchive",new NBTTagByteArray(attachmentData));
        hand(p,chest);
    }
    private static void geometryChecks(){
        for(EnumFacing face:EnumFacing.values())for(int joints=1;joints<=4;joints++)
            for(int length:new int[]{4,5,16})for(int style=0;style<=RobotArmPose.CYBER;style++)
                for(Vec goal:new Vec[]{RobotArmPose.home(face.getIndex()),new Vec(8,8,8),new Vec(0,0,0),new Vec(4,96,-45)}){
                    RobotArmPose pose=new RobotArmPose(face.getIndex(),goal,joints,length,style);
                    need(pose.pivots.size()==joints+2,"all selected elbows");
                    RobotArmPose equivalent=new RobotArmPose(face.getIndex(),goal,joints,length,style,pose.angles());
                    for(int n=0;n<pose.pivots.size();n++)need(equivalent.pivots.get(n).subtract(pose.pivots.get(n)).length()<1e-6,"legacy bend angles reproduce saved pose");
                    for(int axis=1;axis<joints+2;axis++){
                        double[] values=pose.angles();values[axis]=Math.IEEEremainder(values[axis]+30,360);
                        RobotArmPose edited=new RobotArmPose(face.getIndex(),goal,joints,length,style,values);
                        for(int n=0;n<axis;n++)need(equivalent.pivots.get(n).subtract(edited.pivots.get(n)).length()<1e-6,"stationary upstream pivot");
                        need(edited.pivots.get(axis).subtract(equivalent.pivots.get(axis)).length()>.5,"selected joint turns");
                        for(int n=0;n<values.length;n++)need(edited.angle(n)==values[n],"other controls stay set");
                    }
                    for(Vec joint:pose.pivots)
                        need(joint.subtract(pose.shoulder).dot(pose.normal)>=-2.00001,"links clear the mounting plate");
                    for(int i=1;i<pose.pivots.size();i++)
                        need(Math.abs(pose.pivots.get(i).subtract(pose.pivots.get(i-1)).length()-length*4.0/(joints+1))<1e-6,"equal rigid lengths");
                }
    }
    private static void copyCost(WorldServer world,RobotArmTile arm){
        NBTTagCompound saved=arm.writeToNBT(new NBTTagCompound());
        VehicleStructure snapshot=VehicleStructure.display(Collections.singletonList(
                new VehicleStructure.Cell(BlockPos.ORIGIN,world.getBlockState(arm.getPos()),
                        VehicleTileData.translated(saved,BlockPos.ORIGIN.subtract(arm.getPos())))));
        VehicleWorld view=new VehicleWorld(world,snapshot);
        List<CopyMaterials.Need> cost=CopyMaterials.forSnapshot(snapshot,view,false);
        need(CopyMaterials.forSnapshot(snapshot,view,true).isEmpty(),"Creative copy is free");
        need(cost.size()==(arm.payload().isEmpty()?1:2),"only arm and attached item charged");
        for(CopyMaterials.Need material:cost){
            need(material.count==1,"one of each arm material");
            if(material.exact){
                need(CopyMaterials.satisfies(material,arm.payload()),"actual held item funds the copy");
                need(!CopyMaterials.satisfies(material,new ItemStack(arm.payload().getItem())),"unconfigured replacement rejected");
            }else{
                need(material.item.getItem()==net.minecraft.item.Item.getItemFromBlock(world.getBlockState(arm.getPos()).getBlock()),"arm body required");
                ItemStack body=material.item.copy();
                need(CopyMaterials.satisfies(material,body),"ordinary arm funds the body");
                body.setTagInfo("BlockEntityTag",saved);
                need(CopyMaterials.satisfies(material,body)==arm.payload().isEmpty(),"filled material arm cannot be spent as an empty body");
            }
        }
    }
    private static int packetBytes(SPacketUpdateTileEntity packet){
        PacketBuffer bytes=new PacketBuffer(io.netty.buffer.Unpooled.buffer());
        try{
            packet.writePacketData(bytes);
            return bytes.readableBytes();
        }catch(java.io.IOException failure){
            throw new IllegalStateException("Robot Arm packet encoding",failure);
        }finally{
            bytes.release();
        }
    }
    private static void posePackets(WorldServer world,RobotArmTile source){
        RobotArmTile lateViewer=new RobotArmTile();
        lateViewer.setWorld(world);
        lateViewer.handleUpdateTag(source.getUpdateTag());
        need(ItemStack.areItemStacksEqual(lateViewer.payload(),source.payload()),"fresh chunk sync includes full held item");
        NBTTagCompound withoutItem=source.getUpdateTag();
        withoutItem.removeTag("Payload");
        RobotArmTile empty=new RobotArmTile();
        empty.setWorld(world);
        empty.readFromNBT(withoutItem);
        SPacketUpdateTileEntity delta=source.posePacket();
        int full=packetBytes(source.getUpdatePacket()),pose=packetBytes(delta);
        need(pose==packetBytes(empty.posePacket())&&pose<256&&full>=32768,"bounded robot pose packet full="+full+" pose="+pose);
        lateViewer.onDataPacket(null,delta);
        need(ItemStack.areItemStacksEqual(lateViewer.payload(),source.payload())
                &&lateViewer.pose().tip.subtract(source.pose().tip).length()<1e-8,"pose packet preserves held item and orientation");
        lateViewer.onDataPacket(null,empty.getUpdatePacket());
        need(lateViewer.payload().isEmpty(),"detach packet clears old attachment");
        System.out.println("[vandorlabs][reprolab] robot-arm full attachment bytes="+full+" pose bytes="+pose);
    }
    private static boolean click(Minecraft mc,RobotArmTile arm){
        if(arm==null)return false;
        Vec tip=arm.pose().tip;
        Vec3d eye=mc.player.getPositionEyes(1);
        Vec3d direction=new Vec3d(AT).addVector(tip.x/16,tip.y/16,tip.z/16).subtract(eye);
        if(direction.lengthVector()>mc.playerController.getBlockReachDistance())return false;
        mc.player.rotationYaw=mc.player.prevRotationYaw=(float)Math.toDegrees(Math.atan2(-direction.x,direction.z));
        mc.player.rotationPitch=mc.player.prevRotationPitch=(float)-Math.toDegrees(Math.atan2(direction.y,Math.hypot(direction.x,direction.z)));
        Vec3d end=eye.add(mc.player.getLookVec().scale(mc.playerController.getBlockReachDistance()));
        RayTraceResult hit=RobotArmBlock.trace(mc.world,eye,end);
        if(hit==null||!hit.getBlockPos().equals(AT))return false;
        need(mc.playerController.processRightClickBlock(mc.player,mc.world,AT,hit.sideHit,hit.hitVec,EnumHand.MAIN_HAND)
                ==EnumActionResult.SUCCESS,"tip use "+mc.player.getHeldItemMainhand());
        return true;
    }
    private static GuiButton control(GuiRobotArm gui,int id){
        List<GuiButton> buttons=net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(GuiScreen.class,gui,"buttonList","field_146292_n");
        for(GuiButton b:buttons)if(b.id==id)return b;
        throw new IllegalStateException("Robot Arm dialog missing control "+id);
    }
    private static void settings(GuiRobotArm gui)throws Exception{
        GuiButton joints=control(gui,RobotArmDialog.JOINTS),style=control(gui,RobotArmDialog.STYLE),length=control(gui,RobotArmDialog.LENGTH);
        gui.mouseClicked(joints.x+4,joints.y+4,1);
        gui.mouseClicked(style.x+4,style.y+4,0);
        int x=length.x+length.width-2,y=length.y+length.height/2;
        gui.mouseClicked(x,y,0);length.mouseReleased(x,y);
    }
    private static int setSlider(GuiRobotArm gui,int id,double fraction)throws Exception{
        net.minecraftforge.fml.client.config.GuiSlider slider=(net.minecraftforge.fml.client.config.GuiSlider)control(gui,id);
        int x=slider.x+4+(int)Math.round((slider.width-8)*fraction),y=slider.y+slider.height/2;
        gui.mouseClicked(x,y,0);slider.mouseReleased(x,y);
        return slider.getValueInt();
    }

    private static void driveChecks(WorldServer w,EntityPlayerMP player){
        RobotArmTile arm=(RobotArmTile)w.getTileEntity(AT);
        RobotArmContainer editor=(RobotArmContainer)player.openContainer;
        List<Vec> links=arm.pose().pivots;
        need(Math.abs(links.get(2).subtract(links.get(1)).length()-4.8)<1e-5,"half-length actuator");
        need(Math.abs(links.get(3).x-links.get(2).x)>3,"ball swing leaves bend plane");
        int initial=arm.angle(10);
        arm.setAngle(9,100);arm.setAngle(10,initial-90);arm.setAngle(0,90);
        need(editor.enchantItem(player,SAVE_END)&&editor.enchantItem(player,DEPLOYMENT),"store End and select analog");
        RampAnalogRuntimeChecks.Source input=new RampAnalogRuntimeChecks.Source();
        input.setWorld(w);input.setPos(AT.west(4));input.level(5);
        arm.channels(com.vandorlabs.redstone.ChannelList.of(8190));
        try{
            need(editor.enchantItem(player,ACTIVATION+1),"power on");
            for(int i=0;i<25;i++)arm.update();
            need(arm.angle(0)==30&&arm.angle(9)==33&&arm.angle(10)==initial-30,"analog interpolates every joint");
            RobotArmTile restored=new RobotArmTile();restored.setWorld(w);restored.readFromNBT(arm.getUpdateTag());
            need(restored.saved(0)&&restored.saved(1)&&restored.activation()==1&&restored.analog()&&restored.pose().tip.subtract(arm.pose().tip).length()<1e-6,"mixed pose reload");
            editor.enchantItem(player,ACTIVATION+2);
            for(int i=0;i<25;i++)arm.update();
            need(arm.angle(0)==60,"analog inversion");
            editor.enchantItem(player,ACTIVATION);
            Vec goal=arm.pose().tip.add(new Vec(2,1,1));
            double distance=arm.pose().tip.subtract(goal).length();
            arm.move(goal);
            need(arm.pose().tip.subtract(goal).length()<distance&&arm.angle(2)==0,"mixed drag respects actuator");
        }finally{com.vandorlabs.redstone.RedstoneChannels.unregister(input);}
    }

    static boolean tick(Minecraft mc,File dir)throws Exception{
        if(failure!=null)throw new IllegalStateException("Robot Arm server fixture",failure);
        if(++ticks>1100)throw new IllegalStateException("robot-arm stage="+stage+" ready="+ready+" pos="+mc.player.getPosition()+" mode="+mc.playerController.getCurrentGameType()+" slot="+mc.player.inventory.currentItem+" held="+mc.player.getHeldItemMainhand().getDisplayName()+" tile="+mc.world.getTileEntity(AT)+" eye="+mc.player.getPositionEyes(1));
        if(ticks<25)return false;
        RobotArmTile arm=mc.world.getTileEntity(AT) instanceof RobotArmTile?(RobotArmTile)mc.world.getTileEntity(AT):null;
        switch(stage){
            case 0:
                mc.displayGuiScreen(null);mc.setIngameFocus();
                server(mc,RobotArmLiveChecks::setup);stage++;return false;
            case 1:
                if(!ready||arm==null||mc.player.inventory.currentItem!=0||mc.playerController.getCurrentGameType()!=GameType.SURVIVAL
                        ||!NAME.equals(mc.player.getHeldItemMainhand().getDisplayName())||!click(mc,arm))return false;
                stage++;return false;
            case 2:
                if(arm==null||!NAME.equals(arm.payload().getDisplayName())||!mc.player.getHeldItemMainhand().isEmpty())return false;
                before=arm.pose().tip;
                server(mc,(w,p)->hand(p,new ItemStack(ModItems.ALIGNIFIER)));stage++;return false;
            case 3:
                if(!ready||mc.player.getHeldItemMainhand().getItem()!=ModItems.ALIGNIFIER)return false;
                net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(),true);
                need(mc.playerController.processRightClick(mc.player,mc.world,EnumHand.MAIN_HAND)==EnumActionResult.SUCCESS,"grab placed arm");
                stage++;return false;
            case 4:
                if(++delay<6)return false;
                server(mc,(w,p)->{
                    need(p.isHandActive(),"server holds Alignifier");p.connection.setPlayerLocation(p.posX,p.posY,p.posZ,-88,8);
                    ModItems.ALIGNIFIER.onUsingTick(p.getHeldItemMainhand(),p,71990);
                });stage++;return false;
            case 5:
                if(!ready||arm==null||arm.pose().tip.subtract(before).length()<2)return false;
                net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(),false);
                server(mc,(w,p)->{
                    RobotArmTile source=(RobotArmTile)w.getTileEntity(AT);p.stopActiveHand();
                    copyCost(w,source);
                    posePackets(w,source);
                    NBTTagCompound saved=source.writeToNBT(new NBTTagCompound());
                    RobotArmTile reload=new RobotArmTile();reload.setWorld(w);reload.readFromNBT(saved);
                    need(reload.pose().tip.subtract(source.pose().tip).length()<1e-8&&ItemStack.areItemStacksEqual(reload.payload(),source.payload()),"saved articulated payload");
                });
                gallery=new LiveGallery("robot-arm",AT).shot("carrying",3.25,.45,1.7,111,23);
                stage++;return false;
            case 6:
                if(!ready||!gallery.tick(mc,dir))return false;
                server(mc,(w,p)->{hand(p,ItemStack.EMPTY);aim(p,((RobotArmTile)w.getTileEntity(AT)).pose().tip);});
                stage++;return false;
            case 7:
                if(!ready||arm==null||!mc.player.getHeldItemMainhand().isEmpty()||mc.player.posX>AT.getX()-1.9||!click(mc,arm))return false;
                stage++;return false;
            case 8:
                if(arm==null||!arm.payload().isEmpty()||!NAME.equals(mc.player.getHeldItemMainhand().getDisplayName()))return false;
                server(mc,(w,p)->{
                    BlockPos landing=AT.east(2);
                    w.setBlockState(landing.down(),Blocks.IRON_BLOCK.getDefaultState());
                    need(LiveGallery.place(w,p,p.getHeldItemMainhand(),landing.down(),EnumFacing.UP,.5f,1,.5f),"re-place retrieved chest");
                    need(w.getTileEntity(landing) instanceof net.minecraft.tileentity.TileEntityChest
                            &&NAME.equals(((net.minecraft.tileentity.TileEntityChest)w.getTileEntity(landing)).getName()),"retrieved chest keeps custom name");
                    ItemStack tool=new ItemStack(Items.DIAMOND_PICKAXE);tool.setItemDamage(41);hand(p,tool);
                });stage++;return false;
            case 9:
                if(!ready||mc.player.getHeldItemMainhand().getItem()!=Items.DIAMOND_PICKAXE||!click(mc,arm))return false;
                stage++;return false;
            case 10:
                if(arm==null||arm.payload().getItemDamage()!=41)return false;
                server(mc,(w,p)->{
                    copyCost(w,(RobotArmTile)w.getTileEntity(AT));
                    w.setBlockToAir(AT);
                    List<EntityItem> drops=w.getEntitiesWithinAABB(EntityItem.class,new AxisAlignedBB(AT).grow(2),
                            e->e!=null&&e.getItem().getItem()==Items.DIAMOND_PICKAXE);
                    need(drops.size()==1&&drops.get(0).getItem().getItemDamage()==41&&p.getHeldItemMainhand().isEmpty(),"exactly one original tool on removal");
                });stage++;return false;
            case 11:
                if(!ready)return false;
                server(mc,(w,p)->{
                    need(LiveGallery.place(w,p,new ItemStack(Block.getBlockFromName("vandorlabs:robot_arm")),AT.down(),EnumFacing.UP,.5f,1,.5f),"replace fresh arm");
                    RobotArmTile fresh=(RobotArmTile)w.getTileEntity(AT);
                    copyCost(w,fresh);
                    aim(p,fresh.pose().tip);hand(p,ItemStack.EMPTY);
                });stage++;return false;
            case 12:
                if(!ready||arm==null||!mc.player.getHeldItemMainhand().isEmpty()||!click(mc,arm))return false;
                stage++;return false;
            case 13:
                if(!(mc.currentScreen instanceof GuiRobotArm))return false;
                settings((GuiRobotArm)mc.currentScreen);stage++;return false;
            case 14:
                if(arm==null||arm.joints()!=4||arm.length()!=16||arm.style()!=RobotArmPose.PRISM)return false;
                mc.player.closeScreen();
                server(mc,(w,p)->{
                    RobotArmTile source=(RobotArmTile)w.getTileEntity(AT);
                    source.move(new Vec(8,10,150));
                    Vec end=source.pose().tip;
                    need(end.z>64,"gripper reaches outside original two-block lookup");
                    Vec3d tip=new Vec3d(AT).addVector(end.x/16,end.y/16,end.z/16);
                    need(RobotArmBlock.trace(w,tip.addVector(1,0,0),tip.addVector(-1,0,0))!=null,"distant gripper clickable");
                    NBTTagCompound data=source.writeToNBT(new NBTTagCompound());
                    RobotArmTile reload=new RobotArmTile();reload.setWorld(w);reload.readFromNBT(data);
                    need(reload.joints()==4&&reload.style()==1&&reload.length()==16&&end.subtract(reload.pose().tip).length()<1e-6,"four-block Prism reload");
                    source.move(new Vec(9,18,52));aim(p,source.pose().tip);hand(p,new ItemStack(ModItems.CONFIGURIZER));
                });
                gallery=new LiveGallery("robot-arm",AT).shot("prism",4.75,1.1,3.9,119,17);
                stage++;return false;
            case 15:
                if(!ready||!gallery.tick(mc,dir))return false;
                server(mc,(w,p)->aim(p,((RobotArmTile)w.getTileEntity(AT)).pose().tip));
                stage++;return false;
            case 16:
                if(!ready||arm==null||mc.player.posX>AT.getX()-1.9||mc.player.getHeldItemMainhand().getItem()!=ModItems.CONFIGURIZER||!click(mc,arm))return false;
                stage++;return false;
            case 17:
                if(!(mc.currentScreen instanceof GuiRobotArm))return false;
                GuiRobotArm gui=(GuiRobotArm)mc.currentScreen;
                GuiButton range=control(gui,RobotArmDialog.LENGTH);
                need(RobotArmDialog.length(16).equals(range.displayString),"Configurator sees persisted reach");
                gui.mouseClicked(range.x+2,range.y+8,0);range.mouseReleased(range.x+2,range.y+8);
                stage++;return false;
            case 18:
                if(!ready||arm==null||arm.length()!=4)return false;
                need(arm.pose().wrist.subtract(arm.pose().shoulder).length()<=16.00001,"shortening clamps current target");
                GuiRobotArm editor=(GuiRobotArm)mc.currentScreen;
                setSlider(editor,RobotArmDialog.LENGTH,2.0/3);
                GuiButton appearance=control(editor,RobotArmDialog.STYLE);
                editor.mouseClicked(appearance.x+5,appearance.y+5,0);
                int[] target={-20,73,-22,-27,-32,-18,35,20,32};
                expectedAngles=new int[target.length];
                for(int axis=0;axis<target.length;axis++)
                    expectedAngles[axis]=setSlider(editor,RobotArmDialog.FIRST_ANGLE+axis,(target[axis]+180)/360.0);
                stage++;return false;
            case 19:
                if(arm==null||arm.style()!=RobotArmPose.CYBER||arm.length()!=12)return false;
                for(int axis=0;axis<expectedAngles.length;axis++)if(arm.angle(axis)!=expectedAngles[axis])return false;
                javax.imageio.ImageIO.write(ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer()),"png",new File(dir,"robot-arm-dialog.png"));
                mc.player.closeScreen();
                server(mc,(w,p)->{
                    RobotArmTile source=(RobotArmTile)w.getTileEntity(AT);
                    RobotArmTile restored=new RobotArmTile();restored.setWorld(w);
                    restored.readFromNBT(source.writeToNBT(new NBTTagCompound()));
                    for(int axis=0;axis<expectedAngles.length;axis++)need(restored.angle(axis)==expectedAngles[axis],"saved slider "+axis);
                    need(restored.style()==RobotArmPose.CYBER,"Cyber appearance survives reload");
                    Vec tip=source.pose().tip;
                    Vec delta=new Vec(2,1,-1);source.move(tip.add(delta));
                    need(source.pose().tip.subtract(tip.add(delta)).length()<.35,"drag a manually posed arm");
                    for(int axis=RobotArmDialog.PAYLOAD_YAW;axis<RobotArmDialog.AXES;axis++)
                        need(source.angle(axis)==expectedAngles[axis],"payload orientation survives drag");
                    hand(p,new ItemStack(Blocks.CHEST));aim(p,source.pose().tip);
                });stage++;return false;
            case 20:
                if(!ready||arm==null||mc.player.getHeldItemMainhand().getItem()!=net.minecraft.item.Item.getItemFromBlock(Blocks.CHEST)||!click(mc,arm))return false;
                stage++;return false;
            case 21:
                if(arm==null||arm.payload().isEmpty())return false;
                gallery=new LiveGallery("robot-arm",AT).shot("cyber",3.8,1.15,4.4,137,13);
                stage++;return false;
            case 22:
                if(!gallery.tick(mc,dir))return false;
                server(mc,(w,p)->{
                    RobotArmTile source=(RobotArmTile)w.getTileEntity(AT);
                    for(int axis=0;axis<source.joints()+2;axis++)source.setAngle(axis,0);
                    aim(p,source.pose().tip);
                });stage++;return false;
            case 23:
                if(!ready||arm==null||arm.angle(1)!=0||mc.player.posX>AT.getX()-1.9||!click(mc,arm))return false;
                stage++;return false;
            case 24:
                if(arm==null||!arm.payload().isEmpty()||mc.player.getHeldItemMainhand().getItem()!=net.minecraft.item.Item.getItemFromBlock(Blocks.CHEST))return false;
                server(mc,(w,p)->{
                    hand(p,new ItemStack(ModItems.CONFIGURIZER));
                    aim(p,((RobotArmTile)w.getTileEntity(AT)).pose().tip);
                });stage++;return false;
            case 25:
                if(!ready||arm==null||mc.player.getHeldItemMainhand().getItem()!=ModItems.CONFIGURIZER||!click(mc,arm))return false;
                stage++;return false;
            case 26:
                if(!(mc.currentScreen instanceof GuiRobotArm))return false;
                GuiRobotArm mixed=(GuiRobotArm)mc.currentScreen;
                for(int i=0;i<2;i++){
                    GuiButton type=control(mixed,RobotArmDialog.FIRST_TYPE+i);
                    mixed.mouseClicked(type.x+3,type.y+4,i);
                }
                stage++;return false;
            case 27:
                if(arm.kind(0)!=1||arm.kind(1)!=2||++delay<6)return false;
                GuiRobotArm panel=(GuiRobotArm)mc.currentScreen;
                panel.updateScreen();
                setSlider(panel,RobotArmDialog.FIRST_ANGLE+9,0);
                setSlider(panel,RobotArmDialog.FIRST_ANGLE+10,.75);
                stage++;delay=0;return false;
            case 28:
                if(arm.angle(9)!=0||arm.angle(10)<40||++delay<4)return false;
                javax.imageio.ImageIO.write(ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer()),"png",new File(dir,"robot-joints.png"));
                GuiRobotArm screen=(GuiRobotArm)mc.currentScreen;
                GuiButton tab=control(screen,81);screen.mouseClicked(tab.x+3,tab.y+5,0);
                GuiButton save=control(screen,SAVE_START);screen.mouseClicked(save.x+4,save.y+4,0);
                stage++;delay=0;return false;
            case 29:
                if(!arm.saved(0)||++delay<4)return false;
                javax.imageio.ImageIO.write(ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer()),"png",new File(dir,"robot-redstone.png"));
                server(mc,RobotArmLiveChecks::driveChecks);stage++;return false;
            default:
                if(!ready)return false;
                System.out.println("[vandorlabs][reprolab] robot-arm PASS six mounts, survival drag, preserved item and block, rigid bends, saved sliders, independent swivel/shoulder/elbows and payload yaw/pitch/roll, Foundry Prism Cyber, ordinary and Configurizer dialogs");
                return true;
        }
    }
}
