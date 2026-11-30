package com.vandorlabs.vehicle;

import com.vandorlabs.blocks.BlockAnimatedScreenSelector;
import com.vandorlabs.blocks.BlockAPU;
import com.vandorlabs.blocks.BlockWheel;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.drives.MaxwellRuntimeChecks;
import com.vandorlabs.tiles.DeferredTileLoad;
import com.vandorlabs.tiles.TileEntityConstructor;
import com.vandorlabs.tiles.TileEntityAPU;
import com.vandorlabs.tiles.TileEntityHexTank;
import com.vandorlabs.tiles.TileEntityVehicleController;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import java.util.concurrent.Future;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * A fuelled Thermal Fluiduct between a carried Hex Tank and a Maxwell Drive inlet, converted through the
 * Vehicle Status mode request, parked and converted again.
 */
@SideOnly(Side.CLIENT)
public final class VehicleDuctFuelLiveChecks {
    private static final BlockPos ROOT=new BlockPos(229,122,149),CONTROL=ROOT.east();
    private static final BlockPos[] APU_TANKS={ROOT.add(3,0,3),ROOT.add(3,0,6),ROOT.add(3,0,9),ROOT.add(3,0,1)};
    private static final int APU_TANK_SAMPLE=1200;
    private static Future<Boolean> pending;
    private static int stage,ticks,round;
    private static BlockPos engine,tank,origin,blocked;
    private static BlockPos[] ducts;
    private static volatile EntityGroundVehicle craft;
    private static volatile int visualVehicle=-1;
    private static String attachmentShape;
    private static int totalFuel;
    private static int lastTankAmount=-1,stableFuelTicks;

    private VehicleDuctFuelLiveChecks(){}

    public static boolean tick(Minecraft client)throws Exception{
        if(client.currentScreen!=null)client.displayGuiScreen(null);
        client.gameSettings.pauseOnLostFocus=false;
        if(pending!=null){
            if(!pending.isDone())return false;
            if(pending.get())return true;
            pending=null;
        }
        sampleVisuals(client);
        pending=client.getIntegratedServer().callFromMainThread(()->advance(client.getIntegratedServer().getWorld(0),client.getIntegratedServer().getPlayerList().getPlayers().get(0)));
        return false;
    }

