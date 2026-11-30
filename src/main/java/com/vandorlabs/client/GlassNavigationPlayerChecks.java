package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockConstructorCore;
import com.vandorlabs.blocks.BlockGlassWall;
import com.vandorlabs.blocks.GlassVehicleDisplayHit;
import com.vandorlabs.blocks.PanelDepth;
import com.vandorlabs.items.ModItems;
import com.vandorlabs.machines.CoreLayout;
import com.vandorlabs.navigation.NavigationCanvas;
import com.vandorlabs.navigation.NavigationChip;
import com.vandorlabs.navigation.NavigationMap;
import com.vandorlabs.navigation.NavigationService;
import com.vandorlabs.navigation.NavigationVehicle;
import com.vandorlabs.navigation.NavigationViewport;
import com.vandorlabs.navigation.ObserverPower;
import com.vandorlabs.navigation.SavedMapPixels;
import com.vandorlabs.network.MessageNavigationImage;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.TransmitterSlots;
import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntityConstructor;
import com.vandorlabs.tiles.TileEntityProgrammableGlass;
import com.vandorlabs.vehicle.EntityGroundVehicle;
import com.vandorlabs.vehicle.VehicleInteraction;
import com.vandorlabs.vehicle.VehicleScan;
import com.vandorlabs.vehicle.VehicleTransfer;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;
import javax.imageio.ImageIO;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** Watch the real renderer request surveyed terrain, then click each pane through the ordinary use path. */
@Mod.EventBusSubscriber(modid="vandorlabs",value=net.minecraftforge.fml.relauncher.Side.CLIENT)
public final class GlassNavigationPlayerChecks {
    private static final BlockPos ROOT=GlassVehicleDisplayChecks.ROOT;
    private static final BlockPos FLAT=ROOT.up(),WIDE=ROOT.east(),OBSERVER=ROOT.add(-4,0,2);
    private static final BlockPos CHIP_MOUNT=FLAT.north(),CHIP_PIN=ROOT.add(13,0,-12);
    private static final int CHIP_COLOR=0xFFEB26BF;
    private static final boolean LINKS=Boolean.getBoolean("vandorlabs.glassNavigationLinkChecks");
    private static final ChannelList LINK=ChannelList.of(827);
    private static final int ZOOM_IN=5;
    private static final boolean ENABLED=Boolean.getBoolean("vandorlabs.glassNavigationChecksOnly");
    private static final Method RIGHT_CLICK=ReflectionHelper.findMethod(Minecraft.class,"rightClickMouse","func_147121_ag");
    private static Future<?> pending;
    private static volatile EntityGroundVehicle serverCraft;
    private static BlockPos origin;
    private static int stage,scene,ticks,zoom;
    private static Vec3d eye,target;
    private static BufferedImage blank;
    private static volatile WorldServer poweredWorld;

