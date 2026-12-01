package com.vandorlabs.vehicle;

import java.lang.reflect.*;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

/** Typed saved shares for complete native grids. This adapter never registers or ticks a synthetic grid. */
public final class TransferNetworkCompat {
    private static final String MEK="mekanism.common.tile.transmitter.TileEntity";
    private static final String GC="micdoodle8.mods.galacticraft.core.tile.TileEntity";
    private static final Set<String> MEK_TYPES=new HashSet<>(Arrays.asList("UniversalCable","MechanicalPipe","PressurizedTube","ThermodynamicConductor","LogisticalTransporter","RestrictiveTransporter","DiversionTransporter"));
    private static boolean thermal(TileEntity tile){return tile!=null&&tile.getClass().getName().startsWith("cofh.thermaldynamics.duct.tiles.");}
    private static boolean mekanism(TileEntity tile){String name=tile==null?"":tile.getClass().getName();return name.startsWith(MEK)&&MEK_TYPES.contains(name.substring(MEK.length()));}
    private static boolean galacticraft(TileEntity tile){String name=type(tile);return name.equals(GC+"AluminumWire")||name.equals(GC+"FluidPipe");}
    private static String type(TileEntity tile){return tile==null?"":tile.getClass().getName();}
    public static boolean component(TileEntity tile){return thermal(tile)||mekanism(tile)||galacticraft(tile);}
    static boolean onboard(TileEntity tile){
        String name=type(tile);
        return galacticraft(tile)||name.equals(MEK+"UniversalCable")||name.equals(MEK+"MechanicalPipe")
                ||name.startsWith("cofh.thermaldynamics.duct.tiles.TileDuctEnergy")
                ||name.startsWith("cofh.thermaldynamics.duct.tiles.TileDuctFluid")
                ||name.startsWith("cofh.thermaldynamics.duct.tiles.TileDuctOmni");
    }
    static boolean galacticraftStorage(TileEntity tile){String name=type(tile);return name.equals(GC+"EnergyStorageModule")||name.equals(GC+"FluidTank");}
    public static boolean copyableThermal(TileEntity tile){return thermal(tile)&&onboard(tile);}
    /** The native duct item is followed by each physical attachment and cover drop. Filter entries are ghosts. */
    public static List<ItemStack> thermalCopyMaterials(TileEntity tile){
        if(!copyableThermal(tile))throw new IllegalArgumentException("Unsupported Thermal Dynamics copy materials");
        try{
            ThermalAccess access=thermalAccess(tile);
            List<ItemStack> result=new ArrayList<>();
            result.add(requireCopyItem(invoke(access.drop,tile)));
            for(MethodHandle method:new MethodHandle[]{access.attachment,access.cover})for(int side=0;side<6;side++){
                Object part=invoke(method,tile,side);
                if(part==null)continue;
                List<?> drops=(List<?>)invoke(access.drops,part);
                require(!drops.isEmpty(),"A Thermal Dynamics attachment has no material item");
                for(Object drop:drops)result.add(requireCopyItem(drop));
            }
            return result;
        }catch(ReflectiveOperationException|LinkageError failure){throw new IllegalArgumentException("Cannot account for installed Thermal Dynamics ducts and attachments",failure);}
    }
    private static ItemStack requireCopyItem(Object item){
        if(!(item instanceof ItemStack)||((ItemStack)item).isEmpty())throw new IllegalArgumentException("A Thermal Dynamics duct or attachment has no material item");
        return (ItemStack)item;
    }
    public static boolean armView(TileEntity tile){return component(tile)&&tile.getWorld() instanceof VehicleWorld&&((VehicleWorld)tile.getWorld()).navigationArm!=null;}
    public static boolean typed(VehicleStructure.Cell cell){
        String type=cell.state.getBlock().getClass().getName();
        return cell.hasTileData()&&(type.equals("cofh.thermaldynamics.block.BlockDuct")||type.equals("mekanism.common.block.BlockTransmitter"));
    }
    public static boolean retainFrozenPreimage(TileEntity tile){return component(tile)||tile!=null&&tile.getClass().getName().startsWith("mekanism.generators.common.tile.reactor.TileEntityReactor");}
    private static Object call(Object target,String name,Object... values)throws ReflectiveOperationException{
        for(Method method:target.getClass().getMethods())if(method.getName().equals(name)&&method.getParameterCount()==values.length)return method.invoke(target,values);
        throw new NoSuchMethodException(target.getClass().getName()+"."+name);
    }
    /** Exact descriptors avoid resolving unrelated Mekanism methods that mention MCMultiPart. */
    private static final class MekanismAccess {
        final MethodHandle transmitter,network,hasNetwork,update,joining,members,tile;
        MekanismAccess(ClassLoader loader)throws ReflectiveOperationException{
            Class<?> owner=Class.forName(MEK+"Transmitter",false,loader);
            Class<?> impl=Class.forName("mekanism.common.transmitters.TransmitterImpl",false,loader);
            Class<?> grid=Class.forName("mekanism.api.transmitters.DynamicNetwork",false,loader);
            transmitter=virtual(owner,"getTransmitter",impl);network=virtual(impl,"getTransmitterNetwork",grid);
            hasNetwork=virtual(impl,"hasTransmitterNetwork",boolean.class);update=virtual(owner,"updateShare",void.class);
            joining=virtual(grid,"getTransmittersToAdd",Set.class);members=virtual(grid,"getTransmitters",Set.class);
            tile=virtual(impl,"getTileEntity",owner);
        }
        private static MethodHandle virtual(Class<?> owner,String method,Class<?> result)throws ReflectiveOperationException{
            return MethodHandles.publicLookup().findVirtual(owner,method,MethodType.methodType(result));
        }
    }
    /**
     * Thermal Dynamics members by exact descriptor. Enumerating a duct tile's public methods also resolves
     * TileGrid.getBaseIcon(), whose client-only TextureAtlasSprite is absent on a dedicated server.
     */
    private static final class ThermalAccess {
        final MethodHandle units,grid,token,key,stored,connection,setConnection,nodes,idle,parent,drop,attachment,cover,drops;
        final Class<?> fluidUnit;
        ThermalAccess(ClassLoader loader)throws ReflectiveOperationException{
            Class<?> tile=Class.forName("cofh.thermaldynamics.duct.tiles.TileGrid",false,loader);
            Class<?> unit=Class.forName("cofh.thermaldynamics.duct.tiles.DuctUnit",false,loader);
            Class<?> type=Class.forName("cofh.thermaldynamics.duct.tiles.DuctToken",false,loader);
            Class<?> network=Class.forName("cofh.thermaldynamics.multiblock.MultiBlockGrid",false,loader);
            Class<?> members=Class.forName("cofh.thermaldynamics.multiblock.NoComodSet",false,loader);
            Class<?> part=Class.forName("cofh.thermaldynamics.duct.Attachment",false,loader);
            Class<?> covering=Class.forName("cofh.thermaldynamics.duct.attachments.cover.Cover",false,loader);
            fluidUnit=Class.forName("cofh.thermaldynamics.duct.fluid.DuctUnitFluid",false,loader);
            MethodHandles.Lookup lookup=MethodHandles.publicLookup();
            units=lookup.findVirtual(tile,"getDuctUnits",MethodType.methodType(Iterable.class));
            drop=lookup.findVirtual(tile,"getDrop",MethodType.methodType(ItemStack.class));
            attachment=lookup.findVirtual(tile,"getAttachment",MethodType.methodType(part,int.class));
            cover=lookup.findVirtual(tile,"getCover",MethodType.methodType(covering,int.class));
            drops=lookup.findVirtual(part,"getDrops",MethodType.methodType(List.class));
            grid=lookup.findVirtual(unit,"getGrid",MethodType.methodType(network));
            token=lookup.findVirtual(unit,"getToken",MethodType.methodType(type));
            parent=lookup.findGetter(unit,"parent",tile);
            key=lookup.findGetter(type,"key",String.class);
            nodes=lookup.findGetter(network,"nodeSet",members);
            idle=lookup.findGetter(network,"idleSet",members);
            stored=lookup.findGetter(fluidUnit,"fluidForGrid",FluidStack.class);
            connection=lookup.findGetter(fluidUnit,"myConnectionFluid",FluidStack.class);
            setConnection=lookup.findSetter(fluidUnit,"myConnectionFluid",FluidStack.class);
        }
    }
    private static ThermalAccess thermal;
    private static ThermalAccess thermalAccess(TileEntity tile)throws ReflectiveOperationException{
        if(thermal==null)thermal=new ThermalAccess(tile.getClass().getClassLoader());return thermal;
    }
    private static MekanismAccess mek;
    private static MekanismAccess mekanismAccess(TileEntity tile)throws ReflectiveOperationException{
        if(mek==null)mek=new MekanismAccess(tile.getClass().getClassLoader());return mek;
    }

