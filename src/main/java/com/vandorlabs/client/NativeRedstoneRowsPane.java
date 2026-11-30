package com.vandorlabs.client;

import com.vandorlabs.tiles.*;
import com.vandorlabs.redstone.*;
import com.vandorlabs.network.*;
import com.vandorlabs.ui.RedstoneRowsLayout;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.nbt.*;
import java.util.*;

/** Editable Redstone artwork remains in the ordinary screen configuration container. */
final class NativeRedstoneRowsPane {
    private final GuiContainer host;private final TileEntityAnimatedScreenSelector tile;private final int slot;private final RedstoneScreenContents contents;private final RedstoneRowsPane rows;private final boolean header;private GuiTextField title;
    NativeRedstoneRowsPane(GuiContainer host,TileEntityAnimatedScreenSelector tile,int slot){this.host=host;this.tile=tile;this.slot=slot;contents=tile.redstoneScreen(slot);header=!com.vandorlabs.blocks.RedstoneScreenInteractions.half(tile.getBlockType(),slot);NBTTagList values=contents.rowConfiguration();for(int i=0;i<values.tagCount();i++){NBTTagCompound row=values.getCompoundTagAt(i);row.setInteger("Kind",row.getBoolean("Status")?3:row.getBoolean("Pulse")?2:row.getBoolean("Slider")?1:0);}rows=new RedstoneRowsPane(net.minecraft.client.Minecraft.getMinecraft().fontRenderer,contents.maxRows(),values,this::apply);}
    void init(List<GuiButton> buttons){
        RedstoneRowsLayout layout=RedstoneRowsLayout.standalone(host.getGuiLeft(),host.getGuiTop(),host.getXSize(),host.getYSize());
        String draft=title==null?contents.title():title.getText();
        rows.setListOffset(RedstoneRowsLayout.listOffset(header));
        rows.layout(layout.x,layout.y,layout.width,layout.height,buttons);
        title=ForgeDialogWidgets.field(layout.header(draft),net.minecraft.client.Minecraft.getMinecraft().fontRenderer,RedstoneScreenContents.MAX_TITLE);
        title.setVisible(header);
        buttons.add(ForgeDialogWidgets.button(layout.artwork(host.getGuiTop()+host.getYSize(),false)));
    }
    int selector(){return 0;}
    boolean action(GuiButton button){return rows.action(button);}
    boolean click(int x,int y,int button)throws java.io.IOException{if(GuiOptionCycle.rightClick(net.minecraft.client.Minecraft.getMinecraft(),rows.buttons(),x,y,button,this::action,RedstoneRowsLayout.TYPE,RedstoneRowsLayout.LOW,RedstoneRowsLayout.HIGH))return true;title.mouseClicked(x,y,button);rows.mouseClicked(x,y,button);return false;}
    boolean key(char c,int key){if(title.getVisible()&&title.textboxKeyTyped(c,key)){rows.save();return true;}return rows.keyTyped(c,key);}
    void wheel(int delta){rows.wheel(delta);}
    void update(){title.updateCursorCounter();rows.update();}
    void draw(){if(header){net.minecraft.client.Minecraft.getMinecraft().fontRenderer.drawString("Header",title.x,title.y-12,0xdae8f0);title.drawTextBox();}rows.draw();}
    boolean save(){return rows.save();}
    private void apply(NBTTagList values){String text=title==null?contents.title():title.getText();if(!RedstoneScreenContents.validTitle(text)||!RedstoneScreenText.fits(net.minecraft.client.Minecraft.getMinecraft().fontRenderer,text,RedstoneScreenText.TITLE_WIDTH))return;List<String> labels=new ArrayList<>();List<ChannelList> channels=new ArrayList<>();List<Boolean> sliders=new ArrayList<>(),pulses=new ArrayList<>(),status=new ArrayList<>();List<Integer> mins=new ArrayList<>(),maxs=new ArrayList<>();for(int i=0;i<values.tagCount();i++){NBTTagCompound row=values.getCompoundTagAt(i);labels.add(row.getString("Label"));channels.add(ChannelData.read(row,0));sliders.add(row.getInteger("Kind")==1);pulses.add(row.getInteger("Kind")==2);status.add(row.getInteger("Kind")==3);mins.add(row.getInteger("Min"));maxs.add(row.getInteger("Max"));}PacketHandler.INSTANCE.sendToServer(new MessageRedstoneScreen(tile.getPos(),slot,text,labels,channels,tile.getHousingTexture()).withSliders(sliders,mins,maxs).withPulses(pulses).withStatus(status));}
}
