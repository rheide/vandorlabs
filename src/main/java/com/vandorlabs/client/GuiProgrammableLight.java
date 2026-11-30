package com.vandorlabs.client;

import com.vandorlabs.container.ContainerAnimatedScreenSelector;
import com.vandorlabs.network.MessageProgrammableLight;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.tiles.ProgrammableLightTextures;
import com.vandorlabs.tiles.ScreenHousingTextures;
import com.vandorlabs.tiles.TileEntityProgrammableLight;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import org.lwjgl.input.Mouse;

import org.lwjgl.input.Keyboard;

import java.io.IOException;

/** Texture picker with a live preview and a 0 to 15 light level slider. */
public final class GuiProgrammableLight extends GuiContainer {
    private final TileEntityProgrammableLight tile;
    private int selected,offSelected;
    private boolean editingOff;
    private int level,offset;
    private boolean signalBrightness;
    private boolean join;
    private int housing;
    private int trigger;
    private boolean small,tileSides;
    private int textureLayout;
    private HousingTextureList housingList,faceList;
    private GuiTextField channelField;
    private boolean draggingLevel;
    private ProgrammableDialogLayout layout;
    private int textureTab;
    private com.vandorlabs.ui.DialogPage page;
    private static final int SLIDER_W = 138;

    public GuiProgrammableLight(InventoryPlayer inventory, TileEntityProgrammableLight tile) {
        super(new ContainerAnimatedScreenSelector(inventory, tile));
        this.tile = tile;
        small=tile.isSmallInput();tileSides=tile.isSlabTileSides();textureLayout=tile.getMainTextureLayout();
        selected = tile.getFaceTexture();offSelected=tile.getOffFaceTexture();
        level = tile.getConfiguredLightLevel();offset=tile.getLightOffset();signalBrightness=tile.isSignalBrightness();
        join = tile.isJoin();
        housing = tile.getHousingTexture();
        trigger = tile.getTrigger();
        xSize = 420;
        ySize = 240;
    }

    @Override public void initGui() {
        layout=new ProgrammableDialogLayout(width,height);xSize=layout.width;ySize=layout.height;
        super.initGui();buttonList.clear();Keyboard.enableRepeatEvents(true);
        String draft=channelField==null?ChannelFields.text(tile.getRedstoneChannels()):channelField.getText();
        page=com.vandorlabs.ui.LightDialog.page(layout.shared(),textureTab,
                tile.getBlockType() instanceof com.vandorlabs.blocks.BlockProgrammableLightFrame,join,small,textureLayout,offSelected,
                trigger,signalBrightness,draft,com.vandorlabs.redstone.ChannelList.parse(draft)!=null,I18n.format(join?"options.on":"options.off"));
        channelField=ForgeDialogWidgets.field(com.vandorlabs.ui.LightDialog.channels(layout.shared(),draft),fontRenderer,com.vandorlabs.redstone.ChannelList.MAX_TEXT_LENGTH);
        ChannelFields.configure(channelField);
        channelField.setVisible(textureTab==3);
        if(textureTab!=3){
        com.vandorlabs.ui.DialogControl picker=page.control(com.vandorlabs.ui.LightDialog.PICK);
        java.util.function.IntPredicate include=choice->(editingOff || !ScreenHousingTextures.isLightOff(choice)) && (HousingTextureList.generalTexture(choice) || "Lights".equals(ScreenHousingTextures.category(choice)) || ScreenHousingTextures.lightOnly(choice));
        faceList=new HousingTextureList(picker.x,picker.y,picker.width,editingOff && offSelected>=0?offSelected:selected,8,null,include).visibleRows(picker.height/HousingTextureList.ROW_HEIGHT)
                .custom(value->{if(editingOff)offSelected=value;else selected=value;send();});
        housingList=new HousingTextureList(picker.x,picker.y,picker.width,housing,8,null,include).visibleRows(picker.height/HousingTextureList.ROW_HEIGHT)
                .custom(value->{housing=value;tile.setHousingTexture(value);send();});
        }
        for(com.vandorlabs.ui.DialogControl c:page.controls())if(c.tab||c.kind==com.vandorlabs.ui.DialogControl.Kind.BUTTON){
            GuiButton button=ForgeDialogWidgets.button(c);
            buttonList.add(c.id==102?RedstoneActivationButton.from(button,signalBrightness?3:trigger):button);
        }
    }
    private String brightnessLabel(){return signalBrightness?"Brightness: Signal + offset":"Brightness: Slider";}

