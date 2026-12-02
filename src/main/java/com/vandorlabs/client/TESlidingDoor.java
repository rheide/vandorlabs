package com.vandorlabs.client;

import com.vandorlabs.blocks.BlockVandorDoor;
import com.vandorlabs.blocks.BlockDetailedDoor;
import com.vandorlabs.blocks.BlockConnectingDetailedDoor;
import com.vandorlabs.animation.DoorAnimation;
import com.vandorlabs.render.DoorLeafTransform;
import com.vandorlabs.render.DoorLeaf;
import com.vandorlabs.render.SpaceDoorControlPanel;
import com.vandorlabs.tiles.TileEntitySlidingDoor;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.World;

/** Animated Space Door leaves and fixed control panels. */
@SideOnly(Side.CLIENT)
public class TESlidingDoor extends TileEntitySpecialRenderer<TileEntitySlidingDoor> {

    private static final com.vandorlabs.animation.VisualClock CLOCK = new com.vandorlabs.animation.VisualClock();
    private static double visualTime() {
        return CLOCK.sample(System.nanoTime(), Minecraft.getMinecraft().isGamePaused());
    }

    private static final float ANIM_TICKS = 9.0F;
    private static final int ANIMS_CAP = 1024;
    private static final Map<World, LinkedHashMap<net.minecraft.util.math.BlockPos, DoorAnimation>>
            ANIMS_BY_WORLD = new WeakHashMap<>();

    /** The pose a door is drawn at this frame, for retained vehicle batches. */
    static float pose(com.vandorlabs.tiles.TileEntitySpaceDoor tile,IBlockState actual){
        return animPose(tile.getWorld(),tile.getPos(),actual.getValue(BlockVandorDoor.OPEN),visualTime(),tile);
    }

    /** Eased open pose driven by the live blockstate: needs no ticking. */
    private static float animPose(World world, net.minecraft.util.math.BlockPos key,
            boolean open, double now,TileEntitySlidingDoor tile) {
        com.vandorlabs.tiles.TileEntitySpaceDoor configurable=tile instanceof com.vandorlabs.tiles.TileEntitySpaceDoor?(com.vandorlabs.tiles.TileEntitySpaceDoor)tile:null;
        float duration=configurable==null?ANIM_TICKS:configurable.openingTicks();
        float closing=configurable==null?ANIM_TICKS:configurable.closingTicks();
        LinkedHashMap<net.minecraft.util.math.BlockPos, DoorAnimation> animations =
                ANIMS_BY_WORLD.get(world);
        if (animations == null) {
            animations = new LinkedHashMap<>(32, 0.75F, true);
            ANIMS_BY_WORLD.put(world, animations);
        }
        DoorAnimation a = animations.get(key);
        if (a == null || a.duration()!=duration||a.closingDuration()!=closing) {
            a = new DoorAnimation(duration,closing);
            animations.put(key, a);
            if (animations.size() > ANIMS_CAP) {
                // Access-ordered map: evict the genuinely least-recently used
                // door in this world, never an arbitrary door in another one.
                animations.remove(animations.keySet().iterator().next());
            }
        }
        return (float) a.sample(open, now);
    }

