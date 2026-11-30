package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.neoforge.vehicle.NativeVehicleReserves;
import com.vandorlabs.render.ScreenSurface;
import com.vandorlabs.screen.VehicleReservesPanel;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

final class NativeReservesRenderer {
    private record LabelKey(int height,long fuel,long tank,int drives,long charge,long capacity,int racks,boolean complete){}
    private record Sample(long tick,VehicleReservesPanel.Reading reading){}
    private final NativeOverlayCanvas canvas;
    private final Map<net.minecraft.world.level.block.entity.BlockEntity,NativeVehicleReserves> parked=new WeakHashMap<>();
    private final Map<NativeGroundVehicle,Sample> carried=new WeakHashMap<>();
    private final Map<LabelKey,NativeOverlayCanvas.Mesh> labels=new LinkedHashMap<>(32,.75f,true);
    private final Matrix4f matrix=new Matrix4f(),ui=new Matrix4f();
    NativeReservesRenderer(Font font){canvas=new NativeOverlayCanvas(font);}
    VehicleReservesPanel.Reading parked(net.minecraft.world.level.block.entity.BlockEntity screen){
        var scan=parked.get(screen);
        if(scan==null){
            if(parked.size()>=64)parked.clear();
            scan=new NativeVehicleReserves();parked.put(screen,scan);
        }
        return scan.parked(screen.getLevel(),screen.getBlockPos());
    }
    net.minecraft.core.BlockPos controller(net.minecraft.world.level.block.entity.BlockEntity screen){
        var scan=parked.get(screen);
        return scan==null?null:scan.controller();
    }
    VehicleReservesPanel.Reading carried(NativeGroundVehicle craft){
        long tick=craft.level().getGameTime();
        var sample=carried.get(craft);
        if(sample==null||tick<sample.tick||tick-sample.tick>=5){
            sample=new Sample(tick,NativeVehicleReserves.carried(craft));carried.put(craft,sample);
        }
        return sample.reading;
    }
    void draw(VehicleReservesPanel.Reading value,int height,ScreenSurface.Quad content,Matrix4fc transform,
              PoseStack poses,MultiBufferSource buffers){
        NativeOverlayCanvas.uiMatrix(content,128,height,ui);
        matrix.set(poses.last().pose()).mul(transform).mul(ui);
        draw(value,height,matrix,buffers,1);
    }
    void draw(VehicleReservesPanel.Reading value,int height,Matrix4fc surface,MultiBufferSource buffers,float opacity){
        var solid=NativeOverlayCanvas.solid(buffers,opacity==1);
        VehicleReservesPanel.background((l,t,r,b,z,c)->NativeOverlayCanvas.rectangle(solid,surface,l,t,r,b,z,NativeOverlayCanvas.opacity(c,opacity)),value,height,opacity==1);
        var key=new LabelKey(height,value.fuel,value.tankCapacity,value.drives,value.charge,value.batteryCapacity,value.racks,value.complete);
        var mesh=labels.get(key);
        if(mesh==null){
            mesh=canvas.build(text->VehicleReservesPanel.labels(text::fitted,value,height));
            if(labels.size()>=128)labels.remove(labels.keySet().iterator().next());
            labels.put(key,mesh);
        }
        NativeOverlayCanvas.draw(mesh,surface,buffers,LightTexture.FULL_BRIGHT,opacity);
    }
}
