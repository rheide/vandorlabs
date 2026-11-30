package com.vandorlabs.client;

import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.ui.ApuDialog;
import com.vandorlabs.ui.DialogPage;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.container.ContainerAPU;
import com.vandorlabs.network.MessageAPU;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.redstone.ChannelList;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fluids.FluidStack;
import java.io.IOException;

/** APU dialog: Generator status and run mode, and Redstone activation and level transmitters. */
public final class GuiAPU extends GuiContainer {
    static final int TAB_GENERATOR=20,TAB_REDSTONE=21,MODE=30,DONE=7;
    private final ContainerAPU container;
    private ProgrammableDialogLayout panel;
    private DialogPage page;
    private boolean redstone;
    private int mode;
    private GuiTextField receive,rf,fuel;
    private String receiveText,rfText,fuelText;

    public GuiAPU(ContainerAPU container){
        super(container);this.container=container;mode=container.tile.mode();
        receiveText=ChannelFields.text(container.tile.receiveChannels());rfText=ChannelFields.text(container.tile.rfChannels());fuelText=ChannelFields.text(container.tile.fuelChannels());
    }

    @Override public void initGui(){
        panel=new ProgrammableDialogLayout(width,height);xSize=panel.width;ySize=panel.height;super.initGui();buttonList.clear();
        org.lwjgl.input.Keyboard.enableRepeatEvents(true);
        if(receive!=null){receiveText=receive.getText();rfText=rf.getText();fuelText=fuel.getText();}
        receive=rf=fuel=null;
        page=ApuDialog.page(panel.shared(),redstone,mode,receiveText,rfText,fuelText);
        for(DialogControl c:page.controls()){
            if(c.kind==DialogControl.Kind.FIELD){
                GuiTextField field=ForgeDialogWidgets.field(c,fontRenderer,ChannelList.MAX_TEXT_LENGTH);
                ChannelFields.configure(field);
                if(c.id==ApuDialog.RECEIVE)receive=field;
                else if(c.id==ApuDialog.POWER)rf=field;
                else fuel=field;
            }else if(c.kind!=DialogControl.Kind.LABEL)buttonList.add(ForgeDialogWidgets.button(c));
        }
    }

    @Override protected void actionPerformed(GuiButton button){
        if(button.id==TAB_GENERATOR||button.id==TAB_REDSTONE){redstone=button.id==TAB_REDSTONE;initGui();return;}
        if(button.id==MODE){mode=GuiOptionCycle.next(mode,ApuRules.MODES);button.displayString=ApuDialog.run(mode);save();return;}
        if(button.id==DONE)mc.player.closeScreen();
    }
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{
        if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,MODE))return;
        if(redstone){receive.mouseClicked(x,y,button);rf.mouseClicked(x,y,button);fuel.mouseClicked(x,y,button);}
        super.mouseClicked(x,y,button);
    }
    @Override protected void keyTyped(char c,int key)throws IOException{
        if(redstone&&(receive.isFocused()||rf.isFocused()||fuel.isFocused())){
            receive.textboxKeyTyped(c,key);rf.textboxKeyTyped(c,key);fuel.textboxKeyTyped(c,key);save();
            if(key!=org.lwjgl.input.Keyboard.KEY_ESCAPE)return;
        }
        super.keyTyped(c,key);
    }
    /** Changes apply immediately, like the other dialogs; invalid channel text is shown red and not sent. */
    private void save(){
        ChannelList a=ChannelList.parse(receive==null?receiveText:receive.getText());
        ChannelList b=ChannelList.parse(rf==null?rfText:rf.getText());
        ChannelList c=ChannelList.parse(fuel==null?fuelText:fuel.getText());
        if(redstone){
            receive.setTextColor(a==null?0xff7777:0xffffff);
            rf.setTextColor(b==null?0xff7777:0xffffff);
            fuel.setTextColor(c==null?0xff7777:0xffffff);
        }
        if(a==null||b==null||c==null)return;
        PacketHandler.INSTANCE.sendToServer(new MessageAPU(inventorySlots.windowId,mode,a,b,c));
    }
    @Override public void onGuiClosed(){org.lwjgl.input.Keyboard.enableRepeatEvents(false);super.onGuiClosed();}

    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff19232c);drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+26,0xff304858);DialogHeader.logo(guiLeft,guiTop,xSize,26);
    }
    @Override protected void drawGuiContainerForegroundLayer(int x,int y){
        fontRenderer.drawString("APU",12,10,0xffffff);
        boolean inlet=(container.clientFlags&1)!=0,running=(container.clientFlags&2)!=0;
        FluidStack fluid=container.tile.fuelContents();
        for(DialogControl c:page.controls())if(c.kind==DialogControl.Kind.LABEL){
            String text=ApuDialog.text(c,inlet,running,container.clientFuel,container.clientEnergy,fluid==null?"":fluid.getLocalizedName());
            int color=ApuDialog.color(c,inlet,running);
            if(c.height>9)fontRenderer.drawSplitString(text,c.x-guiLeft,c.y-guiTop,c.width,color);
            else fontRenderer.drawString(text,c.x-guiLeft,c.y-guiTop,color);
        }
    }
    @Override public void drawScreen(int x,int y,float partial){
        drawDefaultBackground();super.drawScreen(x,y,partial);GlStateManager.disableLighting();GlStateManager.disableDepth();
        if(redstone){receive.drawTextBox();rf.drawTextBox();fuel.drawTextBox();}
        renderHoveredToolTip(x,y);
    }
    @Override public boolean doesGuiPauseGame(){return false;}
    java.util.List<GuiButton> buttonList(){return buttonList;}
    /** Live checks: a real mouse click at the button's centre. */
    void click(GuiButton button,int mouse)throws IOException{mouseClicked(button.x+button.width/2,button.y+button.height/2,mouse);}
}