    private String sizeLabel(){return "Size: "+(small?"Small":"Full");}
    private String sidesLabel(){return "Texture: "+com.vandorlabs.render.TextureLayoutMode.label(textureLayout);}

    private String joinLabel() {
        return "Join: "
                + (join ? I18n.format("options.on") : I18n.format("options.off"));
    }

    private int channel() {return ChannelFields.first(channelField);}

    private void send() {
        int channel = channel();
        if (channel < 0) return;
        tile.setSmallInput(small);tile.setMainTextureLayout(textureLayout);
        tile.setOffFaceTexture(offSelected);tile.configureSignalBrightness(signalBrightness,offset);tile.setFaceTexture(selected);tile.configure(tile.getTexture(), level, join, ChannelFields.parse(channelField), housing, trigger);
        PacketHandler.INSTANCE.sendToServer(new MessageProgrammableLight(
                tile.getPos(), selected, level, join, channel, housing, trigger,small,tileSides).withChannels(ChannelFields.parse(channelField)).withSignalBrightness(signalBrightness,offset).withOffTexture(offSelected).withTextureLayout(textureLayout));
    }

    private void setLevelFromMouse(int mouseX) {
        int next = Math.max(0, Math.min(15,
                Math.round(15F * (mouseX - layout.controlsX - 8) / SLIDER_W)));
        if(signalBrightness){offset=Math.max(-15,Math.min(15,Math.round(30F*(mouseX-layout.controlsX-8)/SLIDER_W)-15));send();return;}
        if (next != level) {
            level = next;
            send();
        }
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button)
            throws IOException {
        if(GuiOptionCycle.rightClick(mc,buttonList,mouseX,mouseY,button,this::actionPerformed,101,102,103,104))return;

        if(textureTab<2 && faceList.click(mouseX,mouseY,button)){if(faceList.picked()){if(editingOff)offSelected=faceList.selected();else selected=faceList.selected();send();}return;}
        if (textureTab==2 && housingList.click(mouseX, mouseY, button)) {
            if (housing != housingList.selected()) {
                housing = housingList.selected();
                send();
            }
            return;
        }
        if (textureTab==0 && button == 0) {
            if (mouseX >= layout.controlsX && mouseX <= layout.controlsX+154
                    && mouseY >= guiTop+152 && mouseY <= guiTop+166) {
                draggingLevel = true;
                setLevelFromMouse(mouseX);
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, button);
        if(textureTab==3)channelField.mouseClicked(mouseX, mouseY, button);
    }

    @Override protected void mouseClickMove(int mouseX, int mouseY,
            int button, long elapsed) {
        if (textureTab<2&&faceList.drag(mouseY) || textureTab==2&&housingList.drag(mouseY)) return;
        if (draggingLevel && button == 0) setLevelFromMouse(mouseX);
        else super.mouseClickMove(mouseX, mouseY, button, elapsed);
    }

    @Override protected void mouseReleased(int mouseX, int mouseY, int button) {
        draggingLevel = false;
        if(faceList!=null)faceList.release();if(housingList!=null)housingList.release();
        super.mouseReleased(mouseX, mouseY, button);
    }

    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        if(textureTab<2)faceList.wheel(Mouse.getEventX()*width/mc.displayWidth,height-Mouse.getEventY()*height/mc.displayHeight-1,Mouse.getEventDWheel());
        if(textureTab==2)housingList.wheel(Mouse.getEventX() * width / mc.displayWidth,
                height - Mouse.getEventY() * height / mc.displayHeight - 1,
                Mouse.getEventDWheel());
    }

