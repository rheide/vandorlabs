package com.vandorlabs.client;

import com.vandorlabs.appliance.ApuRules;
import com.vandorlabs.blocks.BlockAPU;
import com.vandorlabs.drives.MaxwellRuntimeChecks;
import com.vandorlabs.tiles.TileEntityAPU;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

/** Actual Forge capability calls share the placed/carried budget and never create unpaid RF. */
public final class ApuBudgetChecks {
    private static int checks;
    private static final BlockPos AT=new BlockPos(0,80,0);
    private static BlockAPU block;
    private static void need(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}

    public static void main(String[] ignored)throws Exception{
        net.minecraft.init.Bootstrap.register();
        com.vandorlabs.VandorLabs.proxy=new com.vandorlabs.CommonProxy();
        capabilities();
        net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(TileEntityAPU.class,new ResourceLocation("minecraft:apu_budget_checks"));
        block=new BlockAPU();
        output();
        for(int fuel:new int[]{1,2,7})generation(fuel);
        System.out.println("APU budgets PASS "+checks+" checks (capability/push/carried shared tick limit, simulation, exact fuel, partial-fuel reload)");
    }

    private static TileEntityAPU install(NonRenderingChecks.MemoryWorld world,NBTTagCompound saved){
        TileEntityAPU tile=new TileEntityAPU();
        tile.readFromNBT(saved);tile.setWorld(world);tile.setPos(AT);
        world.states.put(AT,block.getDefaultState());world.tiles.put(AT,tile);
        return tile;
    }

    private static void output(){
        NonRenderingChecks.MemoryWorld world=new NonRenderingChecks.MemoryWorld(false);world.time=10;
        NBTTagCompound saved=new NBTTagCompound();saved.setInteger("ApuEnergy",ApuRules.ENERGY_CAPACITY);saved.setInteger("ApuMode",ApuRules.OFF);
        TileEntityAPU tile=install(world,saved);
        IEnergyStorage outlet=tile.getCapability(CapabilityEnergy.ENERGY,EnumFacing.DOWN);
        need(outlet!=null&&tile.getCapability(CapabilityEnergy.ENERGY,EnumFacing.UP)==null,"energy is available only on the bottom face");
        need(outlet.extractEnergy(Integer.MAX_VALUE,true)==80&&tile.energy()==ApuRules.ENERGY_CAPACITY,"simulation advertises the rate without consuming energy");
        need(outlet.extractEnergy(30,false)==30,"first capability pull");
        need(tile.supply(80,true)==50,"carried supply sees the same remaining capability budget");
        need(tile.supply(20,false)==20&&outlet.extractEnergy(80,false)==30,"mixed consumers share exactly eighty RF");
        for(int i=0;i<10;i++)need(outlet.extractEnergy(80,false)==0,"repeated pipe calls cannot bypass the per-tick limit");
        tile.update();tile.vehicleTick();
        need(tile.supply(80,true)==0,"later placed or carried tick does not reset an already spent budget");
        need(tile.energy()==ApuRules.ENERGY_CAPACITY-80,"mixed consumers account for every RF");
        need(outlet.extractEnergy(-1,false)==0,"negative extraction does not restore energy or budget");

        Sink sink=new Sink();sink.setWorld(world);sink.setPos(AT.down());world.tiles.put(AT.down(),sink);
        world.time++;
        need(outlet.extractEnergy(10,false)==10,"next world tick replenishes the budget even before the APU ticks");
        tile.update();
        need(sink.energy==70,"automatic bottom push gets only the seventy RF left after a pipe pull");
        tile.update();
        need(sink.energy==70&&outlet.extractEnergy(80,false)==0,"repeated updates and capabilities cannot spend the same tick twice");
        world.time++;
        need(tile.supply(80,true)==80&&tile.supply(80,true)==80,"simulation does not reserve the new tick's allowance");
        need(tile.supply(80,false)==80&&tile.energy()==ApuRules.ENERGY_CAPACITY-240,"three ticks release exactly three budgets");
    }

    private static void generation(int fuel){
        NonRenderingChecks.MemoryWorld world=new NonRenderingChecks.MemoryWorld(false);
        NBTTagCompound saved=new NBTTagCompound();
        saved.setTag("MaxwellFuel",new FluidStack(MaxwellRuntimeChecks.testFuel(),fuel).writeToNBT(new NBTTagCompound()));
        TileEntityAPU tile=install(world,saved);
        for(int tick=0;tick<3;tick++){world.time++;tile.generate();}
        need(tile.energy()==360,"first three generator ticks produce120 RF each");
        tile=install(world,tile.writeToNBT(new NBTTagCompound()));
        for(int tick=0;tick<fuel*4+4;tick++){world.time++;tile.generate();}
        need(tile.fuel()==0&&tile.energy()==fuel*ApuRules.RF_PER_MB,"the final partial millibucket and reload preserve exactly400 RF per mB");
        int before=tile.energy();tile.generate();
        need(tile.energy()==before&&!tile.running(),"empty generator cannot produce further energy");
    }

    private static final class Sink extends TileEntity implements IEnergyStorage {
        int energy;
        @Override public int receiveEnergy(int amount,boolean simulate){if(!simulate)energy+=amount;return amount;}
        @Override public int extractEnergy(int amount,boolean simulate){return 0;}
        @Override public int getEnergyStored(){return energy;}
        @Override public int getMaxEnergyStored(){return Integer.MAX_VALUE;}
        @Override public boolean canExtract(){return false;}
        @Override public boolean canReceive(){return true;}
        @Override public <T>T getCapability(Capability<T> capability,EnumFacing side){return capability==CapabilityEnergy.ENERGY?CapabilityEnergy.ENERGY.cast(this):super.getCapability(capability,side);}
    }

    @SuppressWarnings("unchecked")
    private static void capabilities()throws ReflectiveOperationException{
        // The standalone development runner does not execute Forge's field injection.
        java.lang.reflect.Field field=CapabilityManager.class.getDeclaredField("providers");field.setAccessible(true);
        java.util.Map<?,?> providers=(java.util.Map<?,?>)field.get(CapabilityManager.INSTANCE);
        String energy=IEnergyStorage.class.getName().intern(),fluid=IFluidHandler.class.getName().intern();
        if(!providers.containsKey(energy))CapabilityEnergy.register();
        if(!providers.containsKey(fluid))CapabilityFluidHandler.register();
        CapabilityEnergy.ENERGY=(Capability<IEnergyStorage>)providers.get(energy);
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY=(Capability<IFluidHandler>)providers.get(fluid);
    }
    private ApuBudgetChecks(){}
}
