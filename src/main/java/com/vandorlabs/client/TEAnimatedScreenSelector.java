package com.vandorlabs.client;

import com.vandorlabs.VandorLabs;
import com.vandorlabs.animation.CompactAnimationDecoder;
import com.vandorlabs.animation.AnimationFrames;
import com.vandorlabs.render.ScreenSurface;
import com.vandorlabs.render.InputSurfaceLayout;
import com.vandorlabs.render.ScreenHousingMesh;
import com.vandorlabs.tiles.ScreenHousingTextures;
import com.vandorlabs.tiles.FrameAppearance;
import com.vandorlabs.blocks.BlockAnimatedScreenSelector;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.blocks.PanelPlane;
import com.vandorlabs.blocks.LoadedPlaneConnections;
import com.vandorlabs.blocks.BlockProgrammableConsole;
import com.vandorlabs.blocks.BlockProgrammableDiagonalScreen;
import com.vandorlabs.blocks.BlockProgrammableHalfConsole;
import com.vandorlabs.blocks.BlockProgrammableInput;
import com.vandorlabs.blocks.BlockProgrammableFullInput;
import com.vandorlabs.blocks.BlockProgrammableWall;
import com.vandorlabs.blocks.BlockProgrammablePortholeBlock;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntityProgrammableLight;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Paints programmable blocks with their configured screen and supplies the
 * arbitrary triangular geometry used by the console and diagonal wedge.
 * <p>
 * Animated screens ship as lossless base-relative {@code .anim} resources.
 * The first frame is the existing static PNG; later frames store compressed
 * arithmetic RGB deltas and are reconstructed into a vertical dynamic texture
 * once on first use. Animation and speed control are then ordinary UV changes
 * over world time. The static view is {@code <id>_static.png}
 * and the dark view is the shared off texture matching the active variant
 * (framed ids use the border). Raw PNGs are bound directly (never the
 * atlas), so no model or texture registration is needed per screen: any
 * {@code display} block in the catalog works, including ones added later
 * with no Java changes.
 * <p>
 * Lit faces render fullbright (a screen glows); the dark face uses world
 * light so it sits naturally in shadow.
 */
