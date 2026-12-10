package com.vandorlabs.drives;

import com.vandorlabs.blocks.BlockConstructorCore;
import com.vandorlabs.blocks.BlockVandorDirectional;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.machines.CoreLayout;
import com.vandorlabs.navigation.NavigationScreenSettings;
import com.vandorlabs.ports.FluidPortTile;
import com.vandorlabs.ports.ResourcePorts;
import com.vandorlabs.ports.ResourcePortSettings;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.tiles.TileEntityConstructor;
import com.vandorlabs.vehicle.EntityGroundVehicle;
import com.vandorlabs.vehicle.VehicleStructure;
import com.vandorlabs.vehicle.VehicleTileData;
import com.vandorlabs.vehicle.VehicleWeight;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The operational checks exercise real world tiles and carried Forge fluid capabilities. */
public final class MaxwellRuntimeChecks {
    private static final BlockPos ROOT = new BlockPos(50, 140, 47);
    private static int checks;
    private static final Set<String> verifiedFuels = new LinkedHashSet<>();

    private MaxwellRuntimeChecks() {}

    public static Fluid testFuel() {
        Fluid registered = FluidRegistry.getFluid("ethanol");
        if (registered != null) return registered;
        ResourceLocation still = new ResourceLocation("minecraft", "blocks/water_still");
        FluidRegistry.registerFluid(new Fluid("ethanol", still, still));
        return FluidRegistry.getFluid("ethanol");
    }

    public static TileEntityConstructor assemble(WorldServer world, BlockPos root, int width, EnumFacing facing, int cornerX, int cornerZ) {
        BlockConstructorCore block = (BlockConstructorCore) Block.getBlockFromName("vandorlabs:longburn_drive_core");
        world.setBlockState(root, block.getDefaultState().withProperty(BlockVandorDirectional.FACING, facing), 2);
        CoreLayout spec = new CoreLayout(width, width, MaxwellEngine.depth(width), facing.getIndex(), cornerX, cornerZ);
        for (int y = 0; y < spec.height; y++) {
            for (int x = 0; x < spec.width; x++) {
                for (int z = 0; z < spec.depth; z++) {
                    BlockPos at = root.add(spec.x(x, z), y, spec.z(x, z));
                    if (!at.equals(root) && spec.frame(x, y, z)) world.setBlockState(at, ModBlocks.PROGRAMMABLE_BLOCK.getDefaultState(), 2);
                }
            }
        }
        TileEntityConstructor engine = (TileEntityConstructor) world.getTileEntity(root);
        require(engine.assemble(), "real frame assembly " + width + ", " + facing + ", " + cornerX + "/" + cornerZ + " " + engine.assemblyProblem());
        return engine;
    }

    public static IFluidHandler inlet(TileEntityConstructor engine, EnumFacing side) {
        return handler(engine.getWorld().getTileEntity(engine.maxwellPort(side)), side);
    }

