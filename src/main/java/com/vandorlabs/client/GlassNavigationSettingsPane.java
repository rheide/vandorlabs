package com.vandorlabs.client;

import com.vandorlabs.network.MessageGlassVehicleDisplay;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.redstone.ChannelList;
import java.util.List;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.input.Keyboard;

/** The receive-channel page shared by both glass dialogs. */
final class GlassNavigationSettingsPane {
    static final int TAB=274;
    private final BlockPos pos;
    private GuiTextField field;
    private ChannelList sent;

    GlassNavigationSettingsPane(BlockPos pos){this.pos=pos;}

    void tabs(ProgrammableDialogLayout layout,List<GuiButton> buttons,int glassTab,int firstFrame,int active){
        int[] ids={glassTab,firstFrame,firstFrame+1,firstFrame+2,TAB};
        String[] labels={"Glass","Front","Interior","Exterior","Navigation"};
        for(int i=0;i<ids.length;i++){
            GuiButton tab=layout.fullTab(ids[i],i,ids.length,labels[i]);
            tab.enabled=tab.id!=active;
            buttons.add(tab);
        }
    }

    void open(ProgrammableDialogLayout layout,FontRenderer font,ChannelList current){
        Keyboard.enableRepeatEvents(true);
        String draft=field==null?ChannelFields.text(current):field.getText();
        field=new GuiTextField(0,font,layout.left+12,layout.top+68,layout.width-24,18);
        ChannelFields.configure(field);
        field.setText(draft);
        sent=current;
    }

    void close(){
        if(field==null)return;
        field=null;
        Keyboard.enableRepeatEvents(false);
    }

    boolean click(int x,int y,int button){return field.mouseClicked(x,y,button);}

    boolean key(char value,int key){
        if(!field.textboxKeyTyped(value,key))return false;
        ChannelList channels=ChannelFields.parse(field);
        if(channels!=null&&!channels.equals(sent)){
            sent=channels;
            PacketHandler.INSTANCE.sendToServer(new MessageGlassVehicleDisplay(pos,channels));
        }
        return true;
    }

    void update(){field.updateCursorCounter();}

    void draw(FontRenderer font){
        font.drawString("Receive channels",field.x,field.y-12,0xFFFFFF);
        field.drawTextBox();
    }
}
