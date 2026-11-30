package com.vandorlabs.client;

import com.vandorlabs.container.ContainerAnimatedScreenSelector;
import com.vandorlabs.navigation.NavigationMap;
import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.network.MessageSyncScreenSelector;
import com.vandorlabs.network.MessageProgrammableWallShade;
import com.vandorlabs.network.MessageProgrammableSlabSides;
import com.vandorlabs.network.MessageProgrammableDiagonalWidth;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.blocks.BlockProgrammableWall;
import com.vandorlabs.blocks.BlockProgrammableSlab;
import com.vandorlabs.tiles.ScreenHousingTextures;
import com.vandorlabs.persistence.FrameSettings;
import com.vandorlabs.persistence.PanelGlassSettings;
import com.vandorlabs.persistence.WallSettings;
import com.vandorlabs.ui.DiagonalGlassDialog;
import com.vandorlabs.ui.DiagonalWallDialog;
import com.vandorlabs.ui.DialogControl;
import com.vandorlabs.ui.PlainWallDialog;
import com.vandorlabs.ui.PortholeDialog;
import com.vandorlabs.ui.ProgrammableBlockDialog;
import com.vandorlabs.ui.SlabStairDialog;
import com.vandorlabs.ui.WallAppearanceDialog;
import com.vandorlabs.ui.WallVariantDialog;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Scrollable finish picker shared by programmable walls and the full block. */
public class GuiProgrammableWall extends GuiMaterialPicker {
    private int rows = 8;
    private boolean redstonePage,framePage;private int frameFace;private FrameAppearancePane framePane;
    private HousingTextureList textureList;
    private GlassNavigationSettingsPane navigation;
    private boolean navigationPage;
    private static final String[] SHADES = {"Clear", "Cyan", "Dark Grey"};
    private final TileEntityAnimatedScreenSelector tile;
    private final boolean porthole;
    private final boolean slab;
    private final boolean diagonal;
    private final boolean diagonalGlass;
    private int selected;
    private int faceTarget = -1;
    private boolean supportsFaces() {
        net.minecraft.block.Block block = tile.getBlockType();
        return block == com.vandorlabs.blocks.ModBlocks.PROGRAMMABLE_STORAGE
                || block == com.vandorlabs.blocks.ModBlocks.PROGRAMMABLE_BLOCK || slab;
    }
    private boolean glassSurface(){return diagonalGlass || porthole && faceTarget==-3;}
    private int selectedTexture() {
        if(faceTarget==-3)return tile.getGlassMaterial()<0?HousingTextureList.CANOPY_GLASS_BASE+tile.getGlassShade():tile.getGlassMaterial();
        return faceTarget == -2 ? (tile.getSideTexture()>=0?tile.getSideTexture():porthole?26:tile.getHousingTexture())
                : faceTarget < 0 ? tile.getHousingTexture()
                : tile.getFaceTextures().texture(faceTarget, tile.getHousingTexture());
    }
    private void sendFaces(com.vandorlabs.tiles.FaceTextures faces) {
        tile.setFaceTextures(faces);
        PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageFaceTextures(tile.getPos(), faces));
    }
    private int shade;
    private int shape;
    private boolean join;
    private int textureLayout;
    private int listX;
    private int listY;

    public GuiProgrammableWall(InventoryPlayer inventory,
            TileEntityAnimatedScreenSelector tile) {
        super(new ContainerAnimatedScreenSelector(inventory, tile));
        this.tile = tile;
        diagonalGlass=tile.getBlockType() instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass;
        porthole = tile.getWorld().getBlockState(tile.getPos()).getBlock()
                instanceof BlockProgrammableWall
                && ((BlockProgrammableWall) tile.getWorld().getBlockState(tile.getPos())
                .getBlock()).isPortholeShape();
        slab = tile.getWorld().getBlockState(tile.getPos()).getBlock()
                instanceof BlockProgrammableSlab || tile.getBlockType() instanceof com.vandorlabs.blocks.BlockProgrammableStairs;
        diagonal = tile.getWorld().getBlockState(tile.getPos()).getBlock()
                instanceof BlockProgrammableWall
                && ((BlockProgrammableWall) tile.getWorld().getBlockState(tile.getPos())
                .getBlock()).isDiagonalShape();
        selected = diagonalGlass?tile.getGlassShade():tile.getHousingTexture();
        shade = tile.getGlassShade();
        shape = tile.getPortholeShape();
        join = tile.isJoinPortholes();
        textureLayout = tile.getMainTextureLayout();
        xSize = 340;
        ySize = porthole ? 272 : slab || diagonal ? 216 : 190;
    }

    @Override protected HousingTextureList materialPicker(){return navigationPage?null:framePage&&framePane!=null?framePane.picker():redstonePage?null:textureList;}
    @Override public void initGui() { initWallLayout(); }

    private void initWallLayout() {
        ProgrammableDialogLayout layout=new ProgrammableDialogLayout(width,height);
        xSize=layout.width;ySize=layout.height;
        super.initGui();
        if(cubeDialog()){initCubeLayout();return;}
        buttonList.clear();
        com.vandorlabs.ui.ProgrammableDialogLayout panel=layout.shared();
        if(slab){
            initSlab(panel);
            return;
        }
        int page=framePage?(porthole||diagonalGlass?210+frameFace:PlainWallDialog.EXTERIOR)
                :porthole&&faceTarget==-3?PortholeDialog.GLASS:PortholeDialog.MAIN;
        if(diagonalGlass&&tile.getGlassVehicleDisplay()==NavigationMap.SURFACE){
            if(navigation==null)navigation=new GlassNavigationSettingsPane(tile.getPos());
            navigation.tabs(layout,buttonList,DiagonalGlassDialog.GLASS,DiagonalGlassDialog.FRONT,
                    navigationPage?GlassNavigationSettingsPane.TAB:page);
            if(navigationPage){
                navigation.open(layout,fontRenderer,tile.getRedstoneChannels());
                buttonList.add(ForgeDialogWidgets.button(WallVariantDialog.done(panel,I18n.format("gui.done"))));
                return;
            }
        }else{
            navigationPage=false;
        }
        if(navigation!=null)navigation.close();

        List<DialogControl> controls=new ArrayList<>();
        if(porthole||diagonalGlass){
            PanelGlassSettings glass=panelGlassState();
            if(buttonList.isEmpty())controls.addAll(diagonalGlass?DiagonalGlassDialog.tabs(panel,page):PortholeDialog.tabs(panel,page));
            if(diagonalGlass){
                if(framePage)controls.add(DiagonalGlassDialog.frame(panel,glass.framed));
                else for(DialogControl control:DiagonalGlassDialog.body(panel,diagonalGeometry(),glass))
                    if(DiagonalGlassDialog.visible(control.id))controls.add(control);
            }else{
                if(diagonal){
                    DiagonalWallDialog.Geometry geometry=diagonalGeometry();
                    controls.addAll(PortholeDialog.body(panel,page,textureLayout,geometry.walls,glass,true,geometry.facing,geometry.inverted));
                }else controls.addAll(PortholeDialog.body(panel,page,textureLayout,wallSettings(),glass));
            }
            if(!framePage&&glassSurface()&&GlassPlaybackPane.available(glass.material))
                controls.addAll(PortholeDialog.playbackControls(panel,glass,diagonal,tile.glassPlayback.mode(),
                        tile.glassPlayback.speed(),key->I18n.format("gui.vandorlabs.selector."+key)));
            controls.add(WallVariantDialog.done(panel,I18n.format("gui.done")));
            listY=PortholeDialog.listY(panel);
            rows=PortholeDialog.listRows(panel,framePage,diagonalGlass,false);
            initWallPane(panel,controls,PortholeDialog.listWidth(panel,framePage,diagonalGlass));
            return;
        }

        PlainWallDialog.State wall=wallState();
        if(diagonal){
            DiagonalWallDialog.Geometry geometry=diagonalGeometry();
            controls.addAll(DiagonalWallDialog.controls(panel,new DiagonalWallDialog.State(wall,geometry.facing,geometry.inverted),
                    I18n.format("gui.done")));
        }else controls.addAll(PlainWallDialog.controls(panel,wall,I18n.format("gui.done")));
        if(diagonalCornerWall()&&!framePage)controls.addAll(WallVariantDialog.corner(panel,cornerSize(),cornerMeta()));
        listY=PlainWallDialog.listY(panel);
        rows=PlainWallDialog.listRows(panel,wall);
        initWallPane(panel,controls,PlainWallDialog.listWidth(panel,wall));
    }

    private void initSlab(com.vandorlabs.ui.ProgrammableDialogLayout panel){
        SlabStairDialog.State state=slabState();
        boolean stair=tile.getBlockType() instanceof com.vandorlabs.blocks.BlockProgrammableStairs;
        for(DialogControl control:SlabStairDialog.controls(panel,state,stair,I18n.format("gui.done"))){
            if(control.id!=SlabStairDialog.TREAD){
                buttonList.add(ForgeDialogWidgets.button(control));
                continue;
            }
            net.minecraftforge.fml.client.config.GuiSlider slider=new net.minecraftforge.fml.client.config.GuiSlider(
                    control.id,control.x,control.y,control.width,control.height,"Step size: "," px",0,3,
                    SlabStairDialog.treadIndex(state.tread),false,true,dragged->{
                        tile.setStairGeometry(SlabStairDialog.treadForIndex(dragged.getValueInt()),tile.stairRoll());
                        dragged.displayString=SlabStairDialog.treadLabel(tile.stairTread());
                        sendStairs();
                    });
            slider.displayString=control.label;
            slider.enabled=control.enabled;
            buttonList.add(slider);
        }
        listX=panel.listX;listY=SlabStairDialog.listY(panel);rows=SlabStairDialog.listRows(panel);
        textureList=new HousingTextureList(listX,listY,panel.listWidth,selected).visibleRows(rows).custom(this::choose);
    }

    private void initWallPane(com.vandorlabs.ui.ProgrammableDialogLayout panel,List<DialogControl> controls,int listWidth){
        if(!framePage&&!redstonePage)controls=WallVariantDialog.textureJoin(panel,controls,tile.textureJoin());
        for(DialogControl control:controls)if(!redstonePage||control.tab||control.id==ProgrammableBlockDialog.DONE)
            buttonList.add(ForgeDialogWidgets.button(control));
        if(redstonePage)return;
        listX=panel.listX;
        if(framePage){
            if(framePane==null)framePane=new FrameAppearancePane(this,tile);
            int face=diagonalGlass?frameFace:porthole&&frameFace==2?2:1;
            framePane.initWallFace(face,listX,listY,listWidth,rows,buttonList);
            return;
        }
        if(glassSurface()){
            textureList=HousingTextureList.forCanopy(listX,listY,listWidth,tile.getGlassShade(),tile.getGlassMaterial())
                    .visibleRows(rows).keepView(textureList);
            if(diagonalGlass){
                if(tile.showsGlassVehicleDisplay())textureList.setSelected(tile.getGlassVehicleDisplay());
                textureList.vehicle(this::chooseDisplay).navigation(()->chooseDisplay(NavigationMap.SURFACE));
            }
        }else textureList=new HousingTextureList(listX,listY,listWidth,selected).visibleRows(rows).custom(this::choose);
    }

    private SlabStairDialog.State slabState(){
        return new SlabStairDialog.State(cubeState(),tile.getSideTexture(),tile.stairTread(),tile.stairRoll());
    }

    private WallSettings wallSettings(){
        return new WallSettings(tile.isDiagonalFullWidth(),tile.isDiagonalHalfHeight(),tile.getDiagonalFill(),
                tile.getDiagonalJoin(),join,shape);
    }

    private PlainWallDialog.State wallState(){
        com.vandorlabs.tiles.FrameAppearance frame=tile.frameAppearance;
        FrameSettings settings=new FrameSettings(frame.front,frame.interior,frame.exterior,frame.artworkVersion,
                frame.splitTop,frame.splitBottom,frame.tile,frame.displayFit,frame.split,frame.bare);
        PlainWallDialog.State wall=new PlainWallDialog.State(slabState(),wallSettings(),settings,0);
        return framePage?wall.action(PlainWallDialog.EXTERIOR,1):wall;
    }

    private DiagonalWallDialog.Geometry diagonalGeometry(){
        net.minecraft.block.state.IBlockState state=tile.getWorld().getBlockState(tile.getPos());
        return new DiagonalWallDialog.Geometry(wallSettings(),state.getValue(BlockProgrammableWall.FACING).getIndex(),
                state.getValue(BlockProgrammableWall.INVERTED));
    }

    private boolean cubeDialog(){return tile.getBlockType()==com.vandorlabs.blocks.ModBlocks.PROGRAMMABLE_BLOCK;}
    private com.vandorlabs.ui.ProgrammableBlockDialog.State cubeState(){return new com.vandorlabs.ui.ProgrammableBlockDialog.State(tile.getHousingTexture(),textureLayout,tile.getFaceTextures().enabled,tile.getFaceTextures().choices(),faceTarget);}
    private void initCubeLayout(){
        com.vandorlabs.ui.ProgrammableDialogLayout layout=new com.vandorlabs.ui.ProgrammableDialogLayout(width,height);
        com.vandorlabs.ui.ProgrammableBlockDialog.State state=cubeState();
        buttonList.clear();
        for(com.vandorlabs.ui.ProgrammableBlockDialog.Control c:com.vandorlabs.ui.ProgrammableBlockDialog.controls(layout,state,I18n.format("gui.done"))){
            GuiButton button=c.tab?new DialogTabButton(c.id,c.x,c.y,c.width,c.height,c.label):new GuiButton(c.id,c.x,c.y,c.width,c.height,c.label);
            button.enabled=c.enabled;buttonList.add(button);
        }
        TextureJoinPane.install(buttonList,tile,layout.controlsX,layout.top+54,154,layout.doneY);
        listX=layout.listX;listY=com.vandorlabs.ui.ProgrammableBlockDialog.listY(layout,state);rows=com.vandorlabs.ui.ProgrammableBlockDialog.listRows(layout,state);
        textureList=new HousingTextureList(listX,listY,layout.listWidth,selected).visibleRows(rows).custom(this::choose);
    }
    private boolean cubeAction(GuiButton button){
        int id=button.id;
        if(id==195){initGui();return true;}
        if(id==100){mc.player.closeScreen();return true;}
        if(id!=103&&id!=106&&id!=108&&id!=120&&(id<121||id>126))return false;
        com.vandorlabs.ui.ProgrammableBlockDialog.State before=cubeState(),next=before.action(id,GuiOptionCycle.direction());
        if(id==103){textureLayout=next.layout;tile.setMainTextureLayout(textureLayout);button.displayString="Texture: "+com.vandorlabs.render.TextureLayoutMode.label(textureLayout);PacketHandler.INSTANCE.sendToServer(new MessageProgrammableSlabSides(tile.getPos(),textureLayout));return true;}
        if(id==106||id==108&&before.target>=0)sendFaces(new com.vandorlabs.tiles.FaceTextures(next.facesEnabled,next.faces()));
        faceTarget=next.target;selected=next.selectedTexture();initGui();return true;
    }

    private void sendStairs(){PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageStairGeometry(tile.getPos(),tile.stairTread(),tile.stairRoll()));}
    private String shadeLabel() { return "Glass: " + SHADES[shade]; }
    private String joinLabel() { return WallAppearanceDialog.portholeJoinLabel(join); }
    private String shapeLabel() { return WallAppearanceDialog.shapeLabel(shape); }
    private String slabSidesLabel() { return "Texture: " + com.vandorlabs.render.TextureLayoutMode.label(textureLayout); }
    /** Compact glass controls, isolated so the actual legacy presentation can be frozen. */
    private void sendGlassDisplay(int choice){
        tile.setGlassVehicleDisplay(choice);
        PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageGlassVehicleDisplay(tile.getPos(),choice));
    }
    private void chooseDisplay(int choice){sendGlassDisplay(choice);initGui();}
    private PanelGlassSettings panelGlassState(){
        return new PanelGlassSettings(tile.getGlassShade(),tile.getGlassMaterial(),tile.getGlassTextureLayout(),
                tile.getGlassTextureLayout()!=1,tile.getGlassTint(),tile.isGlassFramed(),tile.isGlassTextureJoin());
    }

    private void sendPortholeSettings() {
        PacketHandler.INSTANCE.sendToServer(new MessageProgrammableWallShade(
                tile.getPos(), shade, join, shape).withAppearance(tile.getGlassTint(),tile.isGlassFramed()).withMaterial(tile.getGlassMaterial()).withLayout(tile.getGlassTextureLayout(),tile.isGlassTextureJoin()).withPlayback(tile.glassPlayback.mode(),tile.glassPlayback.speed()));
    }

    static int scrollForDrag(int mouseY, int trackTop, int trackHeight,
            int thumbHeight, int maximum, int dragOffset) {
        return com.vandorlabs.ui.DialogInput.scrollForDrag(mouseY,trackTop,trackHeight,thumbHeight,maximum,dragOffset);
    }

    void choose(int choice) {
        if(diagonalGlass&&GlassVehicleDisplay.shown(choice))return; // chooseDisplay handles panel rows.
        if(diagonalGlass&&glassSurface()&&tile.showsGlassVehicleDisplay())sendGlassDisplay(com.vandorlabs.screen.GlassVehicleDisplay.NONE);
        selected = choice;
        if(cubeDialog()){
            com.vandorlabs.ui.ProgrammableBlockDialog.State before=cubeState(),next=before.choose(choice);
            if(before.facesEnabled&&before.target>=0){sendFaces(new com.vandorlabs.tiles.FaceTextures(next.facesEnabled,next.faces()));initGui();return;}
        }
        if(glassSurface() && textureList!=null && textureList.selected()!=choice)textureList.setSelected(choice);
        if(glassSurface()){if(choice>=HousingTextureList.CANOPY_GLASS_BASE && choice<HousingTextureList.CANOPY_GLASS_BASE+com.vandorlabs.tiles.GlassTextures.IDS.length){shade=choice-HousingTextureList.CANOPY_GLASS_BASE;tile.setGlassShade(shade);tile.setGlassMaterial(-1);}else tile.setGlassMaterial(choice);sendPortholeSettings();initGui();return;}
        if(faceTarget==-2) {
            if(porthole){tile.frameAppearance.interior=choice;com.vandorlabs.tiles.GlassMaterials.changed();PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageFrameAppearance(tile,tile.frameAppearance));initGui();return;}
            tile.setSideTexture(choice);
            PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageSideTexture(tile.getPos(),choice));
            initGui();return;
        }
        if (supportsFaces() && tile.getFaceTextures().enabled && faceTarget >= 0) {
            int[] choices = tile.getFaceTextures().choices();
            choices[faceTarget] = choice;
            sendFaces(new com.vandorlabs.tiles.FaceTextures(true, choices));
            initGui();
            return;
        }
        tile.setHousingTexture(choice);
        PacketHandler.INSTANCE.sendToServer(new MessageSyncScreenSelector(tile.getPos(),
                tile.getSelectedScreen(), tile.isRedstoneEnabled(), tile.getDisplayMode(),
                tile.isFramed(), tile.getAnimationSpeedIndex(), tile.getInputPanel(),
                tile.getSecondaryInputPanel(), tile.isSmallInput(),
                tile.getRedstoneChannel(), choice).withChannels(tile.getRedstoneChannels()));
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button)
            throws IOException {
        if(navigationPage){if(!navigation.click(mouseX,mouseY,button))super.mouseClicked(mouseX,mouseY,button);return;}
        if(GuiOptionCycle.rightClick(mc,buttonList,mouseX,mouseY,button,this::actionPerformed,101,102,103,104,105,106,109,110,111,112,113,114,115,116,131,240,241,CORNER_SIZE,CORNER_SLOPE,DiagonalGlassDialog.FRAME))return;
        if(framePage){if(framePane.click(mouseX,mouseY,button))return;super.mouseClicked(mouseX,mouseY,button);return;}if(redstonePage){super.mouseClicked(mouseX,mouseY,button);return;}
        int before=textureList.selected();
        if(textureList.click(mouseX,mouseY,button)){if(before!=textureList.selected())choose(textureList.selected());return;}
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override protected void keyTyped(char ch,int key)throws IOException{
        if(!navigationPage||!navigation.key(ch,key))super.keyTyped(ch,key);
    }
    @Override public void updateScreen(){super.updateScreen();if(navigationPage)navigation.update();}
    @Override public void onGuiClosed(){if(navigation!=null)navigation.close();super.onGuiClosed();}

    static final int CORNER_SIZE=WallVariantDialog.CORNER_SIZE,CORNER_SLOPE=WallVariantDialog.CORNER_SLOPE;
    private boolean diagonalCornerWall(){
        net.minecraft.block.Block block=tile.getWorld().getBlockState(tile.getPos()).getBlock();
        return block instanceof com.vandorlabs.blocks.BlockProgrammableCornerWall&&((com.vandorlabs.blocks.BlockProgrammableCornerWall)block).sloped();
    }
    private int cornerSize(){return com.vandorlabs.persistence.WallSettings.geometry(tile.isDiagonalHalfHeight(),tile.isDiagonalFullWidth());}
    private int cornerMeta(){net.minecraft.block.state.IBlockState state=tile.getWorld().getBlockState(tile.getPos());return state.getBlock().getMetaFromState(state);}
    /** Size cycles; Slope flips the lean, or for wide corners the half. The bevel keeps its turn. */
    private void cornerAction(int id){
        int size=cornerSize(),meta=cornerMeta();
        if(id==CORNER_SIZE)size=com.vandorlabs.render.DiagonalCornerRules.nextSize(size,GuiOptionCycle.direction());
        else meta=com.vandorlabs.render.DiagonalCornerRules.toggleSlope(meta,size);
        com.vandorlabs.network.PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageCornerGlassGeometry(tile.getPos(),size,(meta&4)!=0,(meta&8)!=0));
        // Show the edit now; the server's block update confirms it.
        tile.setDiagonalGeometry(size,tile.getDiagonalFill());
        initGui();
    }
    @Override protected void actionPerformed(GuiButton button) {
        if(button.id==GlassNavigationSettingsPane.TAB){navigationPage=true;initGui();return;}
        if(navigationPage){
            if(button.id==100){mc.player.closeScreen();return;}
            navigationPage=false;
        }
        if(button.id==CORNER_SIZE||button.id==CORNER_SLOPE){cornerAction(button.id);return;}
        if(diagonalGlass&&framePage&&button.id==DiagonalGlassDialog.FRAME){
            tile.setGlassAppearance(tile.getGlassTint(),!tile.isGlassFramed());
            sendPortholeSettings();initGui();return;
        }
        if(TextureJoinPane.action(button,tile)){join=tile.isJoinPortholes();initGui();return;}
        if(cubeDialog()&&cubeAction(button))return;
        if(GlassPlaybackPane.action(button,tile.glassPlayback)){sendPortholeSettings();initGui();return;}
        if(framePage&&framePane!=null&&framePane.action(button))return;if(button.id==213){framePage=false;redstonePage=false;faceTarget=-3;selected=selectedTexture();textureList=null;initGui();return;}if(button.id>=210&&button.id<=212){if(porthole&&button.id==210)return;frameFace=button.id-210;redstonePage=false;framePage=true;initGui();return;}if(button.id==195||button.id==196||button.id==197){if(porthole&&button.id==195){faceTarget=-1;selected=selectedTexture();textureList=null;}redstonePage=button.id==196;framePage=button.id==197;initGui();return;}if(button.id==198){return;}



        if(button.id==131){tile.setStairGeometry(tile.stairTread(),SlabStairDialog.toggleRoll(tile.stairRoll()));sendStairs();initGui();return;}
        if(button.id==129){faceTarget=-3;selected=selectedTexture();textureList=null;initGui();return;}
        if(diagonalGlass&&button.id>=113&&button.id<=116){com.vandorlabs.persistence.PanelGlassSettings next=com.vandorlabs.ui.DiagonalGlassDialog.action(panelGlassState(),button.id,GuiOptionCycle.direction());if(button.id==113||button.id==114)tile.setGlassAppearance(next.tint,next.framed);else{tile.setGlassLayout(next.stretch,next.textureJoin);tile.setGlassTextureLayout(next.textureLayout());}sendPortholeSettings();initGui();return;}
        if(glassSurface() && (button.id==115 || button.id==116)){
            int mode=button.id==115?GuiOptionCycle.next(tile.getGlassTextureLayout(),3):tile.getGlassTextureLayout();tile.setGlassLayout(mode!=1,button.id==116?!tile.isGlassTextureJoin():tile.isGlassTextureJoin());tile.setGlassTextureLayout(mode);sendPortholeSettings();initGui();return;
        }
        if(glassSurface() && (button.id==113 || button.id==114)) {
            tile.setGlassAppearance(button.id==113?GuiOptionCycle.next(tile.getGlassTint(),com.vandorlabs.tiles.GlassTextures.TINT_COUNT):tile.getGlassTint(),
                    button.id==114?!tile.isGlassFramed():tile.isGlassFramed());
            sendPortholeSettings();initGui();
        }
        if(button.id==112){tile.setDiagonalJoin(WallAppearanceDialog.nextJoin(tile.getDiagonalJoin(),GuiOptionCycle.direction()));
            int mode=tile.isDiagonalHalfHeight()?2:tile.isDiagonalFullWidth()?1:0;
            PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageDiagonalGeometry(tile.getPos(),mode,tile.getDiagonalFill()).withJoin(tile.getDiagonalJoin()));initGui();}

        if (button.id == 111 && diagonal) {
            net.minecraft.block.state.IBlockState next = com.vandorlabs.blocks.DiagonalPanelGeometry.reverseSlope(
                    tile.getWorld().getBlockState(tile.getPos()), tile.isDiagonalHalfHeight());
            tile.getWorld().setBlockState(tile.getPos(), next, 3);
            int mode = tile.isDiagonalHalfHeight() ? 2 : tile.isDiagonalFullWidth() ? 1 : 0;
            tile.setDiagonalGeometry(mode, tile.getDiagonalFill());
            PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageDiagonalGeometry(
                    tile.getPos(), mode, tile.getDiagonalFill(), next.getBlock().getMetaFromState(next)));
            initGui();
        }
        if (button.id == 106) {
            sendFaces(new com.vandorlabs.tiles.FaceTextures(!tile.getFaceTextures().enabled,
                    tile.getFaceTextures().choices()));
            faceTarget = -1;
            selected = selectedTexture();
            initGui();
        }
        if (button.id == 120 || (button.id >= 121 && button.id <= 126 && supportsFaces() && tile.getFaceTextures().enabled)) {
            faceTarget = button.id - 121;
            selected = selectedTexture();
            initGui();
        }
        if(button.id==127 || button.id==128) {
            faceTarget=-2;
            if(button.id==128){tile.setSideTexture(-1);PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageSideTexture(tile.getPos(),-1));}
            selected=selectedTexture();initGui();
        }
        if (button.id == 108 && faceTarget >= 0) {
            int[] choices = tile.getFaceTextures().choices();
            choices[faceTarget] = -1;
            sendFaces(new com.vandorlabs.tiles.FaceTextures(true, choices));
            selected = selectedTexture();
            initGui();
        }
        if (button.id == 100) mc.player.closeScreen();
        if (button.id == 101) {
            shade = GuiOptionCycle.next(shade,SHADES.length);
            tile.setGlassShade(shade);
            button.displayString = shadeLabel();
            sendPortholeSettings();
        }
        if (button.id == 102) {
            join = !join;
            tile.setJoinPortholes(join);
            button.displayString = joinLabel();
            sendPortholeSettings();
        }
        if (button.id == 103) {
            textureLayout = GuiOptionCycle.next(textureLayout,3);
            tile.setMainTextureLayout(textureLayout);
            button.displayString = slabSidesLabel();
            PacketHandler.INSTANCE.sendToServer(new MessageProgrammableSlabSides(
                    tile.getPos(), textureLayout));
        }
        if (button.id == 104) {
            shape = WallAppearanceDialog.nextShape(shape,GuiOptionCycle.direction());
            tile.setPortholeShape(shape);
            button.displayString = shapeLabel();
            sendPortholeSettings();
        }
        if (button.id == 105 || button.id == 109 || button.id == 110) {
            int mode=tile.isDiagonalHalfHeight()?2:tile.isDiagonalFullWidth()?1:0;
            int fill=tile.getDiagonalFill();
            if (button.id==105) mode=WallAppearanceDialog.nextSize(mode,GuiOptionCycle.direction());
            if (button.id==109) fill^=1;
            if (button.id==110) fill^=2;
            tile.setDiagonalGeometry(mode,fill);
            PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageDiagonalGeometry(tile.getPos(),mode,fill));
            initGui();
        }
    }

    @Override protected void drawGuiContainerBackgroundLayer(float partialTicks,
            int mouseX, int mouseY) { }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, WallVariantDialog.SHELL.body);
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + WallVariantDialog.SHELL.headerHeight, WallVariantDialog.SHELL.header);
        fontRenderer.drawString(fontRenderer.trimStringToWidth(tile.getBlockType().getLocalizedName(),xSize-64),
                guiLeft + WallVariantDialog.SHELL.titleX, guiTop + WallVariantDialog.SHELL.titleY, 0xFFFFFFFF);
        if(navigationPage)navigation.draw(fontRenderer);
        else if(framePage)framePane.draw(mouseX,mouseY);else if(!redstonePage)textureList.draw(fontRenderer,mouseX,mouseY);
        DialogHeader.logo(guiLeft,guiTop,xSize,WallVariantDialog.SHELL.logoHeaderHeight);super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override public boolean doesGuiPauseGame() { return false; }
}