    private static IFluidHandler handler(TileEntity tile, EnumFacing side) {
        return tile == null ? null : tile.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side);
    }

    public static void run(WorldServer world) {
        int[] widths = {3, 4, 5, 6, 7, 9}, depths = {4, 5, 7, 8, 9, 12};
        long previousTime = world.getTotalWorldTime();
        Fluid ethanol = testFuel();
        checks = 0;
        verifiedFuels.clear();
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) world.getChunkFromChunkCoords((ROOT.getX() >> 4) + x, (ROOT.getZ() >> 4) + z);
        }
        try {
            for (int i = 0; i < widths.length; i++) {
                for (EnumFacing facing : EnumFacing.HORIZONTALS) {
                    int turn = facing.getHorizontalIndex();
                    int width = widths[i], depth = depths[i];
                    int cornerX = (turn & 1) == 0 ? 0 : width - 1;
                    int cornerZ = (turn & 2) == 0 ? 0 : depth - 1;
                    TileEntityConstructor engine = assemble(world, ROOT, width, facing, cornerX, cornerZ);
                    require(engine.structureWidth() == width && engine.structureHeight() == width
                            && engine.structureDepth() == depth && engine.facing() == facing, "selected frame size and placed facing");
                    require(engine.mount() == null && engine.surfaceCount() == 0
                            && !engine.accepts(new ItemStack(com.vandorlabs.items.ModItems.DATA_CHIP)), "fuel instruments replace the console");
                    EnumFacing left = facing.rotateYCCW(), right = facing.rotateY();
                    int mid = (width - 1) / 2, sideCenter = (depth - 1) / 2;
                    require(engine.maxwellPort(facing).equals(engine.cell(mid, mid, 0))
                            && engine.maxwellPort(left).equals(engine.cell(0, mid, sideCenter))
                            && engine.maxwellPort(right).equals(engine.cell(width - 1, mid, sideCenter))
                            && engine.maxwellPort(facing.getOpposite()) == null, "inlet addresses align to three outward faces");
                    IFluidHandler front = inlet(engine, facing), west = inlet(engine, left), east = inlet(engine, right);
                    require(front != null && west != null && east != null && handler(engine, facing) == null
                            && handler(world.getTileEntity(engine.maxwellPort(facing)), facing.getOpposite()) == null, "fill capability only on correct outward inlet faces");
                    int cap = MaxwellEngine.tankCapacity(width);
                    require(engine.maxwellCapacity() == cap && cap == Math.round(250 * width * width * depth / 36.0)
                            && front.getTankProperties()[0].getCapacity() == cap && !front.getTankProperties()[0].canDrain(), "tank scales with thrust, no extraction");
                    require(front.fill(new FluidStack(FluidRegistry.WATER, 1000), true) == 0, "rejects water");
                    require(front.fill(new FluidStack(ethanol, cap + 500), false) == cap && engine.maxwellFuel() == 0, "simulation respects capacity");
                    int first = cap / 3;
                    require(west.fill(new FluidStack(ethanol, first), true) == first && east.fill(new FluidStack(ethanol, cap), true) == cap - first
                            && engine.maxwellFuel() == cap && front.fill(new FluidStack(ethanol, 1), true) == 0 && front.drain(cap, true) == null,
                            "three inlets feed one bounded tank");
                    require(Math.abs(engine.maxwellDryMass() - MaxwellEngine.sizedDryMass(width)) < .001
                            && (width == 3 || engine.maxwellDryMass() / engine.maxwellThrustUnits() < 160), "larger drives weigh less per thrust unit");
                    require(engine.maxwellThrustLevel(false) == 0 && engine.maxwellThrustLevel(true) == 15, "automatic mode burns only on flight demand");
                    if (i == 0 && facing == EnumFacing.NORTH) {
                        checkPortRefill(world,engine,ethanol);
                        burnAndCarry(world, engine, front, ethanol);
                    }
                    engine.dismantle();
                    require(front.fill(new FluidStack(ethanol, 1), true) == 0, "retired inlet refuses cached writes");
                    clear(world, engine, width);
                }
            }
        } finally {
            world.getWorldInfo().setWorldTotalTime(previousTime);
        }
        System.out.println("[vandorlabs][reprolab] maxwell-runtime PASS assertions=" + checks
                + " frame sizes/facings/corners shared tank/input sides/analog/digital/inverted timing/carried fuel; filled " + verifiedFuels);
    }

    private static void checkPortRefill(WorldServer world,TileEntityConstructor engine,Fluid fuel){
        EnumFacing face=engine.facing();
        BlockPos portPos=engine.maxwellPort(face).offset(face), tankPos=portPos.offset(face);
        world.setBlockState(portPos,ResourcePorts.FLUID.getDefaultState(),3);
        world.setBlockState(tankPos,Block.getBlockFromName("vandorlabs:hexagonal_fuel_tank").getDefaultState(),3);
        com.vandorlabs.tiles.DeferredTileLoad.flush(world);
        FluidPortTile port=(FluidPortTile)world.getTileEntity(portPos);
        ResourcePortSettings layout=ResourcePortSettings.placed(face.getIndex());
        port.configure(layout.withTransfer(0,true,layout.onTexture),0,ChannelList.EMPTY);
        IFluidHandler supply=handler(world.getTileEntity(tankPos),face.getOpposite());
        int cap=engine.maxwellCapacity(),reserve=4000;
        require(supply.fill(new FluidStack(fuel,reserve),true)==reserve,"fill the connected hex tank");
        port.update();
        require(port.stored()==null && supply.drain(reserve,false).amount==reserve,"a full Maxwell drive leaves the reserve in its hex tank");
        require(engine.purgeMaxwell(),"purge only the engine");
        world.getWorldInfo().setWorldTotalTime(world.getTotalWorldTime()+1);
        port.update();
        require(engine.maxwellFuel()==cap && port.stored()==null && supply.drain(reserve,false).amount==reserve-cap,
                "refilling pulls exactly one drive tank from the reserve");
        // A port saved by an older build can already hold a substantial reserve.
        int buffered=62680;
        NBTTagCompound oldPort=port.writeToNBT(new NBTTagCompound());
        oldPort.setTag("PortFluid",new FluidStack(fuel,buffered).writeToNBT(new NBTTagCompound()));
        port.readFromNBT(oldPort);
        require(!port.inert() && port.writeToNBT(new NBTTagCompound()).equals(oldPort),"legacy fluid owner round-trips exactly");
        IFluidHandler input=handler(port,face);
        require(input.getTankProperties()[0].getCapacity()==1000 && input.fill(new FluidStack(fuel,1),false)==0
                && input.fill(new FluidStack(fuel,1),true)==0,"a legacy overfull port declines new input");
        require(engine.purgeMaxwell(),"purge before refilling from the old buffer");
        world.getWorldInfo().setWorldTotalTime(world.getTotalWorldTime()+1);
        port.update();
        require(engine.maxwellFuel()==cap && port.stored().amount==buffered-cap && supply.drain(reserve,false).amount==reserve-cap,
                "stored port fuel feeds the engine before drawing more from the hex tank");
        NBTTagCompound after=port.writeToNBT(new NBTTagCompound());
        FluidPortTile reloaded=(FluidPortTile)TileEntity.create(world,after);
        require(reloaded!=null && !reloaded.inert() && reloaded.stored().amount==buffered-cap,"legacy port saves its remaining balance");
        checkFluidThroughput(world,port,tankPos,portPos,face,fuel);
        world.setBlockToAir(portPos);
        world.setBlockToAir(tankPos);
    }

    private static void checkFluidThroughput(WorldServer world,FluidPortTile port,BlockPos tankPos,BlockPos portPos,EnumFacing inputSide,Fluid fuel){
        // Point the port at a second, independent Hex Tank and start with the stored fuel from the old save.
        EnumFacing outlet=inputSide.rotateY();
        BlockPos targetPos=portPos.offset(outlet);
        world.setBlockState(targetPos,world.getBlockState(tankPos).withProperty(
                com.vandorlabs.blocks.BlockAnimatedScreenSelector.FACING,outlet),3);
        ResourcePortSettings layout=ResourcePortSettings.placed(inputSide.getIndex())
                .withFace(inputSide.getOpposite().getIndex(),ResourcePortSettings.Face.DISABLED)
                .withFace(outlet.getIndex(),ResourcePortSettings.Face.OUTPUT);
        port.configure(layout.withTransfer(4000,true,layout.onTexture),0,ChannelList.EMPTY);
        world.getWorldInfo().setWorldTotalTime(world.getTotalWorldTime()+1);
        int old=port.bufferedAmount();
        port.update();
        require(port.bufferedAmount()==old-4000,"legacy owner delivers 4000 mB under the shared rate");
        IFluidHandler target=handler(world.getTileEntity(targetPos),outlet.getOpposite());
        IFluidHandler source=handler(world.getTileEntity(tankPos),inputSide.getOpposite());
        require(target.drain(4000,true).amount==4000,"legacy output received in full");
        NBTTagCompound empty=port.writeToNBT(new NBTTagCompound());empty.removeTag("PortFluid");port.readFromNBT(empty);
        source.drain(Integer.MAX_VALUE,true);
        require(source.fill(new FluidStack(fuel,9000),true)==9000,"fill supply for transfer test");
        world.getWorldInfo().setWorldTotalTime(world.getTotalWorldTime()+1);
        port.update();port.update();
        require(target.drain(10000,true).amount==4000 && port.bufferedAmount()<=1000 &&
                source.drain(10000,false).amount+port.bufferedAmount()==5000,"active pull moves 4000 in one tick with a one-bucket buffer");
        world.getWorldInfo().setWorldTotalTime(world.getTotalWorldTime()+1);
        IFluidHandler pipe=handler(port,outlet);
        require(pipe.drain(9000,false).amount==4000 && pipe.drain(9000,true).amount==4000 && pipe.drain(1,true)==null,
                "external pipe pulls 4000 using the same tick budget");
        port.configure(layout.withTransfer(4000,false,layout.onTexture),0,ChannelList.EMPTY);
        world.getWorldInfo().setWorldTotalTime(world.getTotalWorldTime()+1);
        IFluidHandler input=handler(port,inputSide);
        FluidStack incoming=new FluidStack(fuel,9000);
        require(input.fill(incoming,false)==5000 && target.drain(9000,false)==null && port.bufferedAmount()==0,"passive push simulation leaves both owners unchanged");
        require(input.fill(incoming,true)==5000 && port.bufferedAmount()==1000 && target.drain(9000,true).amount==4000 &&
                input.fill(incoming,true)==0,"passive push buffers one bucket and routes 4000 to the sink");
        world.setBlockToAir(targetPos);
    }

    private static void burnAndCarry(WorldServer world, TileEntityConstructor engine, IFluidHandler inlet, Fluid ethanol) {
        engine.configureDrive(new DriveSettings(true, false, 1, 8));
        engine.configureMachine(new NavigationScreenSettings(-1, false, 1, true, false), new int[0], false, 127, 0, ChannelList.EMPTY);
        engine.setChannelLevel(7);
        int width = engine.structureWidth(), cap = engine.maxwellCapacity(), micro = com.vandorlabs.physics.FlightTuning.MAXWELL_BURN_MICRO_PER_MB;
        // A placed drive burns at the full-load rate.
        long analog = MaxwellEngine.burnMicroUnits(width, 7, 1), full = MaxwellEngine.burnMicroUnits(width, 15, 1);
        int below = (int) ((micro - 1) / analog);
        for (int i = 0; i < below; i++) tick(world, engine);
        require(engine.maxwellFuel() == cap && engine.maxwellActiveLevel() == 7, "analog burn leaves sub-millibucket progress");
        NBTTagCompound save = engine.writeToNBT(new NBTTagCompound());
        require(save.getInteger(MaxwellTank.BURN_TAG) == below * analog && !save.hasKey("MaxwellBurnUnits"), "burn progress saves in micro-units");
        engine.readFromNBT(save);
        tick(world, engine);
        require(engine.maxwellFuel() == cap - 1, "fractional burn progress survives save and reload");
        long progress = (below + 1) * analog - micro;
        int toNext = (int) ((micro - progress + full - 1) / full);
        engine.configureDrive(new DriveSettings(false, false, 1, 8));
        engine.setChannelLevel(1);
        for (int i = 0; i < toNext - 1; i++) tick(world, engine);
        require(engine.maxwellFuel() == cap - 1 && engine.maxwellActiveLevel() == 15, "digital input gives full afterburner");
        tick(world, engine);
        require(engine.maxwellFuel() == cap - 2, "full throttle burns the sized per-tick amount");
        engine.purgeMaxwell();
        require(engine.maxwellFuel() == 0 && engine.maxwellActiveLevel() == 0, "purge empties and extinguishes the tank");
        // A 3.0 save: 1,000 mB in what is now a smaller tank, with the old level-tick burn counter.
        NBTTagCompound legacy = engine.writeToNBT(new NBTTagCompound());
        NBTTagCompound legacyFuel = new FluidStack(ethanol, 1000).writeToNBT(new NBTTagCompound());
        legacy.setTag("MaxwellFuel", legacyFuel);
        legacy.removeTag(MaxwellTank.BURN_TAG);
        legacy.setInteger("MaxwellBurnUnits", 1500);
        engine.readFromNBT(legacy);
        NBTTagCompound legacyWritten = engine.writeToNBT(new NBTTagCompound());
        require(engine.maxwellFuel() == 1000 && legacyWritten.getInteger("MaxwellBurnUnits") == 1500
                        && !legacyWritten.hasKey(MaxwellTank.BURN_TAG),
                "3.0 fuel and unchanged partial burn retain the exact saved representation");
        require(inlet.fill(new FluidStack(ethanol, 1), true) == (cap > 1000 ? 1 : 0), "an over-full 3.0 tank accepts no fuel until it burns below capacity");
        engine.purgeMaxwell();
        String[] supported = {"refined_fuel", "ethanol", "fuelium", "rocketfuel", "fuelgc", "fuel"};
        for (String name : supported) {
            Fluid fuel = FluidRegistry.getFluid(name);
            if (fuel == null || name.equals("fuel") && !net.minecraftforge.fml.common.Loader.isModLoaded("galacticraftcore")) continue;
            require(inlet.fill(new FluidStack(fuel, 1), true) == 1, "accepts installed " + fuel.getName());
            verifiedFuels.add(fuel.getName());
            if (fuel != ethanol) require(inlet.fill(new FluidStack(ethanol, 1), false) == 0, "refuses mixing two accepted fuels");
            engine.purgeMaxwell();
        }
        int start = Math.max(1, cap - 100);
        require(inlet.fill(new FluidStack(ethanol, start), true) == start, "refill before capture");
        engine.configureDrive(new DriveSettings(true, true, 1, 8));
        engine.setChannelLevel(11);
        require(engine.maxwellThrustLevel(false) == 4, "inversion subtracts the analog input from 15");

        EntityGroundVehicle craft = capture(world, engine);
        try {
            TileEntityConstructor carried = findEngine(craft);
            require(carried.maxwellFuel() == start, "carried snapshot keeps exact tank contents");
            IFluidHandler carriedInput = inlet(carried, carried.facing());
            require(carriedInput.fill(new FluidStack(ethanol, 250), true) == cap - start && carried.maxwellFuel() == cap,
                    "live carried capability feeds the owner tank");
            craft.signals.persist();
            NBTTagCompound persisted = craft.structure.at(carried.getPos()).tileData();
            require(persisted.getCompoundTag("MaxwellFuel").getInteger("Amount") == cap,
                    "vehicle saves the tank through the normal dirty-tile path");
            VehicleWeight estimate = new VehicleWeight(craft.structure, craft.view);
            while (!estimate.step(1024, Long.MAX_VALUE)) { }
            require(estimate.result().units >= 160 && estimate.result().units < 210,
                    "weight includes one engine and its fuel without counting every reservation");
        } finally {
            craft.setDead();
        }
    }

    private static TileEntityConstructor findEngine(EntityGroundVehicle craft) {
        for (TileEntity tile : craft.view.tiles.values()) {
            if (tile instanceof TileEntityConstructor && ((TileEntityConstructor) tile).maxwell()) return (TileEntityConstructor) tile;
        }
        throw new IllegalStateException("Missing carried engine");
    }

    private static void tick(WorldServer world, TileEntityConstructor engine) {
        world.getWorldInfo().setWorldTotalTime(world.getTotalWorldTime() + 1);
        engine.update();
    }

    public static EntityGroundVehicle capture(WorldServer world, TileEntityConstructor engine) {
        List<VehicleStructure.Cell> cells = new ArrayList<>();
        BlockPos origin = engine.getPos().subtract(engine.pivot());
        for (BlockPos at : BlockPos.getAllInBox(origin, origin.add(engine.structureWidth() - 1,
                engine.structureHeight() - 1, engine.structureDepth() - 1))) {
            TileEntity tile = world.getTileEntity(at);
            NBTTagCompound saved = VehicleTileData.translated(tile.writeToNBT(new NBTTagCompound()), BlockPos.ORIGIN.subtract(origin));
            cells.add(new VehicleStructure.Cell(at.subtract(origin), world.getBlockState(at), saved));
        }
        EntityGroundVehicle craft = new EntityGroundVehicle(world);
        craft.install(DriveRuntimeChecks.withCrew(cells, engine.facing()));
        craft.setPosition(ROOT.getX(), ROOT.getY() + 12, ROOT.getZ());
        craft.signals.open();
        craft.signals.tick();
        return craft;
    }

    private static void clear(WorldServer world, TileEntityConstructor engine, int width) {
        BlockPos origin = engine.getPos().subtract(engine.pivot());
        for (BlockPos at : BlockPos.getAllInBox(origin, origin.add(engine.layout().extentX() - 1, width - 1,
                engine.layout().extentZ() - 1))) if (!at.equals(engine.getPos())) world.setBlockState(at, Blocks.AIR.getDefaultState(), 2);
        world.setBlockState(engine.getPos(), Blocks.AIR.getDefaultState(), 2);
    }

    private static void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new IllegalStateException("Maxwell Drive: " + message);
    }
}
