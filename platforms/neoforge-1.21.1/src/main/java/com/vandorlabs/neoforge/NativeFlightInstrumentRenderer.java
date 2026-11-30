package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.physics.FlightEnvelope;
import com.vandorlabs.render.ScreenSurface;
import com.vandorlabs.screen.FlightInstrumentFace;
import com.vandorlabs.screen.VehicleInstrument;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** Draws instruments directly onto the selected surface with the platform's normal vertex buffers. */
public final class NativeFlightInstrumentRenderer implements FlightInstrumentFace.Canvas {
    private final Matrix4f matrix=new Matrix4f(),ui=new Matrix4f(),label=new Matrix4f(),saved=new Matrix4f();
    private final Font font;
    private MultiBufferSource buffers;
    private VertexConsumer solid;
    private float opacity;
    private final java.util.Map<net.minecraft.world.level.block.entity.BlockEntity,
            com.vandorlabs.neoforge.vehicle.NativeVehicleReserves> parked=new java.util.WeakHashMap<>();
    public NativeFlightInstrumentRenderer(Font font){this.font=font;}

    public void draw(VehicleInstrument instrument,int height,ScreenSurface.Quad face,Matrix4fc transform,PoseStack poses,
                     MultiBufferSource target,NativeGroundVehicle vehicle,BlockPos origin,float alpha,boolean front,boolean slope,boolean longCanopy){
        NativeOverlayCanvas.uiMatrix(face,128,height,ui);
        matrix.set(poses.last().pose()).mul(transform).mul(ui);
        draw(instrument,height,matrix,target,vehicle,origin,alpha,front,slope,longCanopy);
    }

    public void draw(VehicleInstrument instrument,int height,Matrix4fc surface,MultiBufferSource target,NativeGroundVehicle vehicle,
                     BlockPos origin,float alpha,boolean front,boolean slope,boolean longCanopy){
        double pitch=0,bank=0,heading=0,altitude=origin.getY(),speed=0,max=0;
        if(vehicle!=null){
            float partial=Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            pitch=vehicle.renderPitch(partial);bank=vehicle.renderBank(partial);
            heading=Mth.positiveModulo(vehicle.facing().toYRot()+180+Mth.rotLerp(partial,vehicle.yRotO,vehicle.getYRot()),360);
            altitude=vehicle.flightAltitude();speed=Math.abs(vehicle.driveSpeed())*72;
            var flight=vehicle.flightReadout();
            max=FlightEnvelope.reserveCruiseSpeed(flight.ceiling(),flight.effectiveMass(),flight.thrust())*72;
        }else{
            var world=Minecraft.getInstance().level;
            var owner=world==null?null:world.getBlockEntity(origin);
            if(owner!=null){
                var scan=parked.computeIfAbsent(owner,key->new com.vandorlabs.neoforge.vehicle.NativeVehicleReserves());
                scan.parked(world,origin);
                var controller=scan.controller();
                if(controller!=null&&world.hasChunkAt(controller)){
                    var state=world.getBlockState(controller);
                    var property=net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
                    if(state.hasProperty(property)){
                        heading=(state.getValue(property).toYRot()+180)%360;
                        altitude=controller.getY();
                    }
                }
            }
        }
        matrix.set(surface);buffers=target;opacity=alpha;
        try{FlightInstrumentFace.draw(this,instrument,height,pitch,bank,heading,altitude,speed,max,front,slope,longCanopy);}
        finally{buffers=null;solid=null;}
    }

    public void begin(){solid=NativeOverlayCanvas.solid(buffers,opacity==1);}
    public void end(){solid=null;}
    public void background(int height,int color){if(opacity==1)NativeOverlayCanvas.rectangle(solid,matrix,0,0,128,height,0,color);}
    public void pushHud(float scale,double x,double y,double originX,double originY){
        saved.set(matrix);matrix.translate((float)x,(float)y,0).scale(scale,scale,1).translate((float)-originX,(float)-originY,0);
    }
    public void popHud(){matrix.set(saved);}
    private int color(int rgb){return Math.round(opacity*255)<<24|(rgb&0xffffff);}
    public void vertex(double x,double y,double z,int rgb){
        NativeOverlayCanvas.vertex(solid,matrix,(float)x,(float)y,(float)z,color(rgb),0,0,LightTexture.FULL_BRIGHT,false);
    }
    public void label(String value,double x,double y,double width,float scale,int rgb){
        if(value.isEmpty())return;
        int pixels=font.width(value);
        float fit=Math.min(scale,(float)(width/Math.max(1,pixels)));
        label.set(matrix).translate((float)x-pixels*fit/2,(float)y,.04f).scale(fit,fit,1);
        font.drawInBatch(value,0,0,color(rgb),false,label,buffers,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
    }
}