    /** A local extraction face. Native attachments with installed filter entries stay on the parked grid. */
    static final class FluidServo {
        private final TileEntity duct;
        private final int side;
        private final Object attachment;
        private final FluidStack contents,connection;
        private final MethodHandle installed;

        FluidServo(TileEntity duct,int side,Object attachment,NBTTagCompound fluid,MethodHandle installed){
            this.duct=duct;this.side=side;this.attachment=attachment;this.installed=installed;
            contents=FluidStack.loadFluidStackFromNBT(fluid);
            connection=FluidStack.loadFluidStackFromNBT(fluid.getCompoundTag("ConnFluid"));
        }

        private static final int MB_PER_TICK=40;
        private long lastTick=Long.MIN_VALUE;
        private int sent;
        int remaining(){
            long now=duct.getWorld().getTotalWorldTime();
            if(now!=lastTick){lastTick=now;sent=0;}
            return MB_PER_TICK-sent;
        }
        void recordDelivery(int amount){sent+=amount;}

        boolean allows(FluidStack offered){
            if(!VehicleResources.live(duct)||contents!=null&&!contents.isFluidEqual(offered)
                    ||connection!=null&&!connection.isFluidEqual(offered))return false;
            try{
                if(invoke(installed,duct,side)!=attachment)return false;
                Object mode=invoke(servoAccess.control,attachment);
                boolean enabled=(boolean)invoke(servoAccess.ignoresRedstone,mode)
                    ||(boolean)invoke(servoAccess.redstoneState,mode)==(boolean)invoke(servoAccess.actualPower,attachment);
                return enabled&&servoAccess.passes(attachment,offered);
            }catch(ReflectiveOperationException failure){
                throw new IllegalArgumentException("Cannot evaluate the carried Thermal Fluiduct Servo",failure);
            }
        }
    }

