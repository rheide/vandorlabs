package com.vandorlabs.client;

import com.vandorlabs.ui.TrapdoorOptions;

import com.vandorlabs.redstone.ChannelList;

import com.vandorlabs.container.ContainerProgrammableTrapdoor;
import com.vandorlabs.network.*;
import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.tiles.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.TextureMap;
import org.lwjgl.input.*;
import java.io.IOException;

/** Same housing finish picker as other programmable blocks, with live settings. */
public final class GuiProgrammableTrapdoor extends GuiMaterialPicker {
    private int textureLayout,page;
    private final TileEntityProgrammableTrapdoor tile;
    private HousingTextureList textures;
    private int position,trigger,channel,tallWidth,doorDetail;
    private ChannelList channelList;
    private net.minecraft.util.EnumFacing facing;
    private boolean rotationFlipped;
    private int hingeSide;
    private boolean sliding,slideIntoWall,slideOverSurface,inverted,cover,tileTexture;
    private boolean diagonal(){return tile instanceof TileEntityProgrammableDiagonalTrapdoor;}
    private GuiTextField channelField;
    private GuiButton done;
    public GuiProgrammableTrapdoor(TileEntityProgrammableTrapdoor tile) {
        super(new ContainerProgrammableTrapdoor(tile));this.tile=tile;
        cover=tile.isCover();position=tile.getPosition();sliding=tile.isSliding();slideIntoWall=tile.isSlideIntoWall();slideOverSurface=tile.isSlideOverSurface();trigger=tile.getTrigger();channelList=tile.getRedstoneChannels();channel=channelList.first();
        doorDetail=0;
        tileTexture=tile.isTileTexture();textureLayout=tile.getTextureLayout();tallWidth=position==0?0:1;facing=tile.getWorld().getBlockState(tile.getPos()).getValue(com.vandorlabs.blocks.BlockProgrammableTrapdoor.FACING);
        hingeSide=diagonal()?((TileEntityProgrammableDiagonalTrapdoor)tile).getHingeSide():0;
        rotationFlipped=diagonal()&&((TileEntityProgrammableDiagonalTrapdoor)tile).isRotationFlipped();
        inverted=diagonal() && ((TileEntityProgrammableDiagonalTrapdoor)tile).isInverted();
        xSize=360;ySize=240;
    }
    private com.vandorlabs.ui.DialogControl channelLabel;
    private int groupOpening=-1;
    @Override protected HousingTextureList materialPicker(){return page==0?textures:null;}
    @Override public void initGui() {
        String channelText=channelField==null?channelList.toString():channelField.getText();
        ProgrammableDialogLayout layout=new ProgrammableDialogLayout(width,height);
        xSize=layout.width;ySize=layout.height;
        super.initGui();
        Keyboard.enableRepeatEvents(true);buttonList.clear();
        com.vandorlabs.ui.ProgrammableDialogLayout p=layout.shared();

        com.vandorlabs.ui.DialogControl list=com.vandorlabs.ui.TrapdoorDialog.picker(p);
        textures=HousingTextureList.forTrapdoors(doorDetail,list.x,list.y,list.width,HousingTextureList.doorSizeChoice(tile.getHousingTexture(),0))
                .visibleRows(list.height/22).custom(value->send());
        channelField=ForgeDialogWidgets.field(com.vandorlabs.ui.TrapdoorDialog.channels(p,channelText),fontRenderer,com.vandorlabs.redstone.ChannelList.MAX_TEXT_LENGTH);
        ChannelFields.configure(channelField);channelField.setVisible(page==1);
        com.vandorlabs.persistence.TrapdoorData settings=new com.vandorlabs.persistence.TrapdoorData(
                tile.getHousingTexture(),position,textureLayout,trigger,tileTexture,cover,sliding,slideIntoWall,slideOverSurface);
        com.vandorlabs.ui.DialogPage resolved=com.vandorlabs.ui.TrapdoorDialog.page(p,page,settings,diagonal(),!diagonal()&&tile.group().size()>1,
                tile.canOffsetClosedLeaf(),facing.getName(),groupOpening<0?tile.groupOpening():groupOpening,hingeSide,rotationFlipped,channelText,parsedChannel()>=0);
        for(com.vandorlabs.ui.DialogControl c:resolved.controls()){
            if(c.kind==com.vandorlabs.ui.DialogControl.Kind.LABEL){channelLabel=c;continue;}
            if(c.tab||c.kind==com.vandorlabs.ui.DialogControl.Kind.BUTTON){
                GuiButton button=ForgeDialogWidgets.button(c);
                if(c.id==3)button=RedstoneActivationButton.from(button,trigger);
                if(c.id==4)done=button;
                buttonList.add(button);
            }
        }
    }
    private String hingeLabel(){return TrapdoorOptions.hingeLabel(hingeSide);}
    private String rotationLabel(){return TrapdoorOptions.rotationLabel(rotationFlipped);}
    private String motionLabel(){return TrapdoorOptions.motionLabel(diagonal(),sliding,cover,slideIntoWall,slideOverSurface);}
    private String positionLabel(){return TrapdoorOptions.positionLabel(diagonal(),position);}
    private String layoutLabel(){return "Texture: "+com.vandorlabs.render.TextureLayoutMode.label(textureLayout);}
    private String heightLabel(){return TrapdoorOptions.heightLabel(position);}
    private String facingLabel(){return "Hinge: "+facing.getName();}

