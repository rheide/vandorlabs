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
        BlockPos board=tile.cell(0,0,1);
        world.getBlockState(board).getBlock().onBlockActivated(world,board,world.getBlockState(board),player,EnumHand.MAIN_HAND,EnumFacing.UP,.66f,1,.02f);
        check(tile.circuitBoard.state(0).getBlock()==Blocks.DIRT,"dirt at corner through top-face interaction");
        player.setGameType(net.minecraft.world.GameType.CREATIVE);
        check(CircuitEditing.protectedInCreative(player,board),"creative guard covers the deck");
        player.setSneaking(true);
        check(!CircuitEditing.protectedInCreative(player,board),"intentional removal");
        player.setSneaking(false);
        for(int side=0;side<4;side++){
            double x=CircuitWorkbench.buttonX(side),z=CircuitWorkbench.buttonZ(side);
            int cell=new int[]{7,127,247,112}[side];
            tile.circuitBoard.put(cell,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
            NBTTagCompound before=tile.circuitBoard.write();
            BlockPos part=tile.cell((int)x,0,(int)z);
            for(int press=0;press<2;press++){
                check(CircuitEditing.click(tile,player,EnumHand.MAIN_HAND,part,EnumFacing.UP,(float)(x-(int)x),(float)(z-(int)z)),"test button "+side);
                check(tile.circuitTest.pressed(side)==(press==0),"toggle "+side);
                CircuitTestBench preview=new CircuitTestBench();
                preview.readPreview(tile.getUpdateTag(),tile.circuitBoard);
                check(preview.display(tile.circuitBoard).state(cell).getValue(BlockRedstoneWire.POWER)==(press==0?15:0),"simulated dust "+side);
                check(before.equals(tile.circuitBoard.write()),"test signal stays out of design");
            }
            tile.circuitBoard.erase(cell);
        }
        for(int side=0;side<4;side++)tile.circuitBoard.cyclePort(side,-1);
        for(int side=0;side<4;side++)for(int pin=0;pin<8;pin++){
            double x=CircuitWorkbench.buttonX(tile.circuitBoard,side,pin);
            double z=CircuitWorkbench.buttonZ(tile.circuitBoard,side,pin);
            BlockPos part=tile.cell((int)x,0,(int)z);
            check(CircuitEditing.click(tile,player,EnumHand.MAIN_HAND,part,EnumFacing.UP,
                    (float)(x-(int)x),(float)(z-(int)z)),"pin click");
            check(tile.circuitTest.pressed(side+4*pin),"button mapping "+side+"/"+pin);
        }
        CircuitTestBench allPressed=new CircuitTestBench();
        allPressed.readPreview(tile.getUpdateTag(),tile.circuitBoard);
        for(int i=0;i<32;i++)check(allPressed.pressed(i),"preview bit "+i);
        tile.circuitTest.close();
        for(int side=0;side<4;side++)tile.circuitBoard.cyclePort(side,1);
        tile.circuitBoard.rename("Demo");
        tile.circuitBoard.put(7,Blocks.REDSTONE_BLOCK.getDefaultState(),ItemStack.EMPTY);
        tile.circuitBoard.put(15,Blocks.REDSTONE_BLOCK.getDefaultState(),ItemStack.EMPTY);
        tile.setInventorySlotContents(0,new ItemStack(ModItems.DATA_CHIP));
        check(tile.exchangeCircuit(true)&&CircuitDesign.chip(tile.getStackInSlot(0)),"write ordinary chip");
        tile.circuitBoard.erase(0);check(tile.exchangeCircuit(false)&&tile.circuitBoard.state(0).getBlock()==Blocks.DIRT,"read mounted design");
        ItemStack legacy=new ItemStack(ModItems.BATTERY_MODULE);
        com.vandorlabs.rack.ModuleBatteryData.receive(legacy,321,false);
        check(!tile.synthesisInventory().insertItem(2,legacy.copy(),false).isEmpty(),"circuit rejects battery installation");
        tile.synthesisInventory().setStackInSlot(2,legacy);
        tile.update();tile.update();
        long recovered=world.getEntitiesWithinAABB(net.minecraft.entity.item.EntityItem.class,new net.minecraft.util.math.AxisAlignedBB(ROOT).grow(2)).stream()
                .filter(e->e.getItem().getItem()==ModItems.BATTERY_MODULE&&com.vandorlabs.rack.ModuleBatteryData.energy(e.getItem())==321).count();
        check(recovered==1&&tile.synthesisInventory().getStackInSlot(2).isEmpty(),"old battery drops once with its stored RF");
        tile.synthesisInventory().insertItem(0,new ItemStack(ModItems.PROGRAMMABLE_MATTER_INGOT),false);
        net.minecraftforge.energy.IEnergyStorage energy=tile.synthesisCapability(CapabilityEnergy.ENERGY,tile.synthesisPowerPort(),EnumFacing.DOWN);
        check(energy!=null && energy.receiveEnergy(20,true)>0 && !tile.circuitPowered(),"RF simulation does not light the indicator");
        for(int i=0;i<200;i++){
            world.getWorldInfo().setWorldTotalTime(world.getTotalWorldTime()+1);tile.update();
            check(energy.receiveEnergy(80,false)==40,"40 RF per tick "+i);
            if(i<199)check(tile.synthesisInventory().getStackInSlot(1).isEmpty(),"no early output");
        }
        ItemStack product=tile.synthesisInventory().getStackInSlot(1);
        check(!product.isEmpty()&&product.getItem() instanceof CircuitItem&&product.getTagCompound().hasKey(CircuitDesign.KEY),"powered output with design");
        check("Demo".equals(product.getDisplayName()),"chip name reaches finished circuit");
        tile.circuitBoard.rename("");
        BlockPos mount=ROOT.east(5);
        CircuitItem item=(CircuitItem)product.getItem();
        check(item.placeBlockAt(product,player,world,mount,EnumFacing.UP,.5f,1,.03f,((CircuitBlock)item.getBlock()).getDefaultState()),"place plate");
        CircuitTile owner=(CircuitTile)world.getTileEntity(mount);
        DeferredTileLoad.flush(world);owner.update();
        check(owner.power(EnumFacing.EAST)==0&&owner.power(EnumFacing.NORTH)==15&&owner.power(EnumFacing.WEST)==0,"center contact conducts, isolated corner has no edge output");
        ItemStack pick=item.getBlock().getPickBlock(world.getBlockState(mount),null,world,mount,player);
        check(ItemStack.areItemStackTagsEqual(product,pick),"pick retains design");
        for(EnumFacing face:EnumFacing.values()){
            BlockPos p=mount.up(4+face.getIndex());IBlockState state=item.getBlock().getDefaultState().withProperty(CircuitBlock.NORMAL,face);
            item.placeBlockAt(product,player,world,p,face,.93f,.71f,.26f,state);CircuitTile plate=(CircuitTile)world.getTileEntity(p);
            check(plate.edge(0).getAxis()!=face.getAxis()&&plate.edge(1).getAxis()!=face.getAxis()&&plate.edge(0).getAxis()!=plate.edge(1).getAxis(),"placement frame "+face);
        }
        com.vandorlabs.vehicle.VehicleStructure snapshot=com.vandorlabs.vehicle.VehicleStructure.display(
                java.util.Collections.singletonList(new com.vandorlabs.vehicle.VehicleStructure.Cell(BlockPos.ORIGIN,world.getBlockState(mount),owner.writeToNBT(new NBTTagCompound()))));
        for(int turns=1;turns<4;turns++){
            com.vandorlabs.vehicle.VehicleStructure turned=com.vandorlabs.vehicle.VehicleRotation.rotate(snapshot,new com.vandorlabs.vehicle.VehicleWorld(world,snapshot),turns);
            check(turned.cells.get(0).tileData().getByte("Top")==Rotation.values()[turns].rotate(owner.top).getIndex(),"parked circuit rotates its output edge");
        }
        verticalSignals(world,player,item,mount.up(13));
        logic(owner);
        multiplex(owner,player,item);
        mechanics(owner,player);
        storageSignals(owner);
        screenControl(owner,player);
        if("1".equals(System.getenv("VANDOR_LABS_CIRCUIT_BENCHMARK")))CircuitBenchmark.run(player);
        for(int stage=1;stage<=3;stage++){
            BlockPos origin=ROOT.north(8*stage);
            for(int x=-2;x<5;x++)for(int z=-2;z<5;z++)world.setBlockState(origin.add(x,-1,z),Blocks.DOUBLE_STONE_SLAB.getDefaultState());
            for(int x=0;x<3;x++)for(int z=0;z<3;z++){
                BlockPos p=origin.add(x,0,z);
                world.setBlockState(p,x==0&&z==0?core.getDefaultState():matter.getDefaultState());
                if(z==0&&(stage==3||stage==2&&x==0))world.setBlockState(p.up(),matter.getDefaultState());
            }
        }
        CircuitDesign show=new CircuitDesign();
        for(int i=0;i<256;i++)if(i%16<7||i%16>8)show.put(i,(i%16<7?Blocks.GOLD_BLOCK:Blocks.LAPIS_BLOCK).getDefaultState(),ItemStack.EMPTY);
        show.cyclePort(0,1);show.cyclePort(1,-1);
        show.put(7,Blocks.DIRT.getDefaultState(),ItemStack.EMPTY);
        CircuitDesign inner=new CircuitDesign();
        inner.put(80,Blocks.REDSTONE_BLOCK.getDefaultState(),ItemStack.EMPTY);
        CircuitDesign insert=new CircuitDesign();
        insert.put(100,item.getBlock().getDefaultState(),inner.product());
        for(int i=7;i<=8;i++)show.put(128+i,item.getBlock().getDefaultState(),insert.product());
        BlockPos sample=ROOT.east(9);world.setBlockState(sample.down(),Blocks.STONE.getDefaultState());
        item.placeBlockAt(show.product(),player,world,sample,EnumFacing.UP,.5f,1,.03f,item.getBlock().getDefaultState());
        world.setWorldTime(6000);
        for(int x=-2;x<7;x++)for(int z=-2;z<5;z++)world.setBlockState(ROOT.add(x,-1,z),Blocks.DOUBLE_STONE_SLAB.getDefaultState());
        BlockPos rear=tile.cell(1,0,2);
        MachineMountSurface reader=tile.mount();
        check(reader.normal.z==1 && Math.abs(reader.center.x-rear.getX()-.5)<.001 && Math.abs(reader.center.y-rear.getY()-.5)<.001
                && reader.center.z>rear.getZ()+1,"reader centered between rear ports");
        player.connection.setPlayerLocation(reader.center.x,reader.center.y-player.getEyeHeight(),reader.center.z+2,180,0);
        player.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);
        player.interactionManager.processRightClickBlock(player,world,ItemStack.EMPTY,EnumHand.MAIN_HAND,rear,EnumFacing.SOUTH,.5f,.5f,1);
        check(tile.getStackInSlot(0).isEmpty(),"click rear middle removes chip");
        player.setHeldItem(EnumHand.MAIN_HAND,CircuitDesign.blankChip());
        player.interactionManager.processRightClickBlock(player,world,player.getHeldItemMainhand(),EnumHand.MAIN_HAND,rear,EnumFacing.SOUTH,.5f,.5f,1);
        check(CircuitDesign.chip(tile.getStackInSlot(0)),"click rear middle inserts chip");
        tile.circuitBoard.put(6,Blocks.UNPOWERED_REPEATER.getDefaultState(),ItemStack.EMPTY);
        for(int i=1;i<8;i++)tile.circuitBoard.put(16*i+6,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        tile.circuitBoard.put(8*16+6,Blocks.REDSTONE_BLOCK.getDefaultState(),ItemStack.EMPTY);
        player.setGameType(net.minecraft.world.GameType.SURVIVAL);
        player.inventory.currentItem=0;
        player.connection.sendPacket(new net.minecraft.network.play.server.SPacketHeldItemChange(0));
        player.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(Blocks.DIRT,3));
        player.inventoryContainer.detectAndSendChanges();
        player.connection.setPlayerLocation(ROOT.getX()+2.15,ROOT.getY()+1,ROOT.getZ()+2.45,0,90);
        world.notifyBlockUpdate(ROOT,world.getBlockState(ROOT),world.getBlockState(ROOT),3);
    }
    public static final BlockPos MUX=ROOT.add(6,0,3);
    private static void multiplex(CircuitTile owner,EntityPlayerMP player,CircuitItem item){
        World world=owner.getWorld();
        CircuitDesign source=new CircuitDesign(),sink=new CircuitDesign();
        source.cyclePort(1,-1);sink.cyclePort(3,-1);
        source.put(15+16*8,Blocks.REDSTONE_BLOCK.getDefaultState(),ItemStack.EMPTY);
        // Right pin 5 meets left pin 5, feeding the second board's ordinary north terminal.
        for(int x=0;x<=7;x++)sink.put(112+x,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        for(int z=0;z<7;z++)sink.put(z*16+7,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        CircuitDesign parent=new CircuitDesign();
        parent.put(6,item.getBlock().getDefaultState(),source.product());
        parent.put(7,item.getBlock().getDefaultState(),sink.product());
        CircuitWorld nested=new CircuitWorld(owner);nested.initialize(parent,new NBTTagCompound());
        for(int t=0;t<4;t++)nested.advance();
        check(nested.output(0)==1,"nested pin 5 feeds adjacent plate, level "+nested.output(0));
        nested.close();

        CircuitDesign all=new CircuitDesign();
        for(int side=0;side<4;side++){
            all.cyclePort(side,-1);
            for(int pin=0;pin<8;pin++)check(all.put(CircuitWorld.index(CircuitWorld.edge(side,CircuitBus.cell(side,pin))),
                    Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY),"distinct contact");
        }
        CircuitWorld isolated=new CircuitWorld(owner);isolated.initialize(all,new NBTTagCompound());
        for(int level=0;level<16;level++){
            int bus=0;
            for(int i=0;i<8;i++)bus|=CircuitBus.signal(i,(level+i)%16);
            isolated.busInput(0,bus);
            for(int i=0;i<8;i++)check(isolated.getBlockState(CircuitWorld.edge(0,2*i)).getValue(BlockRedstoneWire.POWER)==(level+i)%16,"analog pin "+i);
            check(isolated.busOutput(0)==0,"no echo");
        }
        isolated.close();

        // Exercise the guide's corner wire through the fifth pin on every mount.
        CircuitDesign corner=new CircuitDesign();
        corner.cyclePort(0,-1);corner.cyclePort(1,2);
        for(int i=0;i<=7;i++){
            corner.put(i*16+8,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
            corner.put(120+i,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        }
        Block mux=Block.getBlockFromName("vandorlabs:multiplexer");
        for(EnumFacing normal:EnumFacing.values()){
            BlockPos at=ROOT.up(22),port=at.offset(normal.getAxis()==EnumFacing.Axis.Y?EnumFacing.NORTH:EnumFacing.UP);
            EnumFacing top=normal.getAxis()==EnumFacing.Axis.Y?EnumFacing.NORTH:EnumFacing.UP;
            world.setBlockState(at,item.getBlock().getDefaultState().withProperty(CircuitBlock.NORMAL,normal));
            CircuitTile wire=(CircuitTile)world.getTileEntity(at);wire.place(top,corner.product());
            world.setBlockState(port,mux.getDefaultState().withProperty(MultiplexerBlock.NORMAL,normal));
            MultiplexerTile adapter=(MultiplexerTile)world.getTileEntity(port);
            MultiplexerTile.Settings config=new MultiplexerTile.Settings();
            config.top=top.getOpposite();config.mode[4]=MultiplexerTile.BACK;
            adapter.configure(config);DeferredTileLoad.flush(world);
            world.setBlockState(port.offset(top),Blocks.REDSTONE_BLOCK.getDefaultState());
            adapter.update();wire.update();
            check(wire.power(wire.edge(1))==1,"corner guide pin 5 on "+normal);
            world.setBlockToAir(port);wire.update();
            check(wire.power(wire.edge(1))==0,"removed adapter clears "+normal);
            world.setBlockToAir(port.offset(top));world.setBlockToAir(at);
        }
        for(int i=0;i<12;i++)source.put(131+i,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        source.put(130,Blocks.REDSTONE_LAMP.getDefaultState(),ItemStack.EMPTY);
        for(int x=-2;x<=1;x++)for(int z=-1;z<=1;z++)world.setBlockState(MUX.add(x,-1,z),Blocks.DOUBLE_STONE_SLAB.getDefaultState());
        item.placeBlockAt(source.product(),player,world,MUX.west(),EnumFacing.UP,.5f,1,.03f,item.getBlock().getDefaultState());
        world.setBlockState(MUX,mux.getDefaultState());
        MultiplexerTile bridge=(MultiplexerTile)world.getTileEntity(MUX);
        bridge.attach(EnumFacing.NORTH);
        DeferredTileLoad.flush(world);
        MultiplexerTile.Settings settings=new MultiplexerTile.Settings();
        settings.top=bridge.settings.top;
        check(settings.top==EnumFacing.WEST,"automatically locate connector");
        settings.mode[0]=MultiplexerTile.LEFT;settings.mode[1]=MultiplexerTile.BACK;settings.mode[2]=MultiplexerTile.RIGHT;
        settings.mode[4]=MultiplexerTile.OUT;settings.channel[4]=8931;settings.label[4]="Ready";
        settings.mode[6]=MultiplexerTile.IN;settings.channel[6]=8931;settings.label[6]="Monitor";
        bridge.configure(settings);
        CircuitTile plate=(CircuitTile)world.getTileEntity(MUX.west());plate.update();
        EnumFacing[] wires={EnumFacing.SOUTH,EnumFacing.EAST,EnumFacing.NORTH};
        for(int i=0;i<3;i++){
            world.setBlockState(MUX.offset(wires[i]),Blocks.REDSTONE_BLOCK.getDefaultState());
            bridge.update();plate.update();
            for(int j=0;j<3;j++)check(bridge.level(j)==(i==j?15:0),"wired side "+i+" pin "+j);
            world.setBlockToAir(MUX.offset(wires[i]));
        }
        bridge.update();
        check(bridge.linked&&bridge.level(4)==15&&bridge.level(6)==15,"output channel reaches independent input");
        check(plate.power(EnumFacing.EAST)==0,"multiplexed edge isolates vanilla");
        bridge.test(2);bridge.update();check(bridge.level(2)==15,"pulse");
        for(int i=0;i<20;i++)bridge.update();
        check(bridge.level(2)==0,"pulse ends");
        settings.channel[6]=8932;
        bridge.configure(settings);bridge.update();
        check(bridge.level(6)==0,"channel remap clears signal");
    }
    private static void verticalSignals(World world,EntityPlayerMP player,CircuitItem item,BlockPos pos){
        CircuitDesign wire=new CircuitDesign();
        for(int i=0;i<=7;i++){
            wire.put(i*16+7,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
            wire.put(7*16+i,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        }
        wire.cyclePort(0,1);wire.cyclePort(3,2);
        for(EnumFacing normal:EnumFacing.Plane.HORIZONTAL)for(EnumFacing up:EnumFacing.values()){
            if(up.getAxis()==normal.getAxis())continue;
            EnumFacing out=CircuitTile.rightEdge(normal,up).getOpposite();
            IBlockState state=item.getBlock().getDefaultState().withProperty(CircuitBlock.NORMAL,normal);
            BlockPos source=pos.offset(up),receiver=pos.offset(out);
            String label="wall "+normal+" top "+up+" output "+out;
            world.setBlockState(pos.offset(normal.getOpposite()),Blocks.STONE.getDefaultState());
            check(item.placeBlockAt(wire.product(),player,world,pos,normal,.5f+.4f*up.getFrontOffsetX(),
                    .5f+.4f*up.getFrontOffsetY(),.5f+.4f*up.getFrontOffsetZ(),state),label);
            CircuitTile tile=(CircuitTile)world.getTileEntity(pos);
            DeferredTileLoad.flush(world);tile.update();
            check(tile.top==up&&tile.edge(3)==out,label+" rotation");
            world.setBlockState(receiver,Blocks.REDSTONE_LAMP.getDefaultState());
            world.setBlockState(source,Blocks.REDSTONE_BLOCK.getDefaultState());
            tile.update();
            check(world.getRedstonePower(pos,out.getOpposite())==1&&world.getBlockState(receiver).getBlock()==Blocks.LIT_REDSTONE_LAMP,label+" powered");
            for(EnumFacing side:EnumFacing.values())if(side!=out)
                check(world.getRedstonePower(pos,side.getOpposite())==0,label+" isolation "+side);
            world.setBlockToAir(source);tile.update();
            check(world.getRedstonePower(pos,out.getOpposite())==0,label+" unpowered");
            world.setBlockToAir(receiver);world.setBlockToAir(pos);world.setBlockToAir(pos.offset(normal.getOpposite()));
        }
        System.out.println("[vandorlabs] circuit vertical signals PASS 4 walls x 4 rolls, powered lamps, isolation, removal");
    }

    private static void ticks(CircuitWorld board,World host,int count){
        for(int i=0;i<count;i++){host.getWorldInfo().setWorldTotalTime(host.getTotalWorldTime()+1);board.advance();}
    }
    private static void mechanics(CircuitTile owner,EntityPlayerMP player){
        World host=owner.getWorld();CircuitDesign design=new CircuitDesign();
        design.put(128,Blocks.PISTON.getDefaultState().withProperty(BlockPistonBase.FACING,EnumFacing.EAST),ItemStack.EMPTY);
        design.put(129,Blocks.DIRT.getDefaultState(),ItemStack.EMPTY);
        design.put(112,Blocks.DROPPER.getDefaultState().withProperty(BlockDispenser.FACING,EnumFacing.EAST),ItemStack.EMPTY);
        design.stock(112,new ItemStack(Blocks.COBBLESTONE,3));design.put(113,Blocks.CHEST.getDefaultState(),ItemStack.EMPTY);
        CircuitWorld board=new CircuitWorld(owner);board.initialize(design,new NBTTagCompound());
        board.input(3,15);ticks(board,host,8);
        check(board.getBlockState(CircuitWorld.position(130)).getBlock()==Blocks.DIRT,"local piston pushes dirt");
        net.minecraft.inventory.IInventory inv=(net.minecraft.inventory.IInventory)board.getTileEntity(CircuitWorld.position(113));
        check(inv.getStackInSlot(0).getCount()==1,"local dropper inserts into local chest");
        board.close();
        CircuitDesign child=new CircuitDesign();child.put(7,Blocks.REDSTONE_BLOCK.getDefaultState(),ItemStack.EMPTY);
        CircuitDesign parent=new CircuitDesign();parent.put(7,net.minecraft.block.Block.getBlockFromName("vandorlabs:circuit").getDefaultState(),child.product());
        board=new CircuitWorld(owner);board.initialize(parent,new NBTTagCompound());ticks(board,host,1);
        check(board.output(0)==15&&board.output(1)==0&&board.output(3)==0,"nested circuit ports");board.close();
        CircuitDesign radio=new CircuitDesign();
        net.minecraft.block.Block tx=Block.getBlockFromName("vandorlabs:redstone_transmitter_block"),rx=Block.getBlockFromName("vandorlabs:redstone_receiver_block");
        ItemStack remote=new ItemStack(Item.getByNameOrId("vandorlabs:redstone_transmitter"),1,3);
        com.vandorlabs.items.ItemRedstoneTransmitter.configure(remote,com.vandorlabs.redstone.ChannelList.of(319));
        radio.put(128,tx.getDefaultState().withProperty(BlockWirelessRedstone.FACING,EnumFacing.WEST),ItemStack.EMPTY);
        radio.put(127,rx.getDefaultState().withProperty(BlockWirelessRedstone.FACING,EnumFacing.EAST),ItemStack.EMPTY);
        radio.tune(128,remote);radio.tune(127,remote);board=new CircuitWorld(owner);board.initialize(radio,new NBTTagCompound());board.input(3,9);
        check(board.output(1)==9 && com.vandorlabs.redstone.RedstoneChannels.level(host,319)==9,"physical channel and local receiver");
        board.close();check(com.vandorlabs.redstone.RedstoneChannels.level(host,319)==0,"unsubscribe circuit radio");
    }
    private static void storageSignals(CircuitTile owner) {
        Block tank=Block.getBlockFromName("vandorlabs:hexagonal_fuel_tank");
        CircuitDesign design=new CircuitDesign();
        design.put(7,tank.getDefaultState(),ItemStack.EMPTY);
        CircuitWorld board=new CircuitWorld(owner);
        board.initialize(design,new NBTTagCompound());
        TileEntityHexTank tile=(TileEntityHexTank)board.getTileEntity(CircuitWorld.position(7));
        tile.tank.fill(new net.minecraftforge.fluids.FluidStack(net.minecraftforge.fluids.FluidRegistry.WATER,8000),true);
        com.vandorlabs.redstone.TransmitterSlots.configure(tile.fullnessOutput,com.vandorlabs.redstone.ChannelList.of(320),64,true);
        check(board.output(0)==8 && com.vandorlabs.redstone.RedstoneChannels.level(owner.getWorld(),320)==8,"tank analog edge and physical channel");
        ItemStack sample=new ItemStack(tank);
        sample.setTagInfo("BlockEntityTag",tile.writeToNBT(new NBTTagCompound()));
        board.close();
        check(com.vandorlabs.redstone.RedstoneChannels.level(owner.getWorld(),320)==0,"remove tank channel");
        design.erase(7);
        design.put(127,tank.getDefaultState(),sample);
        board=new CircuitWorld(owner);
        board.initialize(design,new NBTTagCompound());
        check(board.output(1)==8 && com.vandorlabs.redstone.RedstoneChannels.level(owner.getWorld(),320)==8,"copy configured storage and change pixel");
        board.close();
    }
    private static void screenControl(CircuitTile owner, EntityPlayerMP player) {
        CircuitDesign design=new CircuitDesign();
        design.put(7,ModBlocks.ANIMATED_SCREEN_SELECTOR.getDefaultState().withProperty(BlockAnimatedScreenSelector.FACING,EnumFacing.UP),ItemStack.EMPTY);
        CircuitWorld board=new CircuitWorld(owner);
        board.initialize(design,new NBTTagCompound());
        TileEntityAnimatedScreenSelector screen=(TileEntityAnimatedScreenSelector)board.getTileEntity(CircuitWorld.position(7));
        screen.setSurfaceTexture(0,TileEntityAnimatedScreenSelector.REDSTONE_SURFACE);
        RedstoneScreenContents controls=screen.redstoneScreen(0);
        check(controls.configureRows(java.util.Collections.singletonList("Signal"),java.util.Collections.singletonList(com.vandorlabs.redstone.ChannelList.of(321)),0),"configure miniature screen");
        com.vandorlabs.redstone.TransmitterSlots.configure(screen,com.vandorlabs.redstone.ChannelList.EMPTY,16,true);
        check(board.activate(7,.5,.22,player),"operate screen through the front of a pixel");
        check(board.output(0)==15 && com.vandorlabs.redstone.RedstoneChannels.level(owner.getWorld(),321)==15,"screen row drives edge and radio");
        board.close();
        check(com.vandorlabs.redstone.RedstoneChannels.level(owner.getWorld(),321)==0,"screen unsubscribes");
    }
    private static void logic(CircuitTile owner){
        World host=owner.getWorld();
        CircuitDesign dust=new CircuitDesign();
        for(int i=0;i<8;i++)dust.put(112+i,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        for(int i=0;i<7;i++)dust.put(16*i+7,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        PassiveCircuit compiled=PassiveCircuit.compile(dust);
        CircuitWorld reference=new CircuitWorld(owner);reference.initialize(dust,new NBTTagCompound());
        for(int strength=0;strength<16;strength++){
            reference.input(3,strength);int[] levels={0,0,0,strength};
            check(reference.output(0)==Math.max(0,strength-14)&&reference.output(0)==compiled.output(0,levels),"dust transfer "+strength);
        }
        BlockPos mount=ROOT.west(5),wire=mount.west();
        host.setBlockState(wire.down(),Blocks.STONE.getDefaultState());
        host.setBlockState(wire,Blocks.REDSTONE_WIRE.getDefaultState());
        CircuitItem item=(CircuitItem)dust.product().getItem();
        item.placeBlockAt(dust.product(),((net.minecraft.world.WorldServer)host).getMinecraftServer().getPlayerList().getPlayers().get(0),host,mount,EnumFacing.UP,.5f,1,.1f,item.getBlock().getDefaultState());
        DeferredTileLoad.flush(host);CircuitTile plate=(CircuitTile)host.getTileEntity(mount);plate.update();
        host.setBlockState(wire.west(),Blocks.REDSTONE_BLOCK.getDefaultState());
        check(plate.power(EnumFacing.WEST)==13 && plate.power(EnumFacing.NORTH)==0,"external dust attenuates into board");
        host.setBlockToAir(wire.west());for(int i=0;i<20;i++)plate.update();
        check(plate.power(EnumFacing.NORTH)==0&&host.getBlockState(wire).getValue(BlockRedstoneWire.POWER)==0,"unpowered external dust clears feedback");
        reference.close();
        // The same terminal gates apply to the compiled path and the ticking miniature world.
        for(boolean dynamic:new boolean[]{false,true}){
            CircuitDesign gated=new CircuitDesign();gated.read(dust.write());
            if(dynamic)gated.put(190,Blocks.STONE.getDefaultState(),ItemStack.EMPTY);
            for(int mode=0;mode<4;mode++){
                if(mode==0)gated.cyclePort(3,2); // West is output-only.
                if(mode==1)gated.cyclePort(3,2); // Back to Both, skipping Multiplexed.
                if(mode==2)gated.cyclePort(0,1); // North is input-only.
                if(mode==3){gated.cyclePort(3,1);gated.cyclePort(0,1);}
                BlockPos at=ROOT.east(15+mode*3).up(dynamic?2:0);
                host.setBlockState(at.west(),Blocks.REDSTONE_BLOCK.getDefaultState());
                ItemStack stack=gated.product();
                item.placeBlockAt(stack,((net.minecraft.world.WorldServer)host).getMinecraftServer().getPlayerList().getPlayers().get(0),host,at,EnumFacing.UP,.5f,1,.03f,item.getBlock().getDefaultState());
                CircuitTile test=(CircuitTile)host.getTileEntity(at);DeferredTileLoad.flush(host);test.update();
                int expected=gated.port(3)!=CircuitDesign.Port.OUTPUT && gated.port(0)!=CircuitDesign.Port.INPUT?1:0;
                check(test.design.port(0)==gated.port(0)&&test.power(EnumFacing.NORTH)==expected,"printed directional ports "+dynamic+"/"+mode+" actual="+test.power(EnumFacing.NORTH));
            }
        }
        CircuitDesign compare=new CircuitDesign();
        compare.put(128,Blocks.UNPOWERED_COMPARATOR.getDefaultState().withProperty(BlockRedstoneDiode.FACING,EnumFacing.WEST)
                .withProperty(BlockRedstoneComparator.MODE,BlockRedstoneComparator.Mode.SUBTRACT),ItemStack.EMPTY);
        // A four-bite cake gives the side comparator a stable analog output of six.
        compare.put(144,Blocks.UNPOWERED_COMPARATOR.getDefaultState().withProperty(BlockRedstoneDiode.FACING,EnumFacing.SOUTH),ItemStack.EMPTY);
        compare.put(160,Blocks.CAKE.getDefaultState().withProperty(BlockCake.BITES,4),ItemStack.EMPTY);
        CircuitWorld adc=new CircuitWorld(owner);adc.initialize(compare,new NBTTagCompound());adc.input(3,12);ticks(adc,host,6);
        int side=((net.minecraft.tileentity.TileEntityComparator)adc.getTileEntity(CircuitWorld.position(144))).getOutputSignal();
        int difference=((net.minecraft.tileentity.TileEntityComparator)adc.getTileEntity(CircuitWorld.position(128))).getOutputSignal();
        check(side==6 && difference==6,"side and rear analog subtraction: side="+side+" result="+difference);adc.close();
        CircuitDesign chain=new CircuitDesign();
        for(int stage=0;stage<3;stage++){
            int i=8*16+stage*3;chain.put(i,Blocks.STONE.getDefaultState(),ItemStack.EMPTY);
            chain.put(i+1,Blocks.REDSTONE_TORCH.getDefaultState().withProperty(BlockTorch.FACING,EnumFacing.EAST),ItemStack.EMPTY);
            chain.put(i+2,Blocks.REDSTONE_WIRE.getDefaultState(),ItemStack.EMPTY);
        }
        CircuitWorld circuit=new CircuitWorld(owner);circuit.initialize(chain,new NBTTagCompound());ticks(circuit,host,10);
        BlockPos first=CircuitWorld.position(129),last=CircuitWorld.position(135);
        check(circuit.getBlockState(last).getBlock()==Blocks.REDSTONE_TORCH,"third torch settled on");
        circuit.input(3,15);ticks(circuit,host,1);circuit.input(3,0);ticks(circuit,host,6);
        check(circuit.getBlockState(first).getBlock()==Blocks.REDSTONE_TORCH&&circuit.getBlockState(last).getBlock()==Blocks.REDSTONE_TORCH,"single-tick pulse filtered at first torch");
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
