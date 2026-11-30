package com.vandorlabs.client;

import com.vandorlabs.network.MessageGlassVehicleDisplay;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.redstone.ChannelList;
import java.util.List;
import com.vandorlabs.ui.GlassNavigationDialog;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.input.Keyboard;

/** The receive-channel page shared by both glass dialogs. */
final class GlassNavigationSettingsPane {
    static final int TAB=GlassNavigationDialog.TAB;
    private final BlockPos pos;
    private GuiTextField field;
    private ChannelList sent;

    GlassNavigationSettingsPane(BlockPos pos){this.pos=pos;}

    void tabs(ProgrammableDialogLayout layout,List<GuiButton> buttons,int glassTab,int firstFrame,int active){
        for (com.vandorlabs.ui.DialogControl tab : GlassNavigationDialog.tabs(layout.shared(), glassTab, firstFrame, active))
            buttons.add(ForgeDialogWidgets.button(tab));
    }

    void open(ProgrammableDialogLayout layout,FontRenderer font,ChannelList current){
        Keyboard.enableRepeatEvents(true);
        String draft=field==null?ChannelFields.text(current):field.getText();
        field=ForgeDialogWidgets.field(GlassNavigationDialog.field(layout.shared()),font,ChannelList.MAX_TEXT_LENGTH);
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
        font.drawString(GlassNavigationDialog.LABEL,field.x,field.y-12,0xFFFFFF);
        field.drawTextBox();
    }
}
