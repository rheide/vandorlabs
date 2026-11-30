package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vandorlabs.neoforge.screen.NativeScreenRenderPlan;
import com.vandorlabs.neoforge.screen.NativeScreenControls;
import com.vandorlabs.neoforge.screen.NativeScreenBlock;
import com.vandorlabs.neoforge.screen.NativeScreenEntity;
import com.vandorlabs.neoforge.screen.NativeScreenRenderProjection;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.neoforge.vehicle.NativeVehicleStatus;
import com.vandorlabs.screen.VehicleStatusLayout;
import com.vandorlabs.screen.ScreenFamily;
import com.vandorlabs.screen.ScreenRenderPose;
import net.minecraft.core.BlockPos;
import com.vandorlabs.render.ScreenSurface;
import org.joml.Matrix4fc;
import com.vandorlabs.redstone.ChannelList;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;

/** Carried mode controls drawn on the same surface and pixel bounds hit-tested by the pilot. */
public final class NativeVehicleStatusRenderer {
    private record Face(Matrix4f local, int height) {}
    private record Reading(int mode, int available, int y, int clearance, int speed, int fuel, int capacity,
                           boolean high, int x, int z, boolean emergency, String flightBlocker, String navigation, boolean following) {}
    private static final class Labels {
        final Reading state;
        NativeOverlayCanvas.Mesh full, half;
        Labels(Reading state) { this.state = state; }
    }
    private final NativeOverlayCanvas canvas;
    private final NativeScreenRowsRenderer rows;
    private NativeReservesRenderer reserves;
    private NativeFlightInstrumentRenderer instruments;
    private NativeSpeedAutopilotRenderer speedAutopilot;
    private NativeGroundVehicle drawingCraft;
    private record ScreenRows(NativeScreenEntity.Visual source,int primary,int secondary,NativeScreenEntity.Visual shown){}
    private final Map<NativeScreenEntity,ScreenRows> liveRows=new WeakHashMap<>();
    private NativeScreenEntity.Visual screenRows(NativeGroundVehicle craft,BlockPos local,NativeScreenEntity tile){
        var visual=tile.visual();
        if(!visual.controls().get(0).enabled()&&!visual.controls().get(1).enabled())return visual;
        int first=craft.meterSurface(local,0),second=craft.meterSurface(local,1);
        var saved=liveRows.get(tile);
        if(saved!=null&&saved.source==visual&&saved.primary==first&&saved.secondary==second)return saved.shown;
        var shown=new NativeScreenEntity.Visual(visual.family(),visual.settings(),visual.frames(),visual.glass(),
            List.of(withMeters(visual.controls().get(0),first),withMeters(visual.controls().get(1),second)),
            visual.effectivePower(),visual.physicalPower(),visual.inert(),visual.geometryRevision(),visual.appearance(),visual.chip(),visual.chipPage());
        liveRows.put(tile,new ScreenRows(visual,first,second,shown));
        return shown;
    }
    private static NativeScreenControls withMeters(NativeScreenControls surface,int packed){
        if(!surface.enabled())return surface;
        var rows=new ArrayList<>(surface.rows());
        for(int i=0;i<rows.size();i++){
            var row=rows.get(i);
            int level = packed >>> (4 * i) & 15;
            if (level == 0) continue;
            rows.set(i, new NativeScreenControls.Row(row.label(), row.channels(), row.slider(), row.pulse(),
                    row.min(), row.max(), level, java.util.Map.of(), ChannelList.EMPTY, !row.status(),
                    row.pulse() ? Long.MAX_VALUE : 0, row.status()));
        }
        return new NativeScreenControls(true,surface.title(),rows);
    }
    private final Map<NativeVehicleStatus.Panel, Face> faces = new WeakHashMap<>();
    private final Map<NativeGroundVehicle, Labels> readings = new WeakHashMap<>();
    private final Map<net.minecraft.world.level.block.entity.BlockEntity, Labels> parkedReadings = new WeakHashMap<>();
    private final Matrix4f matrix = new Matrix4f();
    private NativeFlatWallModel.Bake source;
    private NativeScreenRenderer.Bake screens;

    public NativeVehicleStatusRenderer(Font font) {
        canvas = new NativeOverlayCanvas(font);
        rows = new NativeScreenRowsRenderer(font);
    }

    private static Face face(NativeVehicleStatus.Panel panel) {
        double[] values = new double[16];
        var arm = panel.projection().armPose();
        if (arm == null) ScreenRenderPose.write(ScreenFamily.SCREEN, new ScreenFamily.State(panel.facing(), false, false, false), false, -1, values);
        else NativeDisplayArmMesh.transform(arm, values);
        float[] floats = new float[16];
        for (int index = 0; index < floats.length; index++) floats[index] = (float)values[index];
        var ui = new Matrix4f();
        NativeOverlayCanvas.uiMatrix(panel.projection().surface, VehicleStatusLayout.WIDTH, panel.projection().height, ui);
        return new Face(new Matrix4f().set(floats).mul(ui), panel.projection().height);
    }

