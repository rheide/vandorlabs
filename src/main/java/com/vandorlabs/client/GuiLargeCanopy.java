package com.vandorlabs.client;
import com.vandorlabs.tiles.TileEntityCanopy;
import com.vandorlabs.tiles.GlassTextures;
import com.vandorlabs.canopy.LargeCanopySettings;
import com.vandorlabs.container.ContainerLargeCanopy;
import com.vandorlabs.network.*;
import net.minecraft.client.gui.*;
import net.minecraftforge.fml.client.config.GuiSlider;
import org.lwjgl.input.Mouse;
import java.io.IOException;
/** One live settings view with the shared full-height material picker. */
public final class GuiLargeCanopy extends GuiMaterialPicker {
    private final TileEntityCanopy tile;
    private int depth,scale,shade,tint;
    private final LargeCanopySettings draft=new LargeCanopySettings();
    private HousingTextureList textures;private GuiTextField channels;private int channelLabelY,channelLabelX;
    private int page;
    private HousingTextureList mainView,sideView;
    private boolean side(){return page==2;}
    private boolean materials(){return page!=1;}
    private boolean panelTabs(){return LargeCanopySettings.supportsDisplays(tile.block().kind);}
    private String sent,error="";private boolean ready,sliderDirty,sliderDragging;private int sliderDelay;private MessageCanopySettingsResult pending;
    public GuiLargeCanopy(TileEntityCanopy tile){super(new ContainerLargeCanopy(tile));this.tile=tile.owner();net.minecraft.nbt.NBTTagCompound tag=new net.minecraft.nbt.NBTTagCompound();this.tile.large.write(tag);draft.read(tag);depth=draft.depth;scale=draft.scale;shade=draft.shade;tint=draft.tint;sent=key();}
    private String key(){draft.depth=depth;draft.scale=scale;draft.shade=shade;draft.tint=tint;return draft.key();}
    void apply(){if(!ready)return;if(channels!=null){com.vandorlabs.redstone.ChannelList parsed=ChannelFields.parse(channels);if(parsed==null)return;draft.channels=parsed;}sliderDirty=false;if(!key().equals(sent)){sent=key();PacketHandler.INSTANCE.sendToServer(new MessageLargeCanopy(tile.getPos(),draft));}}
    public void acknowledge(MessageCanopySettingsResult result){if(tile.getPos().equals(result.pos) && result.requested.equals(sent)){pending=result;reconcile();}}
    private void reconcile(){if(pending==null || sliderDragging || Mouse.isButtonDown(0))return;MessageCanopySettingsResult result=pending;pending=null;if(!result.requested.equals(sent))return;if(result.applied){error="";return;}net.minecraft.nbt.NBTTagCompound tag=new net.minecraft.nbt.NBTTagCompound();result.settings.write(tag);draft.read(tag);depth=draft.depth;scale=draft.scale;shade=draft.shade;tint=draft.tint;sent=key();error="Blocked: close first or clear the new surface.";initGui();}
    @Override public void updateScreen(){super.updateScreen();if(sliderDirty && --sliderDelay<=0){apply();sliderDelay=2;}reconcile();if(channels!=null)channels.updateCursorCounter();}
    @Override protected HousingTextureList materialPicker(){return materials()?textures:null;}
    @Override public void initGui(){
        String text=channels==null?draft.channels.toString():channels.getText();
        ProgrammableDialogLayout layout=new ProgrammableDialogLayout(width,height);xSize=layout.width;ySize=layout.height;super.initGui();buttonList.clear();ready=false;
        draft.depth=depth;draft.scale=scale;draft.tint=tint;
        com.vandorlabs.ui.DialogPage resolved=com.vandorlabs.ui.CanopyDialog.page(layout.shared(),page,draft.snapshot(),
                panelTabs(),tile.resizable(),tile.block().opening(),text);
        channels=null;
        for(com.vandorlabs.ui.DialogControl c:resolved.controls()){
            switch(c.kind){
                case PICKER:
                    textures=HousingTextureList.forCanopy(c.x,c.y,c.width,side()?draft.shade(true):shade,draft.material(side()))
                            .visibleRows(c.height/HousingTextureList.ROW_HEIGHT).custom(this::choose);
                    if(panelTabs())textures.vehicle(this::choose);
                    textures.keepView(side()?sideView:mainView);
                    if(side())sideView=textures;else mainView=textures;
                    break;
                case SLIDER:
                    boolean depthSlider=c.id==0;
                    buttonList.add(new GuiSlider(c.id,c.x,c.y,c.width,c.height,depthSlider?"Depth: ":"Inner size: ",
                            depthSlider?" px":"%",depthSlider?0:10,depthSlider?80:100,depthSlider?depth:scale,false,true,
                            slider->sliderChanged(c.id,slider)));
                    break;
                case FIELD:
                    channels=ForgeDialogWidgets.field(c,fontRenderer,com.vandorlabs.redstone.ChannelList.MAX_TEXT_LENGTH);
                    ChannelFields.configure(channels);break;
                case LABEL:channelLabelX=c.x;channelLabelY=c.y;break;
                default:
                    GuiButton button=ForgeDialogWidgets.button(c);
                    if(c.id==7)button=RedstoneActivationButton.from(button,!draft.redstone?0:draft.activateOnPower?1:2);
                    buttonList.add(button);
            }
        }
        ready=true;
    }
    void choose(int choice){
        if(panelTabs())draft.separateSide();
        boolean glass=choice>=HousingTextureList.CANOPY_GLASS_BASE&&choice<HousingTextureList.CANOPY_GLASS_BASE+GlassTextures.IDS.length;
        if(side()){
            draft.sideFinish(glass?-1:choice,glass?choice-HousingTextureList.CANOPY_GLASS_BASE:draft.shade(true),
                    draft.tint(true),draft.textureLayout(true));
        }else if(glass){
            shade=choice-HousingTextureList.CANOPY_GLASS_BASE;draft.material=-1;
        }else draft.material=choice;
        textures.setSelected(choice);apply();
    }
    private void sliderChanged(int id,GuiSlider slider){
        int value=slider.getValueInt();
        if(id==0){if(value==depth)return;depth=value;}
        else {if(value==scale)return;scale=value;}
        sliderDirty=true;
    }
    @Override protected void actionPerformed(GuiButton button){
        if(button.id==90||button.id==91||button.id==93){apply();page=button.id==93?2:button.id-90;initGui();return;}
        if(button.id==92){apply();return;}
        // GuiSlider owns its value callback and drag state. Rebuilding here cancels the drag.
        if(button instanceof GuiSlider)return;
        switch(button.id){
            case 2:
                if(panelTabs())draft.separateSide();
                if(side())draft.sideFinish(draft.material(true),draft.shade(true),GuiOptionCycle.next(draft.tint(true),GlassTextures.TINT_COUNT),draft.textureLayout(true));
                else tint=GuiOptionCycle.next(tint,GlassTextures.TINT_COUNT);
                break;
            case 3:draft.motion=GuiOptionCycle.next(draft.motion,2);break;
            case 12:
                if(panelTabs())draft.separateSide();
                if(side())draft.sideFinish(draft.material(true),draft.shade(true),draft.tint(true),GuiOptionCycle.next(draft.textureLayout(true),3));
                else draft.textureLayout(GuiOptionCycle.next(draft.textureLayout(),3));
                break;
            case 11:draft.slideForward=!draft.slideForward;break;
            case 4:draft.angle=GuiOptionCycle.next(draft.angle,tile.block().length==3?4:3);break;
            case 5:draft.openable=!draft.openable;break;
            case 6:draft.hinge=GuiOptionCycle.next(draft.hinge,4);break;
            case 7:int trigger=GuiOptionCycle.next(!draft.redstone?0:draft.activateOnPower?1:2,3);draft.redstone=trigger!=0;draft.activateOnPower=trigger!=2;break;
            case 8:apply();mc.player.closeScreen();return;
        }
        apply();initGui();
    }
    @Override protected void keyTyped(char typed,int key)throws IOException{if(channels!=null && channels.textboxKeyTyped(typed,key)){apply();return;}if(key==1 || key==mc.gameSettings.keyBindInventory.getKeyCode())apply();super.keyTyped(typed,key);}
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{
        if(channels!=null)channels.mouseClicked(x,y,button);
        if(button==0)for(GuiButton control:buttonList)if(control instanceof GuiSlider && control.enabled && control.visible && x>=control.x && x<control.x+control.width && y>=control.y && y<control.y+control.height)sliderDragging=true;
        if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,2,3,4,5,6,7,11,12))return;
        if(materials() && textures.click(x,y,button)){if(textures.picked())choose(textures.selected());return;}super.mouseClicked(x,y,button);
    }
    @Override protected void mouseReleased(int x,int y,int button){if(button==0){for(GuiButton control:buttonList)if(control instanceof GuiSlider)control.mouseReleased(x,y);sliderDragging=false;if(sliderDirty)apply();reconcile();}super.mouseReleased(x,y,button);}
    @Override public void onGuiClosed(){if(sliderDirty)apply();super.onGuiClosed();}

    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){}
    @Override public void drawScreen(int x,int y,float partial){drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xee101012);fontRenderer.drawString(net.minecraft.client.resources.I18n.format(tile.block().getUnlocalizedName()+".name"),guiLeft+8,guiTop+8,0xffffff);DialogHeader.logo(guiLeft,guiTop,xSize);if(materials())textures.draw(fontRenderer,x,y);super.drawScreen(x,y,partial);DialogOverlay.prepare();if(channels!=null){fontRenderer.drawString("Receive channels",channelLabelX,channelLabelY,0xffffff);channels.drawTextBox();}if(!error.isEmpty())fontRenderer.drawSplitString(error,guiLeft+xSize-166,guiTop+ySize+3,154,0xffffaa88);}
    @Override public boolean doesGuiPauseGame(){return false;}
}
