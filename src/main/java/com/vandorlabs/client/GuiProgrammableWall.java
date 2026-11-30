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
import com.vandorlabs.blocks.BlockProgrammableBlock;
import com.vandorlabs.blocks.BlockProgrammableSlab;
import com.vandorlabs.tiles.ScreenHousingTextures;
import com.vandorlabs.ui.SlabStairDialog;
import com.vandorlabs.ui.WallAppearanceDialog;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;

import java.io.IOException;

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
    private final boolean fullBlock;
    private final boolean slab;
    private final boolean diagonal;
    private final boolean diagonalGlass;
    private int selected;
    private int faceTarget = -1;
    private static final String[] FACE_NAMES = {"Down", "Up", "Front", "Back", "Left", "Right"};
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
    private boolean fullWidth;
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
        fullBlock = tile.getWorld().getBlockState(tile.getPos()).getBlock()
                instanceof BlockProgrammableBlock
                || slab;
        selected = diagonalGlass?tile.getGlassShade():tile.getHousingTexture();
        shade = tile.getGlassShade();
        shape = tile.getPortholeShape();
        join = tile.isJoinPortholes();
        textureLayout = tile.getMainTextureLayout();
        fullWidth = tile.isDiagonalFullWidth();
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
        buttonList.clear();boolean hasFrame=tile.getBlockType() instanceof BlockProgrammableWall;
        boolean separate=porthole||diagonalGlass;if(porthole&&frameFace==0)frameFace=1;
        if(diagonalGlass&&tile.getGlassVehicleDisplay()==NavigationMap.SURFACE){
            if(navigation==null)navigation=new GlassNavigationSettingsPane(tile.getPos());
            navigation.tabs(layout,buttonList,195,210,navigationPage?GlassNavigationSettingsPane.TAB:framePage?210+frameFace:195);
            if(navigationPage){
                navigation.open(layout,fontRenderer,tile.getRedstoneChannels());
                buttonList.add(layout.done(100));
                return;
            }
        }else if(diagonalGlass){
            navigationPage=false;
            for(com.vandorlabs.ui.DialogControl c:com.vandorlabs.ui.DiagonalGlassDialog.tabs(layout.shared(),framePage?210+frameFace:195)){
                GuiButton tab=new DialogTabButton(c.id,c.x,c.y,c.width,c.height,c.label);
                tab.enabled=c.enabled;
                buttonList.add(tab);
            }
        }
        else if(separate){int count=4;buttonList.add(layout.fullTab(195,0,count,porthole?"Main":"Glass"));if(porthole)buttonList.add(layout.fullTab(213,1,count,"Glass"));String[] names={"Front","Interior","Exterior"};for(int i=porthole?1:0;i<3;i++)buttonList.add(layout.fullTab(210+i,i+1,count,names[i]));}
        else{buttonList.add(layout.fullTab(195,0,hasFrame?2:1,"Appearance"));if(hasFrame)buttonList.add(layout.fullTab(197,1,2,"Exterior"));}
        if(navigation!=null)navigation.close();
        for(GuiButton tab:buttonList)tab.enabled=tab.id!=(framePage?(separate?210+frameFace:197):redstonePage?196:porthole&&faceTarget==-3?213:195);
        if(framePage){if(framePane==null)framePane=diagonalGlass?new FrameAppearancePane(this,tile,()->{tile.setGlassAppearance(tile.getGlassTint(),!tile.isGlassFramed());sendPortholeSettings();},()->tile.isGlassFramed()):new FrameAppearancePane(this,tile);if(separate)framePane.initGlassFace(frameFace,54,buttonList);else framePane.init(54,buttonList);buttonList.add(layout.done(100));return;}
        if(redstonePage){buttonList.add(layout.done(100));return;}
        int controlsWidth=ProgrammableDialogLayout.CONTROLS_WIDTH, controlsX=layout.controlsX;
        boolean faceTabs=supportsFaces() && tile.getFaceTextures().enabled;
        listX=guiLeft+12; listY=guiTop+(faceTabs || slab?78:54);
        rows=Math.max(2,(ySize-(faceTabs || slab?108:84))/HousingTextureList.ROW_HEIGHT);
        textureList=porthole&&faceTarget==-2?HousingTextureList.forFrames(listX,listY,controlsX-listX-19,tile.frameAppearance.interior,8).visibleRows(rows).keepView(textureList):glassSurface()?HousingTextureList.forCanopy(listX,listY,controlsX-listX-19,tile.getGlassShade(),tile.getGlassMaterial()).visibleRows(rows).keepView(textureList)
                :new HousingTextureList(listX,listY,controlsX-listX-19,selected).visibleRows(rows).custom(this::choose);
        if(diagonalGlass&&glassSurface()&&!framePage&&textureList!=null){
            if(tile.showsGlassVehicleDisplay())textureList.setSelected(tile.getGlassVehicleDisplay());
            textureList.vehicle(this::chooseDisplay).navigation(()->chooseDisplay(NavigationMap.SURFACE));
        }
        if(faceTabs || slab) {
            int count=faceTabs?(slab?8:7):2;
            int span=faceTabs?xSize-24:controlsX-listX-19;
            int tabWidth=span/count;
            if(slab)for(com.vandorlabs.ui.DialogControl c:SlabStairDialog.tabs(listX,guiTop,span,faceTabs,faceTarget)){
                GuiButton tab=new DialogTabButton(c.id,c.x,c.y,c.width,c.height,c.label);tab.enabled=c.enabled;buttonList.add(tab);
            }
            else for(int i=0;i<count;i++) {
                boolean side=slab && i==1;
                int face=i-((slab || porthole)?2:1);
                boolean glass=porthole && i==1;
                int id=i==0?120:side?127:glass?129:121+face;
                String label=i==0?"Main":side?(porthole?"Frame":"Sides"):glass?"Glass":FACE_NAMES[face];
                GuiButton tab=new DialogTabButton(id,listX+i*tabWidth,guiTop+54,
                        i==count-1?span-i*tabWidth-2:tabWidth-2,18,label);
                tab.enabled=faceTarget!=(i==0?-1:side?-2:glass?-3:face);buttonList.add(tab);
            }
        }
        int y=guiTop+(faceTabs || slab?78:54);
        if (supportsFaces()) {
            buttonList.add(new GuiButton(106,controlsX,y,controlsWidth,20,
                    "Face overrides: "+(tile.getFaceTextures().enabled?"On":"Off")));y+=24;
            if (tile.getFaceTextures().enabled) {
                GuiButton inherit=new GuiButton(108,controlsX,y,controlsWidth,20,
                        faceTarget<0?"Select a face":tile.getFaceTextures().choice(faceTarget)<0?"Using main texture":"Use main texture");
                inherit.enabled=faceTarget>=0 && tile.getFaceTextures().choice(faceTarget)>=0;
                buttonList.add(inherit);y+=24;
            }
        }
        if(faceTarget==-2) {
            com.vandorlabs.ui.DialogControl c=SlabStairDialog.resetSides(controlsX,y,controlsWidth,tile.getSideTexture());
            GuiButton reset=new GuiButton(c.id,c.x,c.y,c.width,c.height,c.label);
            reset.enabled=c.enabled;buttonList.add(reset);y+=24;
        }
        if (!glassSurface() && (slab || fullBlock || tile.getBlockType() instanceof BlockProgrammableWall)) { buttonList.add(new GuiButton(103,controlsX,y,controlsWidth,20,slabSidesLabel())); y+=24; }
        if (porthole) {
            buttonList.add(new GuiButton(102,controlsX,y,controlsWidth,20,joinLabel())); y+=24;
            buttonList.add(new GuiButton(104,controlsX,y,controlsWidth,20,shapeLabel())); y+=24;
        }
        if(diagonalGlass){buttonList.addAll(diagonalGlassControls(layout));y=guiTop+com.vandorlabs.ui.PortholeDialog.playbackY(diagonalGlassState(),true);}else{
        if (diagonal) {
            buttonList.add(new GuiButton(105,controlsX,y,controlsWidth,20,diagonalWidthLabel())); y+=24;
            buttonList.add(new GuiButton(111,controlsX,y,controlsWidth,20,slopeLabel())); y+=24;
            if (!porthole) {
                GuiButton joinShape=new GuiButton(112,controlsX,y,controlsWidth,20,WallAppearanceDialog.joinLabel(tile.getDiagonalJoin()));
                joinShape.enabled=!tile.isDiagonalHalfHeight();buttonList.add(joinShape);y+=24;
                if(diagonalGlass){
                    buttonList.add(new GuiButton(109,controlsX,y,controlsWidth/2-1,20,"Inside: "+((tile.getDiagonalFill()&1)!=0?"On":"Off")));
                    buttonList.add(new GuiButton(110,controlsX+controlsWidth/2+1,y,controlsWidth/2-1,20,"Outside: "+((tile.getDiagonalFill()&2)!=0?"On":"Off")));
                }else{
                    buttonList.add(new GuiButton(109,controlsX,y,controlsWidth,20,"Fill inside: "+((tile.getDiagonalFill()&1)!=0?"On":"Off"))); y+=24;
                    buttonList.add(new GuiButton(110,controlsX,y,controlsWidth,20,"Fill outside: "+((tile.getDiagonalFill()&2)!=0?"On":"Off")));
                }
            }
        }
        if(diagonalCornerWall()){
            // Size and Slope, as on diagonal walls and Diagonal Corner Glass.
            buttonList.add(new GuiButton(CORNER_SIZE,controlsX,y,controlsWidth,20,com.vandorlabs.render.DiagonalCornerRules.sizeLabel(cornerSize()))); y+=24;
            int meta=cornerMeta();
            buttonList.add(new GuiButton(CORNER_SLOPE,controlsX,y,controlsWidth,20,com.vandorlabs.render.DiagonalCornerRules.slopeLabel(cornerSize(),(meta&4)!=0,(meta&8)!=0))); y+=24;
        }
        if(diagonalGlass)y+=24;
        if(glassSurface()) {
            buttonList.add(new GuiButton(113,controlsX,y,diagonalGlass?controlsWidth/2-1:controlsWidth,20,(diagonalGlass?"":"Tint: ")+com.vandorlabs.tiles.GlassTextures.tintLabel(tile.getGlassTint())));
            if(diagonalGlass){GuiButton frameToggle=new GuiButton(114,controlsX+controlsWidth/2+1,y,controlsWidth/2-1,20,tile.isGlassFramed()?"Framed":"Bare");frameToggle.visible=false;buttonList.add(frameToggle);}
            y+=24;
            if(tile.getGlassMaterial()>=0){
                buttonList.add(new GuiButton(115,controlsX,y,diagonalGlass?controlsWidth/2-1:controlsWidth,20,(diagonalGlass?"":"Texture: ")+com.vandorlabs.render.TextureLayoutMode.label(tile.getGlassTextureLayout())));
                if(diagonalGlass)buttonList.add(new GuiButton(116,controlsX+controlsWidth/2+1,y,controlsWidth/2-1,20,"Join: "+(tile.isGlassTextureJoin()?"On":"Off")));y+=24;
            }
        }
        }
        if(glassSurface()&&GlassPlaybackPane.available(tile.getGlassMaterial()))GlassPlaybackPane.init(layout,tile.glassPlayback,buttonList,y-guiTop);
        if(tile.getBlockType() instanceof com.vandorlabs.blocks.BlockProgrammableStairs){
            int step=SlabStairDialog.treadIndex(tile.stairTread());
            buttonList.add(new net.minecraftforge.fml.client.config.GuiSlider(130,controlsX,y,controlsWidth,20,"Step size: "," px",0,3,step,false,true,slider->{
                tile.setStairGeometry(SlabStairDialog.treadForIndex(slider.getValueInt()),tile.stairRoll());slider.displayString=SlabStairDialog.treadLabel(tile.stairTread());sendStairs();
            }));buttonList.get(buttonList.size()-1).displayString=SlabStairDialog.treadLabel(tile.stairTread());y+=24;
            com.vandorlabs.ui.DialogControl c=SlabStairDialog.orientation(controlsX,y,controlsWidth,tile.stairRoll());
            buttonList.add(new GuiButton(c.id,c.x,c.y,c.width,c.height,c.label));
        }
        buttonList.add(new GuiButton(100,controlsX,guiTop+ySize-26,controlsWidth,20,I18n.format("gui.done")));
        if(!slab&&tile.getBlockType()!=com.vandorlabs.blocks.ModBlocks.PROGRAMMABLE_STORAGE)TextureJoinPane.install(buttonList,tile,controlsX,guiTop+54,controlsWidth,guiTop+ySize-26);

        java.util.SortedSet<Integer> positions=new java.util.TreeSet<>();for(GuiButton button:buttonList)if(!(button instanceof DialogTabButton)&&button.id!=100&&button.visible)positions.add(button.y);
        if(!positions.isEmpty()&&positions.last()+20>guiTop+ySize-30){int first=positions.first(),step=Math.min(24,(guiTop+ySize-30-first)/positions.size());java.util.List<Integer> ordered=new java.util.ArrayList<>(positions);for(GuiButton button:buttonList)if(!(button instanceof DialogTabButton)&&button.id!=100&&button.visible){button.y=first+ordered.indexOf(button.y)*step;button.height=Math.min(20,step-2);}}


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
    private java.util.List<GuiButton> diagonalGlassControls(ProgrammableDialogLayout layout){
        java.util.List<GuiButton> result=new java.util.ArrayList<>();
        net.minecraft.block.state.IBlockState state=tile.getWorld().getBlockState(tile.getPos());
        com.vandorlabs.persistence.WallSettings walls=new com.vandorlabs.persistence.WallSettings(tile.isDiagonalFullWidth(),tile.isDiagonalHalfHeight(),tile.getDiagonalFill(),tile.getDiagonalJoin(),tile.isJoinPortholes(),tile.getPortholeShape());
        com.vandorlabs.ui.DiagonalWallDialog.Geometry geometry=new com.vandorlabs.ui.DiagonalWallDialog.Geometry(walls,state.getValue(BlockProgrammableWall.FACING).getIndex(),state.getValue(BlockProgrammableWall.INVERTED));
        for(com.vandorlabs.ui.DialogControl c:com.vandorlabs.ui.DiagonalGlassDialog.body(layout.shared(),geometry,diagonalGlassState())){GuiButton button=new GuiButton(c.id,c.x,c.y,c.width,c.height,c.label);button.enabled=c.enabled;button.visible=com.vandorlabs.ui.DiagonalGlassDialog.visible(c.id);result.add(button);}return result;
    }
    private com.vandorlabs.persistence.PanelGlassSettings diagonalGlassState(){return new com.vandorlabs.persistence.PanelGlassSettings(tile.getGlassShade(),tile.getGlassMaterial(),tile.getGlassTextureLayout(),tile.getGlassTextureLayout()!=1,tile.getGlassTint(),tile.isGlassFramed(),tile.isGlassTextureJoin());}
    private String slopeLabel() {
        net.minecraft.block.state.IBlockState state = tile.getWorld().getBlockState(tile.getPos());
        net.minecraft.util.EnumFacing direction = state.getValue(BlockProgrammableWall.FACING);
        if (!state.getValue(BlockProgrammableWall.INVERTED)) direction = direction.getOpposite();
        String name = direction.getName();
        return (tile.isDiagonalHalfHeight() ? "Slope rises: " : "Slope leans: ")
                + Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private String diagonalWidthLabel() {
        return WallAppearanceDialog.sizeLabel(tile.isDiagonalHalfHeight(),tile.isDiagonalFullWidth());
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
        if(GuiOptionCycle.rightClick(mc,buttonList,mouseX,mouseY,button,this::actionPerformed,101,102,103,104,105,106,109,110,111,112,113,114,115,116,131,240,241,CORNER_SIZE,CORNER_SLOPE))return;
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

    static final int CORNER_SIZE=272,CORNER_SLOPE=273;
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
        if(TextureJoinPane.action(button,tile)){join=tile.isJoinPortholes();initGui();return;}
        if(cubeDialog()&&cubeAction(button))return;
        if(GlassPlaybackPane.action(button,tile.glassPlayback)){sendPortholeSettings();initGui();return;}
        if(framePage&&framePane!=null&&framePane.action(button))return;if(button.id==213){framePage=false;redstonePage=false;faceTarget=-3;selected=selectedTexture();textureList=null;initGui();return;}if(button.id>=210&&button.id<=212){if(porthole&&button.id==210)return;frameFace=button.id-210;redstonePage=false;framePage=true;initGui();return;}if(button.id==195||button.id==196||button.id==197){if(porthole&&button.id==195){faceTarget=-1;selected=selectedTexture();textureList=null;}redstonePage=button.id==196;framePage=button.id==197;initGui();return;}if(button.id==198){return;}



        if(button.id==131){tile.setStairGeometry(tile.stairTread(),SlabStairDialog.toggleRoll(tile.stairRoll()));sendStairs();initGui();return;}
        if(button.id==129){faceTarget=-3;selected=selectedTexture();textureList=null;initGui();return;}
        if(diagonalGlass&&button.id>=113&&button.id<=116){com.vandorlabs.persistence.PanelGlassSettings next=com.vandorlabs.ui.DiagonalGlassDialog.action(diagonalGlassState(),button.id,GuiOptionCycle.direction());if(button.id==113||button.id==114)tile.setGlassAppearance(next.tint,next.framed);else{tile.setGlassLayout(next.stretch,next.textureJoin);tile.setGlassTextureLayout(next.textureLayout());}sendPortholeSettings();initGui();return;}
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
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, 0xFF101012);
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + 24, 0xFF202028);
        fontRenderer.drawString(fontRenderer.trimStringToWidth(tile.getBlockType().getLocalizedName(),xSize-64),
                guiLeft + 8, guiTop + 5, 0xFFFFFFFF);
        if(navigationPage)navigation.draw(fontRenderer);
        else if(framePage)framePane.draw(mouseX,mouseY);else if(!redstonePage)textureList.draw(fontRenderer,mouseX,mouseY);
        DialogHeader.logo(guiLeft,guiTop,xSize);super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override public boolean doesGuiPauseGame() { return false; }
}