    public static boolean tick(Minecraft mc,File output)throws Exception {
        require(++ticks<900,"timed out, mode="+mc.playerController.getCurrentGameType()+" slot="+mc.player.inventory.currentItem
                +" held="+mc.player.getHeldItemMainhand()+" position="+mc.player.getPositionVector());
        if(pending!=null){if(!pending.isDone())return false;pending.get();pending=null;}
        if(stage==0){
            mc.gameSettings.fovSetting=70;
            mc.gameSettings.clouds=0;
            mc.gameSettings.hideGUI=true;
            mc.gameSettings.pauseOnLostFocus=false;
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            enqueue(mc,()->build(mc));
            next(1);
            return false;
        }
        if(stage==8)return true;
        TileEntity pane=pane(mc);
        if(pane==null)return false;
        switch(stage){
            case 1:
                position(mc,pane,.5,.5);
                next(2);
                return false;
            case 2:
                if(!aimed(mc)||ticks<30)return false;
                blank=shot(mc,output,"blank");
                if(LINKS&&!carried()){
                    enqueue(mc,()->held(mc,new ItemStack(ModItems.CONFIGURIZER)));
                    next(9);
                    return false;
                }
                enqueue(mc,()->select(serverPane(mc),NavigationMap.SURFACE));
                next(3);
                return false;
            case 3:
                if(ticks<35||!aimed(mc)||!selected(pane))return false;
                MessageNavigationImage image=image(pane);
                if(image==null||image.noSignal||image.noPower||image.unlinked)return false;
                NavigationCanvas canvas=NavigationViewport.canvas(pane,0);
                require(image.canvasWidth==canvas.width&&image.canvasHeight==canvas.height,
                        "server response uses the actual pane dimensions "+image.canvasWidth+"x"+image.canvasHeight);
                require(canvas.width>=200&&canvas.height>=200&&canvas.height<320,"reasonable physical pane viewport");
                require(terrainPixels(pane)>100,"map texture contains surveyed terrain colours");
                if(LINKS&&carried()&&!wide())require(chipImage(pane,image),"carried view receives the attached chip and its saved map pixels");
                BufferedImage map=shot(mc,output,"map");
                require(changedPixels(blank,map)>450,"the actual pane shows the map and controls");
                if(!wide()) require(transparency(blank,map), "red backing remains visible through the map opening");
                zoom=image.zoom;
                require(zoom>0,"observer viewport starts above minimum zoom");
                position(mc,pane,canvas.buttonU(ZOOM_IN),canvas.buttonV(ZOOM_IN));
                next(4);
                return false;
            case 4:
                if(ticks<12||!aimed(mc))return false;
                click(mc,pane);
                next(5);
                return false;
            case 5:
                MessageNavigationImage updated=image(pane);
                if(updated==null||updated.zoom!=zoom-1)return false;
                System.out.println("[vandorlabs] glass-navigation "+label()+" real map and + click zoom="+zoom+"->"+updated.zoom);
                if(LINKS&&scene==0){
                    point(mc,new Vec3d(CHIP_MOUNT).addVector(.5,1.4,-1),
                            new Vec3d(CHIP_MOUNT).addVector(.5,.05,.5),()->installChipMount(mc));
                    next(12);
                    return false;
                }
                if(++scene==4){
                    poweredWorld=null;
                    next(8);
                    System.out.println("[vandorlabs] glass-navigation PASS regular and Wide / Half Height panes, parked and carried, surveyed pixels and real controls");
                    return true;
                }
                if(scene==2)enqueue(mc,()->assemble(mc));
                if(scene>=2){
                    next(6);
                }else next(1);
                return false;
            case 6:
                require(selected(pane),"Navigation survived capture on the "+label()+" pane");
                enqueue(mc,()->select(serverPane(mc),0));
                next(7);
                return false;
            case 7:
                if(!selected(pane))next(1);
                return false;
            case 9:
                if(ticks<12||!aimed(mc,ModItems.CONFIGURIZER))return false;
                clickBlock(mc,pane.getPos());
                next(10);
                return false;
            case 10:
                if(mc.currentScreen==null)return false;
                configureThroughDialog(mc.currentScreen);
                next(11);
                return false;
            case 11:
                if(!selected(pane)||!LINK.equals(channels(pane)))return false;
                mc.player.closeScreen();
                enqueue(mc,()->{
                    require(LINK.equals(channels(serverPane(mc)))&&selected(serverPane(mc)),"receive-channel and choice packets applied");
                    held(mc,ItemStack.EMPTY);
                });
                System.out.println("[vandorlabs] glass-navigation "+label()+" Configurizer selected Navigation and configured receive channels");
                next(3);
                return false;
            case 12:
                if(ticks<12||!aimed(mc,ModItems.DATA_CHIP))return false;
                clickBlock(mc,CHIP_MOUNT);
                next(13);
                return false;
            case 13:
                if(!NavigationChip.programmed(NavigationService.chip(pane)))return false;
                position(mc,pane,.5,.5,()->{
                    require(NavigationService.overrideMapSnapshot(serverPane(mc))!=null,"inserted chip has a genuine saved map in the parked glass reader");
                    held(mc,ItemStack.EMPTY);
                });
                next(14);
                return false;
            case 14:
                if(!aimed(mc)||!chipImage(pane,image(pane)))return false;
                System.out.println("[vandorlabs] glass-navigation parked-regular attached Data Chip Slot supplied marker and saved map pixels");
                scene++;
                next(1);
                return false;
            default:
                throw new IllegalStateException("Unexpected glass Navigation fixture stage "+stage);
        }
    }

