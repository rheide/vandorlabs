package com.vandorlabs.client;

import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.DialogButtonSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraftforge.fml.client.config.GuiSlider;
import java.util.function.IntConsumer;

/** Bind resolved controls to Forge widgets without laying them out again. */
public final class ForgeDialogWidgets {
    private static final ResourceLocation ART = new ResourceLocation(DialogButtonSkin.TEXTURE);
    private static final class Button extends GuiButton {
        Button(DialogControl c) { super(c.id,c.x,c.y,c.width,c.height,c.label); }
        @Override public void drawButton(Minecraft mc,int mouseX,int mouseY,float partial) {
            if (!visible) return;
            hovered = mouseX >= x && mouseX < x+width && mouseY >= y && mouseY < y+height;
            mc.getTextureManager().bindTexture(ART);
            GlStateManager.color(1,1,1,1);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770,771,1,0);
            DialogButtonSkin.draw((dx,dy,w,h,u,v,sw,sh) ->
                    drawScaledCustomSizeModalRect(dx,dy,u,v,sw,sh,w,h,200,60),
                    x,y,width,height,enabled,hovered);
            drawCenteredString(mc.fontRenderer,displayString,x+width/2,y+(height-8)/2,
                    DialogButtonSkin.textColor(enabled,hovered));
        }
    }
    public static GuiButton button(DialogControl c) {
        GuiButton b=c.tab?new DialogTabButton(c.id,c.x,c.y,c.width,c.height,c.label)
                :c.kind==DialogControl.Kind.ACTIVATION?new RedstoneActivationButton(c.id,c.x,c.y,c.width,0):new Button(c);
        b.height=c.height;
        b.displayString=c.label;
        b.enabled=c.enabled;
        return b;
    }
    public static GuiTextField field(DialogControl c,FontRenderer font,int maxLength) {
        GuiTextField field=new GuiTextField(c.id,font,c.x,c.y,c.width,c.height);
        field.setMaxStringLength(maxLength);field.setText(c.label);field.setEnabled(c.enabled);
        return field;
    }
    public static GuiSlider slider(DialogControl c,int min,int max,int value,String prefix,IntConsumer change) {
        GuiSlider s=new GuiSlider(c.id,c.x,c.y,c.width,c.height,prefix,"",min,max,value,false,true,
                slider->{int next=slider.getValueInt();slider.setValue(next);change.accept(next);});
        s.enabled=c.enabled;
        return s;
    }
    private ForgeDialogWidgets(){}
}