    public void renderScreen(NativeGroundVehicle craft, BlockPos local, NativeScreenEntity tile, PoseStack poses,
                             MultiBufferSource buffers, int light, int overlay) {
        var next = NativePanelPlaybackRenderer.currentBake();
        if (next == null || !(tile.getBlockState().getBlock() instanceof NativeScreenBlock block)) return;
        if (source != next) {
            source = next;
            rows.clear();liveRows.clear();
            reserves=new NativeReservesRenderer(Minecraft.getInstance().font);
            instruments=new NativeFlightInstrumentRenderer(Minecraft.getInstance().font);
            speedAutopilot=new NativeSpeedAutopilotRenderer(Minecraft.getInstance().font);
            screens = new NativeScreenRenderer.Bake(next, Minecraft.getInstance().getResourceManager());
        }
        drawingCraft=craft;
        try {
            var visual=screenRows(craft,local,tile);
            var state=block.screenState(tile.getBlockState());
            if(tile.displayArm())NativeScreenRenderer.renderArmAt(screens,visual,state,tile.armShape().geometry(),craft.level(),tile.getBlockPos(),
                    poses,buffers,light,overlay,craft.level().getGameTime(),this::renderRows);
            else NativeScreenRenderer.renderAt(screens,visual,state,NativeScreenRenderProjection.SINGLE,craft.level(),tile.getBlockPos(),
                    poses,buffers,light,overlay,craft.level().getGameTime(),this::renderRows);
        } finally { drawingCraft=null; }
    }

    private void renderRows(NativeScreenRenderPlan.Binding binding,NativeScreenEntity.Visual visual,
            ScreenFamily.State state,int slot,ScreenSurface.Quad content,Matrix4fc transform,
            PoseStack poses,MultiBufferSource buffers,int light,int overlay,long time){
        if(binding==NativeScreenRenderPlan.Binding.INSTRUMENT)instruments.draw(com.vandorlabs.screen.VehicleInstrument.forChoice(visual.appearance().surface(slot)),visual.family().half(slot)?64:128,content,transform,poses,buffers,drawingCraft,drawingCraft.blockPosition(),1,false,false,false);
        else if(binding==NativeScreenRenderPlan.Binding.SPEED_AUTOPILOT)speedAutopilot.draw(drawingCraft,visual.family().half(slot)?64:128,content,transform,poses,buffers);
        else if(binding==NativeScreenRenderPlan.Binding.RESERVES)reserves.draw(reserves.carried(drawingCraft),visual.family().half(slot)?64:128,content,transform,poses,buffers);
        else if(binding==NativeScreenRenderPlan.Binding.ROWS)
            rows.emit(binding,visual,state,slot,content,transform,poses,buffers,light,overlay,time);
    }

    public void render(NativeGroundVehicle craft, PoseStack poses, MultiBufferSource buffers) {
        if (craft.statusPanels().isEmpty()) return;
        var labels=carried(craft);
        for (var panel : craft.statusPanels()) {
            if (panel.choice() != NativeVehicleStatus.SURFACE) continue;
            var face = faces.computeIfAbsent(panel, NativeVehicleStatusRenderer::face);
            var at = panel.pos();
            matrix.set(poses.last().pose()).translate(at.getX(), at.getY(), at.getZ()).mul(face.local);
            draw(labels,face.height,matrix,buffers,1);
        }
    }

    private Labels carried(NativeGroundVehicle craft) {
        var thrust = craft.flightReadout();
        var player = Minecraft.getInstance().player;
        var reading = new Reading(craft.mode() + 1, craft.statusModes(player), (int)Math.floor(craft.flightAltitude()),
                Math.round(craft.groundClearance()), Math.round(Math.abs(craft.driveSpeed()) * 20), thrust.fuel(),
                thrust.capacity(), craft.highFlight(), (int)craft.routeX(), (int)craft.routeZ(), craft.showsEmergencyPark(player),craft.flightBlocker(player),craft.autonavigationStatus(),craft.autonavigationRunning());
        var labels = readings.get(craft);
        if (labels == null || !labels.state.equals(reading)) {
            labels = new Labels(reading);
            readings.put(craft, labels);
        }
        return labels;
    }

    void renderGlass(net.minecraft.world.level.block.entity.BlockEntity owner,NativeReservesRenderer resources,
                     NativeGroundVehicle craft,Matrix4fc surface,MultiBufferSource buffers,float opacity) {
        if(craft!=null){draw(carried(craft),128,surface,buffers,opacity);return;}
        var value=resources.parked(owner);
        var controller=resources.controller(owner);
        int modes=1<<VehicleStatusLayout.PARK;
        if(controller!=null)modes|=1<<VehicleStatusLayout.TAXI;
        var reading=new Reading(VehicleStatusLayout.PARK,modes,controller==null?owner.getBlockPos().getY():controller.getY(),
                -1,0,(int)value.fuel,(int)value.tankCapacity,false,0,0,false,null,"",false);
        var labels=parkedReadings.get(owner);
        if(labels==null||!labels.state.equals(reading)){labels=new Labels(reading);parkedReadings.put(owner,labels);}
        draw(labels,128,surface,buffers,opacity);
    }