    private static void build(Minecraft mc){
        GlassVehicleDisplayChecks.build(mc);
        EntityPlayerMP player=player(mc);
        WorldServer world=player.getServerWorld();
        player.inventory.currentItem=0;
        player.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);
        player.inventoryContainer.detectAndSendChanges();
        TileEntityProgrammableGlass flat=(TileEntityProgrammableGlass)world.getTileEntity(FLAT);
        flat.setAppearance(1,true);
        if(!LINKS)flat.setNavigationChannels(LINK);
        TileEntityAnimatedScreenSelector wide=(TileEntityAnimatedScreenSelector)world.getTileEntity(WIDE);
        wide.setDiagonalGeometry(2,0);
        wide.setGlassAppearance(1,true);
        if(!LINKS)wide.setRedstoneChannels(LINK);
        // A backing behind the face reveals a solid output even when the map texture itself is valid.
        for(int y=1;y<=2;y++)world.setBlockState(ROOT.add(0,y,3),Blocks.CONCRETE.getStateFromMeta(14),3);
        for(int x=-3;x<=-1;x++)world.setBlockState(ROOT.add(x,0,2),Blocks.IRON_BLOCK.getDefaultState(),3);
        world.setBlockState(ROOT.add(-1,0,1),Blocks.IRON_BLOCK.getDefaultState(),3);

