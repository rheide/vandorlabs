package com.vandorlabs.neoforge.client;

import com.vandorlabs.ui.DialogControl;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** Bind resolved controls to NeoForge widgets without laying them out again. */
public final class NativeDialogWidgets {
    public static Button button(DialogControl c,Button.OnPress action) {
        Component label=Component.literal(c.label);
        Button b=c.tab?new NativeDialogTabButton(c.x,c.y,c.width,c.height,label,action)
                :new NativeDialogButton(c.x,c.y,c.width,c.height,label,action);
        b.active=c.enabled;
        return b;
    }
    public static EditBox field(DialogControl c,Font font,int maxLength) {
        var field=new EditBox(font,c.x,c.y,c.width,c.height,Component.empty());
        field.setMaxLength(maxLength);field.setValue(c.label);field.setEditable(c.enabled);
        return field;
    }
    public static NativeIntegerSlider slider(DialogControl c,int min,int max,int value,String prefix,IntConsumer change) {
        var slider=new NativeIntegerSlider(c.x,c.y,c.width,c.height,min,max,value,
                n->Component.literal(prefix+n),change).sourceForge();
        slider.active=c.enabled;
        return slider;
    }
    private NativeDialogWidgets(){}
}