    private void draw(Labels labels,int height,Matrix4fc surface,MultiBufferSource buffers,float opacity){
        var reading=labels.state;
        var solid=NativeOverlayCanvas.solid(buffers,opacity==1);
        var layout=VehicleStatusLayout.forHeight(height);
        if(opacity==1)NativeOverlayCanvas.rectangle(solid,surface,0,0,128,height,0,0xff17252f);
        for(int mode=0;mode<VehicleStatusLayout.MODE_COUNT;mode++){
            int color=NativeOverlayCanvas.opacity(layout.buttonColor(reading.available,mode,reading.mode),opacity);
            NativeOverlayCanvas.rectangle(solid,surface,layout.left(mode),layout.top(mode),layout.right(mode),layout.bottom(mode),.01,color);
        }
        if (!reading.navigation.isEmpty()) {
            int color = NativeOverlayCanvas.opacity(reading.mode != VehicleStatusLayout.TAXI ? VehicleStatusLayout.DISABLED_COLOR
                    : reading.following ? VehicleStatusLayout.ACTIVE_COLOR : VehicleStatusLayout.ENABLED_COLOR, opacity);
            NativeOverlayCanvas.rectangle(solid, surface, 6, layout.autopilotTop, 122, layout.autopilotBottom, .01, color);
            if (reading.mode == VehicleStatusLayout.TAXI) NativeOverlayCanvas.rectangle(solid, surface, 6, layout.footerTop, 48,
                    layout.footerBottom, .01, NativeOverlayCanvas.opacity(VehicleStatusLayout.ENABLED_COLOR, opacity));
        }
        if(reading.emergency)NativeOverlayCanvas.rectangle(solid,surface,52,layout.footerTop,122,layout.footerBottom,.01,
                NativeOverlayCanvas.opacity(0xff883c41,opacity));
        boolean compact=height<=64;
        if(compact&&labels.half==null)labels.half=labels(reading,true);
        if(!compact&&labels.full==null)labels.full=labels(reading,false);
        NativeOverlayCanvas.draw(compact?labels.half:labels.full,surface,buffers,LightTexture.FULL_BRIGHT,opacity);
    }

    private NativeOverlayCanvas.Mesh labels(Reading reading, boolean compact) {
        var layout = VehicleStatusLayout.forHeight(compact ? 64 : 128);
        return canvas.build(text -> {
            String speed = reading.speed + " m/s";
            if (!compact || reading.navigation.isEmpty()) text.plain(compact && reading.mode == VehicleStatusLayout.FLIGHT ? "Flight   " + speed : "VEHICLE STATUS",
                    8, compact ? 3 : 7, 0xe1efff);
            if (!reading.navigation.isEmpty()) {
                int color = reading.following ? 0x072d24 : 0xe1efff;
                text.fitted(reading.navigation, 9, layout.autopilotTop + (compact ? 1 : 3), 111, color);
                if (reading.mode == VehicleStatusLayout.TAXI)
                    text.fitted("Next >", 9, layout.footerTop + 2, 35, 0xe1efff);
            }
            for (int mode = 0; mode < VehicleStatusLayout.MODE_COUNT; mode++) {
                int color = !layout.enabled(reading.available, mode) ? 0xa0aab0 : mode == reading.mode ? 0x072d24 : 0xffffff;
                text.centered(VehicleStatusLayout.label(mode), layout.centerX(mode), layout.centerY(mode) - 4, color);
            }
            String elevation = "Y " + reading.y;
            String location = reading.high ? "X " + reading.x + "  Z " + reading.z
                    : reading.clearance < 0 ? "" : (compact ? "AGL " : "Ground clearance ") + reading.clearance + " m";
            String fuel = VehicleStatusLayout.fuelText(reading.fuel, reading.capacity);
            if (compact) {
                text.fitted(elevation, 8, 43, 48, 0xc5daf0);
                text.fitted(fuel, 57, 43, 63, 0xf2cf8a);
                if (reading.navigation.isEmpty()) text.fitted(location, 8, 54, reading.emergency ? 40 : 112, 0xc5daf0);
            } else {
                text.fitted(elevation, 8, 79, 50, 0xc5daf0);
                if (reading.mode == VehicleStatusLayout.FLIGHT) text.fitted(speed, 59, 79, 61, 0xc5daf0);
                if(reading.flightBlocker!=null)text.fitted(reading.flightBlocker,8,89,112,0xffd19b);
                else text.fitted(location, 8, 89, 112, 0xc5daf0);
                text.fitted(fuel, 8, 99, 112, 0xf2cf8a);
            }
            if (reading.emergency) text.fitted("Emergency Park", 55, layout.footerTop + 2, 64, 0xffe5bb);
        });
    }
}
