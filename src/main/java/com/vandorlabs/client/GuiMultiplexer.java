package com.vandorlabs.client;

import com.vandorlabs.circuit.*;
import com.vandorlabs.network.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import java.io.IOException;
import static com.vandorlabs.circuit.MultiplexerTile.*;

public final class GuiMultiplexer extends GuiContainer {
    private final MultiplexerTile tile;
    private final Settings draft=new Settings();
    private final GuiTextField[] channels=new GuiTextField[8],labels=new GuiTextField[8];
    private final GuiButton[] modes=new GuiButton[8],tests=new GuiButton[8];
    private GuiButton facing,range;
    private boolean changed;

    public GuiMultiplexer(MultiplexerContainer controls){
        super(controls);tile=controls.tile;
        draft.read(tile.settings.write(new NBTTagCompound()));
        xSize=316;ySize=234;
    }
    private GuiTextField field(int x,int y,int width,int length,String text){
        GuiTextField field=new GuiTextField(y+x,fontRenderer,x,y,width,14);
        field.setMaxStringLength(length);field.setText(text);return field;
    }
    @Override public void initGui(){
        super.initGui();buttonList.clear();
        int x=guiLeft,y=guiTop;
        facing=addButton(new GuiButton(16,x+157,y+3,103,18,""));
        for(int i=0;i<8;i++){
            int row=y+39+i*21;
            modes[i]=addButton(new GuiButton(i,x+23,row,78,18,""));
            channels[i]=field(x+106,row+2,63,10,String.valueOf(draft.channel[i]));
            labels[i]=field(x+176,row+2,68,16,draft.label[i]);
            tests[i]=addButton(new GuiButton(8+i,x+274,row,35,18,"Test"));
        }
        addButton(new GuiButton(17,x+7,y+210,82,19,"Auto-number"));
        addButton(new GuiButton(18,x+92,y+210,64,19,"Reverse"));
        range=addButton(new GuiButton(19,x+159,y+210,86,19,""));
        addButton(new GuiButton(20,x+248,y+210,61,19,"Done"));
        refresh();
    }
    private void refresh(){
        EnumFacing right=right(tile.normal(),draft.top);
        String[] names={"Off","Channel in","Channel out","Left","Back","Right"};
        EnumFacing[] sides={null,null,null,right.getOpposite(),draft.top.getOpposite(),right};
        facing.displayString="Circuit: "+draft.top.getName();
        range.displayString="Range: "+draft.range;
        range.enabled=false;
        for(int i=0;i<8;i++){
            int mode=draft.mode[i];
            modes[i].displayString=names[mode]+(mode>=LEFT?" ("+sides[mode].getName().toUpperCase(java.util.Locale.ROOT).charAt(0)+")":"");
            tests[i].enabled=mode!=OFF;
            channels[i].setVisible(mode==IN||mode==OUT);
            range.enabled|=mode==OUT;
        }
    }
    private void save(){
        if(!changed)return;
        PacketHandler.INSTANCE.sendToServer(new MessageMultiplexer(inventorySlots.windowId,draft));
        changed=false;
    }
    @Override protected void actionPerformed(GuiButton button){
        int id=button.id;
        if(id==20){save();mc.player.closeScreen();return;}
        if(id>=8&&id<16){save();mc.playerController.sendEnchantPacket(inventorySlots.windowId,id-8);return;}
        if(id<8)draft.mode[id]=GuiOptionCycle.next(draft.mode[id],6);
        if(id==16){
            draft.top=right(tile.normal(),draft.top);
            if(GuiOptionCycle.direction()<0)draft.top=draft.top.getOpposite();
        }
        if(id==17){
            int start=Math.max(1,Math.min(Integer.MAX_VALUE-7,draft.channel[0]));
            for(int i=0;i<8;i++)if(draft.mode[i]<LEFT){
                if(draft.mode[i]==OFF)draft.mode[i]=IN;
                draft.channel[i]=start+i;
            }
        }
        if(id==18){
            Settings old=new Settings();old.read(draft.write(new NBTTagCompound()));
            for(int i=0;i<8;i++){
                draft.mode[i]=old.mode[7-i];draft.channel[i]=old.channel[7-i];draft.label[i]=old.label[7-i];
            }
        }
        if(id==19)draft.range=GuiOptionCycle.direction()>0?(draft.range>=256?4:draft.range*2):(draft.range<=4?256:draft.range/2);
        for(int i=0;i<8;i++){
            channels[i].setText(String.valueOf(draft.channel[i]));labels[i].setText(draft.label[i]);
        }
        changed=true;refresh();save();
    }
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{
        for(int i=0;i<8;i++){
            channels[i].mouseClicked(x,y,button);labels[i].mouseClicked(x,y,button);
        }
        save();
        if(!GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,0,1,2,3,4,5,6,7,16,19))
            super.mouseClicked(x,y,button);
    }
    @Override protected void keyTyped(char c,int key)throws IOException{
        if(key==1||key==28){save();mc.player.closeScreen();return;}
        for(int i=0;i<8;i++){
            if(channels[i].getVisible()&&channels[i].textboxKeyTyped(c,key)){
                String value=channels[i].getText();
                try{
                    if(!value.matches("[0-9]*"))throw new NumberFormatException();
                    draft.channel[i]=value.isEmpty()?0:Integer.parseInt(value);changed=true;
                }catch(NumberFormatException invalid){channels[i].setText(String.valueOf(draft.channel[i]));}
                return;
            }
            if(labels[i].textboxKeyTyped(c,key)){draft.label[i]=labels[i].getText();changed=true;return;}
        }
        save();super.keyTyped(c,key);
    }
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int mouseX,int mouseY){
        int x=guiLeft,y=guiTop;
        drawRect(x,y,x+xSize,y+ySize,0xff19232c);
        drawRect(x,y,x+xSize,y+24,0xff304858);
        DialogHeader.logo(x,y,xSize,24);
        fontRenderer.drawString("Multiplexer",x+8,y+8,0xffffff);
        fontRenderer.drawString(tile.linked?"Linked":"No link",x+94,y+8,tile.linked?0x68f8c1:0xffb457);
        fontRenderer.drawString("#",x+9,y+28,0xadc6d9);
        fontRenderer.drawString("Connection",x+26,y+28,0xadc6d9);
        fontRenderer.drawString("Channel",x+106,y+28,0xadc6d9);
        fontRenderer.drawString("Label",x+176,y+28,0xadc6d9);
        fontRenderer.drawString("Live",x+248,y+28,0xadc6d9);
        for(int i=0;i<8;i++){
            int row=y+44+i*21;
            fontRenderer.drawString(""+(i+1),x+9,row,0xd6aaff);
            channels[i].drawTextBox();labels[i].drawTextBox();
            int value=tile.level(i);
            drawCenteredString(fontRenderer,""+value,x+259,row,value>0?0x65ffd6:0x9aaabb);
        }
    }
    @Override public void drawScreen(int x,int y,float partial){
        drawDefaultBackground();super.drawScreen(x,y,partial);
        for(int i=0;i<8;i++){
            if(tests[i].enabled&&tests[i].isMouseOver())drawHoveringText("Send 15 for one second",x,y);
            if(modes[i].isMouseOver()){
                String hint=draft.mode[i]==OUT?"Circuit to channel":draft.mode[i]==IN?"Channel to circuit":
                        draft.mode[i]==OFF?"Click to connect":"Wire to circuit";
                drawHoveringText(hint,x,y);
            }
        }
    }
}