    private static boolean advance(WorldServer world,EntityPlayerMP actor){
        ticks++;
        require(ticks<400,"stage completes in time");
        if(stage==0){
            require(net.minecraftforge.fml.common.Loader.isModLoaded("thermaldynamics"),"Thermal Dynamics installed for the reported Fluiduct");
            actor.setGameType(GameType.CREATIVE);actor.capabilities.isFlying=true;actor.sendPlayerAbilities();
            actor.connection.setPlayerLocation(ROOT.getX()+3.5,ROOT.getY()+3,ROOT.getZ()-2.5,0,12);
            for(BlockPos at:BlockPos.getAllInBox(ROOT.add(-4,-4,-4),ROOT.add(44,8,26))){world.getChunkFromBlockCoords(at);world.removeTileEntity(at);world.setBlockToAir(at);}
            for(int x=-3;x<=14;x++)for(int z=-3;z<=25;z++)world.setBlockState(ROOT.add(x,-3,z),Blocks.STONE.getDefaultState(),2);
            for(int x=0;x<=11;x++)for(int z=0;z<=22;z++)world.setBlockState(ROOT.add(x,-1,z),Blocks.STONE.getDefaultState(),2);
            Block wheel=null;for(Block block:Block.REGISTRY)if(block instanceof BlockWheel){wheel=block;break;}
            require(wheel!=null,"wheel available");
            for(BlockPos point:new BlockPos[]{ROOT.add(0,-2,0),ROOT.add(11,-2,0),ROOT.add(11,-2,22)})world.setBlockState(point,wheel.getDefaultState(),2);
            world.setBlockState(ROOT,ModBlocks.PILOT_SEAT.getDefaultState(),2);ModBlocks.PILOT_SEAT.onBlockPlacedBy(world,ROOT,world.getBlockState(ROOT),actor,new ItemStack(ModBlocks.PILOT_SEAT));
            world.setBlockState(CONTROL,ModBlocks.VEHICLE_CONTROLLER.getDefaultState(),2);ModBlocks.VEHICLE_CONTROLLER.onBlockPlacedBy(world,CONTROL,world.getBlockState(CONTROL),actor,new ItemStack(ModBlocks.VEHICLE_CONTROLLER));
            engine=ROOT.add(7,0,14);
            TileEntityConstructor drive=MaxwellRuntimeChecks.assemble(world,engine,3,EnumFacing.WEST,0,0);
            BlockPos inlet=drive.maxwellPort(EnumFacing.WEST);
            tank=inlet.west(3);
            Block fuelTank=Block.getBlockFromName("vandorlabs:hexagonal_fuel_tank");
            world.setBlockState(tank,fuelTank.getDefaultState().withProperty(BlockAnimatedScreenSelector.FACING,EnumFacing.EAST),2);
            Block fluiduct=Block.getBlockFromName("thermaldynamics:duct_16");
            require(fluiduct!=null&&fluiduct!=Blocks.AIR,"Thermal Fluiduct installed");
            ducts=new BlockPos[]{inlet.west(),inlet.west(2)};
            for(BlockPos duct:ducts){
                world.setBlockState(duct,fluiduct.getStateFromMeta(0),3);
                fluiduct.onBlockPlacedBy(world,duct,world.getBlockState(duct),actor,new ItemStack(fluiduct));
            }
            blocked=ducts[0].north();
            world.setBlockState(blocked,fluiduct.getStateFromMeta(0),3);
            setBlocked(world.getTileEntity(ducts[0]),EnumFacing.NORTH);
            setBlocked(world.getTileEntity(blocked),EnumFacing.SOUTH);
            // A Hex Tank is passive: as on a player's craft, a Servo on the tank side pulls fuel into the duct.
            net.minecraft.item.Item servo=net.minecraft.item.Item.getByNameOrId("thermaldynamics:servo");
            require(servo!=null,"Thermal Servo item installed");
            actor.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND,new ItemStack(servo));
            require(servo.onItemUse(actor,world,tank,net.minecraft.util.EnumHand.MAIN_HAND,EnumFacing.EAST,.5F,.5F,.5F)==net.minecraft.util.EnumActionResult.SUCCESS,"ordinary Servo placement on the tank side of the Fluiduct");
            actor.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND,ItemStack.EMPTY);
            // A Basic Servo runs on a redstone signal; the block rides along on the craft.
            world.setBlockState(ducts[1].up(),Blocks.REDSTONE_BLOCK.getDefaultState(),3);
            totalFuel=8000;
            require(((TileEntityHexTank)world.getTileEntity(tank)).fill(new FluidStack(fuel(),totalFuel),true)==totalFuel,"filled the carried Hex Tank with fuel");
            placeApuRoutes(world,actor,fuelTank,fluiduct,servo);
            DeferredTileLoad.flush(world);
            next();return false;
        }
        if(stage==1){
            // Let the native grid form and carry fuel, as on a player's craft.
            TileEntityConstructor drive=(TileEntityConstructor)world.getTileEntity(engine);
            int stored=((TileEntityHexTank)world.getTileEntity(tank)).tank.getFluidAmount();
            if(stored!=lastTankAmount){lastTankAmount=stored;stableFuelTicks=0;}
            else stableFuelTicks++;
            String flow="tank="+stored+" drive="+drive.maxwellFuel()+"/"+drive.maxwellCapacity()+" ducts="+fuelInTransit(world)+" fuel="+fuel().getName();
            if(ticks%40==0)System.out.println("[vandorlabs] vehicle-duct-fuel flow "+flow);
            require(ticks<240,"fuel reaches the Maxwell inlet through the Fluiduct: "+flow);
            if(ticks<60||stableFuelTicks<10||drive.maxwellFuel()<drive.maxwellCapacity()||fuelInTransit(world)==0)return false;
            require("TILE_CONNECTION".equals(shape(world.getTileEntity(ducts[0]),EnumFacing.EAST)),"parked Fluiduct reaches the Maxwell inlet");
            require("DUCT".equals(shape(world.getTileEntity(ducts[0]),EnumFacing.WEST)),"parked Fluiduct joins its neighbor");
            require("NONE".equals(shape(world.getTileEntity(ducts[0]),EnumFacing.NORTH)),"parked blocked branch stays shut");
            attachmentShape=shape(world.getTileEntity(ducts[1]),EnumFacing.WEST);
            require(!"NONE".equals(attachmentShape),"parked tank side has the Servo shape");
            VehicleScan scan=new VehicleScan(world,CONTROL);scan.holdSource();scan.measureWeight();
            try{for(int i=0;i<400&&!scan.step(256);i++){}}finally{scan.releaseSource();}
            require(scan.error==null&&scan.result!=null,"round "+round+" scan admits the fuelled Fluiduct between the Hex Tank and the Maxwell inlet: "+scan.error);
            origin=scan.origin;
            VehicleService.screenMode(actor,CONTROL,null,1);
            next();return false;
        }
        if(stage==2){
            TileEntity raw=world.getTileEntity(CONTROL);
            if(ticks<10||raw instanceof TileEntityVehicleController&&((TileEntityVehicleController)raw).converting||VehicleTransfer.pending(world)||VehicleTransfer.busy(world))return false;
            craft=null;
            for(Entity e:world.loadedEntityList)if(e instanceof EntityGroundVehicle&&!e.isDead&&e.getDistanceSq(ROOT)<900)craft=(EntityGroundVehicle)e;
            require(craft!=null&&craft.structure!=null,"round "+round+" Vehicle Status Taxi request converts the craft with its Fluiduct");
            require(world.isAirBlock(ducts[0])&&world.isAirBlock(tank),"round "+round+" Fluiduct and tank moved onto the craft");
            int carried=0;
            for(VehicleStructure.Cell cell:craft.structure.cells){
                TileEntity tile=craft.view.getTileEntity(cell.pos);
                if(tile instanceof TileEntityHexTank&&cell.pos.equals(tank.subtract(origin)))carried+=((TileEntityHexTank)tile).tank.getFluidAmount();
                if(tile instanceof TileEntityConstructor&&((TileEntityConstructor)tile).maxwell())carried+=((TileEntityConstructor)tile).maxwellFuel();
            }
            require(carried>0&&carried<=totalFuel,"round "+round+" carried fuel stays bounded by the loaded amount: "+carried);
            if(round==0)for(BlockPos at:APU_TANKS)
                require(apuTank(at).fill(new FluidStack(fuel(),APU_TANK_SAMPLE),true)==APU_TANK_SAMPLE,"fill carried APU supply tank");
            next();return false;
        }
        if(stage==3){
            if(round==0){
                TileEntityAPU active=apu(APU_TANKS[0]);
                active.supply(40,false);
                if(ticks==30){
                    require(active.running()&&active.fuel()>0&&apuTank(APU_TANKS[0]).tank.getFluidAmount()<APU_TANK_SAMPLE,
                        "powered Resonant Servo transfers Refined Fuel into a carried APU under RF demand");
                    require(active.energy()>0&&active.fuel()+apuTank(APU_TANKS[0]).tank.getFluidAmount()<=APU_TANK_SAMPLE,
                        "the APU generates RF and fuel is conserved");
                    for(int i=1;i<APU_TANKS.length;i++)
                        require(apu(APU_TANKS[i]).fuel()==0&&apuTank(APU_TANKS[i]).tank.getFluidAmount()==APU_TANK_SAMPLE,
                            "disabled, rejecting or fitted filter leaves its Tank and APU untouched, route "+i);
                    System.out.println("[vandorlabs] vehicle-duct-fuel APU demand PASS fuel="+active.fuel()+" rf="+active.energy()
                        +" source="+apuTank(APU_TANKS[0]).tank.getFluidAmount()+" disabled/rejecting/filter inventory unchanged");
                }
            }
            if(ticks<30||!craft.onGround||!craft.stopped()||visualVehicle!=craft.getEntityId())return false;
            if(round==1){
                NBTTagCompound saved=craft.writeToNBT(new NBTTagCompound());
                EntityGroundVehicle restored=new EntityGroundVehicle(world);
                restored.readFromNBT(saved);
                world.removeEntityDangerously(craft);
                require(world.spawnEntity(restored),"reload the saved Taxi with its native Thermal NBT");
                craft=restored;
            }
            if(round==1){stage=5;ticks=0;return false;}
            VehicleService.screenMode(actor,craft.structure.controller().pos,craft,0);
            next();return false;
        }
        if(stage==4){
            if(!craft.isDead||VehicleTransfer.pending(world)||VehicleTransfer.busy(world)||ticks<10)return false;
            require(world.getTileEntity(CONTROL) instanceof TileEntityVehicleController,"parked controller returns to its place");
            for(BlockPos duct:ducts)require(TransferNetworkCompat.onboard(world.getTileEntity(duct)),"parked Fluiduct returns to the native world at "+duct);
            round=1;stage=1;ticks=0;lastTankAmount=-1;return false;
        }
        if(stage==5&&visualVehicle==craft.getEntityId()){
            System.out.println("[vandorlabs] vehicle-duct-fuel PASS fuelled Thermal Fluiduct converts, parks, and reloads; native client duct arms, Servo shape and closed branch");
            return true;
        }
        return false;
    }

    private static TileEntityHexTank apuTank(BlockPos at){return (TileEntityHexTank)craft.view.getTileEntity(at.subtract(origin));}
    private static TileEntityAPU apu(BlockPos tank){return (TileEntityAPU)craft.view.getTileEntity(tank.east(2).subtract(origin));}

    private static void placeApuRoutes(WorldServer world,EntityPlayerMP actor,Block tank,Block duct,net.minecraft.item.Item servo){
        Block apu=Block.getBlockFromName("vandorlabs:apu");
        for(int i=0;i<APU_TANKS.length;i++){
            BlockPos supply=APU_TANKS[i],pipe=supply.east(),receiver=pipe.east();
            world.setBlockState(supply,tank.getDefaultState().withProperty(BlockAnimatedScreenSelector.FACING,EnumFacing.EAST),3);
            world.setBlockState(pipe,duct.getStateFromMeta(0),3);
            world.setBlockState(receiver,apu.getDefaultState().withProperty(BlockAPU.FACING,EnumFacing.NORTH),3);
            actor.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND,new ItemStack(servo,1,4));
            require(servo.onItemUse(actor,world,supply,net.minecraft.util.EnumHand.MAIN_HAND,EnumFacing.EAST,.5F,.5F,.5F)
                ==net.minecraft.util.EnumActionResult.SUCCESS,"fit real Resonant Servo for APU route "+i);
            configureServo(world.getTileEntity(pipe),i==1,i==2,i==3);
        }
        actor.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND,ItemStack.EMPTY);
    }

    private static void configureServo(TileEntity pipe,boolean requireSignal,boolean rejectAll,boolean occupiedFilter){
        try{
            ClassLoader loader=pipe.getClass().getClassLoader();
            Class<?> tile=loader.loadClass("cofh.thermaldynamics.duct.tiles.TileGrid");
            Class<?> part=loader.loadClass("cofh.thermaldynamics.duct.Attachment");
            MethodHandles.Lookup lookup=MethodHandles.publicLookup();
            Object servo=lookup.findVirtual(tile,"getAttachment",MethodType.methodType(part,int.class)).invoke(pipe,EnumFacing.WEST.getIndex());
            NBTTagCompound saved=new NBTTagCompound();
            MethodType nbt=MethodType.methodType(void.class,NBTTagCompound.class);
            lookup.findVirtual(part,"writeToNBT",nbt).invoke(servo,saved);
            saved.setByte("rsMode",(byte)(requireSignal?2:0));
            if(rejectAll)saved.setByte("Flags",(byte)(saved.getByte("Flags")&~1));
            if(occupiedFilter){
                NBTTagCompound item=new ItemStack(Items.WATER_BUCKET).writeToNBT(new NBTTagCompound());
                item.setInteger("Slot",0);
                NBTTagList inventory=new NBTTagList();
                inventory.appendTag(item);
                saved.setTag("Inventory",inventory);
            }
            lookup.findVirtual(part,"readFromNBT",nbt).invoke(servo,saved);
        }catch(Throwable failed){throw new IllegalStateException("Cannot configure native test Servo",failed);}
    }

    private static void sampleVisuals(Minecraft client){
        EntityGroundVehicle active=craft;
        if(active==null||visualVehicle==active.getEntityId())return;
        Entity raw=client.world.getEntityByID(active.getEntityId());
        if(!(raw instanceof EntityGroundVehicle))return;
        VehicleWorld view=((EntityGroundVehicle)raw).view;
        if(view==null)return;
        TileEntity inlet=view.getTileEntity(ducts[0].subtract(origin));
        TileEntity servo=view.getTileEntity(ducts[1].subtract(origin));
        TileEntity closed=view.getTileEntity(blocked.subtract(origin));
        require(inlet!=null&&servo!=null&&closed!=null,"the client loaded all three actual Fluiducts from the Taxi snapshot");
        String east=shape(inlet,EnumFacing.EAST),west=shape(inlet,EnumFacing.WEST);
        require("TILE_CONNECTION".equals(east)&&"DUCT".equals(west),"carried renderer reaches the Maxwell and adjacent Fluiduct: "+east+"/"+west);
        require("DUCT".equals(shape(servo,EnumFacing.EAST))&&attachmentShape.equals(shape(servo,EnumFacing.WEST)),"both inter-duct arm and native Servo shape survive capture");
        require("NONE".equals(shape(inlet,EnumFacing.NORTH))&&"NONE".equals(shape(closed,EnumFacing.SOUTH)),"both blocked faces stay closed");
        System.out.println("[vandorlabs] vehicle-duct-fuel client rendered edges "+east+"/"+west+"/"+attachmentShape+" entity="+active.getEntityId());
        visualVehicle=active.getEntityId();
    }

    private static String shape(TileEntity duct,EnumFacing side){
        try{
            ClassLoader loader=duct.getClass().getClassLoader();
            Class<?> tile=loader.loadClass("cofh.thermaldynamics.duct.tiles.TileGrid");
            Class<?> visual=loader.loadClass("cofh.thermaldynamics.block.BlockDuct$ConnectionType");
            return ((Enum<?>)MethodHandles.publicLookup().findVirtual(tile,"getVisualConnectionType",MethodType.methodType(visual,int.class))
                .invoke(duct,side.getIndex())).name();
        }catch(Throwable failed){throw new IllegalStateException("Cannot inspect Thermal model side",failed);}
    }

    private static void setBlocked(TileEntity duct,EnumFacing side){
        try{
            ClassLoader loader=duct.getClass().getClassLoader();
            Class<?> tile=loader.loadClass("cofh.thermaldynamics.duct.tiles.TileGrid");
            Class<?> mode=loader.loadClass("cofh.thermaldynamics.duct.ConnectionType");
            MethodHandles.Lookup lookup=MethodHandles.publicLookup();
            Object value=lookup.findStaticGetter(mode,"BLOCKED",mode).invoke();
            lookup.findVirtual(tile,"setConnectionType",MethodType.methodType(void.class,int.class,mode)).invoke(duct,side.getIndex(),value);
        }catch(Throwable failed){throw new IllegalStateException("Cannot close Thermal test branch",failed);}
    }

    /** Fuel held in the Fluiduct grid's shared buffer, by conservation against the tank and the drive. */
    private static int fuelInTransit(WorldServer world){
        int stored=((TileEntityHexTank)world.getTileEntity(tank)).tank.getFluidAmount();
        return totalFuel-stored-((TileEntityConstructor)world.getTileEntity(engine)).maxwellFuel();
    }
    private static Fluid fuel(){Fluid refined=FluidRegistry.getFluid("refined_fuel");return refined!=null?refined:MaxwellRuntimeChecks.testFuel();}
    private static void next(){stage++;ticks=0;}
    private static void require(boolean ok,String message){
        if(!ok)throw new IllegalStateException("vehicle-duct-fuel stage="+stage+" round="+round+" ticks="+ticks+": "+message);
    }
}
