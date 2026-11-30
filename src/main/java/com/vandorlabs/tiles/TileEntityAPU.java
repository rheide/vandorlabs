package com.vandorlabs.tiles;

import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.blocks.BlockAPU;
import com.vandorlabs.drives.MaxwellTank;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.LoadedRedstonePower;
import com.vandorlabs.redstone.RedstoneChannelMember;
import com.vandorlabs.redstone.RedstoneChannels;
import com.vandorlabs.redstone.StorageChannelOutput;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

/**
 * Auxiliary Power Unit: burns Maxwell fuels from its own tank into an RF buffer. Placed, it delivers RF from its
 * bottom face (for example into a Power Port); carried, its vehicle uses it like the Module Rack's batteries and it
 * recharges Battery Modules while running. It receives one activation signal and transmits its RF and fuel levels.
 */
public final class TileEntityAPU extends TileEntity implements ITickable,RedstoneChannelMember {
    private final MaxwellTank tank=new MaxwellTank(this::fuelChanged,()->ApuRules.TANK_MB);
    private int energy,mode=ApuRules.ALWAYS;
    private ChannelList receive=ChannelList.EMPTY,rfChannels=ChannelList.EMPTY,fuelChannels=ChannelList.EMPTY;
    private boolean channelPowered,inletConnected,running,registered;
    private long lastInletCheck=Long.MIN_VALUE;
    public final StorageChannelOutput rfOutput=StorageChannelOutput.apu(this,false),fuelOutput=StorageChannelOutput.apu(this,true);
    private final IFluidHandler inlet=tank.inlet(()->true);
    private final IEnergyStorage outlet=new IEnergyStorage(){
        @Override public int receiveEnergy(int max,boolean simulate){return 0;}
        @Override public int extractEnergy(int max,boolean simulate){return supply(max,simulate);}
        @Override public int getEnergyStored(){return energy;}
        @Override public int getMaxEnergyStored(){return ApuRules.ENERGY_CAPACITY;}
        @Override public boolean canExtract(){return true;}
        @Override public boolean canReceive(){return false;}
    };

    public int fuel(){return tank.amount();}
    public FluidStack fuelContents(){return tank.contents();}
    public int energy(){return energy;}
    public int mode(){return mode;}
    public boolean running(){return running;}
    public boolean inletConnected(){return inletConnected;}
    public ChannelList receiveChannels(){return receive;}
    public ChannelList rfChannels(){return rfChannels;}
    public ChannelList fuelChannels(){return fuelChannels;}

    public EnumFacing facing(){IBlockState state=world==null?null:world.getBlockState(pos);return state!=null&&state.getBlock() instanceof BlockAPU?state.getValue(BlockAPU.FACING):EnumFacing.NORTH;}
    /** The Fluid Port In face: the block's left side seen from its fan. */
    public EnumFacing inletFace(){return facing().rotateYCCW();}

    public void configure(int nextMode,ChannelList nextReceive,ChannelList nextRf,ChannelList nextFuel){
        mode=ApuRules.clampMode(nextMode);
        boolean channels=!receive.equals(nextReceive)||!rfChannels.equals(nextRf)||!fuelChannels.equals(nextFuel);
        receive=nextReceive;rfChannels=nextRf;fuelChannels=nextFuel;
        if(channels&&registered){
            RedstoneChannels.unregister(this);RedstoneChannels.unregister(rfOutput);RedstoneChannels.unregister(fuelOutput);
            RedstoneChannels.register(this);RedstoneChannels.register(rfOutput);RedstoneChannels.register(fuelOutput);
            rfOutput.publish();fuelOutput.publish();
        }
        markDirty();sync();
    }

    /** One generator tick: fill the buffer from fuel while enabled. Placed APUs also push RF out of their bottom. */
    public void generate(){
        boolean enabled=ApuRules.enabled(mode,signal());
        int made=(int)Math.min(ApuRules.generation(enabled,energy,tank.amount()),
                tank.remainingMicroUnits()*ApuRules.RF_PER_MB/com.vandorlabs.physics.FlightTuning.MAXWELL_BURN_MICRO_PER_MB);
        boolean was=running;running=made>0||enabled&&energy>0&&tank.amount()>0;
        if(made>0){tank.burn(ApuRules.burnMicro(made,com.vandorlabs.physics.FlightTuning.MAXWELL_BURN_MICRO_PER_MB));energy+=made;energyChanged();}
        if(was!=running)sync();
    }
    /** RF a carried vehicle may take this tick (observers first, then Battery Modules while running). */
    public int supply(int maximum,boolean simulate){
        beginDeliveryTick();
        int amount=Math.max(0,Math.min(Math.min(maximum,ApuRules.OUTPUT_RF_PER_TICK-deliveredThisTick),energy));
        if(!simulate&&amount>0){energy-=amount;deliveredThisTick+=amount;energyChanged();}
        return amount;
    }
    private int deliveredThisTick;
    private long deliveryTick=Long.MIN_VALUE;
    private void beginDeliveryTick(){
        if(world==null)return;
        long now=world.getTotalWorldTime();
        if(deliveryTick!=now){deliveryTick=now;deliveredThisTick=0;}
    }
    /** Called once per tick by the carrying vehicle. */
    public void vehicleTick(){beginDeliveryTick();generate();}

