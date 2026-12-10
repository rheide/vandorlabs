package com.vandorlabs.client;

import com.vandorlabs.vehicle.*;
import com.vandorlabs.tiles.*;
import com.vandorlabs.screen.VehicleStatusLayout;
import com.vandorlabs.screen.VehicleInstrument;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.math.BlockPos;
import java.awt.image.BufferedImage;
import java.io.File;

/** Shared status renderer must retain modes while omitting unavailable Autopilot controls. */
final class VehicleStatusRenderChecks {
    static void instruments(Minecraft mc,File output)throws Exception{
        for(VehicleInstrument gauge:VehicleInstrument.values()){
            if(VehicleInstrument.interactive(gauge.choice)||gauge==VehicleInstrument.RESERVES)continue;
            for(int height:new int[]{64,128}){
                BufferedImage first=instrumentFrame(mc,height,()->VehicleInstrumentRenderer.drawFace(gauge,height,0,0,0,200,80,320));
                BufferedImage second=instrumentFrame(mc,height,()->VehicleInstrumentRenderer.drawFace(gauge,height,24,35,115,2350,80,900));
                int delta=0;
                int x0=height==64?280:112,x1=height==64?498:400;
                int y0=height==64?32:88,y1=height==64?225:440;
                for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){
                    if(first.getRGB(x,y)!=second.getRGB(x,y))delta++;
                }
                require(delta>30,gauge.label+" geometry responds to telemetry, including airspeed range: "+height+" pixels="+delta);
                javax.imageio.ImageIO.write(second,"png",new File(output,"shot_vehicle-"+gauge.name().toLowerCase(java.util.Locale.ROOT)+"-"+height+".png"));
            }
        }
        System.out.println("[vandorlabs][reprolab] vehicle-instruments PASS attitude, cardinal heading, altitude, dynamic speed range, compact and full panels");
    }

    static void airborneInstruments(Minecraft mc,File output,EntityGroundVehicle craft,BlockPos screen)throws Exception{
        require(craft.flightReadout().projectedSpeed(com.vandorlabs.physics.FlightEnvelope.MAX_ALTITUDE)==2.5,
                "flight fixture reports the 50 m/s geographic speed limit to the instruments");
        for(VehicleInstrument gauge:VehicleInstrument.values()){
            if(VehicleInstrument.interactive(gauge.choice))continue;
            BufferedImage image=instrumentFrame(mc,128,()->VehicleInstrumentRenderer.draw(gauge,craft.view,screen,128));
            javax.imageio.ImageIO.write(image,"png",new File(output,"shot_airborne-"+gauge.name().toLowerCase(java.util.Locale.ROOT)+".png"));
        }
    }

    static void speedPanel(Minecraft mc,File output,EntityGroundVehicle craft,BlockPos screen,int height)throws Exception{
        BufferedImage image=instrumentFrame(mc,height,()->RedstoneScreenRenderer.drawVehicleSelection(VehicleInstrument.AUTOPILOT,craft.view,screen,height));
        for(int i=7;i<=14;i++){
            int x=com.vandorlabs.screen.SpeedAutopilotPanel.left(i)+1,y=com.vandorlabs.screen.SpeedAutopilotPanel.top(i,height)+1;
            int rgb=image.getRGB(x*4,y*4)&0xffffff;
            require(rgb==(i==7&&craft.speedHoldSetting()>0?0x26886c:0x345d74),"enabled speed control "+i+" rendered at the clickable coordinates");
        }
        javax.imageio.ImageIO.write(image,"png",new File(output,"shot_autopilot-"+height+".png"));
    }
    static void styles(Minecraft mc,File output)throws Exception{
        int height=128;
        BlockPos at=mc.player.getPosition();
        for(int size:new int[]{64,height}){
            BufferedImage sheet=new BufferedImage(128*6,size*3,BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D graphics=sheet.createGraphics();
            try{
                for(VehicleInstrument face:VehicleInstrument.CHOICES){
                    BufferedImage cool=instrumentFrame(mc,size,()->RedstoneScreenRenderer.drawVehicleSelection(face.choice,mc.world,at,size));
                    BufferedImage gold=instrumentFrame(mc,size,()->RedstoneScreenRenderer.drawVehicleSelection(face.goldChoice(),mc.world,at,size));
                    int warm=0,changed=0;
                    for(int y=0;y<gold.getHeight();y+=2)for(int x=0;x<gold.getWidth();x+=2){
                        int pixel=gold.getRGB(x,y),r=(pixel>>16)&255,b=pixel&255;
                        require(!((pixel&0xffffff)==0xff00ff),"instrument artwork resolves in the packaged JAR");
                        if(r>130&&r-b>48)warm++;
                        if(pixel!=cool.getRGB(x,y))changed++;
                    }
                    require(changed>50&&warm>12,face.label+" styled face has distinct illuminated gold pixels: "+changed+"/"+warm);
                    int column=face.ordinal()%3,row=face.ordinal()/3;
                    graphics.drawImage(cool,column*128,row*size,128,size,null);
                    graphics.drawImage(gold,(column+3)*128,row*size,128,size,null);
                }
            }finally{graphics.dispose();}
            javax.imageio.ImageIO.write(sheet,"png",new File(output,"vehicle-panel-styles-"+size+".png"));
        }
        System.out.println("[vandorlabs] vehicle-panel-styles PASS nine instruments, both palettes, full and half sizes");
    }
    private static int[] firstMarkers;
    private static double sampledAt;
    private static int attempts;

    /** Compare actual pixels from four renderer paths at two times, on the parked glass and then in its vehicle view. */
    static boolean borderMotion(Minecraft mc,net.minecraft.world.World world,BlockPos pos)throws Exception{
        if(firstMarkers!=null && VehicleShapeRenderer.ticks()-sampledAt<7)return false;
        VehicleInstrument[] faces={VehicleInstrument.STATUS,VehicleInstrument.AUTOPILOT,VehicleInstrument.RESERVES,VehicleInstrument.COMPASS};
        int[] markers=new int[faces.length*2];
        boolean carried=world instanceof VehicleWorld;
        for(int i=0;i<markers.length;i++){
            boolean gold=i>=faces.length;
            int height=gold?64:128;
            VehicleInstrument face=faces[i%faces.length];
            int choice=gold?face.goldChoice():face.choice;
            VehiclePanelSkin skin=gold?VehiclePanelSkin.GOLD:VehiclePanelSkin.COOL;
            BufferedImage frame=instrumentFrame(mc,height,()->RedstoneScreenRenderer.drawVehicleSelection(choice,world,pos,height));
            markers[i]=topMarker(frame,skin.color(skin.accent));
            require(markers[i]>=0 && (carried||markers[i]==0),face.label+" carried="+carried+" height="+height+" edge position="+markers[i]);
        }
        sampledAt=VehicleShapeRenderer.ticks();
        if(firstMarkers==null){firstMarkers=markers;attempts=0;return false;}
        for(int i=0;i<markers.length;i++){
            if(carried&&markers[i]==firstMarkers[i]){
                require(++attempts<8,"carried edge lights did not advance: "+java.util.Arrays.toString(markers));
                return false;
            }
        }
        System.out.println("[vandorlabs] vehicle-panel-border PASS carried="+carried+" first="+java.util.Arrays.toString(firstMarkers)+" next="+java.util.Arrays.toString(markers));
        firstMarkers=null;
        return true;
    }

    private static int topMarker(BufferedImage frame,int accent){
        // The four-pixel LED travels left along the top edge in six-pixel increments.
        for(int station=0;station<18;station++){
            int left=116-station*6;
            if(frame.getRGB((left+1)*4+2,10)==accent && frame.getRGB((left+2)*4+2,10)==accent)return station;
        }
        return -1;
    }

    private static BufferedImage instrumentFrame(Minecraft mc,int height,Runnable render){
        Framebuffer frame=new Framebuffer(512,height*4,true);
        GlStateManager.matrixMode(5889);GlStateManager.pushMatrix();GlStateManager.loadIdentity();
        GlStateManager.ortho(0,128,height,0,-10,10);GlStateManager.matrixMode(5888);GlStateManager.pushMatrix();
        try(TurntableRenderState saved=new TurntableRenderState()){
            frame.bindFramebuffer(true);
            GlStateManager.loadIdentity();GlStateManager.clearColor(0,0,0,1);
            GlStateManager.depthMask(true);GlStateManager.clear(16640);GlStateManager.enableDepth();
            render.run();
            return net.minecraft.util.ScreenShotHelper.createScreenshot(512,height*4,frame);
        }finally{
            GlStateManager.popMatrix();GlStateManager.matrixMode(5889);GlStateManager.popMatrix();GlStateManager.matrixMode(5888);
            frame.deleteFramebuffer();mc.getFramebuffer().bindFramebuffer(true);
        }
    }

    static void run(Minecraft mc,File output)throws Exception{
        VehicleStructure structure=VehicleStructure.display(java.util.Arrays.asList(new VehicleStructure.Cell(BlockPos.ORIGIN,net.minecraft.init.Blocks.STONE.getDefaultState(),null),new VehicleStructure.Cell(BlockPos.ORIGIN.east(),net.minecraft.block.Block.getBlockFromName("vandorlabs:vehicle_controller").getDefaultState(),null)));
        EntityGroundVehicle craft=new EntityGroundVehicle(mc.world);craft.structure=structure;craft.view=new VehicleWorld(mc.world,structure);craft.view.craft=craft;
        for(int state=-1;state<3;state++){
            craft.structure=state<0?VehicleStructure.display(java.util.Collections.singletonList(new VehicleStructure.Cell(BlockPos.ORIGIN,net.minecraft.init.Blocks.STONE.getDefaultState(),null))):structure;craft.view=new VehicleWorld(mc.world,craft.structure);craft.view.craft=craft;
            craft.view.tiles.clear();
            if(state>0){TileEntityAutopilot tile=state==1?new TileEntityWaypoint():new TileEntityAutopilot();tile.setWorld(craft.view);tile.setPos(BlockPos.ORIGIN);craft.view.tiles.put(BlockPos.ORIGIN,tile);}
            craft.view.tileRevision+=state+2;
            Framebuffer frame=new Framebuffer(512,256,true);
            GlStateManager.matrixMode(5889);GlStateManager.pushMatrix();GlStateManager.loadIdentity();GlStateManager.ortho(0,128,64,0,-10,10);GlStateManager.matrixMode(5888);GlStateManager.pushMatrix();
            try(TurntableRenderState saved=new TurntableRenderState()){
                frame.bindFramebuffer(true);GlStateManager.loadIdentity();GlStateManager.clearColor(0,0,0,1);GlStateManager.depthMask(true);GlStateManager.clear(16640);GlStateManager.enableDepth();
                RedstoneScreenRenderer.drawVehicleContents(craft.view,BlockPos.ORIGIN,64);
                BufferedImage image=net.minecraft.util.ScreenShotHelper.createScreenshot(512,256,frame);
                if(state<0){require(!VehicleStatus.hasController(craft.view,BlockPos.ORIGIN),"missing controller detected");buttons(image,64,0,VehicleStatusLayout.PARK);javax.imageio.ImageIO.write(image,"png",new File(output,"vehicle-status-controller-missing.png"));continue;}
                require(VehicleStatus.hasController(craft.view,BlockPos.ORIGIN),"dedicated controller detected");
                require((image.getRGB(484,20)&0xffffff)==(state==2?0x495c69:0x153a29),"Autopilot option visibility state="+state);
                require((image.getRGB(184,236)&0xffffff)==(state==2?0x495c69:0x153a29),"departure option visibility state="+state);
                buttons(image,64,VehicleStatus.availableModes(craft.view,BlockPos.ORIGIN,mc.player),VehicleStatusLayout.TAXI);
                javax.imageio.ImageIO.write(image,"png",new File(output,"vehicle-status-autopilot-"+state+".png"));
            }finally{GlStateManager.popMatrix();GlStateManager.matrixMode(5889);GlStateManager.popMatrix();GlStateManager.matrixMode(5888);frame.deleteFramebuffer();mc.getFramebuffer().bindFramebuffer(true);}
        }
        System.out.println("[vandorlabs][reprolab] vehicle-status-controller-live PASS missing controller warns and disables all four modes");
        System.out.println("[vandorlabs][reprolab] vehicle-status-autopilot-live PASS absent controller and waypoint hide Autopilot/departure; controller restores controls; vehicle modes retained");
    }
    static void design(Minecraft mc,File output,net.minecraft.nbt.NBTTagCompound data)throws Exception{
        data=data.copy();data.setInteger("x",0);data.setInteger("y",0);data.setInteger("z",0);
        VehicleStructure structure=VehicleStructure.display(java.util.Collections.singletonList(new VehicleStructure.Cell(BlockPos.ORIGIN,net.minecraft.block.Block.getBlockFromName("vandorlabs:vehicle_controller").getDefaultState(),data)));
        EntityGroundVehicle craft=new EntityGroundVehicle(mc.world);craft.structure=structure;craft.view=new VehicleWorld(mc.world,structure);craft.view.craft=craft;
        int[] greens=new int[2];
        for(int busy=0;busy<2;busy++){
            craft.transferInProgress=busy==1;Framebuffer frame=new Framebuffer(512,512,true);
            GlStateManager.matrixMode(5889);GlStateManager.pushMatrix();GlStateManager.loadIdentity();GlStateManager.ortho(0,128,128,0,-10,10);GlStateManager.matrixMode(5888);GlStateManager.pushMatrix();
            try(TurntableRenderState saved=new TurntableRenderState()){
                frame.bindFramebuffer(true);GlStateManager.loadIdentity();GlStateManager.clearColor(0,0,0,1);GlStateManager.depthMask(true);GlStateManager.clear(16640);GlStateManager.enableDepth();
                RedstoneScreenRenderer.drawVehicleContents(craft.view,BlockPos.ORIGIN,128);
                BufferedImage image=net.minecraft.util.ScreenShotHelper.createScreenshot(512,512,frame);int model=0,name=0;
                for(int y=0;y<512;y++)for(int x=0;x<512;x++){int rgb=image.getRGB(x,y)&0xffffff,r=rgb>>16,g=rgb>>8&255,b=rgb&255;if(y>=310&&y<440&&x>=360&&b>g&&g>r&&g>100)model++;if(y>=24&&y<68&&r>150&&g>150&&b>150)name++;if(rgb==0x37d8ad)greens[busy]++;}
                require(model==0,"Vehicle Status leaves the saved 3D model out");require(name>100,"vehicle name rendered");
                javax.imageio.ImageIO.write(image,"png",new File(output,"vehicle-design-status-"+(busy==0?"ready":"busy")+".png"));
            }finally{GlStateManager.popMatrix();GlStateManager.matrixMode(5889);GlStateManager.popMatrix();GlStateManager.matrixMode(5888);frame.deleteFramebuffer();mc.getFramebuffer().bindFramebuffer(true);}
        }
        require(greens[0]>greens[1]&&greens[1]>0,"indeterminate progress accompanies four disabled modes");
        System.out.println("[vandorlabs][reprolab] vehicle-design-status PASS name model-removed progress-and-disabled-modes rendered-pixels");
    }
    static void fuel(Minecraft mc,File output,EntityGroundVehicle craft,BlockPos pos)throws Exception{
        VehicleFlightReadout reading=craft.flightReadout();
        require(reading.capacity==com.vandorlabs.drives.MaxwellEngine.tankCapacity(3)&&reading.fuel==reading.capacity,"full-sized 100% fuel label; fuel="+reading.fuel+" capacity="+reading.capacity);
        reserveScreens(mc,output,craft);
        for(int height:new int[]{64,128}){
            Framebuffer frame=new Framebuffer(512,height*4,true);
            GlStateManager.matrixMode(5889);GlStateManager.pushMatrix();GlStateManager.loadIdentity();GlStateManager.ortho(0,128,height,0,-10,10);GlStateManager.matrixMode(5888);GlStateManager.pushMatrix();
            try(TurntableRenderState saved=new TurntableRenderState()){
                frame.bindFramebuffer(true);GlStateManager.loadIdentity();GlStateManager.clearColor(0,0,0,1);GlStateManager.depthMask(true);GlStateManager.clear(16640);GlStateManager.enableDepth();
                RedstoneScreenRenderer.drawVehicleContents(craft.view,pos,height);
                BufferedImage image=net.minecraft.util.ScreenShotHelper.createScreenshot(512,height*4,frame);
                buttons(image,height,VehicleStatus.availableModes(craft.view,pos,mc.player),VehicleStatusLayout.TAXI);
                int x0=height==64?57:8,y0=height==64?43:99,glyphs=0,overflow=0;
                for(int y=y0*4;y<(y0+9)*4;y++)for(int x=x0*4;x<512;x++){
                    if((image.getRGB(x,y)&0xffffff)!=0xc1e8ff)continue;
                    if(x>=121*4)overflow++;else glyphs++;
                }
                require(glyphs>40&&overflow==0,"100% fuel amount ink fits "+height+"px face");
                javax.imageio.ImageIO.write(image,"png",new File(output,"shot_vehicle_status_full_fuel_"+height+".png"));
            }finally{GlStateManager.popMatrix();GlStateManager.matrixMode(5889);GlStateManager.popMatrix();GlStateManager.matrixMode(5888);frame.deleteFramebuffer();mc.getFramebuffer().bindFramebuffer(true);}
        }
    }
    private static void reserveScreens(Minecraft mc,File output,EntityGroundVehicle craft)throws Exception{
        java.util.List<VehicleStructure.Cell> cells=new java.util.ArrayList<>();
        for(net.minecraft.tileentity.TileEntity tile:craft.view.tiles.values()){
            if(!(tile instanceof TileEntityConstructor))continue;
            TileEntityConstructor drive=(TileEntityConstructor)tile;
            if(!drive.maxwell()||!drive.formed())continue;
            for(int x=0;x<2;x++){
                BlockPos pos=new BlockPos(x,0,0);
                net.minecraft.nbt.NBTTagCompound tag=drive.writeToNBT(new net.minecraft.nbt.NBTTagCompound());
                tag.setInteger("x",x);tag.setInteger("y",0);tag.setInteger("z",0);
                cells.add(new VehicleStructure.Cell(pos,craft.view.getBlockState(drive.getPos()),tag));
            }
            break;
        }
        net.minecraft.block.state.IBlockState rackState=net.minecraft.block.Block.getBlockFromName("vandorlabs:module_rack").getDefaultState();
        for(int x=0;x<2;x++){
            net.minecraft.nbt.NBTTagCompound tag=new TileEntityModuleRack().writeToNBT(new net.minecraft.nbt.NBTTagCompound());
            net.minecraft.nbt.NBTTagList modules=new net.minecraft.nbt.NBTTagList();
            for(int slot=0;slot<=x;slot++){
                net.minecraft.item.ItemStack battery=new net.minecraft.item.ItemStack(com.vandorlabs.items.ModItems.BATTERY_MODULE);
                com.vandorlabs.rack.ModuleBatteryData.receive(battery,5000,false);
                net.minecraft.nbt.NBTTagCompound item=battery.writeToNBT(new net.minecraft.nbt.NBTTagCompound());
                item.setByte("Slot",(byte)slot);modules.appendTag(item);
            }
            tag.setInteger("x",x);tag.setInteger("y",1);tag.setInteger("z",0);
            tag.setTag("Items",modules);
            cells.add(new VehicleStructure.Cell(new BlockPos(x,1,0),rackState,tag));
        }
        VehicleWorld view=new VehicleWorld(mc.world,VehicleStructure.display(cells));
        VehicleStatus.Reserves supply=VehicleStatus.reserves(view,BlockPos.ORIGIN);
        require(supply.drives==2&&supply.fuel==2L*craft.flightReadout().fuel&&supply.fuel==supply.tankCapacity,"combined drive fuel");
        require(supply.racks==2&&supply.charge==15000&&supply.batteryCapacity==30000,"three batteries in two racks");
        for(int height:new int[]{64,128}){
            BufferedImage frame=instrumentFrame(mc,height,()->RedstoneScreenRenderer.drawVehicleSelection(VehicleInstrument.RESERVES,view,BlockPos.ORIGIN,height));
            int fuelY=(height==64?16:37)*4,batteryY=(height==64?47:89)*4;
            require((frame.getRGB(119*4,fuelY)&0xffffff)==0xe5a344,"full fuel bar "+height);
            require((frame.getRGB(60*4,batteryY)&0xffffff)==0x54d4b0&&(frame.getRGB(70*4,batteryY)&0xffffff)==0x32444f,"half charge bar "+height);
            javax.imageio.ImageIO.write(frame,"png",new File(output,"shot_vehicle_reserves_"+height+".png"));
        }
        System.out.println("[vandorlabs] vehicle-reserves PASS two formed drives, three batteries across two racks, 64px and 128px");
    }
    private static void buttons(BufferedImage image,int height,int available,int active){
        VehicleStatusLayout layout=VehicleStatusLayout.forHeight(height);
        for(int mode=0;mode<VehicleStatusLayout.MODE_COUNT;mode++){
            int actual=image.getRGB((layout.left(mode)+2)*4,(layout.top(mode)+1)*4)&0xffffff;
            require(actual==(layout.buttonColor(available,mode,active)&0xffffff),"button "+VehicleStatusLayout.label(mode)+" rendered in its 2x2 cell");
        }
    }
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("Vehicle status render: "+message);}
}