    @Override protected void actionPerformed(GuiButton button) {
        if(button.id==105){offSelected=-1;send();initGui();return;}
        if(button.id==106){send();return;}
        if(button.id>=90 && button.id<=93){textureTab=button.id-90;editingOff=textureTab==1;initGui();return;}
        if (button.id == 101) {
            join = !join;
            button.displayString = joinLabel();
            send();
        }
        if(button.id==103){small=!small;button.displayString=sizeLabel();send();}
        if(button.id==104){textureLayout=GuiOptionCycle.next(textureLayout,3);tileSides=textureLayout==1;button.displayString=sidesLabel();send();}
        if (button.id == 102) {
            int choice=GuiOptionCycle.next(signalBrightness?3:trigger,4);signalBrightness=choice==3;trigger=signalBrightness?2:choice;
            ((RedstoneActivationButton)button).setMode(signalBrightness?3:trigger);
            send();
        }
        if (button.id == 100) {
            if(channel()<0)return;
            send();
            mc.player.closeScreen();
        }
    }

    @Override protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            if(channel()<0)return;
            send();
            mc.player.closeScreen();
            return;
        }
        if (textureTab==3 && channelField.textboxKeyTyped(typedChar, keyCode)) {
            for(GuiButton b:buttonList)if(b.id==100)b.enabled=com.vandorlabs.redstone.ChannelList.parse(channelField.getText())!=null;
            send();
        }
        else super.keyTyped(typedChar, keyCode);
    }

    @Override public void updateScreen() {
        super.updateScreen();
        channelField.updateCursorCounter();
    }

    @Override public void onGuiClosed() {
        super.onGuiClosed();
        Keyboard.enableRepeatEvents(false);
    }

    @Override protected void drawGuiContainerBackgroundLayer(float partialTicks,
            int mouseX, int mouseY) { }

    @Override public void drawScreen(int mouseX,int mouseY,float partialTicks) {
        drawDefaultBackground();
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xFF19232C);
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+24,0xFF304858);
        fontRenderer.drawString(I18n.format("gui.vandorlabs.light.title"),guiLeft+12,guiTop+8,0xFFFFFF);
        if(textureTab<2)faceList.draw(fontRenderer,mouseX,mouseY);else if(textureTab==2)housingList.draw(fontRenderer,mouseX,mouseY);
        if(textureTab==0){
        com.vandorlabs.ui.DialogControl caption=page.control(com.vandorlabs.ui.LightDialog.CAPTION);
        fontRenderer.drawString((signalBrightness?"Signal offset":I18n.format("gui.vandorlabs.light.level"))+": "+(signalBrightness?offset:level),caption.x,caption.y,0xDAE8F0);
        com.vandorlabs.ui.DialogControl slider=page.control(com.vandorlabs.ui.LightDialog.LEVEL);
        int sliderX=slider.x+4;
        drawRect(sliderX,slider.y+4,sliderX+slider.width-8,slider.y+10,0xFF555560);
        int thumb=sliderX+Math.round(SLIDER_W*(signalBrightness?(offset+15)/2F:level)/15F);
        drawRect(thumb-3,slider.y,thumb+3,slider.y+slider.height,0xFFB8D7E8);
        }
        if(textureTab==3){com.vandorlabs.ui.DialogControl caption=page.control(com.vandorlabs.ui.LightDialog.CAPTION);fontRenderer.drawString(caption.label,caption.x,caption.y,0xDAE8F0);
        }
        DialogHeader.logo(guiLeft,guiTop,xSize);super.drawScreen(mouseX,mouseY,partialTicks);DialogOverlay.prepare();if(textureTab==3)channelField.drawTextBox();
    }

    @Override public boolean doesGuiPauseGame() { return false; }
}