        BlockConstructorCore core=(BlockConstructorCore)Block.getBlockFromName("vandorlabs:standalone_antenna_core");
        world.setBlockState(OBSERVER,core.getDefaultState(),3);
        CoreLayout layout=new CoreLayout(2,4,2,2,0,0);
        Block matter=Block.getBlockFromName("vandorlabs:programmable_block");
        for(int y=0;y<4;y++)for(int x=0;x<2;x++)for(int z=0;z<2;z++)if(x!=0||y!=0||z!=0)
            world.setBlockState(OBSERVER.add(x,y,z),layout.frame(x,y,z)?matter.getDefaultState():Blocks.AIR.getDefaultState(),3);
        TileEntityConstructor source=(TileEntityConstructor)world.getTileEntity(OBSERVER);
        require(source.assemble(),"formed observer: "+source.assemblyProblem());
        TransmitterSlots.configure(source,LINK,32,false);
        com.vandorlabs.tiles.DeferredTileLoad.flush(world);
        poweredWorld=world;
    }

    @SubscribeEvent public static void power(TickEvent.WorldTickEvent event){
        if(!ENABLED||poweredWorld==null||event.world!=poweredWorld||event.phase!=TickEvent.Phase.START)return;
        EntityGroundVehicle craft=serverCraft;
        if(craft!=null&&craft.world!=event.world)return;
        World physical=craft==null?event.world:craft.view;
        TileEntity tile=physical.getTileEntity(craft==null?OBSERVER:OBSERVER.subtract(origin));
        if(!(tile instanceof TileEntityConstructor))return;
        TileEntity inlet=physical.getTileEntity(((TileEntityConstructor)tile).observerPowerPort());
        IEnergyStorage feed=inlet==null?null:inlet.getCapability(CapabilityEnergy.ENERGY,EnumFacing.DOWN);
        if(feed!=null)feed.receiveEnergy(ObserverPower.RF_PER_TICK,false);
    }

    private static void assemble(Minecraft mc){
        WorldServer world=player(mc).getServerWorld();
        VehicleScan scan=new VehicleScan(world,ROOT.west());
        for(int n=0;n<1000&&!scan.step(256);n++){}
        require(scan.result!=null,"scan includes the glass and observer: "+scan.error);
        origin=scan.origin;
        try{
            serverCraft=VehicleTransfer.assemble(world,scan.result,origin,player(mc));
        }catch(Exception failure){throw new IllegalStateException("assemble glass Navigation craft",failure);}
        require(serverCraft!=null&&NavigationVehicle.hasObserver(serverCraft),"observer and panes carried by the supported craft");
        TileEntity capturedFlat=serverCraft.view.getTileEntity(FLAT.subtract(origin));
        require(selected(capturedFlat)&&selected(serverCraft.view.getTileEntity(WIDE.subtract(origin))),"both selections survive capture");
        if(LINKS)require(NavigationService.overrideMapSnapshot(capturedFlat)!=null,"separate chip mount and original saved map survive capture");
    }

    private static void select(TileEntity tile,int choice){
        if(tile instanceof TileEntityProgrammableGlass)((TileEntityProgrammableGlass)tile).setVehicleDisplay(choice);
        else ((TileEntityAnimatedScreenSelector)tile).setGlassVehicleDisplay(choice);
        if(choice==NavigationMap.SURFACE){
            NBTTagCompound saved=tile.writeToNBT(new NBTTagCompound());
            require(saved.getInteger(GlassVehicleDisplay.TAG)==choice,"saved glass choice survives");
        }
    }

    private static boolean selected(TileEntity tile){return NavigationService.selected(tile,0);}
    private static boolean wide(){return (scene&1)!=0;}
    private static BlockPos address(){return wide()?WIDE:FLAT;}
    private static boolean carried(){return scene>=2;}
    private static String label(){return (carried()?"carried-":"parked-")+(wide()?"wide-half":"regular");}
    private static TileEntity serverPane(Minecraft mc){return carried()?serverCraft.view.getTileEntity(address().subtract(origin)):player(mc).world.getTileEntity(address());}
    private static TileEntity pane(Minecraft mc){
        if(!carried())return mc.world.getTileEntity(address());
        EntityGroundVehicle source=serverCraft;
        if(source==null)return null;
        Entity entity=mc.world.getEntityByID(source.getEntityId());
        if(!(entity instanceof EntityGroundVehicle))return null;
        EntityGroundVehicle craft=(EntityGroundVehicle)entity;
        if(craft.view==null||!craft.stopped())return null;
        return craft.view.getTileEntity(address().subtract(origin));
    }

    private static void position(Minecraft mc,TileEntity pane,double u,double v){
        position(mc,pane,u,v,()->{});
    }
    private static void position(Minecraft mc,TileEntity pane,double u,double v,Runnable prepare){
        double[] face=wide()?GlassVehicleDisplayHit.diagonalFaces((TileEntityAnimatedScreenSelector)pane,
                pane.getWorld().getBlockState(pane.getPos()))[0]:GlassVehicleDisplay.flatFaces(true)[0];
        double z=(face[5]+v*(face[3]-face[5]))/16;
        if(!wide())z+=PanelDepth.offset(pane.getWorld().getBlockState(pane.getPos()).getValue(BlockGlassWall.DEPTH))/16;
        Vec3d local=new Vec3d(pane.getPos());
        Vec3d hit=NavigationVehicle.point(pane.getWorld(),local.addVector((face[1]+u*(face[0]-face[1]))/16,
                (face[4]+v*(face[2]-face[4]))/16,z),pane.getPos());
        point(mc,NavigationVehicle.point(pane.getWorld(),local.addVector(.5,wide()?1.7:.5,-1.55),pane.getPos()),hit,prepare);
    }

    private static void point(Minecraft mc,Vec3d start,Vec3d end,Runnable prepare){
        eye=start;target=end;
        float[] look=look();
        enqueue(mc,()->{
            prepare.run();
            EntityPlayerMP p=player(mc);
            p.connection.setPlayerLocation(eye.x,eye.y-p.getEyeHeight(),eye.z,look[0],look[1]);
        });
    }
    private static boolean aimed(Minecraft mc){return aimed(mc,null);}
    private static boolean aimed(Minecraft mc,Item item){
        ItemStack held=mc.player.getHeldItemMainhand();
        if(mc.player.getPositionEyes(1).squareDistanceTo(eye)>.02||mc.player.inventory.currentItem!=0
                ||(item==null?!held.isEmpty():held.getItem()!=item)
                ||mc.playerController.getCurrentGameType()!=net.minecraft.world.GameType.CREATIVE)return false;
        float[] look=look();
        mc.player.rotationYaw=mc.player.prevRotationYaw=look[0];
        mc.player.rotationPitch=mc.player.prevRotationPitch=look[1];
        return true;
    }
    private static float[] look(){
        Vec3d d=target.subtract(eye);
        return new float[]{(float)Math.toDegrees(Math.atan2(-d.x,d.z)),(float)-Math.toDegrees(Math.atan2(d.y,Math.hypot(d.x,d.z)))};
    }
    private static void click(Minecraft mc,TileEntity pane)throws Exception{
        require(mc.playerController.getCurrentGameType()==net.minecraft.world.GameType.CREATIVE,"creative synchronized");
        mc.entityRenderer.getMouseOver(1);
        if(carried()){
            VehicleInteraction.Target hit=VehicleInteraction.pointed(mc.player);
            require(hit!=null&&hit.craft==NavigationVehicle.craft(pane.getWorld())&&hit.hit.cell.pos.equals(pane.getPos()),
                    "point at the actual carried button");
            mc.objectMouseOver=new RayTraceResult(RayTraceResult.Type.MISS,mc.player.getPositionEyes(1),EnumFacing.UP,BlockPos.ORIGIN);
            RIGHT_CLICK.invoke(mc);
        }else clickBlock(mc,pane.getPos());
    }

    private static void clickBlock(Minecraft mc,BlockPos expected){
        mc.entityRenderer.getMouseOver(1);
        RayTraceResult hit=mc.objectMouseOver;
        require(hit!=null&&hit.typeOfHit==RayTraceResult.Type.BLOCK&&hit.getBlockPos().equals(expected),
                "real block selection expected="+expected+" found="+hit);
        mc.playerController.processRightClickBlock(mc.player,mc.world,hit.getBlockPos(),hit.sideHit,hit.hitVec,EnumHand.MAIN_HAND);
    }

    private static ChannelList channels(TileEntity pane){
        return pane instanceof TileEntityProgrammableGlass?((TileEntityProgrammableGlass)pane).getNavigationChannels()
                :((TileEntityAnimatedScreenSelector)pane).getRedstoneChannels();
    }

    @SuppressWarnings("unchecked")
    private static void configureThroughDialog(GuiScreen screen)throws Exception{
        require(wide()?screen instanceof GuiProgrammableWall:screen instanceof GuiProgrammableGlass,
                "Configurizer opens the dedicated glass dialog");
        GuiMaterialPicker gui=(GuiMaterialPicker)screen;
        HousingTextureList list=gui.materialPicker();
        int navigation=ReflectionHelper.findField(HousingTextureList.class,"NAVIGATION_ROW").getInt(null);
        List<Integer> rows=ReflectionHelper.getPrivateValue(HousingTextureList.class,list,"rows");
        int row=rows.indexOf(navigation);
        require(row>=0,"glass picker has Navigation");
        int x=ReflectionHelper.getPrivateValue(HousingTextureList.class,list,"x");
        int y=ReflectionHelper.getPrivateValue(HousingTextureList.class,list,"y");
        for(int n=0;n<rows.size();n++)list.wheel(x+8,y+4,-120);
        int scroll=ReflectionHelper.getPrivateValue(HousingTextureList.class,list,"scroll");
        int count=ReflectionHelper.getPrivateValue(HousingTextureList.class,list,"count");
        require(row>=scroll&&row<scroll+count,"Navigation is visible after scrolling the picker");
        Method click=ReflectionHelper.findMethod(screen.getClass(),"mouseClicked","func_73864_a",int.class,int.class,int.class);
        click.invoke(screen,x+8,y+(row-scroll)*HousingTextureList.ROW_HEIGHT+4,0);
        List<GuiButton> buttons=ReflectionHelper.getPrivateValue(GuiScreen.class,screen,"buttonList","field_146292_n");
        GuiButton tab=buttons.stream().filter(b->b.id==GlassNavigationSettingsPane.TAB).findFirst().orElse(null);
        require(tab!=null,"selected Navigation exposes its receive-channel tab");
        click.invoke(screen,tab.x+2,tab.y+2,0);
        GuiContainer container=(GuiContainer)screen;
        click.invoke(screen,container.getGuiLeft()+20,container.getGuiTop()+73,0);
        Method key=ReflectionHelper.findMethod(screen.getClass(),"keyTyped","func_73869_a",char.class,int.class);
        key.invoke(screen,'8',org.lwjgl.input.Keyboard.KEY_8);
        key.invoke(screen,'2',org.lwjgl.input.Keyboard.KEY_2);
        key.invoke(screen,'7',org.lwjgl.input.Keyboard.KEY_7);
    }

    private static void installChipMount(Minecraft mc){
        EntityPlayerMP player=player(mc);
        WorldServer world=player.getServerWorld();
        world.setBlockState(CHIP_MOUNT.down(),Blocks.IRON_BLOCK.getDefaultState(),3);
        ItemStack slot=new ItemStack(Block.getBlockFromName("vandorlabs:data_chip_slot"));
        require(LiveGallery.place(world,player,slot,CHIP_MOUNT.down(),EnumFacing.UP,.5F,1,.5F),"place the adjacent Data Chip Slot using the real item path");
        byte[] pixels=new byte[SavedMapPixels.PIXELS];
        int[] palette=new int[SavedMapPixels.PALETTE_SIZE];palette[1]=CHIP_COLOR;
        Arrays.fill(pixels,(byte)1);
        ItemStack chip=new ItemStack(ModItems.DATA_CHIP);
        NavigationChip.writeMap(chip,new SavedMapPixels(Integer.toString(world.provider.getDimension()),CHIP_PIN.getX(),CHIP_PIN.getZ(),4,pixels,palette));
        held(mc,chip);
    }

    private static void held(Minecraft mc,ItemStack item){
        EntityPlayerMP player=player(mc);
        player.setHeldItem(EnumHand.MAIN_HAND,item);
        player.inventoryContainer.detectAndSendChanges();
    }

    private static boolean chipImage(TileEntity pane,MessageNavigationImage image)throws Exception{
        if(image==null||!image.marker||image.chipX!=CHIP_PIN.getX()||image.chipZ!=CHIP_PIN.getZ())return false;
        Object entry=entry(pane);
        DynamicTexture tex=(DynamicTexture)ReflectionHelper.findField(entry.getClass(),"texture").get(entry);
        for(int color:tex.getTextureData())if(color==CHIP_COLOR)return true;
        return false;
    }

    private static Object entry(TileEntity pane)throws Exception{
        String field=carried()?"CARRIED_IMAGES":"IMAGES";
        Map<?,?> entries=ReflectionHelper.getPrivateValue(NavigationMapRenderer.class,null,field);
        if(carried()){
            entries=(Map<?,?>)entries.get(NavigationVehicle.craft(pane.getWorld()));
            if(entries==null)return null;
        }
        return entries.get(pane.getPos());
    }

    private static MessageNavigationImage image(TileEntity pane)throws Exception{
        Object entry=entry(pane);
        return entry==null?null:(MessageNavigationImage)ReflectionHelper.findField(entry.getClass(),"data").get(entry);
    }
    private static int terrainPixels(TileEntity pane)throws Exception{
        Object entry=entry(pane);
        DynamicTexture texture=(DynamicTexture)ReflectionHelper.findField(entry.getClass(),"texture").get(entry);
        int good=0;
        for(int color:texture.getTextureData())if(color!=NavigationMap.OUTSIDE&&color!=NavigationMap.ERROR&&(color>>>24)!=0)good++;
        return good;
    }
    private static BufferedImage shot(Minecraft mc,File output,String suffix)throws Exception{
        BufferedImage image=ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer());
        ImageIO.write(image,"png",new File(output,"glass_navigation-"+label()+"-"+suffix+".png"));
        return image;
    }
    private static int changedPixels(BufferedImage before,BufferedImage after){
        int changed=0;
        for(int y=before.getHeight()/4;y<before.getHeight()*3/4;y++)for(int x=before.getWidth()/3;x<before.getWidth()*2/3;x++){
            int a=before.getRGB(x,y),b=after.getRGB(x,y);
            if(Math.abs((a>>16&255)-(b>>16&255))+Math.abs((a>>8&255)-(b>>8&255))+Math.abs((a&255)-(b&255))>42)changed++;
        }
        return changed;
    }
    private static boolean transparency(BufferedImage blank,BufferedImage map){
        // A translucent terrain colour can turn red concrete brown. Measure the same
        // concrete-to-sky edge through the painted map, allowing for that colour shift.
        int edges=0,visible=0;
        int distance=Math.max(3,blank.getWidth()/100);
        for(int y=blank.getHeight()*42/100;y<blank.getHeight()*52/100;y++){
            for(int x=blank.getWidth()*45/100;x<blank.getWidth()*55/100;x++){
                int inner=blank.getRGB(x,y),outer=blank.getRGB(x-distance,y);
                int original=(outer&255)-(inner&255);
                if(original<75)continue;
                edges++;
                int through=(map.getRGB(x-distance,y)&255)-(map.getRGB(x,y)&255);
                if(through>original/12)visible++;
            }
        }
        return edges>20&&visible>edges/2;
    }

    private static EntityPlayerMP player(Minecraft mc){return mc.getIntegratedServer().getPlayerList().getPlayers().get(0);}
    private static void enqueue(Minecraft mc,Runnable work){pending=mc.getIntegratedServer().addScheduledTask(work);}
    private static void next(int value){stage=value;ticks=0;}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("glass-navigation "+label()+" stage="+stage+" "+message);}
    private GlassNavigationPlayerChecks(){}
}
