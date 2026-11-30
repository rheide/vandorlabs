package com.vandorlabs.neoforge.shape;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.neoforge.ModernHousingTags;
import com.vandorlabs.neoforge.fluid.*;
import com.vandorlabs.neoforge.glass.NativeGlassDisplay;
import com.vandorlabs.neoforge.glass.NativeGlassNavigation;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.screen.GlassVehicleDisplay;
import com.vandorlabs.persistence.*;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.*;

/** Shared wall save/editor host. Discovery publishes immutable geometry on the owning thread. */
public class NativeWallEntity extends ProgrammableShapeEntity {
    public record WallAppearance(Appearance base,WallSettings walls,FrameSettings frames,PanelGlassSettings glass,NativeWallGeometry geometry,NativePortholeLayout aperture,PanelPlayback playback,boolean chunkBody,NativePanelKind kind,NativeDiagonalGlassLayout diagonalGlass,BlockPos glassSectionOffset){
        public WallAppearance(Appearance base,WallSettings walls,FrameSettings frames,PanelGlassSettings glass,NativeWallGeometry geometry,NativePortholeLayout aperture,PanelPlayback playback,boolean chunkBody,NativePanelKind kind,NativeDiagonalGlassLayout diagonalGlass){this(base,walls,frames,glass,geometry,aperture,playback,chunkBody,kind,diagonalGlass,null);}
        public WallAppearance(Appearance base,WallSettings walls,FrameSettings frames,PanelGlassSettings glass,NativeWallGeometry geometry,NativePortholeLayout aperture,PanelPlayback playback,boolean chunkBody,NativePanelKind kind){this(base,walls,frames,glass,geometry,aperture,playback,chunkBody,kind,NativeDiagonalGlassLayout.unit(geometry instanceof NativeDiagonalWallGeometry.Geometry g?g.pose().mode():0));}
        public WallAppearance(Appearance base,WallSettings walls,FrameSettings frames,PanelGlassSettings glass,NativeWallGeometry geometry,NativePortholeLayout aperture,PanelPlayback playback,boolean chunkBody){this(base,walls,frames,glass,geometry,aperture,playback,chunkBody,NativePanelKind.WALL);}
        public WallAppearance(Appearance base,WallSettings walls,FrameSettings frames,PanelGlassSettings glass,NativeWallGeometry geometry,NativePortholeLayout aperture,PanelPlayback playback){this(base,walls,frames,glass,geometry,aperture,playback,true);}
        public WallAppearance(Appearance base,WallSettings walls,FrameSettings frames,PanelGlassSettings glass,NativeWallGeometry geometry,NativePortholeLayout aperture){this(base,walls,frames,glass,geometry,aperture,PanelPlayback.DEFAULT);}
        public WallAppearance(Appearance base,WallSettings walls,FrameSettings frames,PanelGlassSettings glass,NativeWallGeometry geometry){this(base,walls,frames,glass,geometry,NativePortholeLayout.unit(walls==null||walls.portholeShape<0||walls.portholeShape>3?0:walls.portholeShape));}
        public WallAppearance(Appearance base,WallSettings walls,FrameSettings frames,NativeWallGeometry geometry){this(base,walls,frames,PanelGlassSettings.fresh(),geometry);}
    }
    public static final ModelProperty<WallAppearance> WALL_APPEARANCE=new ModelProperty<>();
    NativeWallLayouts.Group textureGroup;
    NativeWallLayouts.Group apertureGroup;
    NativeWallLayouts.Group glassGroup;
    private NativeDiagonalGlassLayout diagonalGlass=NativeDiagonalGlassLayout.unit(0);
    private NativePortholeLayout aperture=NativePortholeLayout.unit(0);
    private final NativePanelKind kind;
    private WallSettings walls;
    private FrameSettings frames=defaultFrames();
    private PanelGlassSettings glass=PanelGlassSettings.fresh();
    private PanelPlayback playback=PanelPlayback.DEFAULT;
    private int vehicleDisplay;
    private ChannelList navigationChannels=ChannelList.EMPTY;
    private boolean glassTerrainReady;
    private NativeWallGeometry geometry;
    private NativeFluidVolume.Side partition;
    private long geometryGeneration,topologyRevision,modelRevision;
    private volatile WallAppearance wallAppearance;
    private volatile AABB renderBounds;
    public NativeWallEntity(BlockEntityType<?> type,BlockPos pos,BlockState state,boolean porthole){this(type,pos,state,porthole?NativePanelKind.PORTHOLE:NativePanelKind.WALL);}
    public NativeWallEntity(BlockEntityType<?> type,BlockPos pos,BlockState state,NativePanelKind kind){
        super(type,pos,state,false,new com.vandorlabs.ui.ProgrammableBlockDialog.State(0,0,false,new int[]{-1,-1,-1,-1,-1,-1},-1));this.kind=Objects.requireNonNull(kind);if(isGlass())glass=new PanelGlassSettings(0,-1,-1,false,1,true,true);walls=new WallSettings(state.getBlock() instanceof NativeCornerWallBlock,false,0,0,isPorthole(),0);
        geometry=initialGeometry(state);aperture=NativePortholeLayout.unit(0,geometry.fullDepth()?1:0);partition=geometry::side;renderBounds=geometry.renderBounds().move(pos);publishWallAppearance();
    }
    private static FrameSettings defaultFrames(){return new FrameSettings(-1,-1,-2,0,-1,-1,false,false,false,false);}
    private static NativeWallGeometry initialGeometry(BlockState state){
        if(state.getBlock() instanceof NativeDiagonalWallBlock)return NativeDiagonalWallGeometry.build(NativeDiagonalWallTopology.initial(state,0));
        if(state.getBlock() instanceof NativeCornerWallBlock corner)return corner.publication(state,com.vandorlabs.render.CornerGlassGeometry.FULL,0);
        Direction facing=Direction.NORTH;int depth=0;
        for(Property<?> property:state.getProperties()){
            Comparable<?> value=state.getValue(property);
            if(property.getName().equals("facing")&&value instanceof Direction direction&&direction.getAxis()!=Direction.Axis.Y)facing=direction;
            if(property.getName().equals("depth")&&value instanceof Integer number&&number>=0&&number<=2)depth=number;
        }
        return state.getBlock() instanceof NativeFlatWallBlock block&&block.isFullDepth()?NativeFlatWallGeometry.full(facing,depth):NativeFlatWallGeometry.straight(facing,depth);
    }
    public final NativePanelKind panelKind(){return kind;}
    public final boolean isPorthole(){return kind==NativePanelKind.PORTHOLE;}
    public final boolean isGlass(){return kind==NativePanelKind.GLASS;}
    public final WallSettings wallSettings(){return walls;}
    public final FrameSettings frameSettings(){return frames;}
    public final PanelGlassSettings panelGlassSettings(){return glass;}
    public final PanelPlayback panelPlayback(){return playback;}
    public final int vehicleDisplay(){return vehicleDisplay;}
    public final ChannelList navigationChannels(){return navigationChannels;}
    public boolean configureNavigationChannels(ChannelList channels){
        if(vehicleDisplay!=NativeGlassNavigation.CHOICE||!configureVehicleDisplay(vehicleDisplay))return false;
        if(!navigationChannels.equals(channels)){navigationChannels=channels;publishShapeChange();}
        return true;
    }
    public boolean configureVehicleDisplay(int choice){
        if(!(level instanceof ServerLevel server)||!server.getServer().isSameThread()||isRemoved()
                ||!isGlass()||!NativeGlassDisplay.isDiagonal(getBlockState())||NativeGlassDisplay.sanitize(choice)!=choice
                ||level.getBlockEntity(worldPosition)!=this||choice!=0&&!NativeGlassDisplay.diagonalSupported(geometry,choice))return false;
        if(vehicleDisplay!=choice){vehicleDisplay=choice;publishShapeChange();}
        return true;
    }
    boolean publishDiagonalGlassLayout(NativeDiagonalGlassLayout next){Objects.requireNonNull(next);if(diagonalGlass.equals(next))return false;diagonalGlass=next;publishWallAppearance();return true;}
    public final NativePortholeLayout apertureLayout(){return aperture;}
    /** Deferred topology calls this before the owning pass publishes model data. */
    boolean publishApertureLayout(NativePortholeLayout next){
        Objects.requireNonNull(next);if(aperture.equals(next))return false;
        aperture=next;publishWallAppearance();return true;
    }
    public final WallAppearance wallAppearance(){return wallAppearance;}
    public long modelDataRevision(){return modelRevision;}
    public final long topologyRevision(){return topologyRevision;}
    public final AABB renderBounds(){return renderBounds;}
    private boolean chunkBody(){if(isGlass())return false;var state=getBlockState();return !(state.getBlock() instanceof NativeDiagonalWallBlock)||com.vandorlabs.render.DiagonalChunkPolicy.contained(worldPosition.getX(),worldPosition.getY(),worldPosition.getZ(),state.getValue(NativeDiagonalWallBlock.FACING).get3DDataValue(),state.getValue(NativeDiagonalWallBlock.INVERTED),walls.halfHeight,walls.fullWidth);}
    private BlockPos glassSectionOffset(){
        if(!glassTerrainReady||vehicleDisplay!=0||containedFluids().occupied(0)||containedFluids().occupied(1)
                ||intrinsicContainedLight()!=0||!(geometry instanceof NativeDiagonalWallGeometry.Geometry diagonal))return null;
        var pose=diagonal.pose();
        if(!com.vandorlabs.render.DiagonalChunkPolicy.contained(worldPosition.getX(),worldPosition.getY(),worldPosition.getZ(),
                pose.facing().get3DDataValue(),pose.inverted(),pose.mode()==2,pose.mode()==1))return null;
        return new BlockPos(worldPosition.getX()&15,worldPosition.getY()&15,worldPosition.getZ()&15);
    }
    private void publishWallAppearance(){
        modelRevision++;
        wallAppearance=new WallAppearance(appearance(),walls,frames,glass,geometry,aperture,playback,chunkBody(),kind,diagonalGlass,glassSectionOffset());
    }
    @Override protected void appearancePublished(){publishWallAppearance();}
    public static boolean validFrame(int choice){if(choice==-1)return true;if(!ModernFinishCatalog.validChoice(choice))return false;String category=ModernFinishCatalog.option(choice).category();return category.equals("Frame")||category.startsWith("Frame/");}
    public static boolean validSurface(int choice){return validFrame(choice)||ModernFinishCatalog.validChoice(choice)&&ModernFinishCatalog.option(choice).general();}
    @Override public com.vandorlabs.surface.TextureJoinSettings textureJoin(){var saved=super.textureJoin();return walls!=null&&isPorthole()&&!walls.joinPortholes?saved.disabled():saved;}
    @Override public void setTextureJoin(com.vandorlabs.surface.TextureJoinSettings next){
        if(textureJoin().equals(next))return;
        super.setTextureJoin(next);var g=panelGlassSettings();if(isGlass()||isPorthole())configurePanelGlass(new PanelGlassSettings(g.shade,g.material,g.layout,g.stretch,g.tint,g.framed,next.direction!=0),panelPlayback(),next.direction!=0,wallSettings().portholeShape);
    }
    public static boolean valid(WallSettings value){return value!=null&&value.fill>=0&&value.fill<=3&&value.join>=0&&value.join<=11&&value.portholeShape>=0&&value.portholeShape<=3;}
    public static boolean valid(FrameSettings value){return value!=null&&validFrame(value.front)&&validSurface(value.interior)&&(value.exterior==-2||validSurface(value.exterior))&&(value.artworkVersion==0||value.artworkVersion==1)&&(value.splitTop==-1||ModernFinishCatalog.validChoice(value.splitTop))&&(value.splitBottom==-1||ModernFinishCatalog.validChoice(value.splitBottom));}
    private static boolean same(WallSettings a,WallSettings b){return a.fullWidth==b.fullWidth&&a.halfHeight==b.halfHeight&&a.fill==b.fill&&a.join==b.join&&a.joinPortholes==b.joinPortholes&&a.portholeShape==b.portholeShape;}
    private static boolean same(FrameSettings a,FrameSettings b){return a.front==b.front&&a.interior==b.interior&&a.exterior==b.exterior&&a.artworkVersion==b.artworkVersion&&a.splitTop==b.splitTop&&a.splitBottom==b.splitBottom&&a.tile==b.tile&&a.displayFit==b.displayFit&&a.split==b.split&&a.bare==b.bare;}
    /** Validate the complete immediate edit before changing any base, wall or frame field. */
    public boolean configure(Appearance base,WallSettings nextWalls,FrameSettings nextFrames){
        if(base==null||!base.valid()||!valid(nextWalls)||!valid(nextFrames)||level!=null&&(level.isClientSide||level.getServer()==null||!level.getServer().isSameThread()))return false;
        boolean wallChanged=!same(walls,nextWalls),frameChanged=!same(frames,nextFrames);
        if(wallChanged)walls=nextWalls;if(frameChanged)frames=nextFrames;
        Appearance before=appearance();super.applyShape(base);
        if((wallChanged||frameChanged)&&appearance()==before)publishShapeChange();
        if(wallChanged||frameChanged||appearance()!=before)NativeWallLayouts.invalidate(this);
        return true;
    }
    public static boolean validPanelGlass(PanelGlassSettings value){return value!=null&&com.vandorlabs.tiles.GlassTextures.valid(value.shade)&&com.vandorlabs.tiles.GlassTextures.validTint(value.tint)&&(value.material==-1||ModernFinishCatalog.validChoice(value.material))&&(value.layout==-1||com.vandorlabs.render.TextureLayoutMode.valid(value.layout));}
    private static int panelMaterial(int value){return value==-1||ModernFinishCatalog.validChoice(value)?value:-1;}
    /** Atomic equivalent of the current panel appearance/layout setter order. */
    public boolean configurePanelGlass(PanelGlassSettings next,boolean joinPortholes,int portholeShape){return configurePanelGlass(next,playback,joinPortholes,portholeShape);}
    public boolean configurePanelGlass(PanelGlassSettings next,PanelPlayback nextPlayback,boolean joinPortholes,int portholeShape){
        if(nextPlayback==null||!validPanelGlass(next)||portholeShape<0||portholeShape>3||level!=null&&(level.isClientSide||level.getServer()==null||!level.getServer().isSameThread()))return false;
        int raw=glass.layout;boolean stretch=next.stretch;
        if(glass.stretch!=stretch||glass.textureJoin!=next.textureJoin)raw=-1;
        int layout=next.textureLayout();if(PanelGlassSettings.textureLayout(raw,stretch)!=layout){raw=layout;stretch=layout!=1;}
        boolean changed=glass.shade!=next.shade||glass.tint!=next.tint||glass.material!=next.material||glass.layout!=raw||glass.stretch!=stretch||glass.textureJoin!=next.textureJoin||glass.framed!=next.framed;
        boolean wallChanged=walls.joinPortholes!=joinPortholes||walls.portholeShape!=portholeShape;
        if(changed)glass=new PanelGlassSettings(next.shade,next.material,raw,stretch,next.tint,next.framed,next.textureJoin);
        if(wallChanged)walls=new WallSettings(walls.fullWidth,walls.halfHeight,walls.fill,walls.join,joinPortholes,portholeShape);
        boolean playbackChanged=!playback.equals(nextPlayback);if(playbackChanged)playback=nextPlayback;
        if(changed||wallChanged||playbackChanged){NativeWallLayouts.invalidate(this);publishShapeChange();}
        return true;
    }
    /** Stage without neighbour/client notification so the complete projection is published first. */
    protected boolean stageDiagonalState(BlockState next){if(level==null){setBlockState(next);return true;}return level.setBlock(worldPosition,next,net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);}
    private void restoreDiagonalState(BlockState previous){
        if(level==null){setBlockState(previous);return;}
        if(!level.hasChunkAt(worldPosition)||level.getBlockEntity(worldPosition)!=this||level.getBlockState(worldPosition)==previous)return;
        if(!level.setBlock(worldPosition,previous,net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE)||level.getBlockEntity(worldPosition)!=this||level.getBlockState(worldPosition)!=previous)throw new IllegalStateException("Unable to restore refused diagonal state");
    }
    public boolean configureDiagonal(int mode,int fill,int join,Direction facing,boolean inverted){
        var beforeState=getBlockState();if(!(beforeState.getBlock() instanceof NativeDiagonalWallBlock)||mode<0||mode>2||fill<0||fill>3||join<0||join>11||facing==null||facing.getAxis()==Direction.Axis.Y||level!=null&&(level.isClientSide||level.getServer()==null||!level.getServer().isSameThread()||!level.hasChunkAt(worldPosition)||level.getBlockEntity(worldPosition)!=this))return false;
        WallSettings before=walls,next=new WallSettings(mode!=0,mode==2,fill,join,before.joinPortholes,before.portholeShape);var nextState=beforeState.setValue(NativeDiagonalWallBlock.FACING,facing).setValue(NativeDiagonalWallBlock.INVERTED,inverted);boolean changed=!same(before,next),stateChanged=beforeState!=nextState;if(!changed&&!stateChanged)return true;
        walls=next;
        if(stateChanged){
            boolean staged;try{staged=stageDiagonalState(nextState);}catch(RuntimeException|Error failure){walls=before;try{restoreDiagonalState(beforeState);}catch(RuntimeException|Error rollbackFailure){failure.addSuppressed(rollbackFailure);}throw failure;}
            if(!staged||level!=null&&level.getBlockEntity(worldPosition)!=this){walls=before;restoreDiagonalState(beforeState);return false;}
        }
        NativeWallLayouts.invalidate(this);
        if(stateChanged){publishWallAppearance();setChanged();requestModelDataUpdate();NativeFluidWorld.queue(this);if(level!=null)level.markAndNotifyBlock(worldPosition,level.getChunkAt(worldPosition),beforeState,nextState,net.minecraft.world.level.block.Block.UPDATE_ALL,512);}
        else publishShapeChange();return true;
    }
    /**
     * Size and slope of a Diagonal Corner Wall from its open dialog. The size is saved in the wall
     * settings, the slope in {@code nextState}; the bevel's turn is the caller's to keep.
     */
    public boolean configureCornerWall(int size,BlockState nextState){
        var before=getBlockState();
        if(!(before.getBlock() instanceof NativeCornerWallBlock corner)||!corner.sloped()||nextState==null||nextState.getBlock()!=before.getBlock()||!com.vandorlabs.render.DiagonalCornerRules.valid(size)
                ||level!=null&&(level.isClientSide||level.getServer()==null||!level.getServer().isSameThread()||level.getBlockEntity(worldPosition)!=this))return false;
        WallSettings previous=walls;
        walls=new WallSettings(size!=com.vandorlabs.render.CornerGlassGeometry.TALL,size==com.vandorlabs.render.CornerGlassGeometry.WIDE,walls.fill,walls.join,walls.joinPortholes,walls.portholeShape);
        // A refused slope keeps the previous size too, so size and state never disagree.
        if(level!=null&&nextState!=before&&(!level.setBlock(worldPosition,nextState,net.minecraft.world.level.block.Block.UPDATE_ALL)||level.getBlockEntity(worldPosition)!=this)){walls=previous;return false;}
        NativeWallLayouts.invalidate(this);publishShapeChange();return true;
    }
    /** A Corner Wall's bevel follows its block state, so a changed state republishes its topology. */
    @SuppressWarnings("deprecation")
    @Override public void setBlockState(BlockState state){super.setBlockState(state);if(state.getBlock() instanceof NativeCornerWallBlock&&level!=null)NativeFluidWorld.queue(this);}
    /** Derived topology is not saved: no dirty flag or NBT packet is sent here. Equal snapshots do nothing. */
    public boolean publishGeometry(NativeWallGeometry next,long revision){
        if(level instanceof ServerLevel server&&!server.getServer().isSameThread())throw new IllegalStateException("Wall geometry requires owning server thread");
        Objects.requireNonNull(next);if(next.equals(geometry))return false;
        boolean physical=!geometry.sameFluidGeometry(next),boundsChanged=!geometry.selectionBounds().equals(next.selectionBounds())||!geometry.bounds().equals(next.bounds());
        geometry=next;partition=next::side;if(boundsChanged)renderBounds=next.renderBounds().move(worldPosition);topologyRevision=revision;if(physical)geometryGeneration++;publishWallAppearance();NativeFluidWorld.queue(this);return true;
    }
    @Override public void refreshFluidGeometry(){
        NativeWallTopology.refresh(this);
        super.refreshFluidGeometry();
        // Detached transfer render palettes never enter the terrain path.
        if(!isGlass()||level==null||!level.isClientSide||!NativeFluidWorld.installed(this))return;
        glassTerrainReady=true;
        if(!Objects.equals(wallAppearance.glassSectionOffset(),glassSectionOffset()))publishWallAppearance();
    }
    @Override protected long fluidGeometryKey(){return geometryGeneration;}
    @Override protected List<AABB> fluidSolidBoxes(BlockState state,long key){return geometry.fluidBoxes();}
    @Override protected NativeFluidVolume.Side fluidSidePartition(){return partition;}
    @Override public NativeFluidRegions fluidSurfaceRegions(){return geometry.fluidRegions(isPorthole());}
    @Override public boolean acceptsPlacementFluid(int side){return side>=0&&side<2;}
    @Override public Direction[] fluidPlacementFaces(){return geometry.placementFaces();}
    @Override public int containedFluidSide(double x,double y,double z){return geometry.side(x,y,z);}
    private static int frameLight(int choice){if(choice<0)return 0;var frame=ModernFinishCatalog.option(choice).frame();return frame==null?0:Math.max(0,Math.min(5,frame.light()));}
    @Override public int intrinsicContainedLight(){if(isGlass()&&!glass.framed)return 0;return Math.max(isPorthole()||frames.bare?0:frameLight(frames.front),Math.max(frameLight(frames.interior),frameLight(frames.exteriorChoice())));}
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries){
        NativeWallLayouts.invalidate(this);
        playback=PanelPlayback.read(tag);
        vehicleDisplay=isGlass()?NativeGlassDisplay.sanitize(tag.getInt(GlassVehicleDisplay.TAG)):GlassVehicleDisplay.NONE;
        navigationChannels=isGlass()?NativeGlassNavigation.readChannels(tag,true):ChannelList.EMPTY;
        glass=PanelGlassSettings.read(new ModernHousingTags(tag),NativeWallEntity::panelMaterial);
        walls=WallSettings.read(new ModernHousingTags(tag));frames=FrameSettings.read(new ModernHousingTags(tag),NativeWallEntity::validFrame,NativeWallEntity::validSurface,ModernFinishCatalog::validChoice);
        super.loadAdditional(tag,registries);
        // A Corner Wall's size lives in its wall settings: an update from the server republishes its bevel.
        if(level!=null&&getBlockState().getBlock() instanceof NativeCornerWallBlock)NativeFluidWorld.queue(this);
    }
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){
        super.saveAdditional(tag,registries);var data=new ModernHousingTags(tag);WallSettings.write(data,walls.fullWidth,walls.halfHeight,walls.fill,walls.join,walls.joinPortholes,walls.portholeShape);frames.write(data);glass.write(data);playback.write(tag);NativeGlassDisplay.writeChoice(tag,vehicleDisplay);if(isGlass())NativeGlassNavigation.writeChannels(tag,navigationChannels);
    }
    @Override public void setRemoved(){NativeWallLayouts.invalidate(this);super.setRemoved();}
    @Override public void onChunkUnloaded(){NativeWallLayouts.invalidate(this);super.onChunkUnloaded();}
    @Override public ModelData getModelData(){return super.getModelData().derive().with(WALL_APPEARANCE,wallAppearance).build();}
}