@SideOnly(Side.CLIENT)
public class TEAnimatedScreenSelector
        extends TileEntitySpecialRenderer<TileEntityAnimatedScreenSelector> {

    private static final String TEX_ROOT = "textures/blocks/";

    /** Reconstructed animation texture, loaded once on first use. */
    private static class AnimData {
        final ResourceLocation texture;
        final int frameCount;

        AnimData(ResourceLocation texture, int frameCount) {
            this.texture = texture;
            this.frameCount = frameCount;
        }
    }

    private static final Map<String, AnimData> ANIM_CACHE = new HashMap<>();
    private static final Map<String, AnimData> INPUT_ANIM_CACHE = new HashMap<>();

    /** Release the last rendered world even if no later light or porthole is drawn. */
    static void unloadGroups(World world) {
        ScreenSurfaceGroups.unload(world);
        VehicleShapeRenderer.clear();TEChipAppliance.clear();
        LightHousingMeshes.clear();
        SelectorHousingMeshes.clear();
        GlassSurfaceMapping.clear();
        LightGroupCache.unload(world);
        PortholeGroupCache.unload(world);
    }

    static final class LightGroup {
        final int minAxis, minRow, columns, rows;
        final EnumFacing right, up;

        LightGroup(int minAxis, int minRow, int columns, int rows,
                EnumFacing right, EnumFacing up) {
            this.minAxis = minAxis;
            this.minRow = minRow;
            this.columns = columns;
            this.rows = rows;
            this.right = right;
            this.up = up;
        }

        double left(BlockPos pos) { return 16.0 * (axis(pos, right) - minAxis) / columns; }
        double right(BlockPos pos) { return 16.0 * (axis(pos, right) - minAxis + 1) / columns; }
        double top(BlockPos pos) { return 16.0 * (rows - 1 - (axis(pos, up) - minRow)) / rows; }
        double bottom(BlockPos pos) { return 16.0 * (rows - (axis(pos, up) - minRow)) / rows; }
    }

    static LightGroup lightGroup(com.vandorlabs.tiles.TileEntityProgrammableLight tile,
            IBlockState state) {
        return LightGroupCache.get(tile,state);
    }

    static Map<BlockPos,LightGroup> discoverLightGroups(TileEntityProgrammableLight tile,
            IBlockState state,java.util.function.Consumer<BlockPos> inspected) {
        Map<BlockPos,LightGroup> groups=new HashMap<>();
        inspected.accept(tile.getPos());
        EnumFacing facing = state.getValue(BlockAnimatedScreenSelector.FACING);
        PanelPlane plane = PanelPlane.of(facing);
        EnumFacing right = plane.right;
        EnumFacing up = plane.up;
        if (!tile.isJoin()) {
            LightGroup group = new LightGroup(axis(tile.getPos(), right), axis(tile.getPos(), up),
                    1, 1, right, up);
            groups.put(tile.getPos(), group);
            return groups;
        }
        Set<BlockPos> members = com.vandorlabs.blocks.ProgrammableLightConnections
                .members(tile, state, inspected);
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
        for (BlockPos pos : members) {
            minX = Math.min(minX, axis(pos, right)); maxX = Math.max(maxX, axis(pos, right));
            minY = Math.min(minY, axis(pos, up)); maxY = Math.max(maxY, axis(pos, up));
        }
        if ((long)(maxX-minX+1)*(maxY-minY+1) == members.size()) {
            LightGroup group = new LightGroup(minX, minY, maxX-minX+1, maxY-minY+1, right, up);
            for (BlockPos pos : members) groups.put(pos, group);
            return groups;
        }
        Map<Long, BlockPos> positions = new HashMap<>();
        for (BlockPos pos : members)
            positions.put(PortholeRectangles.cell(axis(pos, right), axis(pos, up)), pos);
        for (PortholeRectangles.Rect rect : PortholeRectangles.partition(positions.keySet())) {
            LightGroup group = new LightGroup(rect.x, rect.y, rect.width, rect.height,
                    right, up);
            for (int row = rect.y; row < rect.y + rect.height; row++)
                for (int col = rect.x; col < rect.x + rect.width; col++)
                    groups.put(positions.get(PortholeRectangles.cell(col, row)), group);
        }
        return groups;
    }

    static final class PortholeGroup {
        final int minAxis, minY, columns, rows;
        final EnumFacing right, up;
        private java.lang.ref.WeakReference<PortholeHex> hex;
        final int shape, extraBorder;

        PortholeGroup(int minAxis, int minY, int columns, int rows,
                EnumFacing right, EnumFacing up, int shape, int extraBorder) {
            this.up = up;
            this.minAxis = minAxis;
            this.minY = minY;
            this.columns = columns;
            this.rows = rows;
            this.right = right;
            this.shape = shape;
            this.extraBorder = extraBorder;
        }

        PortholeHex outline() {
            // Long-lived topology descriptors must not pin geometry evicted from
            // the separately bounded shape cache.
            PortholeHex found=hex==null?null:hex.get();
            if(found==null){found=PortholeGeometryCache.outline(columns,rows,shape,extraBorder);hex=new java.lang.ref.WeakReference<>(found);}
            return found;
        }

        PortholeHex.Slice slice(BlockPos pos) { return slice(pos,right,up); }
        PortholeHex.Slice slice(BlockPos pos,EnumFacing localRight,EnumFacing localUp) {
            int column=axis(pos,right)-minAxis;
            if(localRight!=right)column=columns-1-column;
            int row = axis(pos, up) - minY;
            if (localUp != up) row = rows - 1 - row;
            if(shape==PortholeHex.ROUND&&rows>64)
                return PortholeGeometryCache.slice(columns,rows,shape,extraBorder,column,row);
            return PortholeGeometryCache.slice(columns, rows, shape, extraBorder,
                    column, row, outline());
        }
    }

    private static int axis(BlockPos pos, EnumFacing right) {
        return PanelPlane.axis(pos, right);
    }

    static PortholeGroup portholeGroup(TileEntityAnimatedScreenSelector tile,
            IBlockState state) {
        synchronized(PortholeGroupCache.class) {
            if(tile.getClass()!=TileEntityAnimatedScreenSelector.class
                    ||state.getBlock().getClass()!=BlockProgrammableWall.class&&state.getBlock().getClass()!=BlockProgrammablePortholeBlock.class)
                return discoverPortholes(tile,state,new PortholeGroupCache.Dependencies()).get(tile.getPos());
            PortholeGroupCache.Cache cache=PortholeGroupCache.cache(tile.getWorld());
            PortholeGroup found=cache.get(tile.getPos());
            if(found!=null)return found;
            PortholeGroupCache.Dependencies dependencies=new PortholeGroupCache.Dependencies();
            Map<BlockPos,PortholeGroup> groups=discoverPortholes(tile,state,dependencies);
            if(dependencies.cacheable)cache.install(dependencies.ownerSpecific?java.util.Collections.singletonMap(tile.getPos().toImmutable(),groups.get(tile.getPos())):groups,dependencies);
            return groups.get(tile.getPos());
        }
    }

    /** Client proxy hook: no world reads, registration or retained tile reference. */
    public static void portholeChanged(net.minecraft.tileentity.TileEntity tile){
        World world=tile.getWorld();if(world==null||!world.isRemote)return;
        BlockPos pos=tile.getPos();PortholeGroupCache.invalidate(world,pos.getX(),pos.getY(),pos.getZ(),pos.getX(),pos.getY(),pos.getZ());
    }

    /** Original bounded discovery and rectangle partitioning, performed only on a miss. */
    private static Map<BlockPos,PortholeGroup> discoverPortholes(TileEntityAnimatedScreenSelector tile,
            IBlockState state,PortholeGroupCache.Dependencies dependencies) {
        World world=tile.getWorld();
        dependencies.include(tile.getPos());dependencies.ownerSpecific=!com.vandorlabs.blocks.TextureJoins.defaultPolicy(tile);
        Map<BlockPos,PortholeGroup> groups=new HashMap<>();
        EnumFacing facing = state.getValue(BlockProgrammableWall.FACING);
        EnumFacing right = facing.rotateY();
        boolean shallow = ((BlockProgrammableWall) state.getBlock()).isDiagonalShape()
                && tile.isDiagonalHalfHeight();
        EnumFacing up = shallow ? facing.getOpposite() : EnumFacing.UP;
        int extraBorder = state.getBlock() instanceof BlockProgrammablePortholeBlock ? 1 : 0;
        Set<BlockPos> members = tile.isJoinPortholes()
                ? (((BlockProgrammableWall)state.getBlock()).isDiagonalShape()
                        ? collectDiagonalPortholes(world,tile.getPos(),dependencies)
                        : LoadedPlaneConnections.collect(tile.getPos(),PanelPlane.of(facing),
                                next -> {dependencies.include(next);return world.isBlockLoaded(next);},next -> compatiblePorthole(world,tile.getPos(),next,dependencies),(from,to)->{dependencies.include(to);return com.vandorlabs.blocks.TextureJoins.allows(tile,from,to);}))
                : java.util.Collections.singleton(tile.getPos());
        // Every member must select the same basis, including opposite-facing shallow rows.
        BlockPos first=java.util.Collections.min(members);
        facing=world.getBlockState(first).getValue(BlockProgrammableWall.FACING);
        right=facing.rotateY();up=shallow?facing.getOpposite():EnumFacing.UP;
        int minimum=axis(first,right),maximum=minimum,minY=axis(first,up),maxY=minY;
        for (BlockPos member : members) {
            int coordinate = axis(member, right);
            minimum = Math.min(minimum, coordinate); maximum = Math.max(maximum, coordinate);
            minY = Math.min(minY, axis(member, up)); maxY = Math.max(maxY, axis(member, up));
        }
        boolean capped = members.size() >= LoadedPlaneConnections.LIMIT;
        if (capped) {
            for (BlockPos pos : members) groups.put(pos.toImmutable(),
                    new PortholeGroup(axis(pos, right), axis(pos, up), 1, 1, right, up,
                            tile.getPortholeShape(), extraBorder));
            return groups;
        }
        if ((long) (maximum - minimum + 1) * (maxY - minY + 1) != members.size()) {
            Map<Long, BlockPos> positions = new HashMap<>();
            for (BlockPos pos : members)
                positions.put(PortholeRectangles.cell(axis(pos, right), axis(pos, up)), pos);
            for (PortholeRectangles.Rect rect : PortholeRectangles.partition(positions.keySet())) {
                PortholeGroup part = new PortholeGroup(rect.x, rect.y,
                        rect.width, rect.height, right, up, tile.getPortholeShape(),
                        extraBorder);
                for (int row = rect.y; row < rect.y + rect.height; row++)
                    for (int column = rect.x; column < rect.x + rect.width; column++)
                        groups.put(positions.get(PortholeRectangles.cell(column, row)).toImmutable(), part);
            }
            return groups;
        }
        PortholeGroup group = new PortholeGroup(minimum, minY,
                maximum - minimum + 1, maxY - minY + 1, right, up,
                tile.getPortholeShape(), extraBorder);
        for (BlockPos pos : members) groups.put(pos.toImmutable(), group);
        return groups;
    }

    private static boolean eligiblePorthole(World world, BlockPos pos,
            EnumFacing facing, int depth, net.minecraft.block.Block block, int shape) {
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() != block
                || !(state.getBlock() instanceof BlockProgrammableWall)
                || !((BlockProgrammableWall) state.getBlock()).isPortholeShape()
                || state.getValue(BlockProgrammableWall.FACING) != facing
                || state.getValue(BlockProgrammableWall.DEPTH) != depth) return false;
        net.minecraft.tileentity.TileEntity raw = world.getTileEntity(pos);
        return raw instanceof TileEntityAnimatedScreenSelector
                && ((TileEntityAnimatedScreenSelector) raw).isJoinPortholes()
                && ((TileEntityAnimatedScreenSelector) raw).getPortholeShape() == shape;
    }

    /** Uploads reconstructed pixels and releases them immediately afterward.
     * Resource reloads decode them again, just like a normal SimpleTexture. */
    private static class CompactAnimationTexture extends AbstractTexture {
        private final String pathRoot;
        private int frameCount;

        CompactAnimationTexture(String pathRoot) {
            this.pathRoot = pathRoot;
        }

        @Override public void loadTexture(IResourceManager manager) throws IOException {
            DecodedAnimation decoded = decodeCompactAnimation(manager, pathRoot);
            frameCount = decoded.frameCount;
            deleteGlTexture();
            TextureUtil.uploadTextureImageAllocate(getGlTextureId(), decoded.image,
                    false, false);
        }
    }

    private static class DecodedAnimation {
        final BufferedImage image;
        final int frameCount;

        DecodedAnimation(BufferedImage image, int frameCount) {
            this.image = image;
            this.frameCount = frameCount;
        }
    }

    private static synchronized AnimData animData(String screenId) {
        screenId=ScreenHousingTextures.canonicalScreen(screenId);
        AnimData cached=ANIM_CACHE.get(screenId);
        return cached!=null?cached:animation(screenId,TEX_ROOT+screenId);
    }

    private static synchronized AnimData animation(String key,String pathRoot){
        AnimData data = ANIM_CACHE.get(key);
        if (data == null) {
            data = loadCompactAnimation(key,pathRoot);
            ANIM_CACHE.put(key, data);
        }
        return data;
    }

    private static synchronized AnimData inputAnimData(String id) {
        id=ScreenHousingTextures.canonicalInput(id);
        AnimData cached=INPUT_ANIM_CACHE.get(id);
        if(cached==null){cached=animation("input_"+id,TEX_ROOT+"console_inputs/"+id);INPUT_ANIM_CACHE.put(id,cached);}
        return cached;
    }

    private static AnimData loadCompactAnimation(String cacheName, String pathRoot) {
        try {
            ResourceLocation texture = new ResourceLocation(VandorLabs.MODID,
                    "compact_animation/" + cacheName);
            CompactAnimationTexture compact = new CompactAnimationTexture(pathRoot);
            if (!Minecraft.getMinecraft().getTextureManager().loadTexture(texture, compact)) {
                throw new IOException("texture manager rejected compact animation");
            }
            return new AnimData(texture, compact.frameCount);
        } catch (Exception e) {
            org.apache.logging.log4j.LogManager.getLogger("vandorlabs").warn("Cannot load animation {}; using static artwork until resource reload", cacheName, e);
            return new AnimData(new ResourceLocation(VandorLabs.MODID,pathRoot+"_static.png"),1);
        }
    }

    private static DecodedAnimation decodeCompactAnimation(IResourceManager manager,
            String pathRoot) throws IOException {
        ResourceLocation packed = new ResourceLocation(VandorLabs.MODID,
                pathRoot + "_animated.anim");
        ResourceLocation baseLocation = new ResourceLocation(VandorLabs.MODID,
                pathRoot + "_static.png");
        ResourceLocation stripLocation=new ResourceLocation(VandorLabs.MODID,pathRoot+"_animated.png");
        // Layered company artwork retains straight alpha; legacy compact RGB deltas remain unchanged.
        try{manager.getResource(stripLocation).close();
            try(InputStream baseStream=manager.getResource(baseLocation).getInputStream();InputStream resource=manager.getResource(stripLocation).getInputStream()){
                BufferedImage base=TextureUtil.readBufferedImage(baseStream),strip=TextureUtil.readBufferedImage(resource);
                if(base==null||strip==null||strip.getWidth()!=base.getWidth()||strip.getHeight()%base.getHeight()!=0||strip.getHeight()/base.getHeight()>64||strip.getHeight()/base.getHeight()<2||strip.getWidth()>128||base.getHeight()>128)throw new IOException("Invalid layered animation dimensions");
                return new DecodedAnimation(strip,strip.getHeight()/base.getHeight());
            }
        }catch(java.io.FileNotFoundException absentLayeredStrip){/* Existing compact animations use the original decoder. */}
        try(InputStream baseStream=manager.getResource(baseLocation).getInputStream();
                InputStream resource=manager.getResource(packed).getInputStream()){
            BufferedImage base = TextureUtil.readBufferedImage(baseStream);
            CompactAnimationDecoder.Result decoded = CompactAnimationDecoder.decode(base, resource);
            return new DecodedAnimation(decoded.strip, decoded.frameCount);
        }
    }

    @Override
    public void renderTileEntityFast(TileEntityAnimatedScreenSelector tile, double x, double y,
            double z, float partialTicks, int destroyStage, float alpha, BufferBuilder buffer) {
        IBlockState state=tile.getWorld().getBlockState(tile.getPos());
        if(state.getBlock() instanceof BlockProgrammableWall){
            if(WallChunkBake.covered(tile,state))return;
            TextureAtlasSprite wall=wallSprite(tile),metal=Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(tile.frameAppearance.interior("vandorlabs:blocks/programmable_glass/metal_side"));
            StaticSurfaceMesh mesh=DiagonalWallMeshCache.get(tile,state,wall,metal,null);
            if(tile.getMainTextureLayout()!=0)mesh=GlassSurfaceMapping.map(mesh,wall,GlassSurfaceGroups.mainLayout(tile),false,0,0,tile.getMainTextureLayout());
            int rotation=((int)(180-state.getValue(BlockProgrammableWall.FACING).getHorizontalAngle())/90)&3;
            if(!((BlockProgrammableWall)state.getBlock()).isDiagonalShape()&&((BlockProgrammableWall)state.getBlock()).flatCorner(state,tile.getWorld(),tile.getPos())==null){
                double offset=com.vandorlabs.blocks.PanelDepth.offset(state.getValue(BlockProgrammableWall.DEPTH))/16D;
                switch(rotation){case 0:z+=offset;break;case 1:x+=offset;break;case 2:z-=offset;break;default:x-=offset;break;}
            }
            buffer.setTranslation(0,0,0);mesh.drawPlaced(buffer,x,y,z,rotation,tile.getWorld().getCombinedLight(tile.getPos(),0));return;
        }
        ProgrammableSolidRenderer.emit(tile, x, y, z, buffer);
    }

    @Override
    public void render(TileEntityAnimatedScreenSelector te, double x, double y, double z,
            float partialTicks, int destroyStage, float alpha) {
        if (te.getWorld() == null) {
            return;
        }
        IBlockState state = te.getWorld().getBlockState(te.getPos());
        if(te.isInvalid()||state.getBlock()!=te.getBlockType())return;
        if(te instanceof com.vandorlabs.tiles.TileEntityDisplayArm){
            renderDisplayArm((com.vandorlabs.tiles.TileEntityDisplayArm)te,x,y,z);
            return;
        }
        ScreenChipRenderer.reader(te,state,x,y,z,partialTicks);
        if(state.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass || state.getBlock() instanceof BlockProgrammableWall&&((BlockProgrammableWall)state.getBlock()).isPortholeShape())if(GlazingRenderOrder.handle(te,x,y,z,partialTicks,destroyStage,alpha))return;
        if(te.initializeDisplayArtwork(state.getBlock()))com.vandorlabs.tiles.GlassMaterials.changed();
        boolean fluidPass=te.isWaterlogged()&&com.vandorlabs.blocks.WaterloggedParts.supports(state)&&net.minecraftforge.client.MinecraftForgeClient.getRenderPass()==1;
        if(fluidPass&&!(state.getBlock() instanceof BlockProgrammableWall))WaterloggedRenderer.render(te,x,y,z);
        if (!(state.getBlock() instanceof BlockAnimatedScreenSelector)) {
            return;
        }
        if (state.getBlock().getClass() == com.vandorlabs.blocks.BlockProgrammableBlock.class
                || state.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableSlab)
            return; // These housings are cached in the chunk mesh.
        if (state.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableCornerWall) {
            renderCornerWall(te, state, x, y, z);
            return;
        }
        if (state.getBlock() instanceof BlockProgrammableWall) {
            renderProgrammableWall(te, state, x, y, z);
            if(fluidPass)WaterloggedRenderer.render(te,x,y,z);
            if(te.showsGlassVehicleDisplay())GlassVehicleDisplayRenderer.diagonal(te,state,x,y,z);
            return;
        }
        if (state.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableLight) {
            com.vandorlabs.tiles.TileEntityProgrammableLight light =
                    (com.vandorlabs.tiles.TileEntityProgrammableLight) te;
            beginLightTransform(x, y, z, state.getValue(BlockAnimatedScreenSelector.FACING));
            GlStateManager.disableLighting();
            bindAtlas();
            setNeighborWorldLight(te);
            TextureAtlasSprite housing = wallSprite(te);
            TextureAtlasSprite face = Minecraft.getMinecraft().getTextureMapBlocks()
                    .getAtlasSprite(light.activeFaceTexture());
            // Cull outward back faces so hidden rear housing cannot compete
            // with the artwork when distance reduces depth-buffer precision.
            GlStateManager.enableCull();
            GlStateManager.cullFace(GlStateManager.CullFace.BACK);
            int visible=lightVisibleFaces(light,state.getValue(BlockAnimatedScreenSelector.FACING));
            net.minecraft.util.math.AxisAlignedBB box=com.vandorlabs.blocks.ProgrammableLightShape.local(state,light.isSmallInput());
            double minX=box.minX*16,maxX=box.maxX*16,minY=box.minY*16,maxY=box.maxY*16,minZ=box.minZ*16,maxZ=box.maxZ*16;
            renderLightHousing(housing,visible,minX,minY,minZ,maxX,maxY,maxZ,light.getMainTextureLayout());
            if ((visible & (1 << EnumFacing.NORTH.getIndex())) != 0)
                renderProgrammableLightFace(face, lightGroup(light, state), te.getPos(),minX,maxX,minY,maxY,minZ);
            GlStateManager.cullFace(GlStateManager.CullFace.BACK);
            GlStateManager.enableLighting();
            endLocalTransform();
            return;
        }
        if (state.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableSlab) {
            beginLocalTransform(x, y, z, state.getValue(BlockAnimatedScreenSelector.FACING));
            GlStateManager.disableLighting();
            bindAtlas();
            setNeighborWorldLight(te);
            boolean upper = state.getValue(com.vandorlabs.blocks.BlockProgrammableSlab.HALF)
                    == net.minecraft.block.BlockSlab.EnumBlockHalf.TOP;
            renderSlab(wallSprite(te), upper, te.getMainTextureLayout());
            GlStateManager.enableLighting();
            endLocalTransform();
            return;
        }
        if (state.getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableBlock) {
            beginLocalTransform(x, y, z, state.getValue(BlockAnimatedScreenSelector.FACING));
            GlStateManager.disableLighting();
            bindAtlas();
            setNeighborWorldLight(te);
            if(te instanceof com.vandorlabs.tiles.TileEntityProgrammableTrigger){
                com.vandorlabs.tiles.TileEntityProgrammableTrigger trigger=(com.vandorlabs.tiles.TileEntityProgrammableTrigger)te;
                int choice=trigger.getVisibleTexture();
                int front=1<<EnumFacing.NORTH.getIndex();
                if(trigger.isFrontOnly()){
                    TextureAtlasSprite sides=Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(ScreenHousingTextures.texture(trigger.getSidesTexture()));
                    drawWallMesh(sides,SelectorHousingMeshes.cubeFaces(63&~front,te.getMainTextureLayout(),UnifiedTextureSprites.aspect(sides)));
                }
                {TextureAtlasSprite sprite=Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(ScreenHousingTextures.texture(choice));drawWallMesh(sprite,SelectorHousingMeshes.cubeFaces(trigger.isFrontOnly()?front:63,te.getMainTextureLayout(),UnifiedTextureSprites.aspect(sprite)));}
            }else renderHousingBox(wallSprite(te),0,0,0,16,16,16,te.getMainTextureLayout());
            GlStateManager.enableLighting();
            endLocalTransform();
            return;
        }
        if (state.getBlock() instanceof BlockProgrammableFullInput) {
            EnumFacing facing = state.getValue(BlockProgrammableInput.FACING);
            beginLocalTransform(x, y, z, facing);
            GlStateManager.disableLighting();
            renderFullInput(te, state.getValue(BlockProgrammableInput.KEYBOARD),
                    state.getValue(BlockProgrammableInput.UPPER));
            GlStateManager.enableLighting();
            endLocalTransform();
            return;
        }
        if (state.getBlock() instanceof BlockProgrammableInput) {
            EnumFacing facing = state.getValue(BlockProgrammableInput.FACING);
            beginLocalTransform(x, y, z, facing);
            GlStateManager.disableLighting();
            renderInputHousing(te, state.getValue(BlockProgrammableInput.KEYBOARD),
                    state.getValue(BlockProgrammableInput.UPPER),
                    te.getWallPosition(state.getValue(BlockProgrammableInput.UPPER) ? 2 : 0),
                    te.isSmallInput());
            GlStateManager.enableLighting();
            endLocalTransform();
            return;
        }
        if (state.getBlock() instanceof com.vandorlabs.blocks.BlockDiagonalHalfConsole) {
            beginLocalTransform(x,y,z,state.getValue(BlockAnimatedScreenSelector.FACING));
            GlStateManager.disableLighting();
            boolean ceiling=state.getValue(com.vandorlabs.blocks.BlockDiagonalHalfConsole.UPPER);
            if(com.vandorlabs.blocks.ScreenChipSupport.selected(te)){bindAtlas();setWorldLight(te);renderHousingBox(wallSprite(te),0,ceiling?15:0,0,16,ceiling?16:1,8,te.getSurfaceTextureLayout());}
            GlStateManager.pushMatrix();GlStateManager.translate(0,0,8); GlStateManager.scale(1,.5,.5);
            bindAtlas();setWorldLight(te);drawWallMesh(wallSprite(te),SelectorHousingMeshes.layout(ScreenHousingMesh.diagonal(false),te.getSurfaceTextureLayout(),UnifiedTextureSprites.aspect(wallSprite(te))),ceiling);
            if(te.hasRedstoneScreen(0)||te.hasVehiclePanel(0)||te.hasChipSurface(0)||te.hasNavigation(0)){
                FrameSurfaceRenderer.screen(te,ScreenSurface.quad(ScreenSurface.Kind.DIAGONAL,false),ceiling);
                GlStateManager.popMatrix();redstoneFace(te,0);GlStateManager.enableLighting();endLocalTransform();return;
            }
            double[] uv=bindInput(te,te.getInputPanel());
            com.vandorlabs.render.ScreenSurface.Quad q=com.vandorlabs.render.ScreenSurface.quad(com.vandorlabs.render.ScreenSurface.Kind.DIAGONAL,false);
            BufferBuilder b=Tessellator.getInstance().getBuffer();b.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
            drawDiagonalInputQuad(b,FrameSurfaceRenderer.content(te,q),uv,ceiling);
            GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);GL11.glPolygonOffset(-4,-4);
            Tessellator.getInstance().draw();GL11.glPolygonOffset(0,0);GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
            FrameSurfaceRenderer.screen(te,q,ceiling);
            GlStateManager.popMatrix();GlStateManager.enableLighting();endLocalTransform();return;
        }
        if (state.getBlock() instanceof BlockProgrammableHalfConsole) {
            EnumFacing facing = state.getValue(BlockAnimatedScreenSelector.FACING);
            beginLocalTransform(x, y, z, facing);
            if (te.isCeilingMounted()) GlStateManager.translate(0,0,
                    InputSurfaceLayout.ceilingStart(16,te.getCeilingPosition(1)));
            GlStateManager.disableLighting();
            renderHalfConsole(te);
            GlStateManager.enableLighting();
            endLocalTransform();
            return;
        }
        boolean diagonal = state.getBlock() instanceof BlockProgrammableDiagonalScreen;
        EnumFacing facing = diagonal
                ? state.getValue(BlockProgrammableDiagonalScreen.FACING)
                : state.getValue(BlockAnimatedScreenSelector.FACING);
        boolean diagonalInverted = diagonal
                && state.getValue(BlockProgrammableDiagonalScreen.INVERTED);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        // Centered on all axes: X-rotations for floor/ceiling mounts swing
        // around the block middle, otherwise the quad lands mid-block.
        GlStateManager.translate(0.5D, 0.5D, 0.5D);
        if (facing == EnumFacing.UP) {
            // Local -Z (face normal) -> +Y, local +Y (texture top) -> north,
            // unmirrored viewed from above with north up.
            GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
        } else if (facing == EnumFacing.DOWN) {
            // Local -Z -> -Y, texture top -> north.
            GlStateManager.rotate(-90.0F, 1.0F, 0.0F, 0.0F);
        } else {
            GlStateManager.rotate(180.0F - facing.getHorizontalAngle(), 0.0F, 1.0F, 0.0F);
        }
        GlStateManager.translate(-0.5D, -0.5D, -0.5D);
        GlStateManager.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
        GlStateManager.disableCull();

        GlStateManager.disableLighting();
        if (state.getBlock() instanceof BlockProgrammableConsole) {
            renderConsoleHousing(te);
        } else if (state.getBlock() instanceof BlockProgrammableDiagonalScreen) {
            renderDiagonalHousing(te, diagonalInverted);
        } else {
            bindAtlas();
            setWorldLight(te);
            renderHousingBox(wallSprite(te),0,0,0,16,16,16,te.getSurfaceTextureLayout());
        }
        if(te.getSurfaceTexture(0)==TileEntityAnimatedScreenSelector.REDSTONE_SURFACE||te.hasVehiclePanel(0)||te.hasChipSurface(0)||te.hasNavigation(0)){
            redstoneFace(te,0);
            FrameSurfaceRenderer.screen(te,com.vandorlabs.blocks.RedstoneScreenInteractions.surface(state,te,0));
            GlStateManager.enableLighting();GlStateManager.enableCull();GlStateManager.popMatrix();return;
        }
        int mode = te.getEffectiveMode();
        boolean off = mode == TileEntityAnimatedScreenSelector.MODE_OFF;

        int surfaceChoice=te.getSurfaceTexture(0);
        float vTop=0,vBottom=1,uMin=0,uMax=1;
        if(surfaceChoice>=0){
            // A configured surface replaces the legacy artwork. Loading/binding
            // that hidden animation first can stall both main and shadow passes.
            double[] uv=bindSurface(te,0,surfaceChoice);
            vTop=(float)uv[0];vBottom=(float)uv[1];uMin=(float)uv[2];uMax=(float)uv[3];
        }else{
            String screenId=te.getSelectedScreen();
            if(!ModBlocks.DISPLAY_SCREEN_IDS.contains(screenId))screenId=ScreenHousingTextures.canonicalScreen("engineering_screen");
            ResourceLocation texture;
            if(off){
                texture=ScreenTextureLocations.off(false);
            }else if(mode==TileEntityAnimatedScreenSelector.MODE_ANIMATED){
                AnimData data=animData(screenId);
                texture=data.texture;
                int frame=AnimationFrames.frame(te.getWorld().getTotalWorldTime(),te.getAnimationSpeedTicks(),data.frameCount);
                // Global phase keeps adjoining L/R artwork synchronized.
                vTop=(float)AnimationFrames.top(frame,data.frameCount);
                vBottom=(float)AnimationFrames.bottom(frame,data.frameCount);
            }else texture=ScreenTextureLocations.stationary(screenId);
            if("engineering_screen".equals(screenId)){
                float span=vBottom-vTop;vTop+=span/16;vBottom-=span/16;uMin=1F/16;uMax=15F/16;
            }
            bindTexture(texture);
        }

        float lightU;
        float lightV;
        if (off) {
            int combined = te.getWorld().getCombinedLight(te.getPos(), 0);
            lightU = (float) (combined % 65536);
            lightV = (float) (combined / 65536);
        } else {
            // Screens glow: fullbright when lit.
            lightU = 240.0F;
            lightV = 240.0F;
        }

        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightU, lightV);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, BlockSurfaceFormat.get());
        // U runs 1->0 toward +X so paint reads like a vanilla north face.
        // Diagonal artwork lies on the housing plane; depth bias makes it win
        // the depth test without opening a visible slit along the side.
        ScreenSurface.Kind surface=state.getBlock() instanceof BlockProgrammableConsole
                ?ScreenSurface.Kind.CONSOLE:state.getBlock() instanceof BlockProgrammableDiagonalScreen
                ?ScreenSurface.Kind.DIAGONAL:ScreenSurface.Kind.FLAT;
        ScreenSurface.Quad quad=com.vandorlabs.blocks.RedstoneScreenInteractions.surface(state,te,0);
        if(te.frameAppearance.displayFit&&!te.splitDisplay()){GlassSurfaceGroups.Layout group=ScreenSurfaceGroups.layout(te);{float du=(uMax-uMin)/group.columns,dv=((float)vBottom-(float)vTop)/group.rows;uMax=uMin+(group.columns-group.column)*du;uMin+=(group.columns-group.column-1)*du;vBottom=vTop+(group.rows-group.row)*dv;vTop+=(group.rows-group.row-1)*dv;}}
        if(te.splitDisplay()){drawSplitScreen(te,quad,buf);}else drawScreenQuad(buf,FrameSurfaceRenderer.content(te,quad),uMin,uMax,vTop,vBottom,false);
        if (surface==ScreenSurface.Kind.DIAGONAL) {
            GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
            GL11.glPolygonOffset(-4.0F,-4.0F);
        }
        tess.draw();
        if (surface==ScreenSurface.Kind.DIAGONAL) {
            GL11.glPolygonOffset(0.0F,0.0F);
            GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        }
        FrameSurfaceRenderer.screen(te,quad);
        GlStateManager.enableLighting();

        GlStateManager.enableCull();
        GlStateManager.popMatrix();
    }

    private static final Map<com.vandorlabs.display.DisplayArmGeometry,java.nio.FloatBuffer> ARM_POSES=new java.util.WeakHashMap<>();

    /** Mount geometry is in block space; only the display surfaces receive the display pose. */
    private static void renderDisplayArm(com.vandorlabs.tiles.TileEntityDisplayArm tile,double x,double y,double z){
        com.vandorlabs.display.DisplayArmGeometry geometry=tile.geometry();
        java.nio.FloatBuffer pose=ARM_POSES.get(geometry);
        if(pose==null){
            com.vandorlabs.display.DisplayArmGeometry.Pose p=geometry.display;
            pose=org.lwjgl.BufferUtils.createFloatBuffer(16);
            pose.put(new float[]{(float)p.xAxis.x,(float)p.xAxis.y,(float)p.xAxis.z,0,
                    (float)p.yAxis.x,(float)p.yAxis.y,(float)p.yAxis.z,0,
                    (float)p.zAxis.x,(float)p.zAxis.y,(float)p.zAxis.z,0,
                    (float)p.center.x,(float)p.center.y,(float)p.center.z,1}).flip();
            ARM_POSES.put(geometry,pose);
        }
        GlStateManager.pushMatrix();
        try{
            GlStateManager.translate(x,y,z);
            GlStateManager.scale(1D/16,1D/16,1D/16);
            GlStateManager.disableLighting();
            GlStateManager.enableCull();
            GlStateManager.color(1,1,1,1);
            bindAtlas();setWorldLight(tile);
            BufferBuilder buffer=Tessellator.getInstance().getBuffer();
            buffer.setTranslation(0,0,0);
            buffer.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
            DisplayArmMesh.draw(buffer,geometry,wallSprite(tile),Minecraft.getMinecraft().getTextureMapBlocks()
                    .getAtlasSprite("vandorlabs:blocks/screen_white"),tile.getWorld().getCombinedLight(tile.getPos(),0));
            Tessellator.getInstance().draw();
            pose.rewind();GlStateManager.multMatrix(pose);
            for(int slot=0;slot<(geometry.settings.input?2:1);slot++){
                ScreenSurface.Quad quad=geometry.surface(slot);
                if(!redstoneFace(tile,slot)){
                    double[] uv=slot==0?bindScreenSurfaceNative(tile):bindInput(tile,tile.getInputPanel(),1);
                    if(tile.effectiveMode(slot)==TileEntityAnimatedScreenSelector.MODE_OFF)setWorldLight(tile);
                    else OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,240,240);
                    buffer.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
                    if(slot==0&&tile.splitDisplay())drawSplitScreen(tile,FrameSurfaceRenderer.content(tile,quad),buffer);
                    else{
                        double u0=uv.length>2?uv[2]:0,u1=uv.length>2?uv[3]:1;
                        drawScreenQuad(buffer,FrameSurfaceRenderer.content(tile,quad),slot==0?u0:u1,slot==0?u1:u0,uv[0],uv[1],false);
                    }
                    Tessellator.getInstance().draw();
                }
                FrameSurfaceRenderer.screen(tile,quad);
            }
        }finally{
            GlStateManager.color(1,1,1,1);
            GlStateManager.enableLighting();GlStateManager.enableCull();
            GlStateManager.popMatrix();
        }
    }

    private static void beginLocalTransform(double x, double y, double z,
            EnumFacing facing) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5D, y + 0.5D, z + 0.5D);
        GlStateManager.rotate(180.0F - facing.getHorizontalAngle(), 0, 1, 0);
        GlStateManager.translate(-0.5D, -0.5D, -0.5D);
        GlStateManager.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
        GlStateManager.disableCull();
    }

    private static void beginLightTransform(double x, double y, double z,
            EnumFacing facing) {
        if (facing.getAxis().isHorizontal()) {
            beginLocalTransform(x, y, z, facing);
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + .5D, y + .5D, z + .5D);
        GlStateManager.rotate(facing == EnumFacing.UP ? 90F : -90F, 1, 0, 0);
        GlStateManager.translate(-.5D, -.5D, -.5D);
        GlStateManager.scale(1F / 16F, 1F / 16F, 1F / 16F);
        GlStateManager.disableCull();
    }

    private static void endLocalTransform() {
        GlStateManager.enableCull();
        GlStateManager.popMatrix();
    }

    /** Thin wall-mounted panel or folded-out half-depth keyboard shelf. */
    private static void renderInputHousing(TileEntityAnimatedScreenSelector te,
            boolean keyboard, boolean upper, int wallPosition, boolean small) {
        Minecraft mc = Minecraft.getMinecraft();
        bindAtlas();
        setWorldLight(te);
        TextureAtlasSprite wall = wallSprite(te);
        InputSurfaceLayout.Mounted layout=te.isCeilingMounted()
                ?InputSurfaceLayout.ceilingInput(false,small,te.getCeilingPosition(2))
                :InputSurfaceLayout.halfInput(keyboard,upper,wallPosition,small);
        renderHousingBox(wall,layout.housing.x0,layout.housing.y0,layout.housing.z0,
                layout.housing.x1,layout.housing.y1,layout.housing.z1,te.getSurfaceTextureLayout());
        if(!redstoneFace(te,0))drawInputSurface(te,layout.surface,bindInput(te,te.getInputPanel()));FrameSurfaceRenderer.screen(te,ScreenSurface.input(layout.surface));
    }

    /** Full-square screen surface using the half-input's mount/fold state. */
    private static void renderFullInput(TileEntityAnimatedScreenSelector te,
            boolean keyboard, boolean upper) {
        Minecraft mc = Minecraft.getMinecraft();
        bindAtlas();
        setWorldLight(te);
        TextureAtlasSprite wall = wallSprite(te);
        InputSurfaceLayout.Mounted layout=te.isCeilingMounted()
                ?InputSurfaceLayout.ceilingInput(true,te.isSmallInput(),te.getCeilingPosition(1))
                :InputSurfaceLayout.fullInput(keyboard,upper,te.isSmallInput());
        bindAtlas();
        renderHousingBox(wall,layout.housing.x0,layout.housing.y0,layout.housing.z0,
                layout.housing.x1,layout.housing.y1,layout.housing.z1,te.getSurfaceTextureLayout());
        if(!redstoneFace(te,0)){if(te.splitDisplay()){BufferBuilder split=Tessellator.getInstance().getBuffer();split.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());drawSplitScreen(te,ScreenSurface.input(layout.surface),split);Tessellator.getInstance().draw();}else drawInputSurface(te,layout.surface,bindScreenSurface(te));}FrameSurfaceRenderer.screen(te,ScreenSurface.input(layout.surface));
    }

    /** Bind a regular full-height programmable animation and return its V range. */
    private static double[] bindScreenSurface(TileEntityAnimatedScreenSelector te) {
        double[] uv=bindScreenSurfaceNative(te);if(!te.frameAppearance.displayFit)return uv;
        GlassSurfaceGroups.Layout group=ScreenSurfaceGroups.layout(te);
        double u0=uv.length>2?uv[2]:0,u1=uv.length>2?uv[3]:1,du=(u1-u0)/group.columns,dv=(uv[1]-uv[0])/group.rows;
        return new double[]{uv[0]+(group.rows-group.row-1)*dv,uv[0]+(group.rows-group.row)*dv,u0+group.column*du,u0+(group.column+1)*du};
    }
    private static double[] bindScreenSurfaceNative(TileEntityAnimatedScreenSelector te) {
        if(te.getSurfaceTexture(0)>=0)return bindSurface(te,0);
        String id = te.getSelectedScreen();
        if (!ModBlocks.DISPLAY_SCREEN_IDS.contains(id)) id = ScreenHousingTextures.canonicalScreen("engineering_screen");
        int mode = te.getEffectiveMode();
        ResourceLocation texture;
        double vTop = 0;
        double vBottom = 1;
        if (mode == TileEntityAnimatedScreenSelector.MODE_OFF) {
            texture = ScreenTextureLocations.off(false);
            setWorldLight(te);
        } else if (mode == TileEntityAnimatedScreenSelector.MODE_ANIMATED) {
            AnimData data = animData(id);
            int frame=AnimationFrames.frame(te.getWorld().getTotalWorldTime(),
                    com.vandorlabs.animation.ScreenBehavior.animationTicks(te.effectiveSpeed(0)),data.frameCount);
            vTop=AnimationFrames.top(frame,data.frameCount);
            vBottom=AnimationFrames.bottom(frame,data.frameCount);
            texture = data.texture;
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        } else {
            texture = ScreenTextureLocations.stationary(id);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
        double[] uv=new double[]{vTop,vBottom,0,1};if("engineering_screen".equals(id))engineeringBody(uv);return uv;
    }

    /** Existing console layout compressed to half height, with input art on
     * both independently selectable surfaces. */
    private static void renderHalfConsole(TileEntityAnimatedScreenSelector te) {
        Minecraft mc = Minecraft.getMinecraft();
        bindAtlas();
        setWorldLight(te);
        TextureAtlasSprite wall = wallSprite(te);
        renderHousingBox(wall,0,0,0,16,1,16,te.getSurfaceTextureLayout());
        drawWallMesh(wall,SelectorHousingMeshes.layout(ScreenHousingMesh.halfConsole(),te.getSurfaceTextureLayout(),UnifiedTextureSprites.aspect(wall)));

        if(com.vandorlabs.blocks.ScreenChipSupport.selected(te)){
            ScreenSurface.Quad deck=com.vandorlabs.blocks.ScreenChipSupport.deck();if(!redstoneFace(te,0)){double[] uv=bindInput(te,te.getInputPanel());double right=uv.length>2?uv[3]:1,left=uv.length>2?uv[2]:0;
            BufferBuilder b=Tessellator.getInstance().getBuffer();b.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());drawScreenQuad(b,FrameSurfaceRenderer.content(te,deck),right,left+(right-left)*.40,uv[0],uv[1],false);Tessellator.getInstance().draw();}FrameSurfaceRenderer.screen(te,deck);
        }else{if(!redstoneFace(te,0))drawInputSurface(te,InputSurfaceLayout.halfConsoleFront(),bindInput(te,te.getInputPanel()));FrameSurfaceRenderer.screen(te,ScreenSurface.input(InputSurfaceLayout.halfConsoleFront()));}
        if(!redstoneFace(te,1))drawInputSurface(te,InputSurfaceLayout.halfConsoleRear(),bindInput(te,te.getSecondaryInputPanel(),1));FrameSurfaceRenderer.screen(te,ScreenSurface.input(InputSurfaceLayout.halfConsoleRear()));
    }

    private static boolean redstoneFace(TileEntityAnimatedScreenSelector tile,int slot){
        if(tile.hasNavigation(slot)){NavigationMapRenderer.display(tile,slot);return true;}
        if(tile.hasChipSurface(slot)){ScreenChipRenderer.display(tile,tile.getWorld().getBlockState(tile.getPos()),slot);return true;}
        if(tile.hasVehiclePanel(slot)){RedstoneScreenRenderer.drawVehicle(tile,tile.getWorld().getBlockState(tile.getPos()),slot);return true;}
        if(tile.getSurfaceTexture(slot)!=TileEntityAnimatedScreenSelector.REDSTONE_SURFACE)return false;
        RedstoneScreenRenderer.draw(tile.redstoneScreen(slot),tile.getWorld().getBlockState(tile.getPos()));return true;
    }
    private static void drawSplitScreen(TileEntityAnimatedScreenSelector tile,ScreenSurface.Quad quad,BufferBuilder buffer){
        Tessellator.getInstance().draw();
        // Interactive halves stay on their host block so each has its own touch targets.
        boolean interactive=tile.hasInteractiveSplit();
        quad=tile.hasSplitRedstone()?com.vandorlabs.blocks.RedstoneScreenInteractions.splitSurface(tile,quad):FrameSurfaceRenderer.content(tile,quad);
        GlassSurfaceGroups.Layout layout=tile.frameAppearance.displayFit&&!interactive?ScreenSurfaceGroups.layout(tile):new GlassSurfaceGroups.Layout(0,0,1,1);
        int n=layout.rows;boolean middle=(n&1)!=0&&layout.row==n/2,input=tile.getBlockType() instanceof BlockProgrammableInput;
        for(int half=0;half<2;half++){
            boolean upper=layout.row>=n/2;if(!middle&&((half==0)!=upper))continue;
            double localTop=middle&&half==1?.5:0,localBottom=middle&&half==0?.5:1;
            ScreenSurface.Quad part=middle?ScreenSurface.half(quad,half==0):quad;
            int choice=half==0?tile.frameAppearance.splitTop:tile.frameAppearance.splitBottom;
            if(FrameAppearance.redstoneSplit(choice)&&interactive){
                int slot=half==0?TileEntityAnimatedScreenSelector.SPLIT_TOP:TileEntityAnimatedScreenSelector.SPLIT_BOTTOM;
                RedstoneScreenRenderer.draw(tile.redstoneScreen(slot),tile.getWorld().getBlockState(tile.getPos()),part);
                continue;
            }
            if(FrameAppearance.vehicleSplit(choice)&&tile.hasSplitVehiclePanel(0)){
                RedstoneScreenRenderer.drawVehicle(tile,part,com.vandorlabs.screen.ScreenControlLayout.HALF_HEIGHT,com.vandorlabs.screen.VehicleInstrument.forChoice(choice));
                continue;
            }
            if(choice<0)choice=tile.getSurfaceTexture(0)>=0?tile.getSurfaceTexture(0):ScreenHousingTextures.screenIndex(tile.getSelectedScreen()+"_static");
            double[] uv=bindDisplay(tile,choice,tile.getEffectiveMode()!=TileEntityAnimatedScreenSelector.MODE_OFF,tile.getEffectiveMode()==TileEntityAnimatedScreenSelector.MODE_ANIMATED,tile.getAnimationSpeedIndex());
            buffer.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());if(engineeringChoice(choice))engineeringBody(uv);else if(unpairedInputChoice(choice))insetBody(uv,1D/32);
            double du=uv[3]-uv[2],dv=uv[1]-uv[0],left=input?(double)layout.column/layout.columns:(double)(layout.columns-layout.column)/layout.columns,right=input?(double)(layout.column+1)/layout.columns:(double)(layout.columns-layout.column-1)/layout.columns;
            double top=(layout.rows-layout.row-1+localTop)*2/n-half,bottom=(layout.rows-layout.row-1+localBottom)*2/n-half;
            drawScreenQuad(buffer,part,uv[2]+right*du,uv[2]+left*du,uv[0]+top*dv,uv[0]+bottom*dv,false);
            Tessellator.getInstance().draw();
        }
        bindAtlas();buffer.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
    }

    static void drawDiagonalInputQuad(BufferBuilder buffer,ScreenSurface.Quad quad,double[] uv,boolean ceiling){
        // Static/custom controls bind the shared atlas; animated controls bind a
        // standalone strip. Retain both U endpoints returned by either source.
        drawScreenQuad(buffer,quad,uv.length>2?uv[2]:0,uv.length>2?uv[3]:1,uv[0],uv[1],ceiling);
    }

    private static void drawInputSurface(TileEntityAnimatedScreenSelector tile,InputSurfaceLayout.Quad quad,double[] uv) {
        Tessellator tess=Tessellator.getInstance();
        BufferBuilder buf=tess.getBuffer();
        buf.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
        ScreenSurface.Quad content=FrameSurfaceRenderer.content(tile,ScreenSurface.input(quad));
        drawScreenQuad(buf,content,uv.length>2?uv[3]:1,uv.length>2?uv[2]:0,uv[0],uv[1],false);
        tess.draw();
    }

    static void drawInputQuad(BufferBuilder buf,InputSurfaceLayout.Quad quad,double[] uv) {
        for (InputSurfaceLayout.Vertex vertex:quad.vertices) {
            double v=uv[0]+vertex.v*(uv[1]-uv[0]);
            double u=uv.length==4?uv[2]+vertex.u*(uv[3]-uv[2]):vertex.u;
            WorldSurface.vertex(buf,vertex.x,vertex.y,vertex.z,u,v,quad.nx,quad.ny,quad.nz);
        }
    }

    private static boolean unpairedInput(String id){return id.equals("analysis_framed_gas_giant")||id.equals("analysis_framed_ice_planet")||id.equals("analysis_framed_surface_map")||id.equals("analysis_framed_terrestrial");}
    private static boolean unpairedInputChoice(int choice){com.google.gson.JsonObject e=ScreenHousingTextures.entry(choice);if(e==null)return false;String source=e.get("source").getAsString();return source.startsWith("console_inputs/")&&source.endsWith("_static")&&unpairedInput(source.substring(15,source.length()-7));}
    private static double[] inputBody(String id,double top,double bottom){if(!unpairedInput(id))return new double[]{top,bottom};double[] uv={top,bottom,0,1};insetBody(uv,1D/32);return uv;}
    private static void insetBody(double[] uv,double fraction){double height=(uv[1]-uv[0])*fraction,width=(uv[3]-uv[2])*fraction;uv[0]+=height;uv[1]-=height;uv[2]+=width;uv[3]-=width;}
    private static boolean engineeringChoice(int choice){com.google.gson.JsonObject entry=ScreenHousingTextures.entry(ScreenHousingTextures.canonicalChoice(choice));return entry!=null&&"engineering_screen_static".equals(entry.get("source").getAsString());}
    private static void engineeringBody(double[] uv){insetBody(uv,1D/16);}
    private static double[] bindSurface(TileEntityAnimatedScreenSelector te,int slot) {
        return bindSurface(te,slot,te.getSurfaceTexture(slot));
    }
    private static double[] bindSurface(TileEntityAnimatedScreenSelector te,int slot,int choice) {
        if("Screens".equals(ScreenHousingTextures.category(choice)))return bindDisplay(te,choice,te.effectiveMode(slot)!=TileEntityAnimatedScreenSelector.MODE_OFF,te.effectiveMode(slot)==TileEntityAnimatedScreenSelector.MODE_ANIMATED,te.effectiveSpeed(slot));
        if(slot==te.activationSurfaceSlot()&&te.activation.mode>0&&te.effectiveMode(slot)==TileEntityAnimatedScreenSelector.MODE_OFF)return bindDisplay(te,choice,false,false,1);
        bindAtlas();TextureAtlasSprite sprite=Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(ScreenHousingTextures.texture(choice));
        setWorldLight(te);double[] uv={sprite.getMinV(),sprite.getMaxV(),sprite.getMinU(),sprite.getMaxU()};if(engineeringChoice(choice))engineeringBody(uv);else if(unpairedInputChoice(choice))insetBody(uv,1D/32);return uv;
    }
    static double[] bindCockpit(com.vandorlabs.tiles.TileEntityCockpit tile,com.vandorlabs.tiles.TileEntityCockpit.Display screen){
        return bindDisplay(tile,screen.texture,screen.active,screen.animated,screen.speed);
    }
    private static String animationId(String source) {
        int start=source.startsWith("console_inputs/")?15:0;
        int end=source.endsWith("_static")?source.length()-7:source.length();
        return source.substring(start,end);
    }
    static double[] bindDisplay(net.minecraft.tileentity.TileEntity tile,int texture,boolean active,boolean animated,int speed){
        double[] uv=new double[4];
        Minecraft.getMinecraft().getTextureManager().bindTexture(resolveDisplay(tile,texture,active,animated,speed,uv));
        return uv;
    }
    /** Resolve before batching; a first animation load can itself change the bound texture. */
    static ResourceLocation resolveDisplay(net.minecraft.tileentity.TileEntity tile,int texture,boolean active,boolean animated,int speed,double[] uv){
        if(texture>=0)texture=ScreenHousingTextures.clamp(texture);
        uv[0]=0;uv[1]=1;uv[2]=0;uv[3]=1;
        if(texture<0 || !active)return ScreenTextureLocations.off(false);
        com.google.gson.JsonObject entry=ScreenHousingTextures.entry(texture);
        if(animated && entry!=null && "Screens".equals(ScreenHousingTextures.category(texture))){
            String source=entry.get("source").getAsString(),id=animationId(source);
            boolean input=source.startsWith("console_inputs/");
            if(input && TileEntityAnimatedScreenSelector.getInputFrameCount(id)>1 || !input && ModBlocks.DISPLAY_SCREEN_IDS.contains(id)){
                AnimData data=input?inputAnimData(id):animData(id);int frame=AnimationFrames.frame(CockpitVisualMotion.animationTick(tile),com.vandorlabs.animation.ScreenBehavior.animationTicks(speed),data.frameCount);
                uv[0]=AnimationFrames.top(frame,data.frameCount);uv[1]=AnimationFrames.bottom(frame,data.frameCount);return data.texture;
            }
        }
        TextureAtlasSprite sprite=Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(ScreenHousingTextures.fullTexture(texture));
        uv[0]=sprite.getMinV();uv[1]=sprite.getMaxV();uv[2]=sprite.getMinU();uv[3]=sprite.getMaxU();return TextureMap.LOCATION_BLOCKS_TEXTURE;
    }
    private static double[] bindInput(TileEntityAnimatedScreenSelector te,String id){return bindInput(te,id,0);}
    private static double[] bindInput(TileEntityAnimatedScreenSelector te, String id,int slot) {
        if(te.getSurfaceTexture(slot)>=0)return bindSurface(te,slot);
        int mode = te.effectiveMode(slot);
        int frames = TileEntityAnimatedScreenSelector.getInputFrameCount(id);
        String suffix;
        double vTop = 0;
        double vBottom = 1;
        if (mode == TileEntityAnimatedScreenSelector.MODE_OFF) {
            suffix = "_off";
        } else if (mode == TileEntityAnimatedScreenSelector.MODE_ANIMATED && frames > 1) {
            AnimData data = inputAnimData(id);
            int frame=AnimationFrames.frame(te.getWorld().getTotalWorldTime(),
                    com.vandorlabs.animation.ScreenBehavior.animationTicks(te.effectiveSpeed(slot)),data.frameCount);
            vTop=AnimationFrames.top(frame,data.frameCount);
            vBottom=AnimationFrames.bottom(frame,data.frameCount);
            Minecraft.getMinecraft().getTextureManager().bindTexture(data.texture);
            return inputBody(id,vTop,vBottom);
        } else {
            suffix = "_static";
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(RenderIdentifierCache.input(id,suffix.equals("_off")));
        return inputBody(id,vTop,vBottom);
    }

    private static void setWorldLight(TileEntityAnimatedScreenSelector te) {
        int combined = te.getWorld().getCombinedLight(te.getPos(), 0);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,
                combined % 65536, combined / 65536);
    }

    /** A full opaque cube has no useful light value at its own position. */
    private static void setNeighborWorldLight(TileEntityAnimatedScreenSelector te) {
        int combined = neighborLight(te);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, combined & 65535, combined >>> 16);
    }

    static int neighborLight(TileEntityAnimatedScreenSelector te) {
        return com.vandorlabs.blocks.ProgrammableHousingState.neighborLight(te.getWorld(),te.getPos());
    }

    private static void renderWallBox(TextureAtlasSprite wall, double x0, double y0,
            double z0, double x1, double y1, double z1) {
        renderWallBox(wall, wall, true, x0, y0, z0, x1, y1, z1);
    }

    private static void renderSlab(TextureAtlasSprite sprite, boolean upper,
            int layout) {
        drawWallMesh(sprite, SelectorHousingMeshes.layout(ScreenHousingMesh.slab(upper, true),layout,UnifiedTextureSprites.aspect(sprite)));
    }

    private static void renderHousingBox(TextureAtlasSprite sprite,double x0,double y0,double z0,double x1,double y1,double z1,int layout){
        drawWallMesh(sprite,SelectorHousingMeshes.box(x0,y0,z0,x1,y1,z1,layout,UnifiedTextureSprites.aspect(sprite)));
    }

    private static final com.vandorlabs.render.PanelBoxEmitter.Sink<BufferBuilder,TextureAtlasSprite> BOX_MESH=(buffer,sprite,x0,y0,z0,x1,y1,z1,x2,y2,z2,x3,y3,z3)->spriteQuad(buffer,sprite,x0,y0,z0,x1,y1,z1,x2,y2,z2,x3,y3,z3,0,0,16,16);

    /** Broad faces use the selected wall art; exposed thickness uses frame metal. */
    private static void renderWallBox(TextureAtlasSprite face, TextureAtlasSprite side,
            boolean faceAlongZ, double x0, double y0, double z0,
            double x1, double y1, double z1) {
        renderWallBox(face, side, faceAlongZ, x0, y0, z0, x1, y1, z1, true);
    }

    private static void renderWallBox(TextureAtlasSprite face, TextureAtlasSprite side,
            boolean faceAlongZ, double x0, double y0, double z0,
            double x1, double y1, double z1, boolean front) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder b = tess.getBuffer();
        b.begin(GL11.GL_QUADS, BlockSurfaceFormat.get());
        drawWallBox(b,face,side,faceAlongZ,x0,y0,z0,x1,y1,z1,front);
        tess.draw();
    }

    static void drawWallBox(BufferBuilder buffer,TextureAtlasSprite face,TextureAtlasSprite side,
            boolean faceAlongZ,double x0,double y0,double z0,double x1,double y1,double z1,boolean front){
        com.vandorlabs.render.PanelBoxEmitter.box(BOX_MESH,buffer,face,side,faceAlongZ,x0,y0,z0,x1,y1,z1,front);
    }

    /** Draw the console's non-cuboid wall wedge and selectable input deck. */
    private static void renderConsoleHousing(TileEntityAnimatedScreenSelector te) {
        Minecraft mc = Minecraft.getMinecraft();
        bindAtlas();
        int combined = te.getWorld().getCombinedLight(te.getPos(), 0);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,
                (float) (combined % 65536), (float) (combined / 65536));

        TextureAtlasSprite wall = wallSprite(te);
        renderHousingBox(wall,0,0,0,16,1,16,te.getSurfaceTextureLayout());
        drawWallMesh(wall,SelectorHousingMeshes.layout(ScreenHousingMesh.console(),te.getSurfaceTextureLayout(),UnifiedTextureSprites.aspect(wall)));

        // The supplied half-height controls are native 2:1 textures rather
        // than square atlas tiles. Bind them directly so the complete artwork
        // fills the deck without cropping or atlas-induced aspect changes.
        if(com.vandorlabs.blocks.ScreenChipSupport.selected(te)){
            ScreenSurface.Quad deck=com.vandorlabs.blocks.ScreenChipSupport.deck();if(!redstoneFace(te,1)){double[] uv=bindInput(te,te.getInputPanel(),1);double right=uv.length>2?uv[3]:1,left=uv.length>2?uv[2]:0;BufferBuilder b=Tessellator.getInstance().getBuffer();b.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());drawScreenQuad(b,FrameSurfaceRenderer.content(te,deck),right,left+(right-left)*.40,uv[0],uv[1],false);Tessellator.getInstance().draw();}FrameSurfaceRenderer.screen(te,deck);
        }else{if(!redstoneFace(te,1))drawInputSurface(te,InputSurfaceLayout.halfConsoleFront(),bindInput(te,te.getInputPanel(),1));FrameSurfaceRenderer.screen(te,ScreenSurface.input(InputSurfaceLayout.halfConsoleFront()));}
    }

    /** Corner Walls: drawn as global tiles, like Corner Glass, so stacked corners stay visible. */
    @Override public boolean isGlobalRenderer(TileEntityAnimatedScreenSelector te){return CornerGlassRefresh.isCorner(te)||super.isGlobalRenderer(te);}
    private void renderCornerWall(TileEntityAnimatedScreenSelector te,IBlockState state,double x,double y,double z){
        if(net.minecraftforge.client.MinecraftForgeClient.getRenderPass()==1)return;
        com.vandorlabs.blocks.BlockProgrammableCornerWall block=(com.vandorlabs.blocks.BlockProgrammableCornerWall)state.getBlock();
        TextureAtlasSprite wall=wallSprite(te);
        TextureAtlasSprite metal=Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(te.frameAppearance.interior("vandorlabs:blocks/programmable_glass/metal_side"));
        StaticSurfaceMesh mesh=CornerWallMeshes.get(te,wall,metal,block.geometry(state,te),block.joinedEnds(te.getWorld(),te.getPos(),state));
        GlStateManager.pushMatrix();
        GlStateManager.translate(x,y,z);
        GlStateManager.disableCull();GlStateManager.disableLighting();
        bindAtlas();setWorldLight(te);
        BufferBuilder buf=Tessellator.getInstance().getBuffer();
        buf.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
        mesh.draw(buf,(int)OpenGlHelper.lastBrightnessY,(int)OpenGlHelper.lastBrightnessX);
        Tessellator.getInstance().draw();
        GlStateManager.enableLighting();GlStateManager.enableCull();
        GlStateManager.popMatrix();
    }
    private void renderProgrammableWall(TileEntityAnimatedScreenSelector te,
            IBlockState state, double x, double y, double z) {
        if(net.minecraftforge.client.MinecraftForgeClient.getRenderPass()!=1&&WallChunkBake.covered(te,state))return;
        if(((BlockProgrammableWall)state.getBlock()).isPortholeShape()&&PortholeRetained.draw(te,x,y,z))return;
        if(FlatPanelBarRenderer.render(te,state,x,y,z))return;
        BlockProgrammableWall wallBlock = (BlockProgrammableWall) state.getBlock();
        BlockProgrammableWall.FlatCorner flat = wallBlock.flatCorner(state, te.getWorld(), te.getPos());
        beginLocalTransform(x, y, z, state.getValue(BlockProgrammableWall.FACING));
        if (wallBlock instanceof BlockProgrammablePortholeBlock) {
            GlStateManager.translate(0, 0, -24);
            GlStateManager.scale(1, 1, 4);
        } else if (!wallBlock.isDiagonalShape() && flat == null)
            GlStateManager.translate(0, 0, com.vandorlabs.blocks.PanelDepth.offset(
                    state.getValue(BlockProgrammableWall.DEPTH)));
        GlStateManager.disableLighting();
        bindAtlas();
        setWorldLight(te);
        if(wallBlock instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass) {
            TextureAtlasSprite glass=Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(com.vandorlabs.tiles.GlassMaterials.texture(te.getGlassMaterial(),te.getGlassShade(),1,te.getGlassTint()));
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ZERO);
            GlStateManager.alphaFunc(GL11.GL_GREATER,.003F);
            GlStateManager.disableCull();
            BufferBuilder buffer=Tessellator.getInstance().getBuffer();
            int pass=net.minecraftforge.client.MinecraftForgeClient.getRenderPass();
            float opacity=com.vandorlabs.tiles.GlassMaterials.opacity(te.getGlassMaterial(),te.getGlassTint());
            boolean opaque=com.vandorlabs.tiles.GlassMaterials.opaque(te.getGlassMaterial(),te.getGlassTint());
            // Opaque rails belong before the world's translucent water, just like ordinary solids.
            if(te.isGlassFramed()&&pass!=1) {
                GlStateManager.disableBlend();GlStateManager.depthMask(true);GlStateManager.alphaFunc(GL11.GL_GREATER,.1F);
                StaticSurfaceMesh frame=DiagonalWallMeshCache.frame(te,state,glass);
                if(frame!=null){buffer.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());frame.draw(buffer,(int)OpenGlHelper.lastBrightnessY,(int)OpenGlHelper.lastBrightnessX);Tessellator.getInstance().draw();}
                GlStateManager.enableBlend();GlStateManager.alphaFunc(GL11.GL_GREATER,.003F);
            }
            if(pass==0&&!opaque||pass==1&&opaque){GlStateManager.depthMask(true);GlStateManager.enableCull();GlStateManager.alphaFunc(GL11.GL_GREATER,.1F);GlStateManager.disableBlend();GlStateManager.enableLighting();endLocalTransform();return;}
            GlStateManager.depthMask(opaque);
            if(opaque)GlStateManager.disableBlend();
            buffer.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
            StaticSurfaceMesh pane=DiagonalWallMeshCache.get(te,state,glass,glass);
            if(te.getGlassMaterial()>=0)pane=GlassSurfaceMapping.map(pane,glass,GlassSurfaceGroups.layout(te),false,0,0,te.getGlassTextureLayout());
            GlazingDisplay.draw(pane,te,buffer,(int)OpenGlHelper.lastBrightnessY,GlassInsertLighting.block(te,(int)OpenGlHelper.lastBrightnessX),opacity);
            Tessellator.getInstance().draw();
            GlStateManager.depthMask(true);GlStateManager.enableCull();GlStateManager.alphaFunc(GL11.GL_GREATER,.1F);GlStateManager.disableBlend();
            GlStateManager.enableLighting();bindAtlas();endLocalTransform();return;
        }
        TextureAtlasSprite wall = wallSprite(te);
        TextureAtlasSprite metal = Minecraft.getMinecraft().getTextureMapBlocks()
                .getAtlasSprite(te.frameAppearance.interior(wallBlock.isPortholeShape()&&te.getSideTexture()>=0?ScreenHousingTextures.texture(te.getSideTexture()):"vandorlabs:blocks/programmable_glass/metal_side"));
        PortholeHex.Slice porthole = wallBlock.isPortholeShape() && !solidDiagonalPortholeJunction(te,state)
                ? portholeGroup(te, state).slice(te.getPos(),state.getValue(BlockProgrammableWall.FACING).rotateY(),
                        wallBlock.isDiagonalShape() && te.isDiagonalHalfHeight()
                                ? state.getValue(BlockProgrammableWall.FACING).getOpposite() : EnumFacing.UP) : null;
        // Draw glass after all opaque tile housings, so adjacent blocks cannot
        // overwrite an earlier tile's transparent surface at oblique angles.
        int panePass=net.minecraftforge.client.MinecraftForgeClient.getRenderPass();
        boolean solidPane=com.vandorlabs.tiles.GlassMaterials.opaque(te.getGlassMaterial(),te.getGlassTint());
        if(porthole!=null && (panePass<0||panePass==(solidPane?0:1))) {
                GlStateManager.pushMatrix();
                if(flat!=null) {
                    GlStateManager.translate(flat.left(),0,com.vandorlabs.blocks.PanelDepth.offset(state.getValue(BlockProgrammableWall.DEPTH)));
                    GlStateManager.scale((flat.right()-flat.left())/16,1,1);
                }
                renderPortholeGlass(te,state,DiagonalWallMeshCache.glass(te,state,wall,metal,porthole));
                GlStateManager.popMatrix();
        }
        if(panePass==1||wallBlock.isPortholeShape()&&PortholeRetained.handlesHousing(te)){
            GlStateManager.enableLighting();endLocalTransform();return;
        }
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        boolean bentPorthole=flat!=null && wallBlock.isPortholeShape();
        if(bentPorthole) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(flat.left(),0,com.vandorlabs.blocks.PanelDepth.offset(state.getValue(BlockProgrammableWall.DEPTH)));
            GlStateManager.scale((flat.right()-flat.left())/16,1,1);
        }
        buf.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
        StaticSurfaceMesh wallMesh=DiagonalWallMeshCache.get(te,state,wall,metal,porthole);
        if(te.getMainTextureLayout()!=0)wallMesh=GlassSurfaceMapping.map(wallMesh,wall,GlassSurfaceGroups.mainLayout(te),false,0,0,te.getMainTextureLayout());
        wallMesh.draw(buf,
                (int)OpenGlHelper.lastBrightnessY,(int)OpenGlHelper.lastBrightnessX);
        Tessellator.getInstance().draw();
        if(wallBlock.isPortholeShape())PortholeRetained.legacyHousing();
        if(bentPorthole) {
            GlStateManager.popMatrix();
            double near=com.vandorlabs.blocks.PanelDepth.start(state.getValue(BlockProgrammableWall.DEPTH));
            if(flat.frontArm!=null){renderWallBox(wall,metal,false,flat.frontArm,0,0,flat.frontArm+4,16,near,false);PortholeRetained.legacyHousing();}
            if(flat.backArm!=null){renderWallBox(wall,metal,false,flat.backArm,0,near+4,flat.backArm+4,16,16,false);PortholeRetained.legacyHousing();}
        }
        GlStateManager.enableLighting();
        endLocalTransform();
    }

    static DiagonalPortholeMesh portholeMesh(TileEntityAnimatedScreenSelector te,IBlockState state) {
        BlockProgrammableWall wallBlock=(BlockProgrammableWall)state.getBlock();
        return wallBlock.getShape()==BlockProgrammableWall.Shape.DIAGONAL_PORTHOLE
                ? new DiagonalPortholeMesh(BlockProgrammableWall.geometry(te.getWorld(),te.getPos()),
                        state.getValue(BlockProgrammableWall.INVERTED),
                        BlockProgrammableWall.flatEnd(state,te.getWorld(),te.getPos(),false),
                        BlockProgrammableWall.flatEnd(state,te.getWorld(),te.getPos(),true),
                        com.vandorlabs.blocks.DiagonalNeighbourBounds.local(te.getWorld(),te.getPos(),state,BlockProgrammableWall.geometry(te.getWorld(),te.getPos()),16),
                        BlockProgrammableWall.geometry(te.getWorld(),te.getPos())==1?wallBlock.corner(state,te.getWorld(),te.getPos()):null) : null;
    }

    static void drawConfiguredWall(BufferBuilder buf,TileEntityAnimatedScreenSelector te,IBlockState state,
            TextureAtlasSprite wall,TextureAtlasSprite metal,PortholeHex.Slice porthole) {
        BlockProgrammableWall wallBlock=(BlockProgrammableWall)state.getBlock();
        TextureAtlasSprite outer=metal;
        if(wallBlock.isPortholeShape()&&te.frameAppearance.exteriorChoice()!=te.frameAppearance.interior){
            outer=Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(te.frameAppearance.exterior(te.getSideTexture()>=0?ScreenHousingTextures.texture(te.getSideTexture()):"vandorlabs:blocks/programmable_glass/metal_side"));
        }
        if(solidDiagonalPortholeJunction(te,state)) {
            drawConfiguredDiagonalWall(buf,te,state,wall,outer);
            return;
        }
        BlockProgrammableWall.FlatCorner flat=wallBlock.flatCorner(state,te.getWorld(),te.getPos());
        DiagonalPortholeMesh mesh=portholeMesh(te,state);
        double rimDepthUv=wallBlock instanceof BlockProgrammablePortholeBlock?16:4;
        if (wallBlock.getShape() == BlockProgrammableWall.Shape.DIAGONAL) {
            drawConfiguredDiagonalWall(buf,te,state,wall,outer);
        } else if (flat != null && !wallBlock.isPortholeShape()) {
            renderFlatWall(buf, wall, metal,
                    com.vandorlabs.blocks.PanelDepth.start(
                            state.getValue(BlockProgrammableWall.DEPTH)),
                    flat);
        } else {
            if (porthole != null) {
                for (double[] quad : porthole.frameQuads)
                    panelQuad(buf, wall, mesh, quad[0], quad[1], quad[2], quad[3],
                            quad[4], quad[5], quad[6], quad[7]);
                for (double[] edge : porthole.hexEdges)
                    rimSegment(buf, metal, mesh, edge[0], edge[1], edge[2], edge[3], rimDepthUv);
            } else {
                panelRect(buf, wall, mesh, 0, 0, 16, 16);
            }
            panelOuterRim(buf, outer, mesh, porthole, te, state, rimDepthUv);
            if(mesh!=null && mesh.corner!=null) {
                // Reuse the joined solid outline for the arms, but never overlay
                // its solid center across the porthole aperture and pane.
                StaticSurfaceMesh.Capture capture=StaticSurfaceMesh.independentCapture();
                drawConfiguredDiagonalWall(capture,te,state,wall,outer);
                capture.finish().diagonalArms(mesh.mode,mesh.inverted,mesh.lower,mesh.upper).draw(buf,
                        (int)OpenGlHelper.lastBrightnessY,(int)OpenGlHelper.lastBrightnessX);
            }
        }
    }

    /** Straight local source for the center-owned bar of a T; the opening spans that whole bar. */
    static void drawFlatBar(BufferBuilder buf,TextureAtlasSprite wall,TextureAtlasSprite metal,PortholeHex.Slice opening) {
        drawFlatBar(buf,wall,metal,metal,opening);
    }
    static void drawFlatBar(BufferBuilder buf,TextureAtlasSprite wall,TextureAtlasSprite metal,TextureAtlasSprite outer,PortholeHex.Slice opening) {
        drawPortholeBar(buf,wall,metal,outer,opening,4,null);
    }
    /** Standalone inventory previews use the same outline, rim UVs and diagonal projection. */
    static void drawPortholeBar(BufferBuilder buf,TextureAtlasSprite wall,TextureAtlasSprite metal,TextureAtlasSprite outer,PortholeHex.Slice opening,double depthUv,DiagonalPortholeMesh mesh) {
        if(opening==null) {renderFlatWall(buf,wall,outer,6,null);return;}
        for(double[] q:opening.frameQuads)panelQuad(buf,wall,mesh,q[0],q[1],q[2],q[3],q[4],q[5],q[6],q[7]);
        for(double[] edge:opening.hexEdges)rimSegment(buf,metal,mesh,edge[0],edge[1],edge[2],edge[3],depthUv);
        for(int y:new int[]{0,16})topRim(buf,outer,mesh,y,0,16,depthUv);
        for(int x:new int[]{0,16})sideRim(buf,outer,mesh,x,0,16,depthUv);
    }

    /** Build only when this wall or its immediate neighbors change. */
    static void drawConfiguredDiagonalWall(BufferBuilder buf,TileEntityAnimatedScreenSelector te,
            IBlockState state,TextureAtlasSprite wall,TextureAtlasSprite metal) {
        BlockProgrammableWall wallBlock=(BlockProgrammableWall)state.getBlock();
        boolean halfHeight=te.isDiagonalHalfHeight();
        renderDiagonalWall(buf, wall, metal,
                state.getValue(BlockProgrammableWall.INVERTED),
                wallBlock.corner(state, te.getWorld(), te.getPos()),
                BlockProgrammableWall.diagonalSpan(te.getWorld(), te.getPos()),
                te.getDiagonalFill(), halfHeight ? (state.getValue(BlockProgrammableWall.INVERTED)?-8:0) : 0,
                halfHeight ? (state.getValue(BlockProgrammableWall.INVERTED)?8:16) : 16,
                halfHeight ? (state.getValue(BlockProgrammableWall.INVERTED) ? 8 : 0) : Double.NaN,
                BlockProgrammableWall.flatEnd(state,te.getWorld(),te.getPos(),false)*16,
                BlockProgrammableWall.flatEnd(state,te.getWorld(),te.getPos(),true)*16,
                com.vandorlabs.blocks.DiagonalPanelGeometry.coveredEnd(te.getWorld(),te.getPos(),state,false) || !(wallBlock instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass)&&BlockProgrammableWall.coveredFlatEnd(state,te.getWorld(),te.getPos(),false),
                com.vandorlabs.blocks.DiagonalPanelGeometry.coveredEnd(te.getWorld(),te.getPos(),state,true) || !(wallBlock instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass)&&BlockProgrammableWall.coveredFlatEnd(state,te.getWorld(),te.getPos(),true),
                com.vandorlabs.blocks.DiagonalNeighbourBounds.local(te.getWorld(),te.getPos(),state,BlockProgrammableWall.geometry(te.getWorld(),te.getPos()),16));
    }

    static boolean joinsPorthole(TileEntityAnimatedScreenSelector tile,
            IBlockState state, boolean right) {
        if (!tile.isJoinPortholes()) return false;
        EnumFacing side = state.getValue(BlockProgrammableWall.FACING).rotateY();
        if (!right) side = side.getOpposite();
        return adjacentPorthole(tile, state, side);
    }

    private static final com.vandorlabs.render.PanelVertexEmitter.PixelSink<BufferBuilder,TextureAtlasSprite> PANEL_VERTEX=new com.vandorlabs.render.PanelVertexEmitter.PixelSink<BufferBuilder,TextureAtlasSprite>(){
        public void vertex(BufferBuilder buffer,TextureAtlasSprite sprite,double x,double y,double z,double u,double v,float nx,float ny,float nz){
            buffer.pos(x,y,z).color(255,255,255,255).tex(sprite.getInterpolatedU(u),sprite.getInterpolatedV(v))
                    .lightmap((int)OpenGlHelper.lastBrightnessY,(int)OpenGlHelper.lastBrightnessX).normal(nx,ny,nz).endVertex();
        }
    };

    /** The diagonal wall uses per-face normals so shader lighting stays stable as the camera moves. */
    private static void normalQuad(BufferBuilder buf, TextureAtlasSprite sprite, int sign, double halfOffset,
            double[] a, double[] b, double[] c, double[] d) {
        normalQuad(buf,sprite,sign,halfOffset,null,a,b,c,d);
    }

    private static void normalQuad(BufferBuilder buf, TextureAtlasSprite sprite, int sign, double halfOffset,
            double[] clip, double[] a, double[] b, double[] c, double[] d) {
        if(FrameEdgeTextures.authored(sprite))sprite=FrameEdgeTextures.map(sprite,a,b,c,d);
        if(buf instanceof DiagonalWallQuadCapture)((DiagonalWallQuadCapture)buf).texture(sprite);
        com.vandorlabs.render.PanelVertexEmitter.normal(PANEL_VERTEX,buf,sprite,sign,halfOffset,clip,a,b,c,d);
    }

    private static void panelRect(BufferBuilder buf, TextureAtlasSprite sprite, DiagonalPortholeMesh mesh,
            int x0, int y0, int x1, int y1) {
        for (int z : new int[] {6, 10}) {
            DiagonalPortholeMesh.quad(buf, sprite, true, mesh, z==6,
                    new double[]{x0, y0, z, x0, 16 - y0},
                    new double[]{x1, y0, z, x1, 16 - y0},
                    new double[]{x1, y1, z, x1, 16 - y1},
                    new double[]{x0, y1, z, x0, 16 - y1});
        }
    }

    private static final com.vandorlabs.render.PanelApertureEmitter.Sink<BufferBuilder,TextureAtlasSprite,DiagonalPortholeMesh> APERTURE=
            new com.vandorlabs.render.PanelApertureEmitter.Sink<BufferBuilder,TextureAtlasSprite,DiagonalPortholeMesh>(){
        public void quad(BufferBuilder buffer,TextureAtlasSprite sprite,DiagonalPortholeMesh mesh,boolean reverse,double[] a,double[] b,double[] c,double[] d){DiagonalPortholeMesh.quad(buffer,sprite,true,mesh,reverse,a,b,c,d);}
    };

    private static void panelQuad(BufferBuilder buf, TextureAtlasSprite sprite, DiagonalPortholeMesh mesh,
            double x0, double y0, double x1, double y1, double x2, double y2,
            double x3, double y3) {
        com.vandorlabs.render.PanelApertureEmitter.panelQuad(APERTURE,buf,sprite,mesh,x0,y0,x1,y1,x2,y2,x3,y3);
    }

    private static void panelOuterRim(BufferBuilder buf, TextureAtlasSprite metal, DiagonalPortholeMesh mesh,
            PortholeHex.Slice opening, TileEntityAnimatedScreenSelector tile,
            IBlockState state, double depthUv) {
        for (int y : new int[] {0, 16}) {
            if (opening != null && adjacentPorthole(tile, state,
                    portholeRowDirection(tile, state, y != 0))) continue;
            double[] cut = opening == null ? null : opening.edgeOpening(1, y);
            if (cut == null) topRim(buf, metal, mesh, y, 0, 16, depthUv);
            else {
                topRim(buf, metal, mesh, y, 0, cut[0], depthUv);
                topRim(buf, metal, mesh, y, cut[1], 16, depthUv);
            }
        }
        for (int x : new int[] {0, 16}) {
            EnumFacing right = state.getValue(BlockProgrammableWall.FACING).rotateY();
            if (opening != null && adjacentPorthole(tile, state,
                    x == 0 ? right.getOpposite() : right)) continue;
            double[] cut = opening == null ? null : opening.edgeOpening(0, x);
            if (cut == null) sideRim(buf, metal, mesh, x, 0, 16, depthUv);
            else {
                sideRim(buf, metal, mesh, x, 0, cut[0], depthUv);
                sideRim(buf, metal, mesh, x, cut[1], 16, depthUv);
            }
        }
    }

    /** Compound crossing slopes need a solid center rather than an internal window. */
    static boolean solidDiagonalPortholeJunction(TileEntityAnimatedScreenSelector tile,IBlockState state) {
        if(!(state.getBlock() instanceof BlockProgrammableWall) || tile.getWorld()==null
                || ((BlockProgrammableWall)state.getBlock()).getShape()!=BlockProgrammableWall.Shape.DIAGONAL_PORTHOLE
                || BlockProgrammableWall.geometry(tile.getWorld(),tile.getPos())!=1 || tile.getDiagonalJoin()!=0)return false;
        BlockProgrammableWall.Corner corner=((BlockProgrammableWall)state.getBlock()).corner(state,tile.getWorld(),tile.getPos());
        // Crossing slopes form a compound solid node, not a single aperture-bearing pane.
        return corner!=null && corner.frontRight!=null && corner.backRight!=null
                && !corner.frontRight.equals(corner.backRight) && corner.straightLeft!=corner.straightRight;
    }

    /** Compare actual planes, including reversed upper half-width pieces. */
    private static boolean compatiblePorthole(World world,BlockPos root,BlockPos next) {
        return compatiblePorthole(world,root,next,null);
    }
    private static boolean compatiblePorthole(World world,BlockPos root,BlockPos next,PortholeGroupCache.Dependencies dependencies) {
        if(!world.isBlockLoaded(next))return false;
        IBlockState a=world.getBlockState(root),b=world.getBlockState(next);
        if(a.getBlock()!=b.getBlock() || !(a.getBlock() instanceof BlockProgrammableWall))return false;
        net.minecraft.tileentity.TileEntity ar=world.getTileEntity(root),br=world.getTileEntity(next);
        if(!(ar instanceof TileEntityAnimatedScreenSelector)||!(br instanceof TileEntityAnimatedScreenSelector))return false;
        if(dependencies!=null&&(ar.getClass()!=TileEntityAnimatedScreenSelector.class||br.getClass()!=TileEntityAnimatedScreenSelector.class))dependencies.cacheable=false;
        TileEntityAnimatedScreenSelector at=(TileEntityAnimatedScreenSelector)ar,bt=(TileEntityAnimatedScreenSelector)br;
        if(dependencies!=null&&(!com.vandorlabs.blocks.TextureJoins.defaultPolicy(at)||!com.vandorlabs.blocks.TextureJoins.defaultPolicy(bt)))dependencies.ownerSpecific=true;
        if(!at.isJoinPortholes()||!bt.isJoinPortholes()||at.getPortholeShape()!=bt.getPortholeShape())return false;
        if(solidDiagonalPortholeJunction(at,a) || solidDiagonalPortholeJunction(bt,b))return false;
        EnumFacing af=a.getValue(BlockProgrammableWall.FACING),bf=b.getValue(BlockProgrammableWall.FACING);
        if(!((BlockProgrammableWall)a.getBlock()).isDiagonalShape())return af==bf && com.vandorlabs.surface.TextureJoinSettings.samePanelDepth(a.getBlock() instanceof BlockProgrammablePortholeBlock,a.getValue(BlockProgrammableWall.DEPTH),b.getValue(BlockProgrammableWall.DEPTH));
        if(at.isDiagonalHalfHeight()!=bt.isDiagonalHalfHeight()||at.isDiagonalFullWidth()!=bt.isDiagonalFullWidth())return false;
        int mode=at.isDiagonalHalfHeight()?2:at.isDiagonalFullWidth()?1:0;
        return com.vandorlabs.blocks.DiagonalPanelGeometry.samePlane(root,a,next,b,mode)
                || com.vandorlabs.blocks.DiagonalPanelGeometry.rowsMeet(root,a,next,b,mode);
    }

    private static Set<BlockPos> collectDiagonalPortholes(World world,BlockPos root,PortholeGroupCache.Dependencies dependencies) {
        Set<BlockPos> members=new java.util.LinkedHashSet<>();
        java.util.ArrayDeque<BlockPos> queue=new java.util.ArrayDeque<>();
        members.add(root);queue.add(root);
        while(!queue.isEmpty() && members.size()<LoadedPlaneConnections.LIMIT) {
            BlockPos pos=queue.removeFirst();IBlockState state=world.getBlockState(pos);
            int mode=BlockProgrammableWall.geometry(world,pos);
            java.util.List<BlockPos> candidates=new java.util.ArrayList<>();
            EnumFacing right=state.getValue(BlockProgrammableWall.FACING).rotateY();
            candidates.add(pos.offset(right));candidates.add(pos.offset(right.getOpposite()));
            for(boolean positive:new boolean[]{false,true})candidates.addAll(
                    com.vandorlabs.blocks.DiagonalPanelGeometry.rowCandidates(pos,state,mode,positive));
            for(BlockPos next:candidates) {
                dependencies.include(next);
                if(members.contains(next)||!com.vandorlabs.blocks.TextureJoins.allows(world.getTileEntity(root),pos,next)||!compatiblePorthole(world,pos,next,dependencies))continue;
                members.add(next);queue.add(next);
                if(members.size()>=LoadedPlaneConnections.LIMIT)break;
            }
        }
        return members;
    }

    private static EnumFacing portholeRowDirection(TileEntityAnimatedScreenSelector tile,
            IBlockState state, boolean positive) {
        EnumFacing up = ((BlockProgrammableWall) state.getBlock()).isDiagonalShape()
                && tile.isDiagonalHalfHeight() ? state.getValue(BlockProgrammableWall.FACING).getOpposite()
                : EnumFacing.UP;
        return positive ? up : up.getOpposite();
    }

    private static boolean adjacentPorthole(TileEntityAnimatedScreenSelector tile,
            IBlockState state, EnumFacing side) {
        if(((BlockProgrammableWall)state.getBlock()).isDiagonalShape()) {
            int mode=BlockProgrammableWall.geometry(tile.getWorld(),tile.getPos());
            EnumFacing row=mode==2?state.getValue(BlockProgrammableWall.FACING).getOpposite():EnumFacing.UP;
            if(side==row || side==row.getOpposite()) {
                for(BlockPos next:com.vandorlabs.blocks.DiagonalPanelGeometry.rowCandidates(
                        tile.getPos(),state,mode,side==row))
                    if(com.vandorlabs.blocks.TextureJoins.allows(tile,tile.getPos(),next)&&compatiblePorthole(tile.getWorld(),tile.getPos(),next))return true;
                return false;
            }
        }
        BlockPos next = tile.getPos().offset(side);
        return com.vandorlabs.blocks.TextureJoins.allows(tile,tile.getPos(),next)&&compatiblePorthole(tile.getWorld(),tile.getPos(),next);
    }

    private static void topRim(BufferBuilder buf, TextureAtlasSprite metal, DiagonalPortholeMesh mesh,
            double y, double x0, double x1, double depthUv) {
        com.vandorlabs.render.PanelApertureEmitter.topRim(APERTURE,buf,metal,mesh,y,x0,x1,depthUv);
    }

    private static void sideRim(BufferBuilder buf, TextureAtlasSprite metal, DiagonalPortholeMesh mesh,
            double x, double y0, double y1, double depthUv) {
        com.vandorlabs.render.PanelApertureEmitter.sideRim(APERTURE,buf,metal,mesh,x,y0,y1,depthUv);
    }

    private static void rimSegment(BufferBuilder buf, TextureAtlasSprite metal, DiagonalPortholeMesh mesh,
            double x0, double y0, double x1, double y1, double depthUv) {
        com.vandorlabs.render.PanelApertureEmitter.rimSegment(APERTURE,buf,metal,mesh,x0,y0,x1,y1,depthUv);
    }

    private static void renderDiagonalWall(BufferBuilder buf,
            TextureAtlasSprite wall, TextureAtlasSprite metal, boolean inverted,
            BlockProgrammableWall.Corner corner, double span, int fill, double fillLow, double fillHigh,
            double halfOffset) {
        renderDiagonalWall(buf,wall,metal,inverted,corner,span,fill,fillLow,fillHigh,
                halfOffset,Double.NaN,Double.NaN,false,false,null);
    }

    private static final com.vandorlabs.render.PanelMeshEmitter.Sink<BufferBuilder,TextureAtlasSprite> PANEL_MESH=new com.vandorlabs.render.PanelMeshEmitter.Sink<BufferBuilder,TextureAtlasSprite>() {
        public void quad(BufferBuilder buffer,TextureAtlasSprite material,boolean reverse,double[] a,double[] b,double[] c,double[] d){WorldSurface.quad(buffer,material,reverse,a,b,c,d);}
        public void normal(BufferBuilder buffer,TextureAtlasSprite material,int sign,double halfOffset,double[] clip,double[] a,double[] b,double[] c,double[] d){normalQuad(buffer,material,sign,halfOffset,clip,a,b,c,d);}
    };
    static void renderDiagonalWall(BufferBuilder buf,TextureAtlasSprite wall,TextureAtlasSprite metal,boolean inverted,
            BlockProgrammableWall.Corner corner,double span,int fill,double fillLow,double fillHigh,double halfOffset,
            double lowerEnd,double upperEnd,boolean hideLower,boolean hideUpper,double[] clip){
        com.vandorlabs.render.PanelMeshEmitter.diagonal(PANEL_MESH,buf,wall,metal,inverted,corner,span,fill,fillLow,fillHigh,halfOffset,lowerEnd,upperEnd,hideLower,hideUpper,clip);
    }
    static void renderFlatWall(BufferBuilder buf,TextureAtlasSprite wall,TextureAtlasSprite metal,double near,BlockProgrammableWall.FlatCorner corner){
        com.vandorlabs.render.PanelMeshEmitter.flat(PANEL_MESH,buf,wall,metal,near,corner);
    }

    static void drawPortholeGlassGeometry(BufferBuilder buf,PortholeHex.Slice opening,DiagonalPortholeMesh mesh) {
        for(int depth:new int[]{7,9})for(double[] quad:opening.glassQuads) {
            double[][] vertices=new double[4][5];
            for(int v=0;v<4;v++)vertices[v]=new double[]{quad[v*2],quad[v*2+1],depth,quad[v*2]/16,1-quad[v*2+1]/16};
            DiagonalPortholeMesh.quad(buf,null,true,mesh,depth==7,vertices);
        }
    }

    private void renderPortholeGlass(TileEntityAnimatedScreenSelector tile,IBlockState state,StaticSurfaceMesh glass) {
        if(glass.vertexCount()==0)return;
        glass=PortholePane.mesh(tile,state,glass);bindAtlas();
        boolean opaque=com.vandorlabs.tiles.GlassMaterials.opaque(tile.getGlassMaterial(),tile.getGlassTint());
        if(opaque)GlStateManager.disableBlend();else GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ZERO);
        float opacity=com.vandorlabs.tiles.GlassMaterials.opacity(tile.getGlassMaterial(),tile.getGlassTint());
        GlStateManager.alphaFunc(GL11.GL_GREATER,.003F);GlStateManager.depthMask(opaque);
        GlStateManager.color(1,1,1,1);
        BufferBuilder buf=Tessellator.getInstance().getBuffer();
        int sky=(int)OpenGlHelper.lastBrightnessY,block=(int)OpenGlHelper.lastBrightnessX;
        buf.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());GlazingDisplay.draw(glass,tile,buf,sky,block,opacity);
        Tessellator.getInstance().draw();
        PortholeRetained.legacyPane();
        GlStateManager.depthMask(true);GlStateManager.alphaFunc(GL11.GL_GREATER,.1F);
        GlStateManager.disableBlend();bindAtlas();
    }

    /** Full solid half-cube wedge used by the standalone diagonal display. */
    private static void renderDiagonalHousing(TileEntityAnimatedScreenSelector te,
            boolean inverted) {
        Minecraft mc = Minecraft.getMinecraft();
        bindAtlas();
        int combined = te.getWorld().getCombinedLight(te.getPos(), 0);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,
                (float) (combined % 65536), (float) (combined / 65536));
        TextureAtlasSprite wall = wallSprite(te);
        // Explicit upper/lower geometry keeps the artwork upright. Reflecting
        // the model matrix would also reflect the texture.
        drawWallMesh(wall,ScreenHousingMesh.diagonal(inverted,te.isShallowDiagonalScreen()));
    }

    /** Adjacent light cubes fully cover these surfaces, regardless of Join. */
    static int lightVisibleFaces(TileEntityAnimatedScreenSelector tile,EnumFacing facing) {
        return LightGroupCache.visibleFaces(tile,facing);
    }

    static int discoverLightVisibleFaces(TileEntityAnimatedScreenSelector tile,EnumFacing facing) {
        if(tile.isSmallInput())return 63;
        int visible=0;
        for(EnumFacing local:EnumFacing.values()) {
            EnumFacing worldSide=lightWorldSide(facing,local);
            BlockPos neighbor=tile.getPos().offset(worldSide);
            if(!tile.getWorld().isBlockLoaded(neighbor)
                    || tile.getWorld().getTileEntity(neighbor) instanceof TileEntityProgrammableLight && ((TileEntityProgrammableLight)tile.getWorld().getTileEntity(neighbor)).isSmallInput()
                    || tile.getWorld().getBlockState(neighbor).getBlock()!=tile.getWorld().getBlockState(tile.getPos()).getBlock()
                    || tile.getWorld().getBlockState(neighbor).getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableLightSlab
                    && tile.getWorld().getBlockState(neighbor).getValue(com.vandorlabs.blocks.BlockProgrammableLightSlab.HALF)
                    !=tile.getWorld().getBlockState(tile.getPos()).getValue(com.vandorlabs.blocks.BlockProgrammableLightSlab.HALF))
                visible |= 1 << local.getIndex();
        }
        return visible;
    }

    static EnumFacing lightWorldSide(EnumFacing facing,EnumFacing local) {
        PanelPlane plane=PanelPlane.of(facing);
        return local==EnumFacing.NORTH?facing:local==EnumFacing.SOUTH?facing.getOpposite()
                :local==EnumFacing.EAST?plane.right:local==EnumFacing.WEST?plane.right.getOpposite()
                :local==EnumFacing.UP?plane.up:plane.up.getOpposite();
    }

    private static void renderLightHousing(TextureAtlasSprite sprite,int visible,
            double x0,double y0,double z0,double x1,double y1,double z1,int layout) {
        LightHousingMeshes.render(sprite,visible,x0,y0,z0,x1,y1,z1,layout);
    }

    private static void renderProgrammableLightFace(TextureAtlasSprite face,
            LightGroup group, BlockPos pos,double minX,double maxX,double minY,double maxY,double minZ) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, BlockSurfaceFormat.get());
        spriteQuad(buf, face, maxX,maxY,minZ, minX,maxY,minZ,
                minX,minY,minZ, maxX,minY,minZ, group.right(pos), group.top(pos),
                group.left(pos), group.bottom(pos));
        tess.draw();
    }

    private static void bindAtlas() {
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
    }

    static TextureAtlasSprite wallSprite(TileEntityAnimatedScreenSelector te) {
        int choice = te instanceof com.vandorlabs.tiles.TileEntityProgrammableTrigger
                ? ((com.vandorlabs.tiles.TileEntityProgrammableTrigger) te).getVisibleTexture()
                : te.getHousingTexture();
        return Minecraft.getMinecraft().getTextureMapBlocks()
                .getAtlasSprite(ScreenHousingTextures.texture(choice));
    }

    private static void spriteQuad(BufferBuilder buf, TextureAtlasSprite sprite,
            double x0, double y0, double z0, double x1, double y1, double z1,
            double x2, double y2, double z2, double x3, double y3, double z3,
            double u0, double v0, double u1, double v1) {
        if(FrameEdgeTextures.authored(sprite)){
            WorldSurface.quad(buf,sprite,true,new double[]{x0,y0,z0,u0,v0},new double[]{x1,y1,z1,u1,v0},
                    new double[]{x2,y2,z2,u1,v1},new double[]{x3,y3,z3,u0,v1});return;
        }
        double ua=sprite.getInterpolatedU(u0),va=sprite.getInterpolatedV(v0),ub=sprite.getInterpolatedU(u1),vb=sprite.getInterpolatedV(v1);
        WorldSurface.rawQuad(buf,true,x0,y0,z0,ua,va,x1,y1,z1,ub,va,x2,y2,z2,ub,vb,x3,y3,z3,ua,vb);
    }

    private static void drawWallMesh(TextureAtlasSprite sprite,ScreenHousingMesh mesh) {
        drawWallMesh(sprite,mesh,false);
    }

    private static void drawWallMesh(TextureAtlasSprite sprite,SelectorHousingMeshes.Mesh mesh) {
        drawWallMesh(sprite,mesh,false);
    }

    private static void drawWallMesh(TextureAtlasSprite sprite,SelectorHousingMeshes.Mesh mesh,boolean ceiling) {
        drawWallFaces(sprite,mesh.quads,mesh.triangles,ceiling);
    }

    private static void drawWallMesh(TextureAtlasSprite sprite,ScreenHousingMesh mesh,boolean ceiling) {
        drawWallFaces(sprite,mesh.quads,mesh.triangles,ceiling);
    }

    private static void drawWallFaces(TextureAtlasSprite sprite,ScreenHousingMesh.Face[] quads,
            ScreenHousingMesh.Face[] triangles,boolean ceiling) {
        Tessellator tess=Tessellator.getInstance();
        BufferBuilder buf=tess.getBuffer();
        if (quads.length>0) {
            buf.begin(GL11.GL_QUADS,BlockSurfaceFormat.get());
            drawWallFaces(buf,sprite,quads,ceiling);
            tess.draw();
        }
        if (triangles.length>0) {
            buf.begin(GL11.GL_TRIANGLES,BlockSurfaceFormat.get());
            drawWallFaces(buf,sprite,triangles,ceiling);
            tess.draw();
        }
    }

    private static void drawWallFaces(BufferBuilder buf,TextureAtlasSprite sprite,
            ScreenHousingMesh.Face[] faces,boolean ceiling) {
        for (ScreenHousingMesh.Face face:faces) for(int i=0;i<face.vertices.length;i++) {
            ScreenHousingMesh.Vertex vertex=face.vertices[ceiling?i:(face.vertices.length-i)%face.vertices.length];
            WorldSurface.vertex(buf,vertex.x,ceiling?32-vertex.y:vertex.y,vertex.z,
                    sprite.getInterpolatedU(vertex.u),sprite.getInterpolatedV(vertex.v),
                    face.nx,ceiling?-face.ny:face.ny,face.nz);
        }
    }

    static boolean suppressDisplayContent;
    private static void drawScreenQuad(BufferBuilder buf,ScreenSurface.Quad quad,double uMin,double uMax,
            double vTop,double vBottom,boolean ceiling) {
        if(suppressDisplayContent)return;
        for(int i=0;i<4;i++) {
            int index=ceiling?(4-i)&3:i;
            ScreenSurface.Vertex vertex=quad.vertices[index];
            WorldSurface.vertex(buf,vertex.x,ceiling?32-vertex.y:vertex.y,vertex.z,
                    index==0 || index==3?uMax:uMin,index<2?vTop:vBottom,
                    quad.nx,ceiling?-quad.ny:quad.ny,quad.nz);
        }
    }

    /** TextureManager caches per ResourceLocation; drop entries on pack reload. */
    public static synchronized void clearCache() {
        ARM_POSES.clear();
        NavigationMapRenderer.clear();NavigationModuleRenderer.clear();
        PortholeGroupCache.clear();
        LightGroupCache.clear();
        VehicleShapeRenderer.clear();TEChipAppliance.clear();
        LightHousingMeshes.clear();
        SelectorHousingMeshes.clear();
        GlassSurfaceMapping.clear();
        for(AnimData data:ANIM_CACHE.values())Minecraft.getMinecraft().getTextureManager().deleteTexture(data.texture);
        ANIM_CACHE.clear();
        INPUT_ANIM_CACHE.clear();
    }
}
