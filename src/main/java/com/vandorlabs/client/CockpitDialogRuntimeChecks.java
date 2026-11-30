package com.vandorlabs.client;

import com.vandorlabs.container.ContainerCockpit;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.tiles.ScreenHousingTextures;
import com.vandorlabs.tiles.TileEntityCockpit;
import com.vandorlabs.ui.CockpitDialogLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import java.awt.Rectangle;
import java.io.File;
import java.lang.reflect.Field;
import java.util.*;

/** Render every cockpit page and check interactive bounds at small and normal GUI sizes. */
final class CockpitDialogRuntimeChecks {
    static void run(Minecraft mc,File output)throws Exception{run(mc,output,false);}
    static void runStandalone(Minecraft mc,File output)throws Exception{run(mc,output,true);}
    private static void run(Minecraft mc,File output,boolean standalone)throws Exception{
        GuiScreen previous=mc.currentScreen;int checked=0;
        if (Boolean.getBoolean("vandorlabs.cockpitDialogPairs")) {
            capturePages(mc,output);
            captureAdvanced(mc,output);
        }
        Field redstone=GuiCockpit.class.getDeclaredField("redstonePage"),surfacePage=GuiCockpit.class.getDeclaredField("surfacePage"),receiverField=GuiCockpit.class.getDeclaredField("receiverPane"),rowsField=GuiCockpit.class.getDeclaredField("rowsPane");redstone.setAccessible(true);surfacePage.setAccessible(true);receiverField.setAccessible(true);rowsField.setAccessible(true);
        Field page=GuiCockpit.class.getDeclaredField("page"),fields=GuiCockpit.class.getDeclaredField("fields");page.setAccessible(true);fields.setAccessible(true);
        Field buttons;try{buttons=GuiScreen.class.getDeclaredField("buttonList");}catch(NoSuchFieldException mapped){buttons=GuiScreen.class.getDeclaredField("field_146292_n");}buttons.setAccessible(true);
        try{
            for(int model=0;model<com.vandorlabs.cockpit.CockpitData.IDS.length;model++){
                TileEntityCockpit tile;
                if(standalone){tile=new TileEntityCockpit(com.vandorlabs.cockpit.CockpitData.IDS[model]);tile.setWorld(mc.world);tile.setPos(new BlockPos(2048+model*6,128,2048));}
                else tile=(TileEntityCockpit)mc.world.getTileEntity(new BlockPos(222+model*6,30,120));
                require(tile!=null,"fixture synchronized");GuiCockpit gui=new GuiCockpit(new ContainerCockpit(tile,null));gui.inventorySlots.windowId=-77;mc.displayGuiScreen(gui);
                int firstCategory=999,selectedCategory=-1;for(Object raw:(List<?>)buttons.get(gui)){GuiButton button=(GuiButton)raw;if(button.id>=200&&button.id<206){firstCategory=Math.min(firstCategory,button.id);if(!button.enabled)selectedCategory=button.id;}}
                require(firstCategory==selectedCategory,"new "+tile.design()+" dialog opens leftmost available category");
                if(standalone && tile.data().seat!=null){
                    page.setInt(gui,0);
                    gui.setWorldAndResolution(mc,427,240);
                    for(String state:new String[]{"On","Off"}){
                        GuiButton taxi=null;
                        for(Object raw:(List<?>)buttons.get(gui)){
                            GuiButton button=(GuiButton)raw;
                            if(button.id==10 && button.visible)taxi=button;
                        }
                        require(taxi!=null && taxi.displayString.equals("Taxi on boarding: "+state),
                            "fresh Pilot dialog boarding toggle "+state);
                        gui.mouseClicked(taxi.x+2,taxi.y+2,0);
                    }
                }
                checkControls(mc,gui,tile,page,surfacePage,rowsField,buttons);
                int count=(tile.data().seat==null?0:1)+1+tile.displays.size()+tile.controls.size();
                for(int[] size:new int[][]{{320,240},{460,340},{new ScaledResolution(mc).getScaledWidth(),new ScaledResolution(mc).getScaledHeight()}})for(int index=0;index<=count;index++)for(int variant=0;variant<=CockpitDialogLayout.CONTROLS;variant++){
                    int display=index-(tile.data().seat==null?0:1)-1;if(variant>0&&(display<0||display>=tile.displays.size()))continue;surfacePage.setInt(gui,variant);
                    redstone.setBoolean(gui,index==count);page.setInt(gui,index==count?0:index);gui.setWorldAndResolution(mc,size[0],size[1]);
                    if(size[0]==320)checkDrag(gui);
                    ReceiverPane receiver=(ReceiverPane)receiverField.get(gui);if(variant==1){require(receiver!=null&&receiver.getClass()==ReceiverPane.class&&receiver.button().getClass()==RedstoneActivationButton.class,"cockpit reuses native receiver pane and activation button");int mode=tile.displays.get(display).activation();GuiButton activation=receiver.button();gui.mouseClicked(activation.x+2,activation.y+2,0);require(tile.displays.get(display).activation()==(mode+1)%3,"shared receiver left-cycle");activation=((ReceiverPane)receiverField.get(gui)).button();gui.mouseClicked(activation.x+2,activation.y+2,1);require(tile.displays.get(display).activation()==mode,"shared receiver right-cycle");receiver=(ReceiverPane)receiverField.get(gui);}

                    RedstoneRowsPane rowPane=(RedstoneRowsPane)rowsField.get(gui);if(variant==2)require(rowPane!=null&&rowPane.getClass()==RedstoneRowsPane.class,"same shared inline control editor");
                    List<Rectangle> occupied=new ArrayList<>();
                    for(Object raw:(List<?>)buttons.get(gui)){GuiButton button=(GuiButton)raw;if(button.visible&&button.id==11){require(button.getClass()==RedstoneActivationButton.class,"Pilot uses standard activation button");String caption=button.displayString;for(int mode=0;mode<3;mode++){((RedstoneActivationButton)button).setMode(mode);require(mc.fontRenderer.getStringWidth(button.displayString)<=button.width-4,"Pilot activation caption fits at "+size[0]+" mode="+mode);}button.displayString=caption;}if(button.visible&&button instanceof DialogTabButton)require(mc.fontRenderer.getStringWidth(button.displayString)<=button.width-4,"tab label fits at "+size[0]);if(button.visible)add(occupied,new Rectangle(button.x,button.y,button.width,button.height),size);}
                    if(rowPane!=null){for(GuiTextField field:new GuiTextField[]{rowPane.labelField(),rowPane.channelField()})if(field.getVisible())add(occupied,new Rectangle(field.x,field.y,field.width,field.height),size);}
                    if(receiver!=null){GuiTextField field=receiver.field();add(occupied,new Rectangle(field.x,field.y,field.width,field.height),size);}
                    for(Object raw:(List<?>)fields.get(gui)){GuiTextField field=(GuiTextField)raw;add(occupied,new Rectangle(field.x,field.y,field.width,field.height),size);}
                    mc.getFramebuffer().bindFramebuffer(true);net.minecraft.client.renderer.GlStateManager.clear(16640);mc.entityRenderer.setupOverlayRendering();gui.drawScreen(-1,-1,0);
                    if(variant==CockpitDialogLayout.ARTWORK&&(index==0 || index==(tile.data().seat==null?0:1) || index==(tile.data().seat==null?0:1)+1 || index==(tile.data().seat==null?0:1)+1+tile.displays.size()))javax.imageio.ImageIO.write(ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer()),"png",new File(output,"shot_utility22_cockpit_dialog_"+model+"_"+size[0]+"_"+index+".png"));
                    checked++;
                }
            }
        }finally{mc.displayGuiScreen(previous);if(previous==null)mc.player.openContainer=mc.player.inventoryContainer;}
        System.out.println("[vandorlabs][reprolab] cockpit-dialog PASS "+checked+" pages/resolutions visible control bounds and overlap checks");
    }

    private static void checkControls(Minecraft mc,GuiCockpit gui,TileEntityCockpit tile,Field page,
                                      Field surfacePage,Field rowsField,Field buttons)throws Exception{
        page.setInt(gui,(tile.data().seat==null?0:1)+1);
        TileEntityCockpit.Display first=tile.displays.get(0);
        first.setChoice(false,VehicleInstrument.COMPASS.choice);
        gui.initGui();
        clickTab(gui,buttons,CockpitDialogLayout.ROWS);
        require(rowsField.get(gui) instanceof RedstoneRowsPane,"Rows exposes the inline editor");
        clickTab(gui,buttons,CockpitDialogLayout.CONTROLS);
        require(first.choice(false)==VehicleInstrument.COMPASS.choice,"visiting Rows preserves the selected artwork");
        require(surfacePage.getInt(gui)==CockpitDialogLayout.CONTROLS&&rowsField.get(gui)==null,"Controls opens its own picker page");
        HousingTextureList picker=gui.materialPicker();
        require(picker!=null,"Controls exposes the texture list");
        List<Integer> visible=pickerRows(picker);
        int scroll=value(picker,"scroll"),end=Math.min(visible.size(),scroll+value(picker,"count"));
        require(visible.subList(scroll,end).stream().anyMatch(choice->choice>=0
                &&ScreenHousingTextures.menuCategory(choice).equals(CockpitDialogLayout.CONTROL_ARTWORK_CATEGORY)),
                "Controls initially shows actual control artwork while an instrument remains selected");
        gui.mouseClicked(value(picker,"x")+4,value(picker,"y")-HousingTextureList.ROW_HEIGHT+4,0);
        for(char character:"biology".toCharArray())gui.keyTyped(character,0);
        int artwork=pickerRows(picker).stream().filter(choice->choice>=0&&ScreenHousingTextures.category(choice).startsWith("Controls/")
                &&HousingTextureList.name(choice).toLowerCase(Locale.ROOT).contains("biology")).findFirst()
                .orElseThrow(()->new IllegalStateException("Cockpit Controls search can't find Biology Controls artwork"));
        clickRow(gui,picker,artwork);
        require(first.choice(false)==ScreenHousingTextures.choiceAt(artwork),"actual Controls artwork reaches the selected surface");
        clickTab(gui,buttons,CockpitDialogLayout.ARTWORK);
        clickTab(gui,buttons,CockpitDialogLayout.CONTROLS);
        picker=gui.materialPicker();
        gui.mouseClicked(value(picker,"x")+4,value(picker,"y")-HousingTextureList.ROW_HEIGHT+4,0);
        for(char character:"compass".toCharArray())gui.keyTyped(character,0);
        clickRow(gui,picker,VehicleInstrument.COMPASS.choice);
        require(first.choice(false)==VehicleInstrument.COMPASS.choice,"Controls picker saves an instrument");
        Field redstoneRow=HousingTextureList.class.getDeclaredField("REDSTONE_ROW");redstoneRow.setAccessible(true);
        clickRow(gui,picker,redstoneRow.getInt(null));
        require(mc.currentScreen==gui&&rowsField.get(gui) instanceof RedstoneRowsPane
                &&surfacePage.getInt(gui)==CockpitDialogLayout.ROWS,"explicit Redstone artwork opens the inline Rows editor");
        require(gui.inventorySlots.windowId==-77,"inline controls retain original authenticated window");
    }

    private static void clickTab(GuiCockpit gui,Field buttons,int page)throws Exception{
        for(Object raw:(List<?>)buttons.get(gui)){
            GuiButton button=(GuiButton)raw;
            if(button.id==400+page){gui.mouseClicked(button.x+2,button.y+2,0);return;}
        }
        throw new IllegalStateException("Missing cockpit surface tab "+page);
    }

    @SuppressWarnings("unchecked")
    private static List<Integer> pickerRows(HousingTextureList picker)throws Exception{
        Field field=HousingTextureList.class.getDeclaredField("rows");field.setAccessible(true);
        return (List<Integer>)field.get(picker);
    }

    private static void clickRow(GuiCockpit gui,HousingTextureList picker,int choice)throws Exception{
        int row=pickerRows(picker).indexOf(choice);
        require(row>=0,"interactive picker row is present for "+choice);
        Field scroll=HousingTextureList.class.getDeclaredField("scroll");scroll.setAccessible(true);
        scroll.setInt(picker,Math.max(0,row-value(picker,"count")+1));
        gui.mouseClicked(value(picker,"x")+4,value(picker,"y")+(row-scroll.getInt(picker))*HousingTextureList.ROW_HEIGHT+4,0);
    }
    private static void capturePages(Minecraft mc,File output)throws Exception {
        TileEntityCockpit tile=new TileEntityCockpit("cockpit") {
            @Override public net.minecraft.block.Block getBlockType() { return net.minecraft.block.Block.getBlockFromName("vandorlabs:cockpit"); }
        };
        tile.setWorld(mc.world);
        tile.setPos(new BlockPos(2048,128,2048));
        GuiCockpit gui=new GuiCockpit(new ContainerCockpit(tile,null));
        gui.inventorySlots.windowId=-77;
        Field page=GuiCockpit.class.getDeclaredField("page");
        Field redstone=GuiCockpit.class.getDeclaredField("redstonePage");
        Field surfacePage=GuiCockpit.class.getDeclaredField("surfacePage");
        for(Field field:new Field[]{page,redstone,surfacePage})field.setAccessible(true);
        String[] ids={"touch_right_keyboard","screen_center","screen_left","screen_right","touch_left_forward",
                "touch_center_keyboard","touch_right_forward"};
        for (int i=0;i<tile.displays.size();i++) {
            TileEntityCockpit.Display display=tile.displays.get(i);
            int slot=java.util.Arrays.asList(ids).indexOf(display.id);
            if(slot<0)continue;
            page.setInt(gui,2+i);
            int artwork=display.choice(false);
            tile.configureRows(i,new net.minecraft.nbt.NBTTagList(),false);
            display.setChoice(false,artwork);
            for(int variant=0;variant<=CockpitDialogLayout.CONTROLS;variant++){
                surfacePage.setInt(gui,variant);
                capturePage(mc,gui,output,"cockpit-editor-"+("touch".equals(display.role)?"touch":"display")+"-"+slot+"-"+variant);
            }
        }
        Field bottom=GuiCockpit.class.getDeclaredField("bottom");bottom.setAccessible(true);
        for(int i=0;i<tile.displays.size();i++)if(tile.displays.get(i).id.equals("screen_right")){
            page.setInt(gui,2+i);
            TileEntityCockpit.Display display=tile.displays.get(i);
            display.split=true;
            for(boolean lower:new boolean[]{false,true}){
                bottom.setBoolean(gui,lower);
                String name="cockpit-editor-split-"+(lower?"bottom":"top");
                for(int variant=0;variant<=CockpitDialogLayout.CONTROLS;variant++){
                    surfacePage.setInt(gui,variant);
                    capturePage(mc,gui,output,name+(variant==CockpitDialogLayout.ARTWORK?"":"-"+variant));
                }
            }
            display.split=false;
            bottom.setBoolean(gui,false);
            break;
        }
        for (int i=0;i<tile.controls.size();i++) {
            String id=tile.controls.get(i).id;
            if(!id.startsWith("throttle_"))continue;
            page.setInt(gui,2+tile.displays.size()+i);
            capturePage(mc,gui,output,"cockpit-editor-throttle-"+id.substring(9));
        }
        page.setInt(gui,0);
        capturePage(mc,gui,output,"cockpit-editor-pilot");
        page.setInt(gui,1);
        capturePage(mc,gui,output,"cockpit-editor-casing");
        redstone.setBoolean(gui,true);
        capturePage(mc,gui,output,"cockpit-editor-redstone");
    }
    private static void capturePage(Minecraft mc,GuiCockpit gui,File output,String name)throws Exception {
        gui.setWorldAndResolution(mc,427,240);
        javax.imageio.ImageIO.write(DialogRenderCapture.image(mc,gui,427,240),"png",new File(output,name+".png"));
    }
    private static void captureAdvanced(Minecraft mc,File output)throws Exception{
        TileEntityCockpit tile=new TileEntityCockpit("chair_siderests") {
            @Override public net.minecraft.block.Block getBlockType(){return net.minecraft.block.Block.getBlockFromName("vandorlabs:chair_siderests");}
        };
        tile.setWorld(mc.world);tile.setPos(new BlockPos(2052,128,2048));
        tile.setHeight(3);tile.setTaxiMode(false);
        TileEntityCockpit.Display touch=tile.displays.get(0);
        int artwork=touch.choice(false);
        tile.configureRows(0,new net.minecraft.nbt.NBTTagList(),false);touch.setChoice(false,artwork);
        GuiCockpit gui=new GuiCockpit(new ContainerCockpit(tile,null));gui.inventorySlots.windowId=-77;
        Field page=GuiCockpit.class.getDeclaredField("page"),surfacePage=GuiCockpit.class.getDeclaredField("surfacePage"),
            redstone=GuiCockpit.class.getDeclaredField("redstonePage");
        for(Field field:new Field[]{page,surfacePage,redstone})field.setAccessible(true);
        page.setInt(gui,2);
        capturePage(mc,gui,output,"advanced-chair-touch-editor");
        surfacePage.setInt(gui,CockpitDialogLayout.RECEIVE);
        capturePage(mc,gui,output,"advanced-chair-receive-editor");
        surfacePage.setInt(gui,CockpitDialogLayout.ROWS);
        capturePage(mc,gui,output,"advanced-chair-rows-editor");
        surfacePage.setInt(gui,CockpitDialogLayout.CONTROLS);
        capturePage(mc,gui,output,"advanced-chair-controls-editor");
        page.setInt(gui,0);
        capturePage(mc,gui,output,"advanced-chair-pilot-editor");
        page.setInt(gui,1);
        capturePage(mc,gui,output,"advanced-chair-casing-editor");
        redstone.setBoolean(gui,true);
        capturePage(mc,gui,output,"advanced-chair-redstone-editor");
        redstone.setBoolean(gui,false);
        for(int i=0;i<tile.controls.size();i++){
            TileEntityCockpit.Control arm=tile.controls.get(i);
            if(!arm.isArmrest())continue;
            boolean left=arm.id.equals("slider_left");
            arm.min=left?0:5;
            arm.setRedstoneChannels(left?com.vandorlabs.redstone.ChannelList.of(8451,8452):com.vandorlabs.redstone.ChannelList.of(8452));
            page.setInt(gui,2+tile.displays.size()+i);
            capturePage(mc,gui,output,"advanced-chair-"+(left?"left":"right")+"-armrest-editor");
        }
    }
    private static void checkDrag(GuiCockpit gui)throws Exception{
        Field field=GuiCockpit.class.getDeclaredField("textures");field.setAccessible(true);HousingTextureList list=(HousingTextureList)field.get(gui);if(list==null)return;
        int x=value(list,"x"),y=value(list,"y"),width=value(list,"width"),count=value(list,"count");
        Field rows=HousingTextureList.class.getDeclaredField("rows");rows.setAccessible(true);if(((List<?>)rows.get(list)).size()<=count)return;
        gui.mouseClicked(x+width+3,y+1,0);gui.mouseClickMove(x+width+3,y+count*HousingTextureList.ROW_HEIGHT-1,0,100);
        require(value(list,"scroll")>0,"actual mouse drag scrolls texture list");gui.mouseReleased(x+width+3,y,0);
    }
    private static int value(Object object,String name)throws Exception{Field field=object.getClass().getDeclaredField(name);field.setAccessible(true);return field.getInt(object);}
    private static void add(List<Rectangle> occupied,Rectangle next,int[] size){require(next.x>=0 && next.y>=0 && next.x+next.width<=size[0] && next.y+next.height<=size[1],"control outside screen "+next);for(Rectangle other:occupied)require(!next.intersects(other),"overlapping controls "+next+" and "+other);occupied.add(next);}
    private static void require(boolean value,String message){if(!value)throw new IllegalStateException("cockpit-dialog: "+message);}
}
