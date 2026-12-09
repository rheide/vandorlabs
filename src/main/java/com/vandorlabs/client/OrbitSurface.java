package com.vandorlabs.client;

import com.vandorlabs.navigation.CruiseAtlas;
import com.vandorlabs.navigation.CruiseAtlas.Tile;
import com.vandorlabs.network.MessageCruiseTerrain;
import com.vandorlabs.orbit.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;

/** A tangent patch with spherical sagitta. Texture coordinates stay fixed to surface geography. */
@Mod.EventBusSubscriber(modid="vandorlabs",value=Side.CLIENT)
public final class OrbitSurface {
    private static final double RADIUS=1_000_000;
    private static final ResourceLocation CLOUDS=new ResourceLocation("vandorlabs","textures/environment/orbit_clouds.png");
    private static final Map<Tile,ResourceLocation> cache=new LinkedHashMap<>();
    private static final List<Tile> order=new ArrayList<>();
    private static World world;
    private static boolean entering;
    private static final Map<Tile,int[]> uploads=new LinkedHashMap<>();
    static void beginCrossing() {
        World current=Minecraft.getMinecraft().world;
        if(current!=null && current.provider.getDimension()==0){
            reset(current);
            entering=true;
            CruiseSky.releaseTiles(cache);
            rebuildOrder();
        }else entering=false;
    }
    private static void rebuildOrder() {
        order.clear(); order.addAll(cache.keySet());
        order.sort(Comparator.comparingInt((Tile t)->t.step).reversed());
    }
    public static boolean covered() {
        Minecraft mc=Minecraft.getMinecraft();
        if(world==null || !(world.provider instanceof OrbitProvider) || mc.player==null)return false;
        OrbitMapping map=OrbitPlanet.mapping(world);
        double x=map.ground(mc.player.posX), z=map.ground(mc.player.posZ);
        int count=0;
        for(Tile tile:order) {
            int span=tile.step*CruiseAtlas.SIZE;
            if(tile.x<=x && x<tile.x+span && tile.z<=z && z<tile.z+span)count++;
        }
        int coarse=64*64;
        int cx=(int)Math.floor(x/(coarse*CruiseAtlas.SIZE)),cz=(int)Math.floor(z/(coarse*CruiseAtlas.SIZE));
        for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++)
            if(!cache.containsKey(new Tile((cx+i)*coarse*CruiseAtlas.SIZE,(cz+j)*coarse*CruiseAtlas.SIZE,coarse)))return false;
        return count>=3 && cache.size()<=CruiseAtlas.RESIDENT_TILES;
    }
    private static void reset(World next) {
        if(world==next || entering&&next==null)return;
        if(entering && next!=null && next.provider instanceof OrbitProvider) {
            world=next;entering=false;return;
        }
        entering=false;
        for(ResourceLocation id:cache.values())Minecraft.getMinecraft().getTextureManager().deleteTexture(id);
        uploads.clear();cache.clear(); order.clear(); world=next;
    }
    public static boolean receive(MessageCruiseTerrain msg) {
        Minecraft mc=Minecraft.getMinecraft();
        if(mc.world==null || !(mc.world.provider instanceof OrbitProvider) || mc.player==null || msg.entity!=mc.player.getEntityId())return false;
        reset(mc.world);
        Tile tile=new Tile(msg.x,msg.z,msg.step);
        if(cache.containsKey(tile)){ResourceLocation previous=cache.remove(tile);cache.put(tile,previous);return true;}
        uploads.put(tile,msg.pixels);
        if(uploads.size()>CruiseAtlas.RESIDENT_TILES)uploads.remove(uploads.keySet().iterator().next());
        return true;
    }
    private static void uploadTile(Minecraft mc){
        Iterator<Map.Entry<Tile,int[]>> it=uploads.entrySet().iterator();
        if(!it.hasNext())return;
        Map.Entry<Tile,int[]> entry=it.next();
        Tile tile=entry.getKey();
        int[] pixels=entry.getValue();
        it.remove();
        DynamicTexture tex=new DynamicTexture(CruiseAtlas.SIZE,CruiseAtlas.SIZE);
        System.arraycopy(pixels,0,tex.getTextureData(),0,pixels.length);
        cache.put(tile,mc.getTextureManager().getDynamicTextureLocation("orbit_biomes",tex));
        tex.updateDynamicTexture(); tex.setBlurMipmap(true,false);
        if(cache.size()>CruiseAtlas.RESIDENT_TILES) {
            Tile oldest=cache.keySet().iterator().next();
            mc.getTextureManager().deleteTexture(cache.remove(oldest));
        }
        rebuildOrder();
    }
    @SubscribeEvent public static void render(RenderWorldLastEvent event) {
        Minecraft mc=Minecraft.getMinecraft();
        reset(mc.world);
        if(world==null || !(world.provider instanceof OrbitProvider))return;
        uploadTile(mc);
        OrbitMapping map=OrbitPlanet.mapping(world);
        RenderManagerView view=new RenderManagerView(mc,map,event.getPartialTicks());
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.scale(view.scale,view.scale,view.scale);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.depthMask(false);
        GL11.glDepthRange(1,1);
        boolean lit=GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean fog=GL11.glIsEnabled(GL11.GL_FOG);
        boolean blend=GL11.glIsEnabled(GL11.GL_BLEND);
        boolean alpha=GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        boolean cull=GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.disableFog();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770,771,1,0);
        GlStateManager.disableAlpha();
        try {
            GlStateManager.disableTexture2D();
            shell(view,false);
            GlStateManager.enableTexture2D();
            for(Tile tile:order) {
                int span=tile.step*CruiseAtlas.SIZE;
                double x=tile.x-view.x, z=tile.z-view.z;
                if(x>view.horizon || z>view.horizon || x+span< -view.horizon || z+span< -view.horizon)continue;
                mc.getTextureManager().bindTexture(cache.get(tile));
                mesh(view,tile,x,z,span);
            }
            mc.getTextureManager().bindTexture(CLOUDS);
            GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_LINEAR);
            GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_LINEAR);
            shell(view,true);
        } finally {
            if(alpha)GlStateManager.enableAlpha();
            if(cull)GlStateManager.enableCull();
            if(!blend)GlStateManager.disableBlend();
            if(lit)GlStateManager.enableLighting();
            if(fog)GlStateManager.enableFog();
            GlStateManager.depthMask(true); GL11.glDepthRange(0,1);
            GlStateManager.matrixMode(GL11.GL_PROJECTION); GlStateManager.popMatrix();
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        }
    }
    private static final class RenderManagerView {
        final double x,z,height,horizon,scale,drift;
        final float light;
        RenderManagerView(Minecraft mc,OrbitMapping map,float partial) {
            x=map.ground(mc.getRenderManager().viewerPosX); z=map.ground(mc.getRenderManager().viewerPosZ);
            height=Math.max(1,map.altitude(mc.getRenderManager().viewerPosY)-63);
            horizon=RADIUS*Math.sqrt(1-Math.pow(RADIUS/(RADIUS+height),2));
            scale=mc.gameSettings.renderDistanceChunks*10/Math.hypot(height+horizon*horizon/RADIUS,horizon);
            light=.12f+.88f*mc.world.getSunBrightness(partial);
            // Wrap on a full repeat to retain subpixel drift in long-running worlds.
            drift=(Math.floorMod(mc.world.getTotalWorldTime(),1_048_576L)+partial)/8;
        }
    }
    /** One continuous limb and cloud mesh, independent of streamed tile boundaries. */
    private static void shell(RenderManagerView v,boolean clouds) {
        BufferBuilder b=Tessellator.getInstance().getBuffer();
        for(int ring=0;ring<16;ring++){
            b.begin(GL11.GL_TRIANGLE_STRIP,DefaultVertexFormats.POSITION_TEX_COLOR);
            for(int col=0;col<=96;col++) {
                double a=col*2*Math.PI/96;
                for(int edge=0;edge<2;edge++){
                    double fraction=(ring+edge)/16.0;
                    double distance=v.horizon*fraction;
                    double x=Math.sin(a)*distance,z=Math.cos(a)*distance;
                    double sag=distance*distance/(RADIUS+Math.sqrt(Math.max(0,RADIUS*RADIUS-distance*distance)));
                    float haze=(float)Math.pow(fraction,6);
                    float light=v.light;
                    float alpha=clouds?(float)((1-fraction*fraction)*.68):1;
                    b.pos(x,-v.height-sag+(clouds?120:0),z).tex((x+v.x+v.drift)/65536,(z+v.z+v.drift*.5)/65536)
                        .color(clouds?light:light*(.09f+.38f*haze),clouds?light:light*(.21f+.46f*haze),
                            clouds?light:light*(.32f+.65f*haze),alpha).endVertex();
                }
            }
            Tessellator.getInstance().draw();
        }
    }
    private static void mesh(RenderManagerView v,Tile tile,double dx,double dz,int span) {
        BufferBuilder b=Tessellator.getInstance().getBuffer();
        b.begin(GL11.GL_QUADS,DefaultVertexFormats.POSITION_TEX_COLOR);
        // The parent tile stays underneath while adjacent fine tiles are in transit.
        boolean detail=tile.step<4096;
        boolean west=detail&&!cache.containsKey(new Tile(tile.x-span,tile.z,tile.step));
        boolean east=detail&&!cache.containsKey(new Tile(tile.x+span,tile.z,tile.step));
        boolean north=detail&&!cache.containsKey(new Tile(tile.x,tile.z-span,tile.step));
        boolean south=detail&&!cache.containsKey(new Tile(tile.x,tile.z+span,tile.step));
        int cells=Math.min(64,Math.max(8,(int)Math.ceil(span/(v.horizon/32))));
        double size=(double)span/cells;
        int startX=Math.max(0,(int)Math.floor((-v.horizon-dx)/size)), endX=Math.min(cells,(int)Math.ceil((v.horizon-dx)/size));
        int startZ=Math.max(0,(int)Math.floor((-v.horizon-dz)/size)), endZ=Math.min(cells,(int)Math.ceil((v.horizon-dz)/size));
        for(int i=startX;i<endX;i++)for(int j=startZ;j<endZ;j++) {
            for(int corner=0;corner<4;corner++) {
                double u=(i+(corner==1||corner==2?1:0))/(double)cells,w=(j+(corner>=2?1:0))/(double)cells;
                double x=dx+u*span,z=dz+w*span,r2=x*x+z*z;
                double sag=r2/(RADIUS+Math.sqrt(Math.max(0,RADIUS*RADIUS-r2)));
                float haze=(float)Math.min(1,r2/(v.horizon*v.horizon));
                float alpha=(float)Math.min(1,Math.max(0,(1-haze)*3));
                double edge=Math.min(Math.min(west?u:1,east?1-u:1),Math.min(north?w:1,south?1-w:1));
                double lod=detail?Math.max(0,Math.min(1,2.4-Math.max(Math.abs(x),Math.abs(z))/span)):1;
                alpha*=Math.min(1,edge*5)*lod;
                b.pos(x,-v.height-sag,z).tex(u,w)
                    .color(v.light*(1-.35f*haze),v.light*(1-.1f*haze),Math.min(1,v.light+.2f*haze),alpha).endVertex();
            }
        }
        Tessellator.getInstance().draw();
    }
}