    @Override public void update(){
        if(world==null||world.isRemote||world instanceof com.vandorlabs.vehicle.VehicleWorld)return;
        beginDeliveryTick();
        if(world.getTotalWorldTime()-lastInletCheck>=20)checkInlet();
        generate();
        if(energy>0){
            TileEntity below=world.isBlockLoaded(pos.down())?world.getTileEntity(pos.down()):null;
            IEnergyStorage sink=below==null?null:below.getCapability(CapabilityEnergy.ENERGY,EnumFacing.UP);
            if(sink!=null&&sink.canReceive()){int offered=supply(ApuRules.OUTPUT_RF_PER_TICK,true);int accepted=sink.receiveEnergy(offered,false);if(accepted>0)supply(accepted,false);}
        }
    }

    /** Whether a fluid pipe or tank faces the Fluid Port In. */
    public void checkInlet(){
        if(world==null)return;
        lastInletCheck=world.getTotalWorldTime();
        EnumFacing face=inletFace();
        TileEntity neighbour=world.isBlockLoaded(pos.offset(face))?world.getTileEntity(pos.offset(face)):null;
        boolean connected=neighbour!=null&&neighbour.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,face.getOpposite());
        if(connected!=inletConnected){inletConnected=connected;sync();}
    }

    private boolean signal(){return channelPowered||world!=null&&LoadedRedstonePower.isPowered(world,pos);}
    private void fuelChanged(){markDirty();fuelOutput.publish();}
    private void energyChanged(){markDirty();rfOutput.publish();}
    private void sync(){if(world!=null&&!world.isRemote){IBlockState state=world.getBlockState(pos);world.notifyBlockUpdate(pos,state,state,3);}}

    @Override public void onLoad(){
        super.onLoad();
        if(world==null||world.isRemote)return;
        DeferredTileLoad.schedule(this,()->{registered=true;RedstoneChannels.register(this);RedstoneChannels.register(rfOutput);RedstoneChannels.register(fuelOutput);checkInlet();});
    }
    private void unregisterAll(){if(registered){registered=false;RedstoneChannels.unregister(this);RedstoneChannels.unregister(rfOutput);RedstoneChannels.unregister(fuelOutput);}}
    @Override public void invalidate(){unregisterAll();super.invalidate();}
    @Override public void onChunkUnload(){unregisterAll();super.onChunkUnload();}

    @Override public boolean hasCapability(Capability<?> capability,EnumFacing side){
        if(capability==CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY)return side==inletFace();
        if(capability==CapabilityEnergy.ENERGY)return side==EnumFacing.DOWN;
        return super.hasCapability(capability,side);
    }
    @Override public <T>T getCapability(Capability<T> capability,EnumFacing side){
        if(capability==CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY)return side==inletFace()?CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(inlet):null;
        if(capability==CapabilityEnergy.ENERGY)return side==EnumFacing.DOWN?CapabilityEnergy.ENERGY.cast(outlet):null;
        return super.getCapability(capability,side);
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag){
        super.writeToNBT(tag);tank.write(tag);
        tag.setInteger("ApuEnergy",energy);tag.setInteger("ApuMode",mode);
        tag.setIntArray("ApuReceive",receive.toArray());tag.setIntArray("ApuRfChannels",rfChannels.toArray());tag.setIntArray("ApuFuelChannels",fuelChannels.toArray());
        tag.setBoolean("ApuInlet",inletConnected);tag.setBoolean("ApuRunning",running);
        return tag;
    }
    @Override public void readFromNBT(NBTTagCompound tag){
        super.readFromNBT(tag);tank.read(tag);
        energy=Math.max(0,Math.min(ApuRules.ENERGY_CAPACITY,tag.getInteger("ApuEnergy")));mode=ApuRules.clampMode(tag.getInteger("ApuMode"));
        receive=channels(tag,"ApuReceive");rfChannels=channels(tag,"ApuRfChannels");fuelChannels=channels(tag,"ApuFuelChannels");
        inletConnected=tag.getBoolean("ApuInlet");running=tag.getBoolean("ApuRunning");
    }
    private static ChannelList channels(NBTTagCompound tag,String key){
        if(!tag.hasKey(key,11))return ChannelList.EMPTY;
        try{return ChannelList.of(tag.getIntArray(key));}catch(IllegalArgumentException invalid){return ChannelList.EMPTY;}
    }
    @Override public NBTTagCompound getUpdateTag(){return writeToNBT(new NBTTagCompound());}
    @Override public SPacketUpdateTileEntity getUpdatePacket(){return new SPacketUpdateTileEntity(pos,0,getUpdateTag());}
    @Override public void onDataPacket(NetworkManager net,SPacketUpdateTileEntity packet){
        boolean before=inletConnected,wasRunning=running;readFromNBT(packet.getNbtCompound());
        if((before!=inletConnected||wasRunning!=running)&&world!=null)world.markBlockRangeForRenderUpdate(pos,pos);
    }

    // Activation input: adjacent redstone or any receive channel.
    @Override public TileEntity channelTile(){return this;}
    @Override public int getRedstoneChannel(){return receive.first();}
    @Override public ChannelList getRedstoneChannels(){return receive;}
    @Override public void setRedstoneChannel(int value){setRedstoneChannels(ChannelList.of(value));}
    @Override public void setRedstoneChannels(ChannelList value){configure(mode,value,rfChannels,fuelChannels);}
    @Override public ChannelList transmittedChannels(){return ChannelList.EMPTY;}
    @Override public int transmissionRange(){return -1;}
    @Override public boolean hasLocalRedstoneSignal(){return world!=null&&LoadedRedstonePower.isPowered(world,pos);}
    @Override public void setChannelSignal(boolean powered){channelPowered=powered;}
}
