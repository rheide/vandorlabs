package com.vandorlabs.neoforge.client;

import com.vandorlabs.ui.RedstoneActivation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Source boxed activation selector. */
public final class NativeActivationButton extends Button {
    public NativeActivationButton(int x,int y,int width,int height,Component title,OnPress action) {
        super(x,y,width,height,title,action,DEFAULT_NARRATION);
    }

    @Override protected void renderWidget(GuiGraphics graphics,int mouseX,int mouseY,float partial) {
        int x=getX(),y=getY(),right=x+getWidth(),bottom=y+getHeight();
        int border=RedstoneActivation.border(active,isHovered());
        graphics.fill(x,y,right,bottom,RedstoneActivation.body(active,isHovered()));
        graphics.fill(x,y,right,y+1,border);
        graphics.fill(x,bottom-1,right,bottom,border);
        graphics.fill(x,y,x+1,bottom,border);
        graphics.fill(right-1,y,right,bottom,border);
        graphics.drawCenteredString(Minecraft.getInstance().font,getMessage(),x+getWidth()/2,
                y+(getHeight()-8)/2,RedstoneActivation.text(active));
    }
}