    private int parsedChannel(){return ChannelFields.first(channelField);}
    private void send() {
        if(parsedChannel()>=0){channelList=ChannelFields.parse(channelField);channel=channelList.first();}
        int selected=textures.selected();
        tile.configureGroup(selected,position,sliding,trigger,channelList,inverted,cover,tileTexture,facing,slideIntoWall,slideOverSurface);
        for(TileEntityProgrammableTrapdoor leaf:tile.group())leaf.setTextureLayout(textureLayout);
        if(diagonal()){((TileEntityProgrammableDiagonalTrapdoor)tile).setHingeSide(hingeSide);((TileEntityProgrammableDiagonalTrapdoor)tile).setRotationFlipped(rotationFlipped);}
        PacketHandler.INSTANCE.sendToServer(new MessageProgrammableTrapdoor(tile.getPos(),selected,position,sliding,trigger,channel,inverted,cover,tileTexture,facing,slideIntoWall,slideOverSurface).withChannels(channelList).withTextureLayout(textureLayout).withRotationFlipped(rotationFlipped).withHingeSide(hingeSide).withGroupOpening(groupOpening));
    }
    @Override protected void actionPerformed(GuiButton button) {
        if(button.id==100||button.id==101){page=button.id-100;initGui();return;}
        if(button.id==90){send();return;}
        if(button.id==4){if(parsedChannel()>=0){send();mc.player.closeScreen();}return;}
        if(button.id==1){TrapdoorOptions.Motion next=TrapdoorOptions.cycleMotion(diagonal(),tile.canOffsetClosedLeaf(),sliding,cover,slideIntoWall,slideOverSurface,GuiOptionCycle.direction());sliding=next.sliding;cover=next.cover;slideIntoWall=next.intoWall;slideOverSurface=next.overSurface;button.displayString=motionLabel();}
        else if(button.id==2){position=diagonal()?(position==0?1:0):GuiOptionCycle.next(position,3);if(diagonal())tallWidth=position;button.displayString=positionLabel();}
        else if(button.id==3){trigger=GuiOptionCycle.next(trigger,3);((RedstoneActivationButton)button).setMode(trigger);}
        else if(button.id==5){inverted=!inverted;}
        else if(button.id==6){textureLayout=GuiOptionCycle.next(textureLayout,3);tileTexture=textureLayout==1;button.displayString=layoutLabel();}
        else if(button.id==7){
            if(diagonal()){if(position==2)position=tallWidth;else{tallWidth=position;position=2;}button.displayString=heightLabel();for(GuiButton other:buttonList)if(other.id==2){other.enabled=position!=2;other.displayString=positionLabel();}}

        }
        else if(button.id==8){if(!tile.canOffsetClosedLeaf())return;facing=GuiOptionCycle.next(facing);button.displayString=facingLabel();}
        else if(button.id==11){groupOpening=TrapdoorOptions.cycleGroupOpening(groupOpening<0?tile.groupOpening():groupOpening,GuiOptionCycle.direction());button.displayString=TrapdoorOptions.groupOpeningLabel(groupOpening);}
        else if(button.id==9){rotationFlipped=!rotationFlipped;button.displayString=rotationLabel();}
        else if(button.id==10){hingeSide=GuiOptionCycle.next(hingeSide,3);button.displayString=hingeLabel();}
        for(GuiButton control:buttonList)if(control.id==9 || control.id==10)control.enabled=!sliding;
        send();
    }
    @Override protected void mouseClicked(int x,int y,int button)throws IOException {
        if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,1,2,3,5,6,7,8,9,10,11))return;
        if(page==1)channelField.mouseClicked(x,y,button);int before=textures.selected();
        if(page==0&&textures.click(x,y,button)){if(before!=textures.selected())send();return;}super.mouseClicked(x,y,button);
    }

    @Override protected void keyTyped(char c,int key)throws IOException {
        if(key==Keyboard.KEY_RETURN || key==Keyboard.KEY_NUMPADENTER){if(parsedChannel()>=0){send();mc.player.closeScreen();}return;}
        if(page==1&&channelField.textboxKeyTyped(c,key)){done.enabled=parsedChannel()>=0;channelField.setTextColor(done.enabled?0xE0E0E0:0xFF7777);if(done.enabled)send();return;}
        super.keyTyped(c,key);
    }
    @Override public void updateScreen(){super.updateScreen();channelField.updateCursorCounter();}
    @Override public void onGuiClosed(){super.onGuiClosed();Keyboard.enableRepeatEvents(false);}
    @Override public boolean doesGuiPauseGame(){return false;}
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y) {
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xFF19232C);
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+24,0xFF304858);DialogHeader.logo(guiLeft,guiTop,xSize);if(page==0)textures.draw(fontRenderer,x,y);

    }
    @Override protected void drawGuiContainerForegroundLayer(int x,int y) {
        fontRenderer.drawString(diagonal()?"Programmable Diagonal Trapdoor":"Programmable Trapdoor",12,8,0xFFFFFF);
        if(page==0)fontRenderer.drawString("Block texture",12,54,0xDAE8F0);
        if(page==1)fontRenderer.drawString(channelLabel.label,channelLabel.x-guiLeft,channelLabel.y-guiTop,0xDAE8F0);
    }
    @Override public void drawScreen(int x,int y,float partial){drawDefaultBackground();super.drawScreen(x,y,partial);DialogOverlay.prepare();channelField.drawTextBox();}
}
