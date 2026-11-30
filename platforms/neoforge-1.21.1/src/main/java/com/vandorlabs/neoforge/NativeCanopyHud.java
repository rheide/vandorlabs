package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vandorlabs.canopy.CanopyFace;
import com.vandorlabs.canopy.CanopyGlazing;
import com.vandorlabs.canopy.CanopyPoint;
import com.vandorlabs.canopy.CanopyTransform;
import com.vandorlabs.neoforge.canopy.NativeCanopyRenderSnapshot;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.screen.FlightInstrumentFace;
import com.vandorlabs.screen.VehicleInstrument;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.LinkedHashMap;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Flight instruments and transparent HUDs mapped continuously across the posed canopy panes. */
public final class NativeCanopyHud {
    private static final int SIZE=512;
    private static final LinkedHashMap<Reading,ResourceLocation> textures=new LinkedHashMap<>(16,.75f,true);
    private record Reading(VehicleInstrument view,boolean front,boolean slope,boolean longCanopy,
                           int height,int pitch,int bank,int heading,int altitude,int speed,int maxSpeed){}
    private record FlightSample(long tick,int pitch,int bank,int heading,int altitude,int speed,int maxSpeed){}
    private static final java.util.Map<NativeGroundVehicle,FlightSample> flights=new java.util.WeakHashMap<>();
    private static FlightSample sample(NativeGroundVehicle craft,float partial){
        long tick=craft.level().getGameTime();
        var current=flights.get(craft);
        if(current!=null&&tick>=current.tick&&tick-current.tick<3)return current;
        var flight=craft.flightReadout();
        var next=new FlightSample(tick,Math.round(craft.renderPitch(partial)),Math.round(craft.renderBank(partial)),
                Math.round(Mth.positiveModulo(craft.facing().toYRot()+180+Mth.rotLerp(partial,craft.yRotO,craft.getYRot()),360)),
                (int)Math.round(craft.flightAltitude()),(int)Math.round(Math.abs(craft.driveSpeed())*72),
                (int)Math.round(com.vandorlabs.physics.FlightEnvelope.reserveCruiseSpeed(flight.ceiling(),flight.effectiveMass(),flight.thrust())*72));
        flights.put(craft,next);return next;
    }
    private static final BufferedImage image=new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_ARGB);
    private static BufferedImage font;
    private NativeCanopyHud(){}

    public static void draw(NativeCanopyRenderer.Draw draw,NativeCanopyRenderSnapshot canopy,NativeGroundVehicle craft,
                            BlockPos origin,float partial,PoseStack poses,MultiBufferSource buffers){
        if(draw.hud.isEmpty()&&draw.sideDisplay.isEmpty())return;
        var flight=craft==null?null:sample(craft,partial);
        int heading=flight==null?Math.round((net.minecraft.core.Direction.from3DDataValue(canopy.facing()).toYRot()+180)%360):flight.heading;
        int pitch=flight==null?0:flight.pitch,bank=flight==null?0:flight.bank;
        int altitude=flight==null?origin.getY():flight.altitude,speed=flight==null?0:flight.speed;
        int maxSpeed=flight==null?0:flight.maxSpeed;
        var settings=canopy.settings().data();
        boolean longCanopy=canopy.kind().equals("long_canopy");
        boolean front=com.vandorlabs.persistence.CanopySettingsData.supports(canopy.kind());
        if(!draw.hud.isEmpty())emit(draw.hud,new Reading(VehicleInstrument.forChoice(settings.material),front,
                longCanopy&&settings.angle>=2,longCanopy,CanopyGlazing.displayHeight(false),pitch,bank,heading,altitude,speed,maxSpeed),poses,buffers);
        if(!draw.sideDisplay.isEmpty())emit(draw.sideDisplay,new Reading(VehicleInstrument.forChoice(settings.material(true)),false,
                false,longCanopy,CanopyGlazing.displayHeight(true),pitch,bank,heading,altitude,speed,maxSpeed),poses,buffers);
    }

    private static void emit(java.util.List<Triangle> triangles,Reading reading,PoseStack poses,MultiBufferSource buffers){
        var texture=textures.get(reading);
        if(texture==null)texture=texture(reading);
        var sink=buffers.getBuffer(RenderType.entityCutout(texture));
        for(Triangle t:triangles){
            var face=t.face;var normal=t.normal;var a=t.a;var b=t.b;var c=t.c;int i=t.index;boolean flip=t.flip;
            for(int sign=1;sign>=-1;sign-=2){
                boolean mirror=sign>0?flip:!flip;
                vertex(sink,poses,sign>0?a:c,normal,sign,face,sign>0?0:i+1,mirror);
                vertex(sink,poses,b,normal,sign,face,i,mirror);
                vertex(sink,poses,sign>0?c:a,normal,sign,face,sign>0?i+1:0,mirror);
                vertex(sink,poses,sign>0?c:a,normal,sign,face,sign>0?i+1:0,mirror);
            }
        }
    }

    record Triangle(CanopyFace face,int index,CanopyPoint a,CanopyPoint b,CanopyPoint c,CanopyPoint normal,boolean flip){}
    static java.util.List<Triangle> triangles(java.util.List<CanopyFace> faces,int facing){
        var result=new java.util.ArrayList<Triangle>();
        for(CanopyFace face:faces)for(int i=1;i+1<face.points();i++){
            var a=CanopyTransform.rotate(face.vertex(0),facing);
            var b=CanopyTransform.rotate(face.vertex(i),facing);
            var c=CanopyTransform.rotate(face.vertex(i+1),facing);
            var normal=b.subtract(a).crossProduct(c.subtract(a)).normalize();
            if(normal.lengthSquared()<1e-12)continue;
            boolean flip=(face.u(i)-face.u(0))*(face.v(i+1)-face.v(0))-(face.v(i)-face.v(0))*(face.u(i+1)-face.u(0))<0;
            result.add(new Triangle(face,i,a,b,c,normal,flip));
        }
        return java.util.List.copyOf(result);
    }

    private static void vertex(com.mojang.blaze3d.vertex.VertexConsumer sink,PoseStack poses,CanopyPoint p,CanopyPoint n,
                               int sign,CanopyFace face,int i,boolean mirror){
        double lift=sign*.002;
        sink.addVertex(poses.last().pose(),(float)(p.x+n.x*lift),(float)(p.y+n.y*lift),(float)(p.z+n.z*lift))
                .setColor(-1).setUv((float)(mirror?1-face.u(i):face.u(i)),(float)(1-face.v(i)))
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(poses.last(),(float)n.x*sign,(float)n.y*sign,(float)n.z*sign);
    }

    private static ResourceLocation texture(Reading reading){
        var graphics=image.createGraphics();
        try{
            graphics.setComposite(AlphaComposite.Clear);
            graphics.fillRect(0,0,SIZE,SIZE);
            graphics.setComposite(AlphaComposite.SrcOver);
            graphics.scale(SIZE/128.,(double)SIZE/reading.height);
            FlightInstrumentFace.draw(new Canvas(graphics),reading.view,reading.height,reading.pitch,reading.bank,reading.heading,
                    reading.altitude,reading.speed,reading.maxSpeed,reading.front,reading.slope,reading.longCanopy);
        }finally{graphics.dispose();}
        var manager=Minecraft.getInstance().getTextureManager();
        // Slots are released and reused, so neither the texture manager nor the render-layer cache grows on a long flight.
        ResourceLocation id;
        if(textures.size()==32){
            var entries=textures.entrySet().iterator();
            id=entries.next().getValue();entries.remove();manager.release(id);
        }else id=ResourceLocation.fromNamespaceAndPath("vandorlabs","dynamic/canopy_hud_"+textures.size());
        var texture=new DynamicTexture(SIZE,SIZE,true);
        var pixels=texture.getPixels();
        int[] colors=((DataBufferInt)image.getRaster().getDataBuffer()).getData();
        for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++){
            int c=colors[y*SIZE+x];
            if(c!=0)pixels.setPixelRGBA(x,y,c&0xff00ff00|(c&255)<<16|(c>>>16&255));
        }
        texture.upload();manager.register(id,texture);textures.put(reading,id);return id;
    }

    public static void clear(){
        var manager=Minecraft.getInstance().getTextureManager();
        for(var id:textures.values())manager.release(id);
        textures.clear();flights.clear();font=null;
    }

    private static final class Canvas implements FlightInstrumentFace.Canvas {
        private final Graphics2D g;
        private AffineTransform saved;
        private final Path2D.Double quad=new Path2D.Double();
        private int vertices;
        Canvas(Graphics2D graphics){g=graphics;}
        public void begin(){}
        public void end(){}
        public void background(int height,int color){g.setColor(new Color(color,true));g.fillRect(0,0,128,height);}
        public void pushHud(float scale,double x,double y,double originX,double originY){
            saved=g.getTransform();g.translate(x,y);g.scale(scale,scale);g.translate(-originX,-originY);
        }
        public void popHud(){g.setTransform(saved);}
        public void vertex(double x,double y,double z,int color){
            if(vertices++==0){quad.reset();quad.moveTo(x,y);}else quad.lineTo(x,y);
            if(vertices==4){quad.closePath();g.setColor(new Color(color,true));g.fill(quad);vertices=0;}
        }
        public void label(String value,double x,double y,double width,float scale,int rgb){
            if(font==null){
                var path=ResourceLocation.withDefaultNamespace("textures/font/ascii.png");
                try(var stream=Minecraft.getInstance().getResourceManager().getResourceOrThrow(path).open()){
                    font=ImageIO.read(stream);
                }catch(java.io.IOException ex){throw new IllegalStateException("Loading the Minecraft HUD numerals",ex);}
            }
            int measured=Minecraft.getInstance().font.width(value);
            var before=g.getTransform();
            double fit=Math.min(scale,width/Math.max(1,measured));
            g.translate(x-measured*fit/2,y);g.scale(fit,fit);g.setColor(new Color(rgb|0xff000000,true));
            int cell=font.getWidth()/16;
            for(int i=0;i<value.length();i++){
                char ch=value.charAt(i);
                if(ch=='°')g.drawRect(0,0,2,2);
                else{
                    int ox=(ch%16)*cell,oy=(ch/16)*cell;
                    for(int row=0;row<8;row++)for(int col=0;col<8;col++)
                        if((font.getRGB(ox+col*cell/8,oy+row*cell/8)>>>24)>127)g.fillRect(col,row,1,1);
                }
                g.translate(Minecraft.getInstance().font.width(Character.toString(ch)),0);
            }
            g.setTransform(before);
        }
    }
}
