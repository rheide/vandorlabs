package com.vandorlabs.client;

import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.DialogPage;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiTextField;

/** Shared receiving-channel and activation controls for native and cockpit displays. */
public final class ReceiverPane {
    public static final int HEIGHT=62;
    private final FontRenderer font;
    private final GuiTextField field;
    private final RedstoneActivationButton button;
    private final int x,y;
    private final String label;
    public ReceiverPane(int fieldId,int buttonId,FontRenderer font,int x,int y,int width,ChannelList channels,int mode){
        this.font=font;this.x=x;this.y=y;this.label="Receive channels (blank = local)";
        field=new GuiTextField(fieldId,font,x,y+12,width,18);ChannelFields.configure(field);field.setText(ChannelFields.text(channels));
        button=new RedstoneActivationButton(buttonId,x,y+42,width,mode);
    }
    public ReceiverPane(FontRenderer font,DialogPage page,ChannelList channels,int mode){
        this(32,font,page,channels,mode);
    }
    public ReceiverPane(int buttonId,FontRenderer font,DialogPage page,ChannelList channels,int mode){
        DialogControl caption=page.control(100),entry=page.control(40),activation=page.control(32);
        this.font=font;this.x=caption.x;this.y=caption.y;this.label=caption.label;
        field=new GuiTextField(entry.id,font,entry.x,entry.y,entry.width,entry.height);
        ChannelFields.configure(field);field.setText(ChannelFields.text(channels));
        button=new RedstoneActivationButton(buttonId,activation.x,activation.y,activation.width,mode);
    }
    public GuiTextField field(){return field;}
    public RedstoneActivationButton button(){return button;}
    public ChannelList channels(){return ChannelFields.parse(field);}
    public void setMode(int mode){button.setMode(mode);}
    public void setVisible(boolean visible){field.setVisible(visible);button.visible=visible;if(!visible)field.setFocused(false);}
    public void drawLabel(){if(field.getVisible())font.drawString(label,x,y,0xdae8f0);}
    public void draw(){drawLabel();field.drawTextBox();}
    public boolean keyTyped(char character,int key){return field.getVisible()&&field.textboxKeyTyped(character,key);}
    public void mouseClicked(int mouseX,int mouseY,int mouseButton){if(field.getVisible())field.mouseClicked(mouseX,mouseY,mouseButton);}
}
