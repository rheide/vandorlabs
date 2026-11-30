package com.vandorlabs.client;

import com.vandorlabs.tiles.*;
import com.vandorlabs.container.ContainerRedstoneChannel;
import com.vandorlabs.network.*;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.DialogPage;
import com.vandorlabs.ui.WaypointDialog;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.item.*;
import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.client.config.GuiSlider;
import java.io.IOException;

public final class GuiAutopilot extends GuiContainer {
    private final TileEntityAutopilot tile;
    private final boolean waypoint;
    private GuiTextField channels,delay;
    private String markerId;private int markerMeta;
    private int trigger,stop,depart,hoverHeight;
    private String delayDraft;
    private DialogPage waypointPage;
    private boolean auto,direct;
    private InventorySamplePicker routePicker;private int page;private boolean closeAfterSubmit=true;
    public GuiAutopilot(TileEntityAutopilot tile){super(new ContainerRedstoneChannel(tile));this.tile=tile;markerId=tile.marker;markerMeta=tile.markerMeta;waypoint=tile instanceof TileEntityWaypoint;trigger=tile.trigger;xSize=WaypointDialog.WIDTH;ySize=waypoint?WaypointDialog.HEIGHT:238;if(waypoint){TileEntityWaypoint w=(TileEntityWaypoint)tile;stop=w.stopMode;depart=w.departMode;auto=w.autoDepart;direct=w.directSignal;hoverHeight=w.hoverHeight;delayDraft=Integer.toString(w.delay);}}
    public void initGui(){if(delay!=null)delayDraft=delay.getText();ySize=Math.min(waypoint?WaypointDialog.HEIGHT:238,super.height-12);super.initGui();buttonList.clear();routePicker=null;String channelDraft=channels==null?ChannelFields.text(tile.getRedstoneChannels()):channels.getText();channels=new GuiTextField(1,fontRenderer,guiLeft+14,guiTop+68,xSize-28,18);ChannelFields.configure(channels);channels.setText(channelDraft);channels.setVisible(page==1&&!waypoint);channels.setFocused(false);
        if(waypoint){bindWaypoint();return;}
        int tabWidth=(xSize-32)/2;
        buttonList.add(new DialogTabButton(100,guiLeft+14,guiTop+32,tabWidth,20,"General"));
        buttonList.add(new DialogTabButton(101,guiLeft+18+tabWidth,guiTop+32,tabWidth,20,"Redstone"));
        for(GuiButton button:buttonList)button.enabled=button.id!=100+page;
        GuiButton activation=new RedstoneActivationButton(0,guiLeft+14,guiTop+96,xSize-28,trigger);
        activation.visible=page==1;
        buttonList.add(activation);
        if(!waypoint&&page==0)routePicker=InventorySamplePicker.hotbar(guiLeft+(xSize-162)/2,guiTop+112,GuiAutopilot::routeBlock,stack->{Block block=((ItemBlock)stack.getItem()).getBlock();markerId=block.getRegistryName().toString();markerMeta=stack.getMetadata();closeAfterSubmit=false;submit();closeAfterSubmit=true;});
        buttonList.add(new net.minecraftforge.fml.client.config.GuiButtonExt(1,guiLeft+14,guiTop+ySize-32,xSize-28,20,"Done"));org.lwjgl.input.Keyboard.enableRepeatEvents(true);
    }
    private void bindWaypoint(){
        delay=null;
        waypointPage=WaypointDialog.page(guiLeft,guiTop,ySize,page==1,true,auto,direct,stop,depart,hoverHeight,true,delayDraft,"");
        for(DialogControl control:waypointPage.controls()){
            switch(control.kind){
                case FIELD:delay=ForgeDialogWidgets.field(control,fontRenderer,32);break;
                case SLIDER:
                    buttonList.add(new GuiSlider(control.id,control.x,control.y,control.width,control.height,
                            "Hover height: "," blocks",0,16,hoverHeight,false,true,slider->{
                        hoverHeight=slider.getValueInt();
                        slider.setValue(hoverHeight);
                    }));
                    break;
                case BUTTON:
                case TAB:buttonList.add(ForgeDialogWidgets.button(control));break;
                default:break;
            }
        }
        org.lwjgl.input.Keyboard.enableRepeatEvents(true);
    }
    protected void actionPerformed(GuiButton b){switch(b.id){case 100:case 101:page=b.id-100;initGui();return;case 90:closeAfterSubmit=false;submit();closeAfterSubmit=true;return;case 0:trigger=GuiOptionCycle.next(trigger,3);((RedstoneActivationButton)b).setMode(trigger);break;case 1:submit();break;case 3:auto=!auto;b.displayString=WaypointDialog.automaticLabel(auto);break;case 4:direct=!direct;b.displayString=WaypointDialog.directLabel(direct);break;case 5:stop=GuiOptionCycle.next(stop,3);b.displayString=WaypointDialog.stopLabel(stop);break;case 6:depart=GuiOptionCycle.next(depart,1,2);b.displayString=WaypointDialog.departLabel(depart);break;default:break;}}
    private static boolean routeBlock(ItemStack stack){return !stack.isEmpty()&&stack.getItem() instanceof ItemBlock&&((ItemBlock)stack.getItem()).getBlock()!=net.minecraft.init.Blocks.AIR&&stack.getMetadata()>=0&&stack.getMetadata()<=15;}
    private ItemStack markerStack(){Block block=Block.getBlockFromName(markerId);if(block==null||block==net.minecraft.init.Blocks.AIR)return ItemStack.EMPTY;return new ItemStack(block,1,markerMeta);}
    private void submit(){ChannelList list=ChannelFields.parse(channels);if(list==null)return;NBTTagCompound n=new NBTTagCompound();com.vandorlabs.redstone.ChannelData.write(n,list);
        try{if(waypoint){int ticks=Integer.parseInt(delay==null?delayDraft:delay.getText());if(ticks<0||ticks>72000)return;n.setInteger("WaypointDelay",ticks);n.setBoolean("WaypointAuto",auto);n.setBoolean("WaypointDirect",direct);n.setInteger("WaypointStop",stop);n.setInteger("WaypointDepart",depart);n.setInteger("WaypointHeight",hoverHeight);}
            else{int value=markerMeta;if(value<0||value>15||Block.getBlockFromName(markerId)==null)return;n.setInteger("AutopilotTrigger",trigger);n.setString("RouteMarker",markerId);n.setInteger("RouteMarkerMeta",value);}
        }catch(IllegalArgumentException invalid){return;}
        PacketHandler.INSTANCE.sendToServer(new MessageAutopilot(tile.getPos(),n));if(closeAfterSubmit)mc.player.closeScreen();
    }
    protected void keyTyped(char c,int key)throws IOException{if(key==org.lwjgl.input.Keyboard.KEY_RETURN){submit();return;}boolean used=page==1&&!waypoint&&channels.textboxKeyTyped(c,key);if(waypoint&&page==0)used|=delay.textboxKeyTyped(c,key);if(!used)super.keyTyped(c,key);}
    protected void mouseClicked(int x,int y,int button)throws IOException{if(page==0&&routePicker!=null&&routePicker.click(x,y,button))return;if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,0,3,4,5,6))return;super.mouseClicked(x,y,button);if(page==1&&!waypoint)channels.mouseClicked(x,y,button);if(waypoint&&page==0)delay.mouseClicked(x,y,button);}
    public void onGuiClosed(){super.onGuiClosed();org.lwjgl.input.Keyboard.enableRepeatEvents(false);}
    protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xEE171B23);DialogHeader.logo(guiLeft,guiTop,xSize);}
    protected void drawGuiContainerForegroundLayer(int x,int y){
        fontRenderer.drawString(waypoint?"Waypoint":"Autonavigation",14,12,0xFFFFFF);
        if(waypoint){
            for(DialogControl control:waypointPage.controls())if(control.kind==DialogControl.Kind.LABEL)
                fontRenderer.drawString(control.label,control.x-guiLeft,control.y-guiTop,0xDDDDDD);
        }else if(page==1)fontRenderer.drawString("Receive channels",14,54,0xDDDDDD);
        else {
            fontRenderer.drawString("Route marker block",14,64,0xDDDDDD);
            fontRenderer.drawString("A pulse runs until the next waypoint.",14,156,0xAAAAAA);
        }
    }
    public void drawScreen(int x,int y,float partial){drawDefaultBackground();super.drawScreen(x,y,partial);DialogOverlay.prepare();channels.drawTextBox();if(page==0&&routePicker!=null)routePicker.draw(x,y);if(delay!=null)delay.drawTextBox();else if(!waypoint&&page==0){ItemStack stack=markerStack();net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();itemRender.renderItemAndEffectIntoGUI(stack,guiLeft+14,guiTop+80);net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();DialogOverlay.prepare();fontRenderer.drawString(fontRenderer.trimStringToWidth(stack.isEmpty()?markerId:stack.getDisplayName(),240),guiLeft+38,guiTop+80,0xFFFFFF);fontRenderer.drawString(fontRenderer.trimStringToWidth(markerId+" : "+markerMeta,240),guiLeft+38,guiTop+91,0xAAAAAA);}}
}
