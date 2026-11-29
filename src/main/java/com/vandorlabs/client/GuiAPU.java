package com.vandorlabs.client;

import com.vandorlabs.appliance.ApuRules;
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
        GuiButton generator=panel.fullTab(TAB_GENERATOR,0,2,"Generator"),signals=panel.fullTab(TAB_REDSTONE,1,2,"Redstone");
        generator.enabled=redstone;signals.enabled=!redstone;buttonList.add(generator);buttonList.add(signals);
        GuiButton run=panel.control(MODE,62,"");run.visible=!redstone;buttonList.add(run);
        int x=guiLeft+12,w=xSize-24;
        if(receive!=null){receiveText=receive.getText();rfText=rf.getText();fuelText=fuel.getText();}
        receive=field(1,x,guiTop+76,w,receiveText);rf=field(2,x,guiTop+120,w,rfText);fuel=field(3,x,guiTop+164,w,fuelText);
        buttonList.add(panel.done(DONE));labels();
    }
    private GuiTextField field(int id,int x,int y,int w,String text){GuiTextField f=new GuiTextField(id,fontRenderer,x,y,w,18);ChannelFields.configure(f);f.setText(text);f.setVisible(redstone);return f;}
    private void labels(){for(GuiButton b:buttonList)if(b.id==MODE)b.displayString="Run: "+ApuRules.modeLabel(mode);}

    @Override protected void actionPerformed(GuiButton button){
        if(button.id==TAB_GENERATOR||button.id==TAB_REDSTONE){redstone=button.id==TAB_REDSTONE;initGui();return;}
        if(button.id==MODE){mode=GuiOptionCycle.next(mode,ApuRules.MODES);labels();save();return;}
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
        ChannelList a=ChannelList.parse(receive.getText()),b=ChannelList.parse(rf.getText()),c=ChannelList.parse(fuel.getText());
        receive.setTextColor(a==null?0xff7777:0xffffff);rf.setTextColor(b==null?0xff7777:0xffffff);fuel.setTextColor(c==null?0xff7777:0xffffff);
        if(a==null||b==null||c==null)return;
        PacketHandler.INSTANCE.sendToServer(new MessageAPU(inventorySlots.windowId,mode,a,b,c));
    }
    @Override public void onGuiClosed(){org.lwjgl.input.Keyboard.enableRepeatEvents(false);super.onGuiClosed();}

    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xff19232c);drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+26,0xff304858);DialogHeader.logo(guiLeft,guiTop,xSize,26);
    }
    @Override protected void drawGuiContainerForegroundLayer(int x,int y){
        fontRenderer.drawString("APU",12,10,0xffffff);
        int c=0xabcfe8;
        if(!redstone){
            boolean connected=(container.clientFlags&1)!=0,running=(container.clientFlags&2)!=0;
            FluidStack contents=container.tile.fuelContents();
            fontRenderer.drawString("Fuel inlet: "+(connected?"Connected":"Not connected"),12,66,connected?0x8fe3a4:0xe3a48f);
            fontRenderer.drawString("Fuel  "+container.clientFuel+" / "+ApuRules.TANK_MB+" mB"+(contents==null||container.clientFuel==0?"":"  "+contents.getLocalizedName()),12,82,c);
            fontRenderer.drawString("Energy  "+container.clientEnergy+" / "+ApuRules.ENERGY_CAPACITY+" RF",12,98,c);
            fontRenderer.drawString(running?"Running":container.clientFuel<=0?"Stopped: no fuel":"Stopped",12,114,running?0x8fe3a4:c);
            fontRenderer.drawSplitString("Converts 1 mB of fuel into "+ApuRules.RF_PER_MB+" RF, making up to "+ApuRules.GENERATION_RF_PER_TICK+" RF/t and delivering up to "
                    +ApuRules.OUTPUT_RF_PER_TICK+" RF/t: enough for a Survey Dish (20 RF/t) with spare for Battery Modules. "
                    +"On a vehicle it powers the craft directly; placed, it delivers RF from its bottom face.",12,136,panel.controlsX-guiLeft-24,c);
        }else{
            fontRenderer.drawString("Activation channels (blank: adjacent redstone)",12,64,c);
            fontRenderer.drawString("Transmit RF level on",12,108,c);
            fontRenderer.drawString("Transmit fuel level on",12,152,c);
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