    /**
     * A Large Door anchor draws its whole door, and for a joined group the whole opening, which can
     * reach into render sections other than its own. Drawn as a global tile it stays visible while
     * any part is in view, with the usual frustum check on its render box.
     */
    @Override public boolean isGlobalRenderer(TileEntitySlidingDoor te){
        return te instanceof com.vandorlabs.tiles.TileEntityLargeProgrammableDoor&&((com.vandorlabs.tiles.TileEntityLargeProgrammableDoor)te).isAnchor();
    }
    /** Test hook: draws of a Large Door group by its anchor, counted on the render thread. */
    static int largeGroupDraws;
    /** Test hook: the glass tiling scale last requested for a Large Door leaf. */
    static double lastGlassScaleX,lastGlassScaleY;
    private static void countGroupDraw(TileEntitySlidingDoor raw){
        if(raw instanceof com.vandorlabs.tiles.TileEntityLargeProgrammableDoor&&raw.getWorld()!=null
                &&((com.vandorlabs.tiles.TileEntityLargeProgrammableDoor)raw).joinedGroup().anchor==raw)largeGroupDraws++;
    }
    @Override public void renderTileEntityFast(TileEntitySlidingDoor raw,double x,double y,double z,
            float partialTicks,int destroyStage,float alpha,BufferBuilder buffer) {
        countGroupDraw(raw);
        if (!(raw instanceof com.vandorlabs.tiles.TileEntitySpaceDoor) || raw.getWorld()==null) return;
        IBlockState state=raw.getWorld().getBlockState(raw.getPos());
        if (!(state.getBlock() instanceof com.vandorlabs.blocks.BlockConfigurableSpaceDoor)) return;
        state=state.getBlock().getActualState(state,raw.getWorld(),raw.getPos());
        float progress=animPose(raw.getWorld(),raw.getPos(),state.getValue(BlockVandorDoor.OPEN),visualTime(),raw);
        if(DoorChunkBake.covered((com.vandorlabs.tiles.TileEntitySpaceDoor)raw,state,progress))return;
        OpaqueDoorBatch.draw((com.vandorlabs.tiles.TileEntitySpaceDoor)raw,state,progress,x,y,z,buffer);
    }

    @Override
    public void render(TileEntitySlidingDoor te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        countGroupDraw(te);
        if (te.getWorld() == null) {
            return;
        }
        IBlockState state = te.getWorld().getBlockState(te.getPos());
        if (!(state.getBlock() instanceof BlockVandorDoor)) {
            return;
        }
        if(te instanceof com.vandorlabs.tiles.TileEntitySpaceDoor&&net.minecraftforge.client.MinecraftForgeClient.getRenderPass()==1)WaterloggedRenderer.render(te,x,y,z);
        // A wet upper half may be dispatched for its water alone. Its stored
        // HALF is sufficient; do not resolve the entire paired assembly.
        if(te instanceof com.vandorlabs.tiles.TileEntitySpaceDoor
                &&!(te instanceof com.vandorlabs.tiles.TileEntityLargeProgrammableDoor)
                &&state.getBlock().getClass()==com.vandorlabs.blocks.BlockConfigurableSpaceDoor.class
                &&state.getValue(BlockVandorDoor.HALF)==BlockDoor.EnumDoorHalf.UPPER)return;
        state = state.getBlock().getActualState(state, te.getWorld(), te.getPos());
        EnumFacing facing = state.getValue(BlockVandorDoor.FACING);
        boolean upper = state.getValue(BlockVandorDoor.HALF) == BlockDoor.EnumDoorHalf.UPPER;
        ResourceLocation key = state.getBlock().getRegistryName();
        if (key == null) {
            return;
        }
        if (te instanceof com.vandorlabs.tiles.TileEntitySpaceDoor
                && state.getBlock() instanceof com.vandorlabs.blocks.BlockConfigurableSpaceDoor) {
            if (!upper) {
                float progress=animPose(te.getWorld(),te.getPos(),state.getValue(BlockVandorDoor.OPEN),
                        visualTime(),te);
                if(net.minecraftforge.client.MinecraftForgeClient.getRenderPass()!=1
                        &&DoorChunkBake.covered((com.vandorlabs.tiles.TileEntitySpaceDoor)te,state,progress))return;
                renderSpaceDoor((com.vandorlabs.tiles.TileEntitySpaceDoor)te,state,facing,progress,x,y,z);
            }
            return;
        }
        if (state.getBlock() instanceof BlockDetailedDoor) {
            if (!upper) {
                net.minecraft.util.math.BlockPos doorKey = te.getPos();
                float p = animPose(te.getWorld(), doorKey,
                        state.getValue(BlockVandorDoor.OPEN),
                        visualTime(),te);
                BlockDetailedDoor placedDoor = (BlockDetailedDoor) state.getBlock();
                BlockDetailedDoor visualDoor = placedDoor;
                if (visualDoor instanceof BlockConnectingDetailedDoor) {
                    visualDoor = ((BlockConnectingDetailedDoor) visualDoor)
                            .getVisualModel(state);
                }
                renderDetailedDoor(te, state, placedDoor, visualDoor,
                        facing, p, x, y, z);
            }
            return;
        }
    }