    private static final class ServoAccess {
        final Class<?> servo;
        final MethodHandle control,ignoresRedstone,redstoneState,actualPower,filter;

        ServoAccess(ClassLoader loader)throws ReflectiveOperationException {
            servo=Class.forName("cofh.thermaldynamics.duct.attachments.servo.ServoFluid",false,loader);
            Class<?> mode=Class.forName("cofh.api.tileentity.IRedstoneControl$ControlMode",false,loader);
            MethodHandles.Lookup lookup=MethodHandles.publicLookup();
            control=lookup.findVirtual(servo,"getControl",MethodType.methodType(mode));
            ignoresRedstone=lookup.findVirtual(mode,"isDisabled",MethodType.methodType(boolean.class));
            redstoneState=lookup.findVirtual(mode,"getState",MethodType.methodType(boolean.class));
            actualPower=lookup.findVirtual(servo,"getPowerState",MethodType.methodType(boolean.class));
            filter=lookup.findVirtual(servo,"fluidPassesFiltering",MethodType.methodType(boolean.class,FluidStack.class));
        }

        boolean passes(Object attachment,FluidStack offered)throws ReflectiveOperationException {
            try{return (boolean)filter.invoke(attachment,offered);}
            catch(RuntimeException|LinkageError failed){throw new InvocationTargetException(failed);}
            catch(Error failed){throw failed;}
            catch(Throwable failed){throw new InvocationTargetException(failed);}
        }
    }

