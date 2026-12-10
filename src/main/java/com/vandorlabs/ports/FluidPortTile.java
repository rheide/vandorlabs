package com.vandorlabs.ports;

import com.vandorlabs.tiles.TileEntityConstructorPart;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.*;

/** One bounded fluid buffer; rejected output stays owned here. */
public final class FluidPortTile extends ResourcePortTile {
    public static final int CAPACITY=1000;
    private static final int LEGACY_CAPACITY=64000;
    private boolean transferring;
    // Describes an offer for fair output allocation; only fluid is owned or serialized.
    private FluidStack offer,allocationFluid;
    // Bulk pulls from effectively unlimited handlers must also leave time for other tiles.
    private static final long BULK_PULL_WORK_NANOS=1_000_000L;
    private FluidStack fluid;
    private final IFluidHandler[] faces=new IFluidHandler[6];
    public FluidPortTile(){for(int i=0;i<6;i++)faces[i]=new Face(i);}
    public FluidStack stored(){return fluid==null?null:fluid.copy();}
    public int returnCarriedFluid(FluidStack resource,int beforeDrain){
        if(!accepts(resource)||!com.vandorlabs.vehicle.VehicleResources.live(this))return 0;
        // This path only returns a refused portion of a committed onboard drain.
        int count=Math.min(resource.amount,Math.max(0,Math.max(CAPACITY,beforeDrain)-bufferedAmount()));
        if(count>0){add(resource,count);markDirty();}
        return count;
    }
    public int bufferedAmount(){return fluid==null?0:fluid.amount;}
    private int room(){return Math.max(0,CAPACITY-bufferedAmount());}
    @Override protected int storedUnits(){return offer==null?bufferedAmount():offer.amount;}
    @Override protected int simulateOutputCapacity(int side,int maximum){FluidStack sample=offer==null?fluid:offer;
        if(sample==null||maximum<=0)return 0;
        Object raw=neighbor(side);
        return raw instanceof IFluidHandler?Math.min(maximum,Math.max(0,((IFluidHandler)raw).fill(portion(sample,maximum),false))):0;}
    private boolean accepts(FluidStack stack){return stack!=null&&stack.amount>0&&(fluid==null||fluid.isFluidEqual(stack));}
    private void add(FluidStack stack,int amount){if(fluid==null){fluid=stack.copy();fluid.amount=amount;}else fluid.amount+=amount;}
    private void remove(int amount){fluid.amount-=amount;if(fluid.amount==0)fluid=null;}
    private static FluidStack portion(FluidStack fluid,int amount){FluidStack part=fluid.copy();part.amount=amount;return part;}
    @Override protected Object findHandler(TileEntity tile,EnumFacing side){return world instanceof com.vandorlabs.vehicle.VehicleWorld?com.vandorlabs.vehicle.VehicleResources.endpoint(tile,side,CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY):tile.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,side);}
    @Override protected boolean compatible(Object handler,boolean receiving){
        if(!(handler instanceof IFluidHandler))return false;IFluidTankProperties[] properties=((IFluidHandler)handler).getTankProperties();if(properties==null)return false;
        for(IFluidTankProperties tank:properties)if(tank!=null&&(receiving?tank.canFill():tank.canDrain()))return true;return false;
    }
    /** A port feeding a single Maxwell inlet draws the outstanding engine demand from its source. */
    private int pullAmount(FluidStack offer,int request){
        int outlet=-1;
        for(int side=0;side<6;side++)if(output(side)){
            if(outlet>=0)return request;
            outlet=side;
        }
        if(outlet<0)return request;
        Object sink=neighbor(outlet);
        if(!(sink instanceof IFluidHandler))return request;
        EnumFacing face=EnumFacing.getFront(outlet);
        TileEntity target=world.getTileEntity(pos.offset(face));
        if(!(target instanceof TileEntityConstructorPart)
                ||!((TileEntityConstructorPart)target).isMaxwellInlet(face.getOpposite()))return request;
        int offered=boundedOutput(bufferedAmount()+request);
        int demand=((IFluidHandler)sink).fill(portion(offer,offered),false);
        return Math.min(request,Math.max(0,demand-bufferedAmount()));
    }
    private void offerForOutput(FluidStack stack){
        boolean different=allocationFluid==null||!allocationFluid.isFluidEqual(stack);
        if(different)allocationFluid=portion(stack,1);
        offer=stack;
        offerOutputSupply(stack.amount,different);
    }
    private int send(FluidStack stack,boolean commit){
        int maximum=boundedOutput(stack.amount);
        if(maximum<=0)return 0;
        offerForOutput(stack);
        try{
            for(int side=0;side<6;side++)
                capacities[side]=output(side)?simulateOutputCapacity(side,maximum):0;
            allocate(stack.amount);
            int total=0;
            for(int side=0;side<6;side++)if(grants[side]>0){
                int count=(int)grants[side];
                if(commit){
                    Object target=neighbor(side);
                    if(!(target instanceof IFluidHandler))continue;
                    count=Math.max(0,Math.min(count,((IFluidHandler)target).fill(portion(stack,count),true)));
                    transferred(side,count,true);
                }
                total+=count;
            }
            return total;
        }finally{offer=null;}
    }
    private int flushStored(){
        if(fluid==null)return 0;
        int sent=send(fluid,true);
        if(sent>0)remove(sent);
        return sent;
    }
    @Override protected void transferTick(){
        if(transferring)return;
        transferring=true;
        try{
            flushStored();
            if(!settings().pullInputs || room()==0)return;
            for(int side=0;side<6 && room()>0;side++)if(input(side)){
                Object raw=neighbor(side);
                if(raw instanceof IFluidHandler)pull(side,(IFluidHandler)raw);
            }
        }finally{transferring=false;}
    }
    private void pull(int side,IFluidHandler source){
        int maximum=(int)Math.min(Integer.MAX_VALUE,(long)boundedOutput(Integer.MAX_VALUE)+room());
        FluidStack sample=fluid==null?source.drain(maximum,false):source.drain(portion(fluid,maximum),false);
        if(!accepts(sample))return;
        int remaining=Math.min(maximum,sample.amount);
        // Limit the ask to what the connected outputs advertise plus the free buffer.
        if(remaining>room())remaining=room()+send(portion(sample,remaining-room()),false);
        long started=remaining>64*CAPACITY?System.nanoTime():0;
        int batches=0;
        while(remaining>0 && room()>0){
            int request=pullAmount(sample,Math.min(remaining,room()));
            if(request<=0)return;
            FluidStack actual=source.drain(portion(sample,request),true);
            if(actual==null||actual.amount<=0)return;
            if(!actual.isFluidEqual(sample)||actual.amount>request){source.fill(actual,true);return;}
            add(actual,actual.amount);
            transferred(side,actual.amount,false);
            remaining-=actual.amount;
            // Refused output stays in the one-bucket buffer. Never extract on credit.
            if(flushStored()==0 || actual.amount<request)return;
            if(started!=0 && ++batches%64==0 && System.nanoTime()-started>=BULK_PULL_WORK_NANOS)return;
        }
    }

    @Override protected void writeContents(NBTTagCompound tag){if(fluid!=null)tag.setTag("PortFluid",fluid.writeToNBT(new NBTTagCompound()));}
    @Override protected void readContents(NBTTagCompound tag){
        if(tag.hasKey("PortEnergy")||tag.hasKey("Items"))throw new IllegalArgumentException("Mixed fluid port resource owners");
        fluid=null;if(!tag.hasKey("PortFluid"))return;
        if(!tag.hasKey("PortFluid",10))throw new IllegalArgumentException("Invalid saved fluid port contents");
        NBTTagCompound raw=tag.getCompoundTag("PortFluid");FluidStack decoded=FluidStack.loadFluidStackFromNBT(raw);
        if(decoded==null||decoded.amount<=0||decoded.amount>LEGACY_CAPACITY||!decoded.writeToNBT(new NBTTagCompound()).equals(raw))throw new IllegalArgumentException("Unknown saved fluid port contents");
        fluid=decoded;
    }
    @Override public boolean hasCapability(Capability<?> cap,EnumFacing side){return cap==CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY?!inert()&&side!=null&&settings().face(side.getIndex())!=ResourcePortSettings.Face.DISABLED:super.hasCapability(cap,side);}
    @Override public <T>T getCapability(Capability<T> cap,EnumFacing side){if(cap==CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY)return hasCapability(cap,side)?CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(faces[side.getIndex()]):null;return super.getCapability(cap,side);}
    private final class Face implements IFluidHandler {
        final int side;private final IFluidTankProperties[] properties;
        Face(int side){this.side=side;properties=new IFluidTankProperties[]{new IFluidTankProperties(){
            public FluidStack getContents(){return stored();}public int getCapacity(){return CAPACITY;}public boolean canFill(){return input(side);}public boolean canDrain(){return output(side);}
            public boolean canFillFluidType(FluidStack resource){return input(side)&&accepts(resource);}public boolean canDrainFluidType(FluidStack resource){return output(side)&&fluid!=null&&resource!=null&&fluid.isFluidEqual(resource);}
        }};}
        @Override public IFluidTankProperties[] getTankProperties(){return properties.clone();}
        @Override public int fill(FluidStack resource,boolean commit){
            if(transferring||!input(side)||!transferAllowed()||!accepts(resource)||bufferedAmount()>CAPACITY)return 0;
            transferring=true;
            try{
                int buffered=Math.min(resource.amount,room());
                int excess=resource.amount-buffered;
                int sent=excess==0?0:send(portion(resource,excess),commit);
                if(commit){
                    if(buffered>0)add(resource,buffered);
                    transferred(side,buffered+sent,false);
                }
                return buffered+sent;
            }finally{transferring=false;}
        }
        @Override public FluidStack drain(FluidStack resource,boolean commit){
            if(resource==null || fluid!=null&&!fluid.isFluidEqual(resource))return null;
            return extract(resource,resource.amount,commit);
        }
        @Override public FluidStack drain(int max,boolean commit){return extract(fluid,max,commit);}
        private FluidStack extract(FluidStack requested,int maximum,boolean commit){
            if(transferring||maximum<=0||!output(side)||!transferAllowed())return null;
            transferring=true;
            try{
                int limit=boundedOutput(maximum);
                FluidStack sample=fluid==null?requested:fluid;
                int stored=Math.min(bufferedAmount(),limit);
                FluidStack supply=collectInputs(sample,limit-stored,false);
                if(sample==null)sample=supply;
                int available=stored+(supply==null?0:supply.amount);
                if(sample==null||available==0)return null;
                offerForOutput(portion(sample,Math.max(bufferedAmount(),available)));
                int grant=boundedOutput(side,available);
                if(!commit)return grant==0?null:portion(sample,grant);
                int total=Math.min(stored,grant);
                if(total>0)remove(total);
                FluidStack drawn=collectInputs(sample,grant-total,true);
                if(drawn!=null)total+=drawn.amount;
                transferred(side,total,true);
                return total==0?null:portion(sample,total);
            }finally{offer=null;transferring=false;}
        }
        private FluidStack collectInputs(FluidStack sample,int limit,boolean commit){
            if(!settings().pullInputs||limit<=0)return null;
            int total=0;
            for(int i=0;i<6 && total<limit;i++)if(input(i)){
                Object raw=neighbor(i);
                if(!(raw instanceof IFluidHandler))continue;
                FluidStack found=drainFrom((IFluidHandler)raw,sample,limit-total,commit);
                if(found!=null){
                    sample=found;
                    total+=found.amount;
                    if(commit)transferred(i,found.amount,false);
                }
            }
            return total==0?null:portion(sample,total);
        }
        private FluidStack drainFrom(IFluidHandler source,FluidStack sample,int limit,boolean commit){
            FluidStack taken=sample==null?source.drain(limit,commit):source.drain(portion(sample,limit),commit);
            if(taken==null||taken.amount<=0)return null;
            if(taken.amount>limit||sample!=null&&!taken.isFluidEqual(sample)){
                if(commit)source.fill(taken,true);
                return null;
            }
            return taken;
        }
    }
}
