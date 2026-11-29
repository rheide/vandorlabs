package com.vandorlabs.client;

import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.blocks.BlockAPU;
import com.vandorlabs.blocks.BlockBattery;
import com.vandorlabs.blocks.BlockWheel;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.drives.MaxwellRuntimeChecks;
import com.vandorlabs.items.ModItems;
import com.vandorlabs.rack.ModuleBatteryData;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.RedstoneChannels;
import com.vandorlabs.tiles.DeferredTileLoad;
import com.vandorlabs.tiles.TileEntityAPU;
import com.vandorlabs.tiles.TileEntityBattery;
import com.vandorlabs.tiles.TileEntityModuleRack;
import com.vandorlabs.vehicle.EntityGroundVehicle;
import com.vandorlabs.vehicle.VehicleScan;
import com.vandorlabs.vehicle.VehicleTransfer;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.concurrent.Future;

/**
 * The APU placed: its inlet shows connected beside a tank, it burns fuel into RF delivered from its bottom into a
 * Battery Block, transmits its RF and fuel levels, stops when Off, and its dialog changes the run mode both ways.
 * Then carried: it recharges a Module Rack's Battery Module while running.
 */
final class ApuLiveChecks {
    private static final BlockPos GROUND=new BlockPos(260,150,200),CRAFT=new BlockPos(260,150,230);
    private static final int RF_CHANNEL=701,FUEL_CHANNEL=702;
    private static Future<?> pending;
    private static int stage,ticks,fuelBefore,chargeBefore;
    private static BlockPos apu,battery;
    private static EntityGroundVehicle craft;
    private static BlockPos rackLocal;
    private static LiveGallery gallery;

    private ApuLiveChecks(){}