    private static ServoAccess servoAccess;
    static FluidServo fluidServo(TileEntity tile,VehicleStructure.Cell cell,EnumFacing side){
        if(!type(tile).startsWith("cofh.thermaldynamics.duct.tiles.TileDuctFluid"))return null;
        NBTTagCompound data=cell.tileData();
        byte[] connections=data.getByteArray("Connections");
        int face=side.getIndex();
        if(face<connections.length&&(connections[face]==1||connections[face]==2))return null;
        NBTTagList parts=data.getTagList("Attachments",10);
        for(int i=0;i<parts.tagCount();i++){
            NBTTagCompound part=parts.getCompoundTagAt(i);
            if(part.getInteger("side")!=side.getIndex())continue;
            if(!part.getString("id").equals("thermaldynamics:servo_fluid")||!part.hasKey("Inventory",9)
                    ||!((NBTTagList)part.getTag("Inventory")).hasNoTags())return null;
            try{
                ThermalAccess access=thermalAccess(tile);
                Object live=invoke(access.attachment,tile,side.getIndex());
                if(servoAccess==null)servoAccess=new ServoAccess(tile.getClass().getClassLoader());
                return live!=null&&live.getClass()==servoAccess.servo
                    ?new FluidServo(tile,side.getIndex(),live,data.getCompoundTag("Fluid"),access.attachment):null;
            }catch(ReflectiveOperationException|LinkageError failure){
                VehicleCompatibility.warn(tile.getBlockType(),"carried Thermal Fluiduct Servo",failure);
                return null;
            }
        }
        return null;
    }
    private static Object invoke(MethodHandle method,Object target)throws ReflectiveOperationException{
        try{return method.invoke(target);}catch(RuntimeException|LinkageError failure){throw new InvocationTargetException(failure);}
        catch(Error failure){throw failure;}catch(Throwable failure){throw new InvocationTargetException(failure);}
    }
    private static Object invoke(MethodHandle method,Object target,int value)throws ReflectiveOperationException{
        try{return method.invoke(target,value);}catch(RuntimeException|LinkageError failure){throw new InvocationTargetException(failure);}
        catch(Error failure){throw failure;}catch(Throwable failure){throw new InvocationTargetException(failure);}
    }
    private static void invoke(MethodHandle method,Object target,Object value)throws ReflectiveOperationException{
        try{method.invoke(target,value);}catch(RuntimeException|LinkageError failure){throw new InvocationTargetException(failure);}
        catch(Error failure){throw failure;}catch(Throwable failure){throw new InvocationTargetException(failure);}
    }
    private static Object field(Object target,String name)throws ReflectiveOperationException{return target.getClass().getField(name).get(target);}
    private static Iterable<?> units(ThermalAccess access,TileEntity tile)throws ReflectiveOperationException{return (Iterable<?>)invoke(access.units,tile);}
    private static String token(ThermalAccess access,Object unit)throws ReflectiveOperationException{return (String)invoke(access.key,invoke(access.token,unit));}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalArgumentException(message);}

    /** Run on the physical server before any member is serialized or detached. */
    public static void prepareCapture(World world,Collection<BlockPos> positions){
        if(world instanceof VehicleWorld)return;
        Set<BlockPos> selected=new HashSet<>(positions);Set<Object> inspected=Collections.newSetFromMap(new IdentityHashMap<>());
        try{
            for(BlockPos pos:positions){TileEntity tile=world.getTileEntity(pos);if(!component(tile))continue;
                require(world.isBlockLoaded(pos,false)&&tile.getWorld()==world&&!tile.isInvalid(),"Load the complete transfer network before moving it");
                if(thermal(tile)){ThermalAccess access=thermalAccess(tile);for(Object unit:units(access,tile)){
                    Object grid=invoke(access.grid,unit);if(grid==null||!inspected.add(grid))continue;
                    for(MethodHandle set:new MethodHandle[]{access.nodes,access.idle})for(Object member:(Iterable<?>)invoke(set,grid))requireMember(world,selected,(TileEntity)invoke(access.parent,member));
                }}else if(mekanism(tile)){
                    MekanismAccess access=mekanismAccess(tile);
                    Object transmitter=invoke(access.transmitter,tile);Object grid=invoke(access.network,transmitter);
                    if(grid!=null&&inspected.add(grid)){
                        require(((Set<?>)invoke(access.joining,grid)).isEmpty(),"Wait for the Mekanism network to finish joining");
                        for(Object member:(Iterable<?>)invoke(access.members,grid))requireMember(world,selected,(TileEntity)invoke(access.tile,member));
                    }
                }else for(EnumFacing side:EnumFacing.VALUES){
                    BlockPos neighbor=pos.offset(side);
                    require(world.isBlockLoaded(neighbor,false),"Load the complete Galacticraft network before moving it");
                    TileEntity other=world.getTileEntity(neighbor);
                    if(type(other).equals(type(tile)))requireMember(world,selected,other);
                }
            }
            // Compute every native save share while the complete grid still exists.
            for(BlockPos pos:positions){TileEntity tile=world.getTileEntity(pos);if(mekanism(tile))invoke(mekanismAccess(tile).update,tile);}
        }catch(ReflectiveOperationException|LinkageError failure){throw new IllegalArgumentException("Cannot inspect the installed transfer network",failure);}
    }
    private static void requireMember(World world,Set<BlockPos> selected,TileEntity tile){
        require(tile!=null&&tile.getWorld()==world&&world.isBlockLoaded(tile.getPos(),false)&&world.getTileEntity(tile.getPos())==tile&&selected.contains(tile.getPos()),"Include the complete connected transfer network, or disconnect its boundary before moving it");
    }
    /** Discovery can finish its bounded flood before refreshing native share snapshots. */
    public static List<VehicleStructure.Cell> snapshot(World world,List<VehicleStructure.Cell> cells){
        boolean found=false;List<BlockPos> positions=new ArrayList<>(cells.size());for(VehicleStructure.Cell cell:cells){positions.add(cell.pos);found|=component(world.getTileEntity(cell.pos));}
        if(!found||world instanceof VehicleWorld)return cells;prepareCapture(world,positions);
        List<VehicleStructure.Cell> result=new ArrayList<>(cells.size());for(VehicleStructure.Cell cell:cells){TileEntity tile=world.getTileEntity(cell.pos);result.add(component(tile)?new VehicleStructure.Cell(cell.pos,cell.state,write(tile)):cell);}return result;
    }
    /** Preserve decoded native buffer ownership rather than its unsaved network cache. */
    public static NBTTagCompound write(TileEntity tile){
        if(!component(tile))return tile.writeToNBT(new NBTTagCompound());
        try{
            if(mekanism(tile)){
                MekanismAccess access=mekanismAccess(tile);
                Object transmitter=invoke(access.transmitter,tile);
                if(!(Boolean)invoke(access.hasNetwork,transmitter)){
                    String name=tile.getClass().getName();
                    if(name.endsWith("UniversalCable"))tile.getClass().getField("lastWrite").setDouble(tile,((Number)field(field(tile,"buffer"),"amount")).doubleValue());
                    else if(name.endsWith("MechanicalPipe"))tile.getClass().getField("lastWrite").set(tile,call(field(tile,"buffer"),"getFluid"));
                    else if(name.endsWith("PressurizedTube"))tile.getClass().getField("lastWrite").set(tile,call(field(tile,"buffer"),"getGas"));
                }
                return tile.writeToNBT(new NBTTagCompound());
            }
            if(!thermal(tile))return tile.writeToNBT(new NBTTagCompound());
            ThermalAccess access=thermalAccess(tile);
            Map<String,NBTTagCompound> fluids=new HashMap<>();Map<Object,Object> connections=new IdentityHashMap<>();
            for(Object unit:units(access,tile))if(invoke(access.grid,unit)==null&&access.fluidUnit.isInstance(unit)&&token(access,unit).equals("Fluid")){
                FluidStack stored=(FluidStack)invoke(access.stored,unit),connection=(FluidStack)invoke(access.connection,unit);
                NBTTagCompound data=new NBTTagCompound();if(stored!=null)stored.writeToNBT(data);
                if(connection!=null)data.setTag("ConnFluid",connection.writeToNBT(new NBTTagCompound()));fluids.put(token(access,unit),data);connections.put(unit,connection);
            }
            NBTTagCompound result;
            try{result=tile.writeToNBT(new NBTTagCompound());}finally{for(Map.Entry<Object,Object> entry:connections.entrySet())invoke(access.setConnection,entry.getKey(),entry.getValue());}
            // A joined Fluxduct node writes an explicit zero share. The same empty
            // buffer writes no share after loading without a native grid.
            NBTTagCompound energy=result.getCompoundTag("Energy");
            if(energy.hasKey("Energy",3)&&energy.getInteger("Energy")==0)energy.removeTag("Energy");
            for(Map.Entry<String,NBTTagCompound> entry:fluids.entrySet()){NBTTagCompound data=result.getCompoundTag(entry.getKey());data.merge(entry.getValue());if(!data.hasNoTags())result.setTag(entry.getKey(),data);}
            return result;
        }catch(ReflectiveOperationException|LinkageError failure){throw new IllegalArgumentException("Cannot preserve the installed transfer buffer",failure);}
    }
    public static void validateIdle(NBTTagCompound data){
        require(!data.hasKey("stacks",9)||data.getTagList("stacks",10).tagCount()==0,"Wait for traveling Mekanism items to arrive before moving this network");
        for(String key:data.getKeySet())if(data.hasKey(key,10)){
            NBTTagCompound unit=data.getCompoundTag(key);
            require(!unit.hasKey("TravellingItems",9)||unit.getTagList("TravellingItems",10).tagCount()==0,"Wait for traveling Thermal Dynamics items to arrive before moving this network");
            for(int i=0;i<6;i++)require(!unit.hasKey("crossover"+i),"Disconnect long-range transport crossovers before moving this network");
        }
    }
    public static void rotate(NBTTagCompound data,int[] basis){
        validateIdle(data);
        NBTTagCompound original=data.copy();
        for(EnumFacing side:EnumFacing.values()){
            int mapped=side(side,basis).getIndex();String key="connection"+side.getIndex();if(original.hasKey(key,3))data.setInteger("connection"+mapped,original.getInteger(key));
        }
        if(original.hasKey("modes",11)){int[] before=original.getIntArray("modes");require(before.length==6,"Invalid diversion transporter modes");int[] after=new int[6];for(EnumFacing side:EnumFacing.values())after[side(side,basis).getIndex()]=before[side.getIndex()];data.setIntArray("modes",after);}
        if(original.hasKey("Connections",7)){byte[] before=original.getByteArray("Connections");require(before.length==6,"Invalid Thermal connection bank");byte[] after=new byte[6];for(EnumFacing side:EnumFacing.values())after[side(side,basis).getIndex()]=before[side.getIndex()];data.setByteArray("Connections",after);}
        for(String key:new String[]{"Attachments","Covers"})if(data.hasKey(key,9)){
            NBTTagList before=data.getTagList(key,10);List<NBTTagCompound> rows=new ArrayList<>();for(int i=0;i<before.tagCount();i++){NBTTagCompound row=before.getCompoundTagAt(i).copy();int at=row.getInteger("side");require(at>=0&&at<6,"Invalid Thermal attachment side");row.setInteger("side",side(EnumFacing.getFront(at),basis).getIndex());rows.add(row);}
            rows.sort(Comparator.comparingInt(row->row.getInteger("side")));NBTTagList after=new NBTTagList();for(NBTTagCompound row:rows)after.appendTag(row);data.setTag(key,after);
        }
    }
    static void rotate(NBTTagCompound data,net.minecraft.util.Rotation rotation){
        EnumFacing east=rotation.rotate(EnumFacing.EAST),south=rotation.rotate(EnumFacing.SOUTH);
        rotate(data,new int[]{east.getFrontOffsetX(),0,south.getFrontOffsetX(),0,1,0,east.getFrontOffsetZ(),0,south.getFrontOffsetZ()});
    }

    /** One independent RF or fluid lane. Blocked/attached faces cannot bypass native policy. */
    static final class Lane {
        final String family;
        final int incoming,outgoing,links;
        Lane(String family,int incoming,int outgoing,int links){this.family=family;this.incoming=incoming;this.outgoing=outgoing;this.links=links;}
        boolean accepts(EnumFacing side){return (incoming&(1<<side.getIndex()))!=0;}
        boolean emits(EnumFacing side){return (outgoing&(1<<side.getIndex()))!=0;}
        boolean connects(Lane other,EnumFacing side){return other!=null&&family.equals(other.family)&&(links&(1<<side.getIndex()))!=0&&(other.links&(1<<side.getOpposite().getIndex()))!=0;}
    }
    static Lane lane(TileEntity tile,VehicleStructure.Cell cell,boolean energy){
        if(!onboard(tile))return null;
        String name=type(tile);NBTTagCompound data=cell.tileData();int incoming=63,outgoing=63,links=63;
        if(galacticraft(tile)){
            if(energy!=name.endsWith("AluminumWire"))return null;
            String color="";
            if(!energy)for(net.minecraft.block.properties.IProperty<?> property:cell.state.getPropertyKeys())if(property.getName().equals("color"))color=cell.state.getValue(property).toString();
            if(!energy&&cell.state.getBlock().getRegistryName().getResourcePath().equals("fluid_pipe_pull"))outgoing=0;
            return new Lane("galacticraft"+color,incoming,outgoing,links);
        }
        if(mekanism(tile)){
            if(energy!=name.endsWith("UniversalCable"))return null;
            for(EnumFacing side:EnumFacing.VALUES){
                int bit=1<<side.getIndex(),mode=data.getInteger("connection"+side.getIndex());
                if(mode==1||mode==3)incoming&=~bit;
                if(mode==2||mode==3)outgoing&=~bit;
                if(mode==3)links&=~bit;
            }
            return new Lane("mekanism",incoming,outgoing,links);
        }
        boolean omni=name.contains("TileDuctOmni")||name.contains("TileDuctFluid$Energy");
        if(!omni&&energy!=name.contains("TileDuctEnergy"))return null;
        byte[] connections=data.getByteArray("Connections");
        for(int i=0;i<connections.length&&i<6;i++)if(connections[i]==1||connections[i]==2&&!energy)links&=~(1<<i);
        int attached=0;NBTTagList attachments=data.getTagList("Attachments",10);
        for(int i=0;i<attachments.tagCount();i++){int side=attachments.getCompoundTagAt(i).getInteger("side");if(side>=0&&side<6)attached|=1<<side;}
        links&=~attached;
        return new Lane("thermal",links,links,links);
    }
    private static EnumFacing side(EnumFacing side,int[] b){int x=side.getFrontOffsetX(),y=side.getFrontOffsetY(),z=side.getFrontOffsetZ();return EnumFacing.getFacingFromVector(b[0]*x+b[1]*y+b[2]*z,b[3]*x+b[4]*y+b[5]*z,b[6]*x+b[7]*y+b[8]*z);}
    private TransferNetworkCompat(){}
}
