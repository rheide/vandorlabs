package com.vandorlabs.circuit;

import com.vandorlabs.blocks.BlockWirelessRedstone;
import net.minecraft.block.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.*;
import net.minecraft.tileentity.*;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.chunk.*;
import net.minecraft.world.storage.WorldInfo;
import java.util.*;

/** A one-layer board. Native redstone callbacks see only local positions and the configured edge terminals. */
final class CircuitWorld extends World {
    static final EnumFacing[] SIDES={EnumFacing.NORTH,EnumFacing.EAST,EnumFacing.SOUTH,EnumFacing.WEST};
    private static final EnumFacing[] NOTIFY={EnumFacing.WEST,EnumFacing.EAST,EnumFacing.DOWN,EnumFacing.UP,EnumFacing.NORTH,EnumFacing.SOUTH};
    private final CircuitTile owner;
    private final IBlockState[] states=new IBlockState[256];
    private final Map<BlockPos,TileEntity> tiles=new LinkedHashMap<>();
    private final Set<ITickable> ticking=new LinkedHashSet<>();
    private final TreeSet<NextTickListEntry> queue=new TreeSet<>();
    private final Set<NextTickListEntry> scheduled=new HashSet<>();
    private final Set<NextTickListEntry> ready=new LinkedHashSet<>();
    private final Map<BlockPos,CircuitWireless> wireless=new HashMap<>();
    private final Map<BlockPos,ArrayDeque<Long>> torchHistory=new HashMap<>();
    private final List<BlockEventData> events=new ArrayList<>();
    private CircuitDesign layout;
    private final int[] buses=new int[4];
    private final int[] inputs=new int[4];
    private final boolean[] dustNeighbor=new boolean[4],diodeNeighbor=new boolean[4];
    private boolean outputsDirty=true;
    private Chunk chunk;
    private boolean initialized;
    CircuitWorld(CircuitTile owner) {
        super(null,new WorldInfo(owner.getWorld().getWorldInfo()),new WorldProviderSurface(),new net.minecraft.profiler.Profiler(),false);
        this.owner=owner;
        this.provider.setWorld(this);
        getWorldBorder().setCenter(8,8);getWorldBorder().setTransition(16);
        this.chunkProvider=createChunkProvider();
        Arrays.fill(states,Blocks.AIR.getDefaultState());
    }
    void initialize(CircuitDesign design,NBTTagCompound saved){
        layout=design;
        boolean restore=saved.hasKey("States",9);
        for(int i=0;i<256;i++)states[i]=restore?Blocks.AIR.getDefaultState():design.state(i);
        NBTTagList cells=saved.getTagList("States",10);
        for(int j=0;j<cells.tagCount();j++){
            NBTTagCompound cell=cells.getCompoundTagAt(j);
            states[cell.getByte("Cell")&255]=NBTUtil.readBlockState(cell);
        }
        for(int i=0;i<256;i++){
            BlockPos p=position(i);IBlockState state=states[i];
            newTile(p,state);
            if(state.getBlock() instanceof BlockWirelessRedstone){
                CircuitWireless port=new CircuitWireless(owner,this,p,design.cell(i));
                wireless.put(p,port);
            }
            TileEntity tile=tiles.get(p);
            if(!restore && tile!=null && storesSettings(state.getBlock()) && design.cell(i).hasKey("Settings",10)){
                NBTTagCompound settings=design.cell(i).getCompoundTag("Settings").copy();
                settings.setInteger("x",p.getX());settings.setInteger("y",p.getY());settings.setInteger("z",p.getZ());
                tile.readFromNBT(settings);
            }
            if(!restore&&tile instanceof net.minecraft.inventory.IInventory&&design.cell(i).hasKey("Sample",10)){
                net.minecraft.inventory.IInventory inv=(net.minecraft.inventory.IInventory)tile;
                if(inv.getSizeInventory()>0)inv.setInventorySlotContents(0,new net.minecraft.item.ItemStack(design.cell(i).getCompoundTag("Sample")));
            }
            if(tile instanceof CircuitTile && design.nested(i)!=null){
                ((CircuitTile)tile).design.read(design.nested(i));
                ((CircuitTile)tile).top=design.top(i);
            }
        }
        NBTTagList data=saved.getTagList("Tiles",10);
        for(int j=0;j<data.tagCount();j++){
            NBTTagCompound tag=data.getCompoundTagAt(j);BlockPos p=new BlockPos(tag.getInteger("x"),tag.getInteger("y"),tag.getInteger("z"));
            TileEntity t=tiles.get(p);
            if(t!=null && tag.getString("id").equals(String.valueOf(TileEntity.getKey(t.getClass()))))t.readFromNBT(tag);
        }
        int[] old=saved.getIntArray("Inputs");
        int[] prior=saved.getIntArray("Buses");
        if(prior.length==4)System.arraycopy(prior,0,buses,0,4);
        if(old.length==4)System.arraycopy(old,0,inputs,0,4);
        NBTTagList pending=saved.getTagList("Ticks",10);
        for(int i=0;i<pending.tagCount();i++){
            NBTTagCompound tag=pending.getCompoundTagAt(i);Block b=Block.getBlockFromName(tag.getString("Block"));
            if(b!=null)updateBlockTick(position(tag.getByte("Cell")&255),b,Math.max(0,tag.getInteger("Delay")),tag.getInteger("Priority"));
        }
        NBTTagList toggles=saved.getTagList("TorchHistory",10);
        for(int i=0;i<toggles.tagCount();i++){
            NBTTagCompound tag=toggles.getCompoundTagAt(i);ArrayDeque<Long> history=new ArrayDeque<>();
            for(int age:tag.getIntArray("Ages"))if(age>=0&&age<=60)history.add(getTotalWorldTime()-age);
            torchHistory.put(position(tag.getByte("Cell")&255),history);
        }
        NBTTagList savedEvents=saved.getTagList("Events",10);
        for(int i=0;i<savedEvents.tagCount();i++){
            NBTTagCompound e=savedEvents.getCompoundTagAt(i);Block b=Block.getBlockFromName(e.getString("Block"));
            if(b!=null)addBlockEvent(position(e.getByte("Cell")&255),b,e.getInteger("Id"),e.getInteger("Param"));
        }
        initialized=true;
        for(TileEntity tile:new ArrayList<>(tiles.values()))if(storesSettings(getBlockState(tile.getPos()).getBlock()))tile.onLoad();
        com.vandorlabs.tiles.DeferredTileLoad.flushInstalled(this,new ArrayList<>(tiles.keySet()));
        for(CircuitWireless endpoint:wireless.values())endpoint.open();
        if(!restore)for(int i=0;i<256;i++){
            BlockPos p=position(i);IBlockState s=states[i];Block b=s.getBlock();
            if(b==Blocks.REDSTONE_WIRE||b instanceof BlockRedstoneDiode||b instanceof BlockRedstoneTorch||b instanceof BlockObserver||b instanceof BlockPistonBase||b instanceof BlockRailBase||b instanceof BlockTripWireHook||b instanceof BlockTripWire)
                b.onBlockAdded(this,p,s);
            neighborChanged(p,Blocks.AIR,p.down());
        }
        NBTTagList entities=saved.getTagList("Entities",10);
        for(int i=0;i<entities.tagCount();i++){
            Entity e=net.minecraft.entity.EntityList.createEntityFromNBT(entities.getCompoundTagAt(i),this);
            if(e!=null)spawnEntity(e);
        }
    }
    CircuitTile physical(){return owner.getWorld() instanceof CircuitWorld?((CircuitWorld)owner.getWorld()).physical():owner;}
    static BlockPos position(int i){return new BlockPos(i&15,64,i>>4);}
    static int index(BlockPos p){return p.getY()==64 && inside(p)?p.getZ()*16+p.getX():-1;}
    private static boolean inside(BlockPos p){return p.getX()>=0&&p.getX()<16&&p.getZ()>=0&&p.getZ()<16;}
    static BlockPos edge(int side,int i){return side==0?position(i):side==1?position(i*16+15):side==2?position(240+i):position(i*16);}
    static final int FIRST_CONTACT=7, LAST_CONTACT=8;
    static boolean contact(int pixel){return pixel>=FIRST_CONTACT && pixel<=LAST_CONTACT;}
    private static int coordinate(BlockPos p,int side){return side%2==0?p.getX():p.getZ();}
    static int terminal(BlockPos p,CircuitDesign design){
        if(p.getY()!=64||design==null)return -1;
        int side=p.getZ()==-1?0:p.getX()==16?1:p.getZ()==16?2:p.getX()==-1?3:-1;
        if(side<0)return -1;
        int i=coordinate(p,side);
        return (design.mux(side)?CircuitBus.pin(side,i)>=0:contact(i))?side:-1;
    }
    private int terminal(BlockPos p){return terminal(p,layout);}
    private int strength(BlockPos p,int side){
        return layout.mux(side)?CircuitBus.level(buses[side],CircuitBus.pin(side,coordinate(p,side))):inputs[side];
    }
    void busInput(int side,int bus){
        int diff=buses[side]^bus;
        if(diff==0)return;
        buses[side]=bus;
        for(int pin=0;pin<8;pin++)if(CircuitBus.level(diff,pin)!=0)
            notifyContact(side,CircuitBus.cell(side,pin));
        changed();
    }
    int busOutput(int side){
        int bus=0;
        for(int pin=0;pin<8;pin++){
            BlockPos p=edge(side,CircuitBus.cell(side,pin));
            IBlockState state=getBlockState(p);
            boolean dust=state.getBlock()==Blocks.REDSTONE_WIRE;
            int value=dust?state.getValue(BlockRedstoneWire.POWER):getRedstonePower(p,SIDES[side].getOpposite());
            // Never reflect a received level straight back into the driving plate.
            if(!dust||value>CircuitBus.level(buses[side],pin))bus|=CircuitBus.signal(pin,value);
        }
        return bus;
    }
    public IBlockState getBlockState(BlockPos p){
        int i=index(p);
        if(i>=0)return states[i];
        int side=terminal(p);
        if(side>=0)return diodeNeighbor[side]?Blocks.UNPOWERED_REPEATER.getDefaultState():Blocks.LEVER.getDefaultState();
        if(p.getY()==63&&inside(p))return Blocks.OBSIDIAN.getDefaultState();
        return Blocks.AIR.getDefaultState();
    }
    public int getRedstonePower(BlockPos p,EnumFacing side){
        int edge=terminal(p);
        if(edge>=0){
            if(side!=SIDES[edge])return 0;
            boolean attenuate=dustNeighbor[edge] && !Blocks.REDSTONE_WIRE.canProvidePower(Blocks.REDSTONE_WIRE.getDefaultState())
                    && getBlockState(p.offset(side.getOpposite())).getBlock()==Blocks.REDSTONE_WIRE;
            return Math.max(0,strength(p,edge)-(attenuate?1:0));
        }
        CircuitWireless w=wireless.get(p);if(w!=null)return w.power(side);
        return super.getRedstonePower(p,side);
    }
    public int getStrongPower(BlockPos p,EnumFacing side){
        int edge=terminal(p);if(edge>=0)return side==SIDES[edge]?strength(p,edge):0;
        CircuitWireless w=wireless.get(p);return w==null?super.getStrongPower(p,side):w.power(side);
    }
    void input(int side,int value){input(side,value,false,false);}
    void input(int side,int value,boolean dust,boolean diode){
        if(inputs[side]==value&&dustNeighbor[side]==dust&&diodeNeighbor[side]==diode)return;
        dustNeighbor[side]=dust;diodeNeighbor[side]=diode;
        inputs[side]=value;
        for(int i=FIRST_CONTACT;i<=LAST_CONTACT;i++)notifyContact(side,i);
        changed();
    }
    private void notifyContact(int side,int i){
        BlockPos p=edge(side,i),from=p.offset(SIDES[side]);
        neighborChanged(p,Blocks.REDSTONE_BLOCK,from);
        observedNeighborChanged(p,Blocks.REDSTONE_BLOCK,from);
        if(getBlockState(p).isNormalCube())notifyNeighborsOfStateChange(p,Blocks.REDSTONE_BLOCK,false);
    }
    int output(int side){
        int level=0;
        for(int i=FIRST_CONTACT;i<=LAST_CONTACT && level<15;i++){
            BlockPos p=edge(side,i);IBlockState state=getBlockState(p);
            if(state.getBlock()==Blocks.REDSTONE_WIRE)level=Math.max(level,state.getValue(BlockRedstoneWire.POWER)-(dustNeighbor[side]?1:0));
            else if(state.getBlock()!=Blocks.AIR)level=Math.max(level,getRedstonePower(p,SIDES[side].getOpposite()));
        }
        return level;
    }
    void changed(){outputsDirty=true;owner.markDirty();}
    boolean takeChanges(){boolean dirty=outputsDirty;outputsDirty=false;return dirty;}
    private static boolean nativeBlock(Block b){return b.getRegistryName()!=null&&"minecraft".equals(b.getRegistryName().getResourceDomain());}
    private static boolean vandorControl(Block b){
        return b instanceof com.vandorlabs.blocks.BlockVandorSwitch || b instanceof com.vandorlabs.blocks.BlockIndustrialLever || b instanceof com.vandorlabs.plate.PlateBlock;
    }
    static boolean storesSettings(Block block) {
        return vandorControl(block) || block instanceof com.vandorlabs.blocks.BlockBattery || block instanceof com.vandorlabs.blocks.BlockHexTank
                || com.vandorlabs.blocks.RedstoneScreenInteractions.supports(block);
    }
    private static boolean reacts(Block block) {
        if(nativeBlock(block))return block!=Blocks.STRUCTURE_BLOCK && block!=Blocks.MOB_SPAWNER && block!=Blocks.END_GATEWAY;
        return block instanceof CircuitBlock || storesSettings(block);
    }
    private void newTile(BlockPos p,IBlockState state){
        Block b=state.getBlock();
        if(!reacts(b)||!b.hasTileEntity(state))return;
        TileEntity t=b.createTileEntity(this,state);
        if(t!=null)setTileEntity(p,t);
    }
    public TileEntity getTileEntity(BlockPos p){return tiles.get(p);}
    public void setTileEntity(BlockPos p,TileEntity t){
        if(index(p)<0)return;removeTileEntity(p);
        t.setWorld(this);t.setPos(p.toImmutable());t.validate();tiles.put(t.getPos(),t);
        if(t instanceof ITickable)ticking.add((ITickable)t);
        if(initialized && storesSettings(getBlockState(p).getBlock())){
            t.onLoad();
            com.vandorlabs.tiles.DeferredTileLoad.flushInstalled(this,Collections.singleton(p));
        }
    }
    public void removeTileEntity(BlockPos p){TileEntity t=tiles.remove(p);if(t!=null){ticking.remove(t);t.invalidate();}}
    public boolean setBlockState(BlockPos p,IBlockState state,int flags){
        int i=index(p);if(i<0 || states[i]==state)return false;
        IBlockState before=states[i];Block old=before.getBlock(),next=state.getBlock();states[i]=state;
        if(old!=next){
            if(reacts(old))old.breakBlock(this,p,before);
            if(tiles.get(p)!=null && tiles.get(p).shouldRefresh(this,p,before,state))removeTileEntity(p);
            CircuitWireless endpoint=wireless.remove(p);if(endpoint!=null)endpoint.close();
            if(!tiles.containsKey(p))newTile(p,state);
            if(reacts(next))next.onBlockAdded(this,p,state);
        }
        if((flags&1)!=0){notifyNeighborsOfStateChange(p,old,true);if(state.hasComparatorInputOverride())updateComparatorOutputLevel(p,next);}
        else if((flags&16)==0)updateObservingBlocksAt(p,next);
        changed();return true;
    }
    public void neighborChanged(BlockPos p,Block block,BlockPos from){
        int i=index(p);if(i<0)return;
        CircuitWireless endpoint=wireless.get(p);
        if(endpoint!=null){endpoint.sample();return;}
        IBlockState s=states[i];
        if(s.getBlock() instanceof BlockDoor){
            boolean powered=isBlockPowered(p);
            if(s.getValue(BlockDoor.POWERED)!=powered)setBlockState(p,s.withProperty(BlockDoor.POWERED,powered).withProperty(BlockDoor.OPEN,powered),3);
        }else if(s.getBlock()!=Blocks.AIR&&reacts(s.getBlock()))s.neighborChanged(this,p,block,from);
    }
    public void notifyNeighborsOfStateChange(BlockPos p,Block block,boolean observers){
        for(EnumFacing f:NOTIFY)neighborChanged(p.offset(f),block,p);
        if(observers)updateObservingBlocksAt(p,block);
    }
    public void notifyNeighborsOfStateExcept(BlockPos p,Block block,EnumFacing except){
        for(EnumFacing f:NOTIFY)if(f!=except)neighborChanged(p.offset(f),block,p);
    }
    public void observedNeighborChanged(BlockPos p,Block block,BlockPos from){
        IBlockState s=getBlockState(p);if(s.getBlock() instanceof BlockObserver)s.getBlock().observedNeighborChange(s,this,p,block,from);
    }
    public void updateBlockTick(BlockPos p,Block b,int delay,int priority){
        if(index(p)<0)return;
        NextTickListEntry tick=new NextTickListEntry(p,b).setScheduledTime(getTotalWorldTime()+delay);tick.setPriority(priority);
        if(scheduled.add(tick)){queue.add(tick);owner.markDirty();}
    }
    public void scheduleUpdate(BlockPos p,Block b,int delay){updateBlockTick(p,b,delay,0);}
    public boolean isUpdateScheduled(BlockPos p,Block b){return scheduled.contains(new NextTickListEntry(p,b));}
    public boolean isBlockTickPending(BlockPos p,Block b){return ready.contains(new NextTickListEntry(p,b));}
    public void addBlockEvent(BlockPos p,Block b,int id,int param){
        if(index(p)<0)return;
        if(b instanceof BlockPistonBase && id==0 && index(p.offset(getBlockState(p).getValue(BlockPistonBase.FACING)))<0)return;
        BlockEventData event=new BlockEventData(p,b,id,param);
        if(!events.contains(event))events.add(event);
    }
    boolean activate(int index,double u,double v,net.minecraft.entity.player.EntityPlayer player){
        BlockPos p=position(index);IBlockState state=getBlockState(p);Block b=state.getBlock();
        if(b instanceof CircuitBlock){
            TileEntity child=getTileEntity(p);return child instanceof CircuitTile&&((CircuitTile)child).activate(u,.125,v,player);
        }
        if(com.vandorlabs.blocks.RedstoneScreenInteractions.supports(b)){
            TileEntity tile=getTileEntity(p);
            return tile instanceof com.vandorlabs.tiles.TileEntityAnimatedScreenSelector
                    && com.vandorlabs.blocks.RedstoneScreenInteractions.activateRows(this,state,(com.vandorlabs.tiles.TileEntityAnimatedScreenSelector)tile,
                            new net.minecraft.util.math.Vec3d(u,2,v),new net.minecraft.util.math.Vec3d(u,-1,v));
        }
        if(player.isSneaking() && vandorControl(b))return false;
        if(!(b instanceof BlockLever||b instanceof BlockButton||b instanceof BlockRedstoneDiode||b instanceof BlockDaylightDetector
                ||b instanceof BlockTrapDoor||b instanceof BlockDoor||b instanceof BlockFenceGate||b instanceof com.vandorlabs.blocks.BlockVandorSwitch||b instanceof com.vandorlabs.blocks.BlockIndustrialLever))return false;
        return b.onBlockActivated(this,p,state,player,EnumHand.MAIN_HAND,EnumFacing.UP,(float)u,.5f,(float)v);
    }
    @Override public boolean checkLight(BlockPos p){return false;}
    @Override public int getLightFor(EnumSkyBlock type,BlockPos p){return type==EnumSkyBlock.SKY?15:0;}
    @Override public int getSkylightSubtracted(){return physical().getWorld().getSkylightSubtracted();}
    @Override public boolean canSeeSky(BlockPos p){return true;}
    void advance(){
        if(queue.isEmpty()&&ticking.isEmpty()&&events.isEmpty()&&loadedEntityList.isEmpty())return;
        long now=getTotalWorldTime();
        while(!queue.isEmpty()&&queue.first().scheduledTime<=now){
            NextTickListEntry t=queue.pollFirst();scheduled.remove(t);ready.add(t);
        }
        while(!ready.isEmpty()){
            Iterator<NextTickListEntry> it=ready.iterator();NextTickListEntry t=it.next();it.remove();
            IBlockState state=getBlockState(t.position);
            if(Block.isEqualTo(state.getBlock(),t.getBlock())){
                if(state.getBlock() instanceof BlockRedstoneTorch)torchTick(t.position,state);
                else state.getBlock().updateTick(this,t.position,state,rand);
            }
            owner.markDirty();
        }
        if(!ticking.isEmpty())for(ITickable t:new ArrayList<>(ticking))if(!((TileEntity)t).isInvalid())t.update();
        if(!events.isEmpty()){
            List<BlockEventData> batch=new ArrayList<>(events);events.clear();
            for(BlockEventData e:batch){IBlockState state=getBlockState(e.getPosition());if(state.getBlock()==e.getBlock())state.onBlockEventReceived(this,e.getPosition(),e.getEventID(),e.getEventParameter());}
        }
        if(!loadedEntityList.isEmpty())for(Entity e:new ArrayList<>(loadedEntityList)){
            if(!e.isDead){e.ticksExisted++;e.onUpdate();if(index(new BlockPos(e.posX,64,e.posZ))<0||Math.abs(e.posY-64)>4)e.setDead();}
            if(e.isDead){loadedEntityList.remove(e);if(chunk!=null)chunk.removeEntity(e);}
        }
    }
    // Same 60-tick window, eighth-off threshold and 160-tick retry as BlockRedstoneTorch.
    // The native weak-keyed World table is transient; our window travels with the board.
    private void torchTick(BlockPos p,IBlockState state){
        EnumFacing facing=state.getValue(BlockTorch.FACING),support=facing.getOpposite();
        boolean powered=isSidePowered(p.offset(support),support);
        ArrayDeque<Long> history=torchHistory.get(p);
        long now=getTotalWorldTime();
        if(history!=null)while(!history.isEmpty()&&now-history.peekFirst()>60)history.removeFirst();
        if(state.getBlock()==Blocks.REDSTONE_TORCH&&powered){
            setBlockState(p,Blocks.UNLIT_REDSTONE_TORCH.getDefaultState().withProperty(BlockTorch.FACING,facing),3);
            if(history==null){history=new ArrayDeque<>();torchHistory.put(p.toImmutable(),history);}
            history.addLast(now);
            if(history.size()>=8)scheduleUpdate(p,Blocks.UNLIT_REDSTONE_TORCH,160);
        }else if(state.getBlock()==Blocks.UNLIT_REDSTONE_TORCH&&!powered&&(history==null||history.size()<8)){
            setBlockState(p,Blocks.REDSTONE_TORCH.getDefaultState().withProperty(BlockTorch.FACING,facing),3);
        }
    }
    NBTTagCompound save(){
        NBTTagCompound tag=new NBTTagCompound();
        NBTTagList cells=new NBTTagList(),data=new NBTTagList(),pending=new NBTTagList(),entities=new NBTTagList();
        for(int i=0;i<256;i++)if(states[i].getBlock()!=Blocks.AIR){NBTTagCompound cell=NBTUtil.writeBlockState(new NBTTagCompound(),states[i]);cell.setByte("Cell",(byte)i);cells.appendTag(cell);}
        for(TileEntity t:tiles.values())data.appendTag(t.writeToNBT(new NBTTagCompound()));
        for(NextTickListEntry t:queue){
            NBTTagCompound tick=new NBTTagCompound();tick.setByte("Cell",(byte)index(t.position));tick.setString("Block",t.getBlock().getRegistryName().toString());
            tick.setInteger("Delay",(int)Math.max(0,t.scheduledTime-getTotalWorldTime()));tick.setInteger("Priority",t.priority);pending.appendTag(tick);
        }
        for(Entity e:loadedEntityList){NBTTagCompound entity=new NBTTagCompound();if(e.writeToNBTOptional(entity))entities.appendTag(entity);}
        NBTTagList toggles=new NBTTagList();
        for(Map.Entry<BlockPos,ArrayDeque<Long>> entry:torchHistory.entrySet()){
            int[] ages=entry.getValue().stream().mapToInt(t->(int)(getTotalWorldTime()-t)).filter(age->age>=0&&age<=60).toArray();
            if(ages.length!=0){NBTTagCompound toggle=new NBTTagCompound();toggle.setByte("Cell",(byte)index(entry.getKey()));toggle.setIntArray("Ages",ages);toggles.appendTag(toggle);}
        }
        NBTTagList eventList=new NBTTagList();
        for(BlockEventData event:events){
            NBTTagCompound e=new NBTTagCompound();e.setByte("Cell",(byte)index(event.getPosition()));e.setString("Block",event.getBlock().getRegistryName().toString());
            e.setInteger("Id",event.getEventID());e.setInteger("Param",event.getEventParameter());eventList.appendTag(e);
        }
        tag.setTag("Events",eventList);
        tag.setTag("TorchHistory",toggles);
        tag.setTag("States",cells);tag.setTag("Tiles",data);tag.setTag("Ticks",pending);tag.setTag("Entities",entities);tag.setIntArray("Inputs",inputs);tag.setIntArray("Buses",buses);
        return tag;
    }
    void close(){
        for(CircuitWireless w:wireless.values())w.close();
        for(TileEntity tile:tiles.values())tile.invalidate();
    }
    public long getTotalWorldTime(){return owner.getWorld().getTotalWorldTime();}
    public long getWorldTime(){return owner.getWorld().getWorldTime();}
    public int getHeight(){return 65;}
    public boolean isSideSolid(BlockPos p,EnumFacing f,boolean fallback){return terminal(p)>=0||getBlockState(p).isSideSolid(this,p,f);}
    public void markChunkDirty(BlockPos p,TileEntity tile){if(initialized)changed();}
    public boolean spawnEntity(Entity e){
        if(!inside(e.getPosition())||e.world!=this)return false;
        localChunk().addEntity(e);loadedEntityList.add(e);owner.markDirty();return true;
    }
    protected boolean isChunkLoaded(int x,int z,boolean allowEmpty){return x==0&&z==0;}
    private Chunk localChunk(){if(chunk==null)chunk=new Chunk(this,0,0);return chunk;}
    protected IChunkProvider createChunkProvider(){return new IChunkProvider(){
        public Chunk getLoadedChunk(int x,int z){return x==0&&z==0?localChunk():null;}
        public Chunk provideChunk(int x,int z){return x==0&&z==0?localChunk():new Chunk(CircuitWorld.this,x,z);}
        public boolean tick(){return false;}
        public boolean isChunkGeneratedAt(int x,int z){return x==0&&z==0;}
        public String makeString(){return "Circuit";}
    };}
}