    static boolean tick(Minecraft mc,File output)throws Exception{
        if(mc.player==null||mc.world==null||mc.getIntegratedServer()==null)return false;
        if(pending!=null){if(!pending.isDone())return false;pending.get();pending=null;ticks=0;}
        require(++ticks<2000,"timeout");
        mc.gameSettings.pauseOnLostFocus=false;
        if(stage==0){pending=mc.getIntegratedServer().addScheduledTask(()->ground(mc));stage=1;return false;}
        if(stage==1){
            if(ticks<60)return false;
            net.minecraft.block.state.IBlockState state=mc.world.getBlockState(apu).getActualState(mc.world,apu);
            require(state.getValue(com.vandorlabs.blocks.BlockAPU.RUNNING),"active front model reaches the client");
            require(mc.getTextureMapBlocks().getAtlasSprite("vandorlabs:blocks/apu/fan_running").getFrameCount()==24,"all 24 supplied fan frames stitched");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer w=player(mc).getServerWorld();TileEntityAPU tile=(TileEntityAPU)w.getTileEntity(apu);
                TileEntityBattery store=(TileEntityBattery)w.getTileEntity(battery);
                System.out.println("[vandorlabs] apu ground fuel="+tile.fuel()+" energy="+tile.energy()+" battery="+store.stored()+" running="+tile.running()+" rfLevel="+RedstoneChannels.level(w,RF_CHANNEL)+" fuelLevel="+RedstoneChannels.level(w,FUEL_CHANNEL));
                require(tile.running()&&tile.fuel()<1000,"the APU burns fuel while running: "+tile.fuel());
                require(store.stored()>0,"RF leaves the bottom into a Battery Block: "+store.stored());
                require(RedstoneChannels.level(w,RF_CHANNEL)>0&&RedstoneChannels.level(w,FUEL_CHANNEL)>0,"RF and fuel levels are transmitted");
                fuelBefore=tile.fuel();
                tile.configure(ApuRules.OFF,tile.receiveChannels(),tile.rfChannels(),tile.fuelChannels());
            });
            stage=2;return false;
        }
        if(stage==2){
            if(ticks<30)return false;
            require(!mc.world.getBlockState(apu).getActualState(mc.world,apu).getValue(com.vandorlabs.blocks.BlockAPU.RUNNING),"idle front model reaches the client");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer w=player(mc).getServerWorld();TileEntityAPU tile=(TileEntityAPU)w.getTileEntity(apu);
                require(tile.fuel()==fuelBefore&&!tile.running(),"Off stops the generator: "+fuelBefore+" -> "+tile.fuel());
                player(mc).openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_APU,w,apu.getX(),apu.getY(),apu.getZ());
            });
            stage=3;return false;
        }
        if(stage==3){
            if(!(mc.currentScreen instanceof GuiAPU))return false;
            GuiAPU gui=(GuiAPU)mc.currentScreen;
            if(ticks<10)return false;
            ImageIO.write(ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer()),"png",new File(output,"apu-dialog.png"));
            GuiButton run=null;for(GuiButton b:gui.buttonList())if(b.id==GuiAPU.MODE)run=b;
            require(run!=null&&run.displayString.equals("Run: Off"),"dialog shows the run mode: "+(run==null?null:run.displayString));
            gui.click(run,0);require(run.displayString.equals("Run: Always"),"left click selects the next mode");
            gui.click(run,1);require(run.displayString.equals("Run: Off"),"right click selects the previous mode");
            gui.click(run,0);
            stage=4;return false;
        }
        if(stage==4){
            if(ticks<10)return false;
            mc.player.closeScreen();
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer w=player(mc).getServerWorld();TileEntityAPU tile=(TileEntityAPU)w.getTileEntity(apu);
                require(tile.mode()==ApuRules.ALWAYS,"the dialog's mode reaches the server: "+tile.mode());
                vehicle(mc);
            });
            stage=5;return false;
        }
        if(stage==5){
            if(ticks<80)return false;
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                TileEntityModuleRack rack=(TileEntityModuleRack)craft.view.getTileEntity(rackLocal);
                int charge=ModuleBatteryData.energy(rack.getStackInSlot(0));
                System.out.println("[vandorlabs] apu vehicle battery "+chargeBefore+" -> "+charge);
                require(charge>chargeBefore,"a carried, running APU recharges the Battery Module: "+chargeBefore+" -> "+charge);
            });
            gallery=new LiveGallery("apu",GROUND).shot("placed",-1.5,1.6-1.62,2.5,225,20)
                    .shot("carried",-1.5,1.6-1.62,CRAFT.getZ()-GROUND.getZ()+4.5,248,12);
            stage=6;return false;
        }
        if(stage==6&&!gallery.tick(mc,output))return false;
        System.out.println("[vandorlabs] apu PASS inlet state, fuel to RF out of the bottom, level transmitters, Off, dialog run mode both ways, carried battery recharge");
        return true;
    }

    private static void ground(Minecraft mc){
        EntityPlayerMP p=player(mc);WorldServer w=p.getServerWorld();
        p.setGameType(GameType.CREATIVE);p.capabilities.isFlying=true;p.sendPlayerAbilities();
        for(BlockPos at:BlockPos.getAllInBox(GROUND.add(-6,-4,-6),CRAFT.add(12,8,14)))if(!w.isAirBlock(at))w.setBlockToAir(at);
        for(BlockPos at:BlockPos.getAllInBox(GROUND.add(-6,-3,-6),CRAFT.add(12,-3,14)))w.setBlockState(at,Blocks.STONE.getDefaultState(),2);
        battery=GROUND.down();
        w.setBlockState(battery,Block.getBlockFromName("vandorlabs:battery_block").getDefaultState().withProperty(BlockBattery.FACING,EnumFacing.NORTH),2);
        ((TileEntityBattery)w.getTileEntity(battery)).place(EnumFacing.UP);
        // Place through the real item path, looking north: the fan faces the player (south).
        p.connection.setPlayerLocation(GROUND.getX()+.5,GROUND.getY(),GROUND.getZ()+3.5,180,30);p.rotationYaw=180;
        Block block=Block.getBlockFromName("vandorlabs:apu");
        p.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(block));
        require(p.getHeldItemMainhand().onItemUse(p,w,battery,EnumHand.MAIN_HAND,EnumFacing.UP,.5F,1,.5F)==EnumActionResult.SUCCESS,"APU placed");
        p.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);
        apu=GROUND;DeferredTileLoad.flush(w);
        TileEntityAPU tile=(TileEntityAPU)w.getTileEntity(apu);
        require(w.getBlockState(apu).getValue(BlockAPU.FACING)==EnumFacing.SOUTH,"fan faces the player: "+w.getBlockState(apu).getValue(BlockAPU.FACING));
        tile.checkInlet();require(!tile.inletConnected(),"inlet starts unconnected");
        w.setBlockState(apu.offset(tile.inletFace()),Block.getBlockFromName("vandorlabs:fluid_port").getDefaultState(),3);
        ((com.vandorlabs.ports.ResourcePortTile)w.getTileEntity(apu.offset(tile.inletFace()))).place(tile.inletFace().getOpposite());
        DeferredTileLoad.flush(w);
        net.minecraft.tileentity.TileEntity tank=w.getTileEntity(apu.offset(tile.inletFace()));
        tile.checkInlet();require(tile.inletConnected(),"a Fluid Port beside the Fluid Port In connects it: port="+tank+" capability="+(tank!=null&&tank.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,tile.inletFace().getOpposite())));
        IFluidHandler inlet=tile.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,tile.inletFace());
        require(inlet!=null&&tile.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,tile.inletFace().getOpposite())==null,"only the Fluid Port In takes fuel");
        require(inlet.fill(new FluidStack(MaxwellRuntimeChecks.testFuel(),1000),true)==1000,"inlet accepts Maxwell fuel");
        require(inlet.fill(new FluidStack(net.minecraftforge.fluids.FluidRegistry.WATER,100),false)==0,"inlet refuses water");
        tile.configure(ApuRules.ALWAYS,ChannelList.EMPTY,ChannelList.of(RF_CHANNEL),ChannelList.of(FUEL_CHANNEL));
    }

    private static void vehicle(Minecraft mc){
        EntityPlayerMP p=player(mc);WorldServer w=p.getServerWorld();
        for(int x=0;x<=4;x++)for(int z=0;z<=4;z++)w.setBlockState(CRAFT.add(x,-1,z),Blocks.STONE.getDefaultState(),2);
        Block wheel=null;for(Block block:Block.REGISTRY)if(block instanceof BlockWheel){wheel=block;break;}
        for(BlockPos at:new BlockPos[]{CRAFT.add(0,-2,0),CRAFT.add(4,-2,0),CRAFT.add(4,-2,4)})w.setBlockState(at,wheel.getDefaultState(),2);
        w.setBlockState(CRAFT,ModBlocks.PILOT_SEAT.getDefaultState(),2);ModBlocks.PILOT_SEAT.onBlockPlacedBy(w,CRAFT,w.getBlockState(CRAFT),p,new ItemStack(ModBlocks.PILOT_SEAT));
        w.setBlockState(CRAFT.east(),ModBlocks.VEHICLE_CONTROLLER.getDefaultState(),2);
        BlockPos rack=CRAFT.add(2,0,0);
        w.setBlockState(rack,Block.getBlockFromName("vandorlabs:module_rack").getDefaultState(),2);
        ItemStack module=new ItemStack(ModItems.BATTERY_MODULE);ModuleBatteryData.receive(module,ModuleBatteryData.CAPACITY/4,false);
        require(((TileEntityModuleRack)w.getTileEntity(rack)).insertModule(0,module,true),"a quarter-charged Battery Module installs");
        BlockPos carried=CRAFT.add(3,0,2);
        w.setBlockState(carried,Block.getBlockFromName("vandorlabs:apu").getDefaultState(),2);
        DeferredTileLoad.flush(w);
        TileEntityAPU tile=(TileEntityAPU)w.getTileEntity(carried);
        require(tile.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,tile.inletFace()).fill(new FluidStack(MaxwellRuntimeChecks.testFuel(),1000),true)==1000,"fuel the carried APU");
        VehicleScan scan=new VehicleScan(w,CRAFT);for(int i=0;i<300&&!scan.step(128);i++){}
        require(scan.result!=null,"craft scan "+scan.error);
        rackLocal=rack.subtract(scan.origin);
        try{craft=VehicleTransfer.assemble(w,scan.result,scan.origin,p);}catch(Exception failure){throw new IllegalStateException("APU craft assembly",failure);}
        require(craft!=null&&craft.view.getTileEntity(carried.subtract(scan.origin)) instanceof TileEntityAPU,"the APU rides on the craft");
        chargeBefore=ModuleBatteryData.energy(((TileEntityModuleRack)craft.view.getTileEntity(rackLocal)).getStackInSlot(0));
    }
    private static EntityPlayerMP player(Minecraft mc){return mc.getIntegratedServer().getPlayerList().getPlayers().get(0);}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("apu stage="+stage+" "+message);}
}
