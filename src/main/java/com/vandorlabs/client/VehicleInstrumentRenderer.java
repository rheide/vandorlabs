package com.vandorlabs.client;

import com.vandorlabs.physics.FlightEnvelope;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.vehicle.EntityGroundVehicle;
import com.vandorlabs.vehicle.VehiclePose;
import com.vandorlabs.vehicle.VehicleStatus;
import com.vandorlabs.vehicle.VehicleWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;


/** Square-pixel instrument faces for the same physical displays as Vehicle Status. */
final class VehicleInstrumentRenderer {
    private VehicleInstrumentRenderer() {}

    static void draw(VehicleInstrument instrument, World world, BlockPos pos, int height) {
        draw(instrument,world,pos,height,false);
    }

    static void draw(VehicleInstrument instrument,World world,BlockPos pos,int height,boolean frontGlass){
        draw(instrument,world,pos,height,frontGlass,false);
    }

    /**
     * @param longSlope the picture covers one long sloping pane read from beneath its rear end. The glass
     *                  above the pilot's sightline is then very close to their head, so the HUD keeps its
     *                  horizon on that sightline and lists every readout at or below it.
     */
    static void draw(VehicleInstrument instrument,World world,BlockPos pos,int height,boolean frontGlass,boolean longSlope){
        draw(instrument,world,pos,height,frontGlass,longSlope,false);
    }

    static void draw(VehicleInstrument instrument,World world,BlockPos pos,int height,boolean frontGlass,boolean longSlope,boolean longCanopy){
        EntityGroundVehicle craft = world instanceof VehicleWorld ? ((VehicleWorld)world).craft : null;
        if(instrument==VehicleInstrument.RESERVES){
            RedstoneScreenRenderer.drawReserves(VehicleStatus.reserves(world,pos),height,craft!=null);
            return;
        }
        if (craft == null || craft.structure == null) {
            TileEntity controller = VehicleStatus.controller(world, pos);
            double altitude = controller == null ? pos.getY() : controller.getPos().getY();
            EnumFacing facing = controller == null ? EnumFacing.NORTH : world.getBlockState(controller.getPos())
                    .getValue(com.vandorlabs.blocks.BlockVehicleController.FACING);
            drawFace(instrument,height,0,0,heading(facing,0),altitude,0,0,frontGlass,longSlope,longCanopy,false);
            return;
        }
        VehiclePose pose = craft.visualPose(Minecraft.getMinecraft().getRenderPartialTicks());
        double ceiling = craft.dimension == 0 || craft.cruise.orbit() ? FlightEnvelope.MAX_ALTITUDE
                : ((VehicleWorld)world).parent.getActualHeight() - craft.structure.bounds.maxY - 1;
        double projected = craft.flightReadout().projectedSpeed(ceiling) * 72;
        drawFace(instrument,height,pose.pitch,pose.bank,heading(craft.structure.facing,pose.yaw),
                craft.flightAltitude(),Math.abs(craft.driveSpeed)*72,projected,frontGlass,longSlope,longCanopy,true);
    }

    private static double heading(EnumFacing face, double yaw) {
        return (face.getHorizontalAngle() + 180 + yaw % 360 + 360) % 360;
    }

    static void drawFace(VehicleInstrument instrument, int height, double pitch, double bank, double heading,
                         double altitude, double speed, double projectedMax) {
        drawFace(instrument,height,pitch,bank,heading,altitude,speed,projectedMax,false,false,false,false);
    }

    static final double LONG_SLOPE_HUD_CENTER=com.vandorlabs.screen.FlightInstrumentFace.LONG_SLOPE_HUD_CENTER;
    private static void drawFace(VehicleInstrument instrument,int height,double pitch,double bank,double heading,
                                 double altitude,double speed,double projectedMax,boolean frontGlass,boolean longSlope,boolean longCanopy,boolean carried){
        if(!instrument.isHud()){GlStateManager.enableBlend();GlStateManager.tryBlendFuncSeparate(770,771,1,0);}
        if(!instrument.isHud())RedstoneScreenRenderer.skin().backdrop(height);
        com.vandorlabs.screen.FlightInstrumentFace.draw(carried?CARRIED:PARKED,instrument,height,pitch,bank,heading,altitude,speed,projectedMax,frontGlass,longSlope,longCanopy);
        GlStateManager.color(1,1,1,1);
        if(!instrument.isHud())GlStateManager.disableBlend();
    }

    private static final InstrumentCanvas CARRIED=new InstrumentCanvas(true),PARKED=new InstrumentCanvas(false);
    private static final class InstrumentCanvas implements com.vandorlabs.screen.FlightInstrumentFace.Canvas {
        private final boolean carried;
        InstrumentCanvas(boolean carried){this.carried=carried;}
        private BufferBuilder buffer;
        public void begin(){
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,240,240);
            RedstoneScreenRenderer.bindWhite();
            buffer=Tessellator.getInstance().getBuffer();buffer.begin(7,BlockSurfaceFormat.get());
        }
        public void end(){Tessellator.getInstance().draw();}
        public void background(int height,int color){RedstoneScreenRenderer.skin().scan(buffer,height,carried);}
        public boolean bezel(double x,double y,double radius){
            end();
            RedstoneScreenRenderer.skin().dial(x,y,radius);
            begin();
            return true;
        }
        public void pushHud(float scale,double x,double y,double originX,double originY){
            GlStateManager.pushMatrix();GlStateManager.translate(x,y,0);GlStateManager.scale(scale,scale,1);GlStateManager.translate(-originX,-originY,0);
        }
        public void popHud(){GlStateManager.popMatrix();}
        public void vertex(double x,double y,double z,int color){
            color=RedstoneScreenRenderer.skin().color(color);
            buffer.pos(x,y,z).color(color>>16&255,color>>8&255,color&255,RedstoneScreenRenderer.alpha(color>>>24)).tex(.5,.5).lightmap(240,240).normal(0,0,1).endVertex();
        }
        public void label(String text,double x,double y,double width,float scale,int color){
            if(text.isEmpty())return;
            FontRenderer font=Minecraft.getMinecraft().fontRenderer;
            int size=font.getStringWidth(text);float fit=Math.min(scale,(float)(width/Math.max(1,size)));
            GlStateManager.pushMatrix();GlStateManager.translate(x-size*fit/2,y,0);GlStateManager.scale(fit,fit,1);
            RedstoneScreenRenderer.text(font,text,0,0,color);GlStateManager.popMatrix();
        }
    }
}
