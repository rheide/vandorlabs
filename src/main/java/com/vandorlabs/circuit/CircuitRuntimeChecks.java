package com.vandorlabs.circuit;

import com.vandorlabs.blocks.*;
import com.vandorlabs.tiles.*;
import com.vandorlabs.items.ModItems;
import net.minecraft.block.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.energy.CapabilityEnergy;

/** Exercises the native frame, power and item paths in a disposable focus world. */
public final class CircuitRuntimeChecks {
    public static final BlockPos ROOT=new BlockPos(168,160,168);
    public static void check(boolean value,String message){if(!value)throw new IllegalStateException("Circuit Builder: "+message);}
    public static void run(EntityPlayerMP player){
        World world=player.world;
        BlockConstructorCore core=(BlockConstructorCore)Block.getBlockFromName("vandorlabs:circuit_builder_core");
        Block matter=Block.getBlockFromName("vandorlabs:programmable_block");
        world.setBlockState(ROOT,core.getDefaultState().withProperty(BlockVandorDirectional.FACING,EnumFacing.NORTH));
        TileEntityConstructor tile=(TileEntityConstructor)world.getTileEntity(ROOT);
        for(int x=0;x<3;x++)for(int z=0;z<3;z++)for(int y=0;y<2;y++){
            BlockPos p=tile.cell(x,y,z);if(!p.equals(ROOT))world.setBlockState(p,tile.frame(x,y,z)?matter.getDefaultState():Blocks.AIR.getDefaultState());
        }
        check(tile.assemble()&&world.isAirBlock(tile.cell(1,1,1)),"open assembled center");
        player.connection.setPlayerLocation(ROOT.getX()+1.5,ROOT.getY()+2,ROOT.getZ()-1,0,40);
        player.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(Blocks.DIRT));
        BlockPos board=tile.cell(1,0,1);
        world.getBlockState(board).getBlock().onBlockActivated(world,board,world.getBlockState(board),player,EnumHand.MAIN_HAND,EnumFacing.UP,.02f,1,.02f);
        check(tile.circuitBoard.state(0).getBlock()==Blocks.DIRT,"dirt at corner through top-face interaction");
        tile.circuitBoard.put(15,Blocks.REDSTONE_BLOCK.getDefaultState(),ItemStack.EMPTY);
        tile.setInventorySlotContents(0,new ItemStack(ModItems.DATA_CHIP));
        check(tile.exchangeCircuit(true)&&CircuitDesign.chip(tile.getStackInSlot(0)),"write ordinary chip");
        tile.circuitBoard.erase(0);check(tile.exchangeCircuit(false)&&tile.circuitBoard.state(0).getBlock()==Blocks.DIRT,"read mounted design");
        tile.synthesisInventory().insertItem(0,new ItemStack(ModItems.PROGRAMMABLE_MATTER_INGOT),false);
        net.minecraftforge.energy.IEnergyStorage energy=tile.synthesisCapability(CapabilityEnergy.ENERGY,tile.synthesisPowerPort(),EnumFacing.DOWN);
        check(energy!=null,"RF port");
        for(int i=0;i<402;i++){world.setTotalWorldTime(world.getTotalWorldTime()+1);tile.update();energy.receiveEnergy(20,false);}
        ItemStack product=tile.synthesisInventory().getStackInSlot(1);
        check(!product.isEmpty()&&product.getItem() instanceof CircuitItem&&product.getTagCompound().hasKey(CircuitDesign.KEY),"powered output with design");
        BlockPos mount=ROOT.east(5);
        CircuitItem item=(CircuitItem)product.getItem();
        check(item.placeBlockAt(product,player,world,mount,EnumFacing.UP,.5f,1,.03f,((CircuitBlock)item.getBlock()).getDefaultState()),"place plate");
        CircuitTile owner=(CircuitTile)world.getTileEntity(mount);
        DeferredTileLoad.flush(world);owner.update();
        check(owner.power(EnumFacing.EAST)==15&&owner.power(EnumFacing.NORTH)==15&&owner.power(EnumFacing.WEST)==0,"directional corner ports");
        ItemStack pick=item.getBlock().getPickBlock(world.getBlockState(mount),null,world,mount,player);
        check(ItemStack.areItemStackTagsEqual(product,pick),"pick retains design");
        for(EnumFacing face:EnumFacing.values()){
            BlockPos p=mount.up(4+face.getIndex());IBlockState state=item.getBlock().getDefaultState().withProperty(CircuitBlock.NORMAL,face);
            item.placeBlockAt(product,player,world,p,face,.93f,.71f,.26f,state);CircuitTile plate=(CircuitTile)world.getTileEntity(p);
            check(plate.edge(0).getAxis()!=face.getAxis()&&plate.edge(1).getAxis()!=face.getAxis()&&plate.edge(0).getAxis()!=plate.edge(1).getAxis(),"placement frame "+face);
        }
        logic(owner);
        tile.circuitBoard.put(6,Blocks.UNPOWERED_REPEATER.getDefaultState(),ItemStack.EMPTY);
        for(int i=1;i<8;i++)tile.circuitBoard.put(16*i+6,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        tile.circuitBoard.put(8*16+6,Blocks.REDSTONE_BLOCK.getDefaultState(),ItemStack.EMPTY);
        world.notifyBlockUpdate(ROOT,world.getBlockState(ROOT),world.getBlockState(ROOT),3);
    }
    private static void ticks(CircuitWorld board,World host,int count){
        for(int i=0;i<count;i++){host.setTotalWorldTime(host.getTotalWorldTime()+1);board.advance();}
    }
    private static void logic(CircuitTile owner){
        World host=owner.getWorld();
        CircuitDesign dust=new CircuitDesign();
        for(int i=0;i<5;i++)dust.put(16+i,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        dust.put(4,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        PassiveCircuit compiled=PassiveCircuit.compile(dust);
        CircuitWorld reference=new CircuitWorld(owner);reference.initialize(dust,new NBTTagCompound());
        for(int strength=0;strength<16;strength++){
            reference.input(3,strength);int[] levels={0,0,0,strength};
            check(reference.output(0)==Math.max(0,strength-5)&&reference.output(0)==compiled.output(0,levels),"dust transfer "+strength);
        }
        reference.close();
        CircuitDesign chain=new CircuitDesign();
        for(int stage=0;stage<3;stage++){
            int i=8*16+stage*3;chain.put(i,Blocks.STONE.getDefaultState(),ItemStack.EMPTY);
            chain.put(i+1,Blocks.REDSTONE_TORCH.getDefaultState().withProperty(BlockTorch.FACING,EnumFacing.EAST),ItemStack.EMPTY);
            chain.put(i+2,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        }
        CircuitWorld circuit=new CircuitWorld(owner);circuit.initialize(chain,new NBTTagCompound());ticks(circuit,host,10);
        BlockPos first=CircuitWorld.position(129),last=CircuitWorld.position(135);
        check(circuit.getBlockState(last).getBlock()==Blocks.REDSTONE_TORCH,"third torch settled on");
        circuit.input(3,15);ticks(circuit,host,1);
        check(circuit.getBlockState(first).getBlock()==Blocks.REDSTONE_TORCH,"no early inversion");
        NBTTagCompound midway=circuit.save();circuit.close();circuit=new CircuitWorld(owner);circuit.initialize(chain,midway);
        ticks(circuit,host,1);check(circuit.getBlockState(first).getBlock()==Blocks.UNLIT_REDSTONE_TORCH,"saved first delay");
        ticks(circuit,host,3);check(circuit.getBlockState(last).getBlock()==Blocks.REDSTONE_TORCH,"third torch preserves upstream delay");
        ticks(circuit,host,1);check(circuit.getBlockState(last).getBlock()==Blocks.UNLIT_REDSTONE_TORCH,"six-tick inversion");
        for(int i=0;i<8;i++){circuit.input(3,0);ticks(circuit,host,2);circuit.input(3,15);ticks(circuit,host,2);}
        circuit.input(3,0);ticks(circuit,host,2);check(circuit.getBlockState(first).getBlock()==Blocks.UNLIT_REDSTONE_TORCH,"torch burnout");
        ticks(circuit,host,160);check(circuit.getBlockState(first).getBlock()==Blocks.REDSTONE_TORCH,"burnout recovery");circuit.close();
    }
}
