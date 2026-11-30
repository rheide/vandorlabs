package com.vandorlabs.client;

import com.vandorlabs.container.ContainerProgrammableGlass;
import com.vandorlabs.navigation.NavigationMap;
import com.vandorlabs.ui.GlassDialog;
import com.vandorlabs.network.MessageProgrammableGlass;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.tiles.TileEntityProgrammableGlass;
import net.minecraft.client.gui.GuiButton;
import java.io.IOException;

/** Glass finishes use the same scrollable thumbnail picker as programmable walls. */
public final class GuiProgrammableGlass extends GuiMaterialPicker {
    private final TileEntityProgrammableGlass tile;
    private GlassDialog.State state;
    private final GlassNavigationSettingsPane navigation;
    private boolean navigationPage;
    private HousingTextureList textures;private FrameAppearancePane framePane;
    public GuiProgrammableGlass(TileEntityProgrammableGlass tile) {
        super(new ContainerProgrammableGlass(tile));this.tile=tile;
        navigation=new GlassNavigationSettingsPane(tile.getPos());
        state=new GlassDialog.State(tile.getShade(),tile.getTint(),tile.getMaterial(),tile.getTextureLayout(),tile.isJoin(),tile.isFramed(),tile.isStretch());
        readCorner();
    }
    @Override protected HousingTextureList materialPicker(){return navigationPage?null:state.framePage()&&framePane!=null?framePane.picker():textures;}
    @Override public void initGui() {
        ProgrammableDialogLayout layout=new ProgrammableDialogLayout(width,height);
        xSize=layout.width;ySize=layout.height;super.initGui();buttonList.clear();com.vandorlabs.ui.ProgrammableDialogLayout shared=layout.shared();
        boolean supportsDisplay=com.vandorlabs.blocks.GlassVehicleDisplayHit.flatSupported(tile.getWorld().getBlockState(tile.getPos()));
        if(supportsDisplay&&tile.getVehicleDisplay()==NavigationMap.SURFACE){
            navigation.tabs(layout,buttonList,GlassDialog.FIRST_PAGE,GlassDialog.FIRST_PAGE+1,
                    navigationPage?GlassNavigationSettingsPane.TAB:GlassDialog.FIRST_PAGE+state.page);
            if(navigationPage){
                navigation.open(layout,fontRenderer,tile.getNavigationChannels());
                addControl(GlassDialog.done(shared,"Done"));
                return;
            }
        }else{
            navigationPage=false;
            for(GlassDialog.Control control:GlassDialog.tabs(shared,state))addControl(control);
        }
        navigation.close();
        textures=HousingTextureList.forGlassMaterials(state.size,shared.listX,GlassDialog.listY(shared),GlassDialog.listWidth(shared),state.shade,state.material)
                .visibleRows(GlassDialog.listRows(shared)).keepView(textures);
        if(supportsDisplay){
            // Vehicle Status panels are drawn over the pane; choosing a glass finish again removes the panel.
            if(tile.showsVehicleDisplay())textures.setSelected(tile.getVehicleDisplay());
            textures.vehicle(this::chooseDisplay).navigation(()->chooseDisplay(NavigationMap.SURFACE));
        }
        if(!state.framePage()){
            for(GlassDialog.Control control:GlassDialog.body(shared,state))addControl(control);
            if(diagonalCorner()){
                // Size and slope, as on diagonal glass; TextureJoinPane spaces the column below.
                buttonList.add(new GuiButton(CORNER_SIZE,shared.controlsX,shared.top+126,154,20,com.vandorlabs.render.DiagonalCornerRules.sizeLabel(cornerSize)));
                buttonList.add(new GuiButton(CORNER_SLOPE,shared.controlsX,shared.top+150,154,20,slopeLabel()));
            }
            if(GlassPlaybackPane.available(state.material))GlassPlaybackPane.init(layout,tile.glassPlayback,buttonList,130);
        }else{if(framePane==null)framePane=new FrameAppearancePane(this,tile,()->{state=state.withFramed(!tile.isFramed());send();},()->tile.isFramed());framePane.initGlassFace(state.page-1,54,buttonList);}
        addControl(GlassDialog.done(shared,"Done"));
        if(!state.framePage())TextureJoinPane.install(buttonList,tile,shared.controlsX,shared.top+54,154,shared.doneY);
    }
    static final int CORNER_SIZE=270,CORNER_SLOPE=271;
    private int cornerSize;private boolean cornerInverted,cornerFar;
    private boolean diagonalCorner(){
        net.minecraft.block.state.IBlockState placed=tile.getWorld().getBlockState(tile.getPos());
        return placed.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableCornerGlass&&((com.vandorlabs.blocks.BlockProgrammableCornerGlass)placed.getBlock()).sloped();
    }
    private void readCorner(){
        if(!diagonalCorner())return;
        net.minecraft.block.state.IBlockState placed=tile.getWorld().getBlockState(tile.getPos());
        int meta=placed.getBlock().getMetaFromState(placed);cornerSize=tile.getCornerMode();cornerInverted=(meta&4)!=0;cornerFar=(meta&8)!=0;
    }
    private String slopeLabel(){return com.vandorlabs.render.DiagonalCornerRules.slopeLabel(cornerSize,cornerInverted,cornerFar);}
    private boolean cornerAction(GuiButton button){
        if(button.id!=CORNER_SIZE&&button.id!=CORNER_SLOPE)return false;
        if(button.id==CORNER_SIZE)cornerSize=com.vandorlabs.render.DiagonalCornerRules.nextSize(cornerSize,GuiOptionCycle.direction());
        else{int meta=com.vandorlabs.render.DiagonalCornerRules.toggleSlope((cornerInverted?4:0)|(cornerFar?8:0),cornerSize);cornerInverted=(meta&4)!=0;cornerFar=(meta&8)!=0;}
        PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageCornerGlassGeometry(tile.getPos(),cornerSize,cornerInverted,cornerFar));
        initGui();return true;
    }
    private void addControl(GlassDialog.Control control){GuiButton button=control.tab?new DialogTabButton(control.id,control.x,control.y,control.width,control.height,control.label):new GuiButton(control.id,control.x,control.y,control.width,control.height,control.label);button.enabled=control.enabled;button.visible=control.visible;buttonList.add(button);}
    void chooseDisplay(int choice){
        tile.setVehicleDisplay(choice);
        PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageGlassVehicleDisplay(tile.getPos(),choice));initGui();
    }
    void choose(int choice){if(tile.showsVehicleDisplay()){tile.setVehicleDisplay(com.vandorlabs.screen.GlassVehicleDisplay.NONE);PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageGlassVehicleDisplay(tile.getPos(),com.vandorlabs.screen.GlassVehicleDisplay.NONE));}
        if(textures!=null&&textures.selected()!=choice)textures.setSelected(choice);state=state.choose(choice,HousingTextureList.CANOPY_GLASS_BASE);send();initGui();}
    private void send(){tile.configure(state.size,state.shade,state.material,state.layout,state.join,state.tint,state.framed,-1,1);PacketHandler.INSTANCE.sendToServer(new MessageProgrammableGlass(tile.getPos(),state.size,state.shade,state.join).withAppearance(state.tint,state.framed).withMaterial(state.material).withTextureLayout(state.layout).withPlayback(tile.glassPlayback.mode(),tile.glassPlayback.speed()));}
    @Override protected void actionPerformed(GuiButton button) {
        if(button.id==GlassNavigationSettingsPane.TAB){navigationPage=true;initGui();return;}
        if(navigationPage&&GlassDialog.isPage(button.id)){
            navigationPage=false;state=state.action(button.id,GuiOptionCycle.direction());initGui();return;
        }
        if(navigationPage&&button.id==GlassDialog.DONE){mc.player.closeScreen();return;}
        if(cornerAction(button))return;
        if(TextureJoinPane.action(button,tile)){state=new GlassDialog.State(tile.getShade(),tile.getTint(),tile.getMaterial(),tile.getTextureLayout(),tile.isJoin(),tile.isFramed(),tile.isStretch());initGui();return;}
        if(GlassPlaybackPane.action(button,tile.glassPlayback)){send();initGui();return;}
        if(state.framePage()&&framePane.action(button))return;
        if(GlassDialog.isPage(button.id)){state=state.action(button.id,GuiOptionCycle.direction());initGui();return;}

        if(button.id==2){mc.player.closeScreen();return;}
        state=state.action(button.id,GuiOptionCycle.direction());
        send();initGui();
    }
    @Override protected void mouseClicked(int x,int y,int button)throws IOException {
        if(navigationPage){if(!navigation.click(x,y,button))super.mouseClicked(x,y,button);return;}
        if(state.framePage()){if(!framePane.click(x,y,button))super.mouseClicked(x,y,button);return;}
        if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,new int[]{0,3,4,5,6,240,241,CORNER_SIZE,CORNER_SLOPE}))return;
        if(textures.click(x,y,button)){if(textures.picked())choose(textures.selected());return;}
        super.mouseClicked(x,y,button);
    }

    @Override protected void keyTyped(char ch,int key)throws IOException{
        if(!navigationPage||!navigation.key(ch,key))super.keyTyped(ch,key);
    }
    @Override public void updateScreen(){super.updateScreen();if(navigationPage)navigation.update();}
    @Override public void onGuiClosed(){navigation.close();super.onGuiClosed();}

    @Override protected void drawGuiContainerBackgroundLayer(float partial,int x,int y){}
    @Override public void drawScreen(int x,int y,float partial){
        drawDefaultBackground();drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xFF101012);
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+24,0xFF202028);
        fontRenderer.drawString(GlassDialog.TITLE,guiLeft+8,guiTop+8,0xFFFFFFFF);
        if(navigationPage)navigation.draw(fontRenderer);else if(state.framePage())framePane.draw(x,y);else textures.draw(fontRenderer,x,y);DialogHeader.logo(guiLeft,guiTop,xSize);super.drawScreen(x,y,partial);
    }
    @Override public boolean doesGuiPauseGame(){return false;}
}
