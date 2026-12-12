package com.vandorlabs.client;

import com.vandorlabs.animation.VisualClock;
import com.vandorlabs.container.ContainerSynthesisTower;
import com.vandorlabs.network.*;
import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.DialogPage;
import com.vandorlabs.ui.SynthesisDialog;
import net.minecraft.client.renderer.*;
import net.minecraft.entity.player.InventoryPlayer;
import java.io.IOException;

/** Production selection, full textured design preview and ordinary furnace-style slots. */
public final class GuiSynthesisTower extends GuiContainer {
    private final ContainerSynthesisTower container;
    private final VisualClock clock=new VisualClock();
    private int page,activation,recipeScroll;
    private boolean draggingRecipes;
    private java.util.List<String> recipes(){return container.tile.builderRecipes();}
    private int rows(){return layout.visibleRows();}
    private void clampScroll(){recipeScroll=Math.max(0,Math.min(recipeScroll,Math.max(0,recipes().size()-rows())));}
    private int displayedMode=-1;private boolean digitize(){return container.tile.synthesis()&&container.values[6]==1;}
    private com.vandorlabs.ui.SynthesisDialog.Layout layout=new com.vandorlabs.ui.SynthesisDialog.Layout(false);
    private int machineY(){return layout.machineY;}
    private int inventoryY(){return layout.inventoryY;}
    private int hotbarY(){return layout.hotbarY;}
    int previewTop(){return guiTop+layout.previewTop;}
    int previewBottom(){return guiTop+layout.previewBottom;}
    int previewLeft(){return guiLeft+layout.previewLeft;}
    int dialogLeft(){return guiLeft;}
    int dialogTop(){return guiTop;}
    boolean controlsFit(){
        if(guiLeft<0||guiTop<0||guiLeft+xSize>width||guiTop+ySize>height)return false;
        for(net.minecraft.inventory.Slot slot:inventorySlots.inventorySlots)if(slot.xPos>-1000&&(slot.xPos<0||slot.xPos+16>xSize||slot.yPos<0||slot.yPos+16>ySize))return false;
        return activationButton.y+activationButton.height<=guiTop+inventoryY()-10;
    }
    private GuiButton productionTab,redstoneTab,modeButton,activationButton;
    private GuiTextField receive,circuitName;
    private GuiButton designTab;
    private String originalName;
    private void saveName(){
        if(page==2&&!originalName.equals(circuitName.getText())){
            originalName=circuitName.getText();
            PacketHandler.INSTANCE.sendToServer(new MessageSynthesisTower(inventorySlots.windowId,container.tile.getPos(),originalName));
        }
    }
    private DialogPage signalsPage;
    private ChannelList channels;
    public GuiSynthesisTower(InventoryPlayer inventory,TileEntityConstructor tile){super(new ContainerSynthesisTower(inventory,tile));container=(ContainerSynthesisTower)inventorySlots;xSize=420;ySize=306;activation=tile.synthesisActivation();channels=tile.getRedstoneChannels();}
    @Override public void initGui(){
        layout=SynthesisDialog.layout(width,height);xSize=layout.width;ySize=layout.height;super.initGui();
        draggingRecipes=false;buttonList.clear();org.lwjgl.input.Keyboard.enableRepeatEvents(true);
        boolean tower=container.tile.synthesis();
        DialogPage production=SynthesisDialog.controls(layout,guiLeft,guiTop,false,tower,digitize(),activation,"");
        signalsPage=SynthesisDialog.controls(layout,guiLeft,guiTop,true,tower,digitize(),activation,ChannelFields.text(channels));
        productionTab=ForgeDialogWidgets.button(production.control(SynthesisDialog.PRODUCTION));
        redstoneTab=ForgeDialogWidgets.button(production.control(SynthesisDialog.REDSTONE));
        activationButton=ForgeDialogWidgets.button(signalsPage.control(SynthesisDialog.ACTIVATION));
        receive=ForgeDialogWidgets.field(signalsPage.control(SynthesisDialog.RECEIVE),fontRenderer,ChannelList.MAX_TEXT_LENGTH);
        ChannelFields.configure(receive);
        buttonList.add(productionTab);
        buttonList.add(redstoneTab);
        buttonList.add(activationButton);
        modeButton=tower?ForgeDialogWidgets.button(production.control(SynthesisDialog.MODE)):null;
        if(modeButton!=null)buttonList.add(modeButton);
        if(container.tile.circuitBuilder()){
            int span=(xSize-22)/3;
            productionTab.width=redstoneTab.width=span-2;
            redstoneTab.x=guiLeft+12+span*2;
            designTab=new DialogTabButton(SynthesisDialog.DESIGN,guiLeft+12+span,guiTop+32,span-2,20,"Design");
            buttonList.add(designTab);
            circuitName=new GuiTextField(1,fontRenderer,guiLeft+14,guiTop+73,xSize-28,18);
            circuitName.setMaxStringLength(com.vandorlabs.circuit.CircuitDesign.NAME_LIMIT);
            DialogPage ports=SynthesisDialog.circuitPorts(layout,guiLeft,guiTop);
            for(DialogControl control:ports.controls())buttonList.add(ForgeDialogWidgets.button(control));
            DialogPage chip=SynthesisDialog.circuitChip(layout,guiLeft,guiTop);
            buttonList.add(ForgeDialogWidgets.button(chip.control(SynthesisDialog.READ_CIRCUIT)));
            buttonList.add(ForgeDialogWidgets.button(chip.control(SynthesisDialog.WRITE_CIRCUIT)));
        }
        updatePage();
    }
    private void updatePage(){
        for(GuiButton button:buttonList)if(button.id==90||button.id==91)button.visible=page==0;
        refreshPorts();
        displayedMode=container.values[6];
        for(int i=0;i<inventorySlots.inventorySlots.size();i++){
            net.minecraft.inventory.Slot slot=inventorySlots.inventorySlots.get(i);
            boolean hidden=page!=0||digitize()&&i==1;
            slot.xPos=hidden?-10000:layout.slotX(container.layoutSlot(i),digitize());
            slot.yPos=hidden?-10000:layout.slotY(container.layoutSlot(i));
        }
        productionTab.enabled=page!=0;
        redstoneTab.enabled=page!=1;
        if(designTab!=null){
            designTab.enabled=page!=2;
            circuitName.setFocused(false);
            originalName=container.tile.circuitBoard.name();
            circuitName.setText(originalName);
        }
        activationButton.visible=page==1;
        receive.setVisible(page==1);
        if(page==0)receive.setFocused(false);
        if(modeButton!=null){
            modeButton.visible=page==0;
            modeButton.displayString=SynthesisDialog.modeLabel(digitize());
        }
    }
    private static final String[] PORT_SIDES={"Top","Right","Bottom","Left"};
    private void refreshPorts(){
        for(GuiButton button:buttonList){
            int side=button.id-SynthesisDialog.FIRST_PORT;
            if(side<0||side>=4)continue;
            com.vandorlabs.circuit.CircuitDesign.Port mode=container.tile.circuitBoard.port(side);
            button.displayString=PORT_SIDES[side]+" - "+mode.label;
            button.packedFGColour=mode.color;
            button.visible=page==2;
            button.enabled=!container.tile.processing();
        }
    }
    private boolean saveRedstone(){
        ChannelList parsed=ChannelFields.parse(receive);if(parsed==null)return false;
        channels=parsed;PacketHandler.INSTANCE.sendToServer(new MessageSynthesisRedstone(inventorySlots.windowId,container.tile.getPos(),activation,channels));return true;
    }
    @Override protected void actionPerformed(GuiButton button){
        if(button.id>=92 && button.id<96){mc.playerController.sendEnchantPacket(inventorySlots.windowId,button.id+(GuiOptionCycle.direction()<0?4:0));return;}
        if(button.id==90||button.id==91){mc.playerController.sendEnchantPacket(inventorySlots.windowId,button.id);return;}
        if(button.id==SynthesisDialog.PRODUCTION||button.id==SynthesisDialog.REDSTONE||button.id==SynthesisDialog.DESIGN){
            saveName();
            if(page==1&&!saveRedstone())return;
            page=button.id==SynthesisDialog.PRODUCTION?0:button.id==SynthesisDialog.DESIGN?2:1;
            updatePage();
        }else if(button.id==SynthesisDialog.MODE)mc.playerController.sendEnchantPacket(inventorySlots.windowId,digitize()?0:1);
        else if(button.id==SynthesisDialog.ACTIVATION){
            activation=GuiOptionCycle.next(activation,3);
            activationButton.displayString=SynthesisDialog.activationLabel(activation);
            saveRedstone();
        }
    }
    @Override protected void keyTyped(char c,int key)throws IOException{if(page==2&&!container.tile.processing()){
            if(key==1)saveName();
            if(key==28){saveName();circuitName.setFocused(false);return;}
            if(circuitName.textboxKeyTyped(c,key))return;
        }
        if(page==1&&receive.textboxKeyTyped(c,key)){saveRedstone();return;}super.keyTyped(c,key);}
    @Override public void onGuiClosed(){saveName();if(page==1&&receive!=null)saveRedstone();org.lwjgl.input.Keyboard.enableRepeatEvents(false);super.onGuiClosed();}
    @Override public void updateScreen(){super.updateScreen();refreshPorts();if(displayedMode!=container.values[6])updatePage();if(receive!=null)receive.updateCursorCounter();if(page==2)circuitName.updateCursorCounter();}
    @Override public void drawScreen(int x,int y,float partial){
        drawDefaultBackground();super.drawScreen(x,y,partial);
        if(page==2){
            GlStateManager.disableLighting();GlStateManager.disableDepth();
            circuitName.setEnabled(!container.tile.processing());circuitName.drawTextBox();
            GlStateManager.enableDepth();
        }
        if(page==1){GlStateManager.disableLighting();GlStateManager.disableDepth();receive.drawTextBox();GlStateManager.enableDepth();}
        if(page==0&&isPointInRegion(layout.slotX(0,digitize()),layout.slotY(0),16,16,x,y))drawHoveringText(digitize()?"One supported block to digitize":com.vandorlabs.ui.SynthesisDialog.inputTooltip(container.tile.builderMachine()),x,y);
        else if(page==0&&isPointInRegion(layout.slotX(3,digitize()),layout.slotY(3),16,16,x,y))drawHoveringText(container.tile.circuitBuilder()?"Insert a blank Data Chip or Circuit Design Chip":com.vandorlabs.ui.SynthesisDialog.CATALOG_CHIP_TOOLTIP,x,y);
        else if(page==0&&!container.tile.circuitBuilder()&&isPointInRegion(layout.rfX,layout.rfY,layout.rfWidth,layout.rfHeight,x,y))
            drawHoveringText(SynthesisDialog.rfTooltip(container.values[2],container.values[3]),x,y);
        else if(page==0&&isPointInRegion(layout.previewLeft,layout.previewTop-12,layout.previewRight-layout.previewLeft,10,x,y)&&fontRenderer.getStringWidth(selectedLabel())>layout.previewRight-layout.previewLeft)drawHoveringText(selectedLabel(),x,y);
        else renderHoveredToolTip(x,y);
    }
    private String selectedLabel(){return com.vandorlabs.client.constructors.BuilderRecipePreview.label(container.tile.builderRecipe(container.values[0]),container.tile.getStackInSlot(0));}
    @Override protected void drawGuiContainerBackgroundLayer(float partial,int mouseX,int mouseY){
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,com.vandorlabs.ui.SynthesisDialog.STYLE.body);DialogHeader.logo(guiLeft,guiTop,xSize);
        if(page==0)drawRect(guiLeft+12,guiTop+52,guiLeft+xSize-12,guiTop+layout.machineY+20,0xFF17212C);
        if(page==0){
        drawRect(guiLeft+layout.listLeft,guiTop+layout.listTop,guiLeft+layout.listRight,guiTop+layout.listBottom,0xFF0D1118);
        clampScroll();int selected=container.values[0];java.util.List<String> recipes=recipes();
        for(int i=0;i<Math.min(rows(),recipes.size()-recipeScroll);i++){
            String blueprint=recipes.get(recipeScroll+i);
            int y=guiTop+layout.listTop+i*layout.rowHeight;
            if(container.tile.builderRecipeIndex(blueprint)==selected)drawRect(guiLeft+layout.listLeft+2,y,guiLeft+layout.listRight-8,y+layout.rowHeight-1,0xFF345166);
            fontRenderer.drawString(fontRenderer.trimStringToWidth(com.vandorlabs.client.constructors.BuilderRecipePreview.label(blueprint,container.tile.getStackInSlot(0)),layout.listRight-layout.listLeft-20),guiLeft+layout.listLeft+6,y+(layout.rowHeight-8)/2,container.tile.builderRecipeIndex(blueprint)==selected?0xFFFFFF:0xB6C2CD);
        }
        drawRect(guiLeft+layout.previewLeft,previewTop(),guiLeft+layout.previewRight,previewBottom(),0xFF0D1118);
        if(recipes.size()>rows()){int track=layout.listBottom-layout.listTop,thumb=Math.max(12,track*rows()/recipes.size()),offset=(track-thumb)*recipeScroll/(recipes.size()-rows());drawRect(guiLeft+layout.listRight-6,guiTop+layout.listTop,guiLeft+layout.listRight,guiTop+layout.listBottom,0xFF24323E);drawRect(guiLeft+layout.listRight-6,guiTop+layout.listTop+offset,guiLeft+layout.listRight,guiTop+layout.listTop+offset+thumb,0xFF809AA8);}
        String blueprint=container.tile.builderRecipe(selected);
        GlStateManager.pushMatrix();
        try{
            GlStateManager.translate(guiLeft+(layout.previewLeft+layout.previewRight)/2,guiTop+(layout.previewTop+12+layout.previewBottom)/2,90);
            double previewScale=Math.min(layout.previewRight-layout.previewLeft,layout.previewBottom-layout.previewTop-12)*.8/com.vandorlabs.client.constructors.BuilderRecipePreview.extent(blueprint,container.tile.getStackInSlot(0));GlStateManager.scale(previewScale,-previewScale,previewScale);GlStateManager.rotate(17,1,0,0);
            if(container.tile.circuitBuilder()){
                GlStateManager.rotate(55,1,0,0);GlStateManager.translate(-.5,0,-.5);
                com.vandorlabs.circuit.CircuitRenderer.renderPreview(container.tile.circuitBoard);
            }else com.vandorlabs.client.constructors.BuilderRecipePreview.render(blueprint,container.tile.getStackInSlot(0),(float)(clock.sample(System.nanoTime(),mc.isGamePaused())*1.5));
        }finally{GlStateManager.popMatrix();GlStateManager.color(1,1,1,1);RenderHelper.enableGUIStandardItemLighting();}
        }
        if(page==0){for(int i=0;i<container.machineSlots();i++)if(!(digitize()&&i==1))slot(layout.slotX(container.layoutSlot(i),digitize()),layout.slotY(container.layoutSlot(i)));
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)slot(layout.inventoryX+col*18,inventoryY()+row*18);
        for(int col=0;col<9;col++)slot(layout.inventoryX+col*18,hotbarY());
        if(!container.tile.circuitBuilder()){
        drawRect(guiLeft+layout.rfX-1,guiTop+layout.rfY-1,guiLeft+layout.rfX+layout.rfWidth+1,guiTop+layout.rfY+layout.rfHeight+1,0xFF67727E);
        drawRect(guiLeft+layout.rfX,guiTop+layout.rfY,guiLeft+layout.rfX+layout.rfWidth,guiTop+layout.rfY+layout.rfHeight,0xFF0B1017);
        int stored=container.values[2],capacity=container.values[3];
        int fill=capacity==0?0:(int)((long)Math.min(stored,capacity)*layout.rfWidth/capacity);
        if(fill>0)drawRect(guiLeft+layout.rfX,guiTop+layout.rfY,guiLeft+layout.rfX+fill,guiTop+layout.rfY+layout.rfHeight,0xFF55CBA4);
        }
        drawRect(guiLeft+layout.progressX(),guiTop+machineY()+4,guiLeft+layout.progressX()+layout.progressWidth(),guiTop+machineY()+12,0xFF303947);
        int progress=Math.max(0,Math.min(200,container.values[1]));
        drawRect(guiLeft+layout.progressX(),guiTop+machineY()+4,guiLeft+layout.progressX()+layout.progressWidth()*progress/200,guiTop+machineY()+12,0xFF55CBA4);}
    }
    private void slot(int x,int y){drawRect(guiLeft+x-1,guiTop+y-1,guiLeft+x+17,guiTop+y+17,0xFF67727E);drawRect(guiLeft+x,guiTop+y,guiLeft+x+16,guiTop+y+16,0xFF0B1017);}
    @Override protected void drawGuiContainerForegroundLayer(int mouseX,int mouseY){
        fontRenderer.drawString(container.tile.circuitBuilder()?"Circuit Builder":container.tile.builderMachine().equals("assembly_press")?"Assembly Press":container.tile.builderMachine().equals("enclosed_gantry")?"Enclosed Gantry":"Synthesis Tower",12,10,0xFFFFFF);
        if(page==0){
            String cost=String.format(java.util.Locale.ROOT,digitize()?"Scan: %,d RF":"Cost: %,d RF",container.values[7]);
            fontRenderer.drawString(cost,layout.previewLeft+4,layout.previewTop+3,0xA9E6D4);
            fontRenderer.drawString("Designs",layout.listLeft,layout.listHeadingY(),0xD4DFE9);fontRenderer.drawString(fontRenderer.trimStringToWidth(selectedLabel(),layout.previewRight-layout.previewLeft),layout.previewLeft,layout.previewTop-12,0xD4DFE9);}
        if(page==2){
            fontRenderer.drawString("Circuit name",12,60,0xDAE8F0);
            fontRenderer.drawString("Redstone contacts",12,111,0xDAE8F0);
            fontRenderer.drawString("Right-click to cycle backwards.",12,179,0xA7B3C0);
            fontRenderer.drawString("Test inputs with the buttons beside the grid.",12,195,0xA7B3C0);
        }
        if(page==1)for(DialogControl control:signalsPage.controls())if(control.kind==DialogControl.Kind.LABEL)
            fontRenderer.drawString(control.label,control.x-guiLeft,control.y-guiTop,control.id==SynthesisDialog.RECEIVE_LABEL?0xDAE8F0:0xA7B3C0);
        if(page==0){fontRenderer.drawString(digitize()?"Input":com.vandorlabs.ui.SynthesisDialog.inputLabel(container.tile.builderMachine()),layout.slotX(0,digitize())-6,machineY()-12,0xC3CFDB);if(!digitize())fontRenderer.drawString("Output",layout.machineX(1)-4,machineY()-12,0xC3CFDB);
        fontRenderer.drawString("Chip",layout.slotX(3,digitize())-4,machineY()-12,0xC3CFDB);
        if(container.tile.circuitBuilder()){
            boolean powered=container.values[4]!=0;
            fontRenderer.drawString(powered?"Powered":"Unpowered",layout.rfX+4,layout.rfY+4,powered?0x75E6AC:0xB7BAC0);
        }else fontRenderer.drawString("RF",layout.rfX+4,layout.rfY+4,0xE4EDF4);
        fontRenderer.drawString(">",layout.progressX()+layout.progressWidth()/2-2,machineY()+4,0xD4DFE9);
        fontRenderer.drawString("Inventory",layout.inventoryX,inventoryY()-10,0xD4DFE9);}
    }
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{
        if(page==0&&GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,SynthesisDialog.MODE))return;
        if(page==2){
            circuitName.mouseClicked(x,y,button);
            if(!circuitName.isFocused())saveName();
            if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,92,93,94,95))return;
        }
        if(page==1){receive.mouseClicked(x,y,button);if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,SynthesisDialog.ACTIVATION))return;}
        if(page==0&&button==0&&recipes().size()>rows()&&x>=guiLeft+layout.listRight-6&&x<guiLeft+layout.listRight&&y>=guiTop+layout.listTop&&y<guiTop+layout.listBottom){draggingRecipes=true;scrollAt(y);return;}
        if(page==0&&container.tile.circuitBuilder()&&y>=guiTop+layout.listBottom-40){super.mouseClicked(x,y,button);return;}
        if(page==0&&(button==0||button==1)&&x>=guiLeft+layout.listLeft&&x<guiLeft+layout.listRight-6&&y>=guiTop+layout.listTop&&y<guiTop+layout.listTop+rows()*layout.rowHeight){
            int choice=(y-guiTop-layout.listTop)/layout.rowHeight+recipeScroll;
            if(choice<recipes().size())PacketHandler.INSTANCE.sendToServer(new MessageSynthesisTower(inventorySlots.windowId,container.tile.getPos(),container.tile.builderRecipeIndex(recipes().get(choice))));return;
        }
        super.mouseClicked(x,y,button);
    }
    private void scrollAt(int y){int range=Math.max(0,recipes().size()-rows());int track=layout.listBottom-layout.listTop,thumb=Math.max(12,track*rows()/Math.max(1,recipes().size()));recipeScroll=(int)Math.round((y-guiTop-layout.listTop-thumb/2D)*range/Math.max(1,track-thumb));clampScroll();}
    @Override protected void mouseClickMove(int x,int y,int button,long elapsed){if(draggingRecipes)scrollAt(y);else super.mouseClickMove(x,y,button,elapsed);}
    @Override protected void mouseReleased(int x,int y,int button){draggingRecipes=false;super.mouseReleased(x,y,button);}
    @Override public void handleMouseInput()throws IOException{super.handleMouseInput();int wheel=org.lwjgl.input.Mouse.getEventDWheel();int mouseX=org.lwjgl.input.Mouse.getEventX()*width/mc.displayWidth,mouseY=height-org.lwjgl.input.Mouse.getEventY()*height/mc.displayHeight-1;if(page==0&&wheel!=0&&mouseX>=guiLeft+layout.listLeft&&mouseX<guiLeft+layout.listRight&&mouseY>=guiTop+layout.listTop&&mouseY<guiTop+layout.listBottom){recipeScroll+=wheel>0?-1:1;clampScroll();}}

}
