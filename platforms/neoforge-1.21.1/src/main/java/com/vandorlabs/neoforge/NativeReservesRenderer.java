package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vandorlabs.neoforge.screen.NativeScreenEntity;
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
    private final Map<NativeScreenEntity,NativeVehicleReserves> parked=new WeakHashMap<>();
    private final Map<NativeGroundVehicle,Sample> carried=new WeakHashMap<>();
    private final Map<LabelKey,NativeOverlayCanvas.Mesh> labels=new LinkedHashMap<>(32,.75f,true);
    private final Matrix4f matrix=new Matrix4f(),ui=new Matrix4f();
    NativeReservesRenderer(Font font){canvas=new NativeOverlayCanvas(font);}
    VehicleReservesPanel.Reading parked(NativeScreenEntity screen){
        var scan=parked.get(screen);
        if(scan==null){
            if(parked.size()>=64)parked.clear();
            scan=new NativeVehicleReserves();parked.put(screen,scan);
        }
        return scan.parked(screen.getLevel(),screen.getBlockPos());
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
        var solid=NativeOverlayCanvas.solid(buffers);
        VehicleReservesPanel.background((l,t,r,b,z,c)->NativeOverlayCanvas.rectangle(solid,matrix,l,t,r,b,z,c),value,height,true);
        var key=new LabelKey(height,value.fuel,value.tankCapacity,value.drives,value.charge,value.batteryCapacity,value.racks,value.complete);
        var mesh=labels.get(key);
        if(mesh==null){
            mesh=canvas.build(text->VehicleReservesPanel.labels(text::fitted,value,height));
            if(labels.size()>=128)labels.remove(labels.keySet().iterator().next());
            labels.put(key,mesh);
        }
        NativeOverlayCanvas.draw(mesh,matrix,buffers,LightTexture.FULL_BRIGHT);
    }
}