    /** Renders the pack's full-height leaf model while the baked block model
     * renders only its stationary frame. Hidden item metas 1/2 make the leaf
     * JSONs participate in the 1.12 model bake without registering fake
     * blocks or exposing extra creative-tab entries. */
    private static void renderDetailedDoor(TileEntitySlidingDoor te, IBlockState state,
            BlockDetailedDoor placedDoor, BlockDetailedDoor visualDoor,
            EnumFacing facing, float progress,
            double x, double y, double z) {
        // BlockDoor's enum is mirrored relative to the visual hand names in
        // the SOUTH-authored model pack: vanilla hinge=LEFT rests on the
        // visual right and hinge=RIGHT rests on the visual left.
        boolean right = state.getValue(BlockVandorDoor.HINGE)
                == BlockDoor.EnumHingePosition.LEFT;
        if (visualDoor.isSplitInsideOneBlock()) {
            renderDetailedLeaf(te, state, placedDoor, visualDoor, facing,
                    false, progress, x, y, z);
            renderDetailedLeaf(te, state, placedDoor, visualDoor, facing,
                    true, progress, x, y, z);
        } else {
            renderDetailedLeaf(te, state, placedDoor, visualDoor, facing,
                    right, progress, x, y, z);
        }
    }

    private static void renderDetailedLeaf(TileEntitySlidingDoor te,
            IBlockState state, BlockDetailedDoor placedDoor,
            BlockDetailedDoor visualDoor, EnumFacing facing, boolean right,
            float progress, double x, double y, double z) {
        int metadata = placedDoor instanceof BlockConnectingDetailedDoor
                ? ((BlockConnectingDetailedDoor) placedDoor)
                        .getLeafMetadata(right, state)
                : DoorLeaf.fromRight(right).legacyMetadata;
        DoorRenderModels.Entry leaf = DoorRenderModels.get(placedDoor, metadata);
        RenderItem renderer = Minecraft.getMinecraft().getRenderItem();

        int combined = te.getWorld().getCombinedLight(te.getPos(), 0);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,
                (float) (combined % 65536), (float) (combined / 65536));
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        orientDetailedDoor(facing);
        moveDetailedDoorLeaf(visualDoor, right, progress);
        // RenderItem internally shifts baked coordinates by -0.5 on every
        // axis; cancel that so model [0..16]/16 begins at the block origin.
        GlStateManager.translate(0.5F, 0.5F, 0.5F);
        // The public transform entry point also binds/restores the block
        // atlas and GL color state. Calling the lower-level baked-model
        // method leaked the door atlas into later TESRs, turning screens dark.
        // Item rendering otherwise applies inventory-style directional GL
        // lighting on top of the world lightmap, making the animated leaf
        // visibly darker than its shade=false baked frame.
        GlStateManager.disableLighting();
        if (placedDoor instanceof com.vandorlabs.blocks.BlockSpaceDoor
                && net.minecraftforge.client.MinecraftForgeClient.getRenderPass() == 1) {
            // The normal item entry point forces alpha >= 0.1 and loses the
            // pack's faint reflections. Draw the isolated glass in pass 1.
            DoorRenderModels.Entry glass = DoorRenderModels.get(placedDoor, metadata + 4);
            Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.color(1, 1, 1, 1);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.003F);
            GlStateManager.depthMask(false);
            DoorItemRenderer.baked(renderer,glass,glass.model);
            GlStateManager.depthMask(true);
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
            GlStateManager.disableBlend();
        } else DoorItemRenderer.opaque(renderer,leaf);
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    static void renderSpaceDoor(com.vandorlabs.tiles.TileEntitySpaceDoor tile,IBlockState state,
            EnumFacing facing,float progress,double x,double y,double z) {
        if(tile instanceof com.vandorlabs.tiles.TileEntityLargeProgrammableDoor){
            com.vandorlabs.tiles.TileEntityLargeProgrammableDoor large=(com.vandorlabs.tiles.TileEntityLargeProgrammableDoor)tile;
            com.vandorlabs.render.LargeDoorJoin.Group<com.vandorlabs.tiles.TileEntityLargeProgrammableDoor> group=large.joinedGroup();
            if(group.anchor!=large)return;
            GlStateManager.pushMatrix();GlStateManager.translate(x,y,z);orientDetailedDoor(facing);
            if(large.isHorizontal()){
                GlStateManager.translate(0,1,0);
                GlStateManager.rotate(90,1,0,0);
            }
            // A joined group is taller by its rows here; each leaf is wider by the columns in its own
            // frame, so a hinged leaf keeps its full width when it swings across the doorway.
            double across=group.joined()?group.columns:1,up=group.joined()?group.rows:1;
            GlStateManager.scale(1,up,1);
            for(int hand=0;hand<2;hand++)
                renderSpaceDoorLeaf(tile,state.withProperty(BlockVandorDoor.FACING,EnumFacing.SOUTH)
                        .withProperty(BlockVandorDoor.HINGE,hand==0?BlockDoor.EnumHingePosition.RIGHT:BlockDoor.EnumHingePosition.LEFT),
                        EnumFacing.SOUTH,progress,hand*1.5*across,0,0,1.5,across,up);
            GlStateManager.popMatrix();return;
        }
        renderSpaceDoorLeaf(tile,state,facing,progress,x,y,z,1);
    }
    private static void renderSpaceDoorLeaf(com.vandorlabs.tiles.TileEntitySpaceDoor tile,IBlockState state,
            EnumFacing facing,float progress,double x,double y,double z,double size) {
        renderSpaceDoorLeaf(tile,state,facing,progress,x,y,z,size,1,1);
    }
    /** {@code across} and {@code up}: how many modules wide and tall a joined Large Door leaf spans. */
    private static void renderSpaceDoorLeaf(com.vandorlabs.tiles.TileEntitySpaceDoor tile,IBlockState state,
            EnumFacing facing,float progress,double x,double y,double z,double size,double across,double up) {
        boolean sliding=tile.isSliding();
        BlockDetailedDoor motion=tile.model(sliding).getVisualModel(state);
        boolean paired=state.getValue(BlockConnectingDetailedDoor.PAIRED);
        boolean right=state.getValue(BlockVandorDoor.HINGE)==BlockDoor.EnumHingePosition.LEFT;
        boolean glass=net.minecraftforge.client.MinecraftForgeClient.getRenderPass()==1;
        if (glass && !tile.hasCompanyGlass() && (!tile.hasGlass()||tile.opaqueGlass())) return;
        RenderItem renderer=Minecraft.getMinecraft().getRenderItem();
        int light=tile.getWorld().getCombinedLight(tile.getPos(),0);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,light%65536,light/65536);
        for (int part=glass?2:0;part<=(glass?2:tile.hasGlass()&&tile.opaqueGlass()?2:1);part++) {
            // The inset casting supplies the complete casing, including its rim and outer walls.
            if(part==0&&tile.panelSplit()==com.vandorlabs.render.DoorPanelSplit.IRIS&&!tile.fullIris())continue;
            if(tile.panelSplit()!=null && part!=0) {
                renderSplitPanels(tile.panelSplit(),tile,state,facing,progress,x,y,z,size,across,up,right,part,light,glass);
                continue;
            }
            GlStateManager.pushMatrix();
            GlStateManager.translate(x,y,z);
            orientDetailedDoor(facing);
            GlStateManager.translate(0,0,tile.positionOffset());
            if(part==0 && tile.diagonalFrame()){
                GlStateManager.scale(size*across,size,1);
                IrisDoorArtwork.drawDiagonalFrame(tile,right,size>1||paired,light,size*across,size*up);
                GlStateManager.popMatrix();
                continue;
            }
            if (part!=0) {
                if (sliding && tile.getSlideDirection()!=0)
                    GlStateManager.translate(0,tile.verticalTravel()*progress*size,0);
                else {
                    DoorLeafTransform pose=DoorLeafTransform.calculate(sliding,motion.getSlide(right),motion.getPivot(right),motion.getPivotZ(),motion.getAngle(right),progress);
                    GlStateManager.translate(pose.translateX*size*across,0,0);
                    GlStateManager.translate(pose.pivotX*size*across,0,pose.pivotZ);
                    GlStateManager.rotate((float)pose.angleDegrees,0,1,0);
                    GlStateManager.translate(-pose.pivotX*size*across,0,-pose.pivotZ);
                }
            }
            GlStateManager.scale(size*across,size,1);
            boolean repeat=part!=0 && (across>1 || up>1) && tile.isTileTexture();
            int columns=repeat?(int)across:1, rows=repeat?(int)up:1;
            for(int row=0;row<rows;row++)for(int column=0;column<columns;column++){
                GlStateManager.pushMatrix();

                boolean artworkRight=repeat?com.vandorlabs.render.JoinedDoorTiles.rightArtwork(right,columns,column):right;
                if(repeat){
                    // Tile inside the continuous moving leaf. Authored jamb clearance
                    // belongs at its outside perimeter, never between adjacent modules.
                    double[] target=DoorRenderModels.get(state.getBlock(),tile.metadata(paired,right,1)).selected().bounds;
                    double[] source=DoorRenderModels.get(state.getBlock(),tile.metadata(paired,artworkRight,1)).selected().bounds;
                    double width=com.vandorlabs.render.JoinedDoorTiles.span(target[0],target[3],columns),height=com.vandorlabs.render.JoinedDoorTiles.span(target[1],target[4],rows);
                    GlStateManager.translate(target[0]+column*width,target[1]+row*height,0);
                    GlStateManager.scale(width/(source[3]-source[0]),height/(source[4]-source[1]),1);
                    GlStateManager.translate(-source[0],-source[1],0);
                }
                drawSpaceDoorPart(tile,state,paired,artworkRight,part,glass,renderer,light,size,repeat?1:across,repeat?1:up);
                GlStateManager.popMatrix();
            }
            GlStateManager.popMatrix();
        }
        if (!glass) {
            SpaceDoorControlPanel.Side side=com.vandorlabs.blocks.BlockConfigurableSpaceDoor
                    .panelSide(tile.getWorld(),tile.getPos(),state);
            if (side!=SpaceDoorControlPanel.Side.NONE)
                renderSpaceDoorControlPanel(tile,facing,side,x,y,z,size);
        }
    }

    private static void drawSpaceDoorPart(com.vandorlabs.tiles.TileEntitySpaceDoor tile,IBlockState state,
            boolean paired,boolean right,int part,boolean glass,RenderItem renderer,int light,double size,double across,double up){
        if(glass&&tile.hasCompanyGlass()) {GlStateManager.disableLighting();Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);CompanyDoorGlazing.draw(DoorRenderModels.get(state.getBlock(),tile.metadata(paired,right,1)).selected(),light);GlStateManager.enableLighting();return;}
        if(part==1 && tile.getFaceTexture()>=0) {
            GlStateManager.disableLighting();
            DoorRenderModels.Entry selected=DoorRenderModels.get(state.getBlock(),tile.metadata(paired,right,1));
            renderSelectedDoorFace(tile,light,selected.selected(),size,right&&(paired||size>1),across,up);
            GlStateManager.translate(.5,.5,.5);DoorItemRenderer.baked(renderer,selected,selected.selected());
            GlStateManager.enableLighting();return;
        }
        if(part==2&&com.vandorlabs.tiles.ScreenHousingTextures.reactorArtwork(tile.getFaceTexture())){
            SelectedDoorGeometry geometry=DoorRenderModels.get(state.getBlock(),tile.metadata(paired,right,1)).selected();
            Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.disableCull();GlStateManager.enableBlend();GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ZERO);GlStateManager.depthMask(!glass);
            BufferBuilder paneBuffer=Tessellator.getInstance().getBuffer();paneBuffer.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
            com.vandorlabs.tiles.DoorGlassAppearance appearance=tile.glassAppearance();
            ReactorDoorGlazing.get(geometry,appearance,true,com.vandorlabs.tiles.ScreenHousingTextures.doorArtworkMirror(tile.getFaceTexture(),right&&(paired||size>1)),size).drawColored(paneBuffer,light>>>16,light&65535,1,1,1,com.vandorlabs.tiles.GlassMaterials.opacity(appearance.material==com.vandorlabs.tiles.DoorGlassAppearance.ORIGINAL?-1:appearance.material,appearance.tint));
            Tessellator.getInstance().draw();GlStateManager.depthMask(true);GlStateManager.disableBlend();return;
        }
        GlStateManager.translate(.5,.5,.5);
        GlStateManager.disableLighting();
        DoorRenderModels.Entry item=DoorRenderModels.get(state.getBlock(),
                tile.metadata(paired,right,part));
        if (part==2) {
            Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.color(1,1,1,1);
            if(glass)GlStateManager.enableBlend();else GlStateManager.disableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ZERO);
            GlStateManager.alphaFunc(GL11.GL_GREATER,.003F);
            GlStateManager.depthMask(!glass);
            if(tile instanceof com.vandorlabs.tiles.TileEntityLargeProgrammableDoor){lastGlassScaleX=size*across;lastGlassScaleY=size*up;}
            DoorItemRenderer.baked(renderer,item,DoorGlassModel.get(item.model,tile,size*across,size*up));
            GlStateManager.depthMask(true);
            GlStateManager.alphaFunc(GL11.GL_GREATER,.1F);
            GlStateManager.disableBlend();
        } else if(FrameDoorModel.applies(tile.frameAppearance,part)){Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);DoorItemRenderer.baked(renderer,item,item.framed(tile.frameAppearance,size));}else DoorItemRenderer.opaque(renderer,item);
        GlStateManager.enableLighting();
    }

    private static void renderSplitPanels(com.vandorlabs.render.DoorPanelSplit split,com.vandorlabs.tiles.TileEntitySpaceDoor tile,IBlockState state,
            EnumFacing facing,float progress,double x,double y,double z,double size,double across,double up,boolean right,int part,int light,boolean glass) {
        if(split==com.vandorlabs.render.DoorPanelSplit.IRIS){
            if(part!=1)return;
            GlStateManager.pushMatrix();GlStateManager.translate(x,y,z);orientDetailedDoor(facing);
            GlStateManager.translate(0,0,tile.positionOffset());GlStateManager.scale(size*across,size,1);
            IrisDoorArtwork.draw(tile,progress,right,size>1||state.getValue(BlockConnectingDetailedDoor.PAIRED),light,size*across,size*up);
            GlStateManager.popMatrix();return;
        }
        if(glass&&tile.hasCompanyGlass()&&!CompanyDoorGlazing.enabled)return;
        StaticSurfaceMesh[] panels=XDoorMeshes.get(tile,state,right,part);
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.disableLighting();GlStateManager.color(1,1,1,1);
        GlStateManager.enableAlpha();GlStateManager.alphaFunc(GL11.GL_GREATER,glass?.003F:.1F);
        if(glass) {
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ZERO);
            GlStateManager.alphaFunc(GL11.GL_GREATER,.003F);GlStateManager.depthMask(false);
        }
        double travel=com.vandorlabs.render.DoorPanelSplit.travel(progress,tile.isFramed(),size);
        for(int panel=0;panel<panels.length;panel++) {
            GlStateManager.pushMatrix();GlStateManager.translate(x,y,z);orientDetailedDoor(facing);
            GlStateManager.translate(size*across*split.shiftX(panel,travel),
                    size*split.shiftY(panel,travel),tile.positionOffset());
            GlStateManager.scale(size*across,size,1);
            StaticSurfaceMesh mesh=panels[panel];
            BufferBuilder buffer=Tessellator.getInstance().getBuffer();buffer.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
            mesh.drawColored(buffer,light>>>16,light&65535,1,1,1,part==2&&tile.hasGlassOverride()?com.vandorlabs.tiles.GlassMaterials.opacity(tile.glassAppearance().material,tile.glassAppearance().tint):1);Tessellator.getInstance().draw();GlStateManager.popMatrix();
        }
        if(glass){GlStateManager.depthMask(true);GlStateManager.alphaFunc(GL11.GL_GREATER,.1F);GlStateManager.disableBlend();}
        GlStateManager.enableLighting();
    }

    private static void renderSelectedDoorFace(com.vandorlabs.tiles.TileEntitySpaceDoor tile,int light,SelectedDoorGeometry geometry,double scale,boolean mirror,double columns,double rows) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        BufferBuilder buffer=Tessellator.getInstance().getBuffer();
        buffer.begin(org.lwjgl.opengl.GL11.GL_QUADS,BlockSurfaceFormat.get());
        SelectedDoorFaceCache.get(geometry,tile.getFaceTexture(),tile.getTextureLayout(),scale*columns,scale*rows,com.vandorlabs.tiles.ScreenHousingTextures.doorArtworkMirror(tile.getFaceTexture(),mirror))
                .draw(buffer,light>>>16,light&65535);
        Tessellator.getInstance().draw();
    }

    private static void renderSpaceDoorControlPanel(com.vandorlabs.tiles.TileEntitySpaceDoor tile,
            EnumFacing facing,SpaceDoorControlPanel.Side side,double x,double y,double z,double size) {
        for(int panel=0;panel<(tile.panelMode()==2?2:1);panel++){
            GlStateManager.pushMatrix();
            GlStateManager.translate(x,y,z);orientDetailedDoor(facing);
            if(panel==1){GlStateManager.translate(0,0,1);GlStateManager.scale(1,1,-1);}
            if(tile.securityMode()>0){
                EnumFacing normal=side==SpaceDoorControlPanel.Side.LEFT?EnumFacing.EAST:EnumFacing.WEST;
                double centerX=(side==SpaceDoorControlPanel.Side.LEFT?SpaceDoorControlPanel.x1(side):SpaceDoorControlPanel.x0(side))*size/16;
                double centerY=(SpaceDoorControlPanel.Y0+SpaceDoorControlPanel.Y1)*size/32+SpaceDoorControlPanel.verticalOffset(size);
                double centerZ=(SpaceDoorControlPanel.z0(tile.isSliding(),tile.getPlacementDepth()==2)+SpaceDoorControlPanel.z1(tile.isSliding(),tile.getPlacementDepth()==2))/32+tile.positionOffset();
                GlStateManager.translate(centerX,centerY,centerZ);GlStateManager.scale(.5*size,.5*size,.5*size);
                GlStateManager.translate(-.5+normal.getFrontOffsetX()*.5,-.5,-.5);
                GlStateManager.disableCull();TETokenSlot.frame(false,normal);TETokenSlot.contents(tile.keyReader(panel),normal,0,Minecraft.getMinecraft().getRenderPartialTicks());GlStateManager.enableCull();
            }else{
                GlStateManager.translate(0,SpaceDoorControlPanel.verticalOffset(size),tile.positionOffset());
                GlStateManager.scale(size/16,size/16,1D/16);GlStateManager.disableLighting();GlStateManager.disableCull();
                Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
                BufferBuilder buf=Tessellator.getInstance().getBuffer();buf.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
                panelGeometry(buf,tile.isSliding(),tile.getPlacementDepth()==2,side);Tessellator.getInstance().draw();GlStateManager.enableLighting();GlStateManager.enableCull();
            }
            GlStateManager.popMatrix();
        }
    }

    /** Atlas geometry only; also used by the GL-free shared opaque batch. */
    static void panelGeometry(BufferBuilder buf,boolean sliding,boolean farEdge,SpaceDoorControlPanel.Side side) {
        DoorControlPanelMeshes.get(sliding,farEdge,side)
                .draw(buf,(int)OpenGlHelper.lastBrightnessY,(int)OpenGlHelper.lastBrightnessX);
    }
    static void panelGeometry(BufferBuilder buf,boolean sliding,boolean farEdge,SpaceDoorControlPanel.Side side,TextureAtlasSprite buttons,TextureAtlasSprite wall) {
        PadEmitter emitter=PAD_EMITTER.get();emitter.buffer=buf;emitter.buttons.sprite=buttons;emitter.wall.sprite=wall;
        try{com.vandorlabs.render.DoorControlPadMesh.emit(sliding,farEdge,side,emitter.buttons,emitter.wall,emitter);}finally{emitter.buffer=null;emitter.buttons.sprite=null;emitter.wall.sprite=null;}
    }
    private static final ThreadLocal<PadEmitter> PAD_EMITTER=ThreadLocal.withInitial(PadEmitter::new);
    private static final class PadUV implements com.vandorlabs.render.DoorControlPadMesh.UV {
        TextureAtlasSprite sprite;
        public float u(double pixels){return sprite.getInterpolatedU(pixels);}
        public float v(double pixels){return sprite.getInterpolatedV(pixels);}
    }
    private static final class PadEmitter implements com.vandorlabs.render.DoorControlPadMesh.Sink {
        BufferBuilder buffer;final PadUV buttons=new PadUV(),wall=new PadUV();
        public void quad(float x0,float y0,float z0,float x1,float y1,float z1,float x2,float y2,float z2,float x3,float y3,float z3,float u0,float v0,float u1,float v1,float u2,float v2,float u3,float v3){TESlidingDoor.quad(buffer,x0,y0,z0,x1,y1,z1,x2,y2,z2,x3,y3,z3,u0,v0,u1,v1,u2,v2,u3,v3);}
    }

    private static void orientDetailedDoor(EnumFacing facing) {
        float degrees;
        switch (facing) {
            case WEST: degrees = -90.0F; break;
            case NORTH: degrees = 180.0F; break;
            case EAST: degrees = 90.0F; break;
            case SOUTH:
            default: degrees = 0.0F;
        }
        GlStateManager.translate(0.5F, 0.0F, 0.5F);
        GlStateManager.rotate(degrees, 0.0F, 1.0F, 0.0F);
        GlStateManager.translate(-0.5F, 0.0F, -0.5F);
    }

    private static void moveDetailedDoorLeaf(BlockDetailedDoor door, boolean right,
            float progress) {
        DoorLeafTransform transform=DoorLeafTransform.calculate(door.isSlidingModel(),
                door.getSlide(right),door.getPivot(right),door.getPivotZ(),door.getAngle(right),progress);
        if (door.isSlidingModel()) {
            GlStateManager.translate(transform.translateX,0,0);
        } else {
            GlStateManager.translate(transform.pivotX,0,transform.pivotZ);
            GlStateManager.rotate((float)transform.angleDegrees,0,1,0);
            GlStateManager.translate(-transform.pivotX,0,-transform.pivotZ);
        }
    }

    private static void quad(BufferBuilder buf,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3,
            float u0, float v0, float u1, float v1, float u2, float v2, float u3, float v3) {
        WorldSurface.rawQuad(buf,false,x0,y0,z0,u0,v0,x1,y1,z1,u1,v1,
                x2,y2,z2,u2,v2,x3,y3,z3,u3,v3);
    }

}
