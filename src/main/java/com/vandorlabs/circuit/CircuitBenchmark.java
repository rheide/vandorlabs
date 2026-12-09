package com.vandorlabs.circuit;

import com.vandorlabs.tiles.DeferredTileLoad;
import net.minecraft.block.BlockRedstoneWire;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import java.util.Arrays;

/** Optional, isolated whole-world input transitions for the same fourteen-dust bend. */
final class CircuitBenchmark {
    static void run(EntityPlayerMP player){
        World world=player.world;
        BlockPos origin=CircuitRuntimeChecks.ROOT.east(32);
        CircuitDesign design=new CircuitDesign();
        for(int x=0;x<=10;x++)dust(world,origin,design,x,3);
        for(int z=0;z<3;z++)dust(world,origin,design,10,z);
        BlockPos platePos=origin.south(12),nativeInput=origin.add(-1,0,3),nativeOut=origin.east(10);
        ItemStack stack=design.product();CircuitItem item=(CircuitItem)stack.getItem();
        item.placeBlockAt(stack,player,world,platePos,EnumFacing.UP,.5f,1,.02f,item.getBlock().getDefaultState());
        DeferredTileLoad.flush(world);CircuitTile plate=(CircuitTile)world.getTileEntity(platePos);plate.update();
        java.util.function.IntSupplier direct=()->world.getBlockState(nativeOut).getValue(BlockRedstoneWire.POWER);
        java.util.function.IntSupplier packed=()->plate.power(EnumFacing.NORTH);
        measure(world,nativeInput,direct,32);measure(world,platePos.west(),packed,32);
        long[] nativeTime=new long[7],circuitTime=new long[7];
        for(int i=0;i<7;i++){
            if((i&1)!=0)circuitTime[i]=measure(world,platePos.west(),packed,128);
            nativeTime[i]=measure(world,nativeInput,direct,128);
            if((i&1)==0)circuitTime[i]=measure(world,platePos.west(),packed,128);
        }
        Arrays.sort(nativeTime);Arrays.sort(circuitTime);
        System.out.println("[vandorlabs] circuit-performance fourteen dust pixels, median ns per source transition: physical="+nativeTime[3]/128+" circuit="+circuitTime[3]/128+" samples=7x128 validatedVoltage=2");
    }
    private static void dust(World world,BlockPos origin,CircuitDesign design,int x,int z){
        BlockPos p=origin.add(x,0,z);world.setBlockState(p.down(),Blocks.STONE.getDefaultState());
        world.setBlockState(p,Blocks.REDSTONE_WIRE.getDefaultState());design.put(z*16+x,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
    }
    private static long measure(World world,BlockPos source,java.util.function.IntSupplier output,int count){
        long start=System.nanoTime();
        for(int i=0;i<count;i++){
            world.setBlockState(source,((i&1)==0?Blocks.REDSTONE_BLOCK:Blocks.AIR).getDefaultState(),3);
            CircuitRuntimeChecks.check(output.getAsInt()==((i&1)==0?2:0),"benchmark output matches dust attenuation");
        }
        return System.nanoTime()-start;
    }
    private CircuitBenchmark(){}
}
