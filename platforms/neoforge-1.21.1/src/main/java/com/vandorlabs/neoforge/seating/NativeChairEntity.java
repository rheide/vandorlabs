package com.vandorlabs.neoforge.seating;
import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.persistence.*;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import java.util.List;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.*;
/** One lower-cell owner for seating, cockpit controls and their stationary power. */
public final class NativeChairEntity extends BlockEntity {
    public static final String ITEM_SETTINGS="ChairSettings";public static final ModelProperty<View> VIEW=new ModelProperty<>();
    public static final ModelProperty<Integer> CASING = new ModelProperty<>();
    public record View(NativeSeatKind kind,int style,int height,int angle,boolean join,int pilotHeight,int part,int arms,int left,int right,boolean singleThrottle){
        public View(NativeSeatKind kind,int style,int height,int angle,boolean join,int pilotHeight,int part,int arms,int left,int right){this(kind,style,height,angle,join,pilotHeight,part,arms,left,right,false);}
        public View(NativeSeatKind kind,int style,int height,int angle,boolean join,int pilotHeight,int part,int arms){this(kind,style,height,angle,join,pilotHeight,part,arms,0,0);}
    }
    private final NativeChairArmrest left,right;
    private int throttleCount=2;
    private int notifiedCockpitOutput;
    private NativeCockpitOptions cockpitOptions = NativeCockpitOptions.DEFAULT;
    private NativeCockpitPilot cockpitPilot = NativeCockpitPilot.DEFAULT;
    public NativeCockpitPilot cockpitPilot() { return cockpitPilot; }

    void configureCockpitPilot(NativeCockpitPilot next) {
        if (next.equals(cockpitPilot)) return;
        cockpitPilot = next;
        cockpitPilot.write(retained);
        armrestsChanged();
    }
    public NativeCockpitOptions cockpitOptions() { return cockpitOptions; }

    void configureCockpitOptions(NativeCockpitOptions next) {
        if (cockpitOptions.equals(next)) return;
        var old = cockpitOptions;
        if (level instanceof ServerLevel server && (old.range()!=next.range()||!old.defaults().equals(next.defaults()))) {
            NativeRedstoneChannels.batch(server,()->{
                unregisterArmrests();
                cockpitOptions=next;
                left.transmissionChanged();
                right.transmissionChanged();
                cockpitTouch.transmissionChanged();
                registerArmrests();
            });
        } else cockpitOptions = next;
        if (old.casing() != next.casing()) changed();
        else armrestsChanged();
        reconcileCockpitOutput();
    }

    ChannelList controlTargets(ChannelList selected){
        return usesArmrests()&&selected.isEmpty()?cockpitOptions.defaults():selected;
    }

    public int cockpitLocalOutput(){
        if(cockpitTouch==null||!cockpitOptions.local()||inert||heldForTransfer()||level==null)return 0;
        int rows=cockpitTouch.localOutput(level.getGameTime());
        return Math.max(rows,Math.max(left.level(),throttleCount==2?right.level():0));
    }

    void reconcileCockpitOutput(){
        if(!usesArmrests()||!(level instanceof ServerLevel))return;
        int output=cockpitLocalOutput();
        if(output==notifiedCockpitOutput)return;
        notifiedCockpitOutput=output;
        var block=getBlockState().getBlock();
        for(var face:Direction.values()){
            var neighbor=worldPosition.relative(face);
            if(!level.hasChunkAt(neighbor))continue;
            level.neighborChanged(neighbor,block,worldPosition);
            if(level.getBlockState(neighbor).isRedstoneConductor(level,neighbor))for(var side:Direction.values()){
                var target=neighbor.relative(side);
                if(level.hasChunkAt(target))level.neighborChanged(target,block,neighbor);
            }
        }
    }

    public static final int COCKPIT_THROTTLES=0,COCKPIT_OPERATE=2,COCKPIT_LIFT=6,COCKPIT_SLIDE=7,COCKPIT_SPLIT=8,
        COCKPIT_PARK=12,CHAIR_HEIGHT=16;
    public boolean cockpitButton(net.minecraft.server.level.ServerPlayer player, int id) {
        if (!usesArmrests() || inert || heldForTransfer()
                || !NativeConfigurationAccess.canEditDialog(player,this)) return false;
        if(kind()==NativeSeatKind.ADVANCED&&id>=CHAIR_HEIGHT&&id<CHAIR_HEIGHT+4)
            return configure(player,settings.style,id-CHAIR_HEIGHT,settings.angle,settings.join);
        if (id >= COCKPIT_THROTTLES && id < COCKPIT_THROTTLES + 2) return setThrottleCount(id + 1);
        if (id == COCKPIT_LIFT) return pressLift(player);
        if (id == COCKPIT_SLIDE) return pressSeat(player);
        if (id >= COCKPIT_PARK && id <= COCKPIT_PARK + 2)
            return com.vandorlabs.neoforge.vehicle.NativeVehicleTransfer.cockpitMode(player,this,id - COCKPIT_PARK,false);
        if (id >= COCKPIT_SPLIT + 1 && id <= COCKPIT_SPLIT + 3) return cockpitTouch.toggleSplit(id - COCKPIT_SPLIT);
        if (id < COCKPIT_OPERATE || id >= COCKPIT_OPERATE + 4) return false;
        int step = id - COCKPIT_OPERATE;
        var arm = (step & 1) == 0 ? left : right;
        if (!arm.isChannelMemberActive()) return false;
        arm.cycle(step < 2 ? 1 : -1);
        return true;
    }
    private static final String CONTROLS="CockpitControls";
    NativeChairArmrest armrest(int index){return index==NativeChairArmrest.LEFT?left:index==NativeChairArmrest.RIGHT?right:null;}
    public int armrestLevel(int index){return armrest(index).level();}
    public int throttleCount(){return throttleCount;}
    public int throttleStep(int index){return armrest(index==0?NativeChairArmrest.LEFT:NativeChairArmrest.RIGHT).step();}
    boolean armrestEnabled(NativeChairArmrest arm){return kind()==NativeSeatKind.ADVANCED||kind()==NativeSeatKind.COCKPIT&&(arm==left||throttleCount==2);}
    boolean usesArmrests(){return kind()==NativeSeatKind.ADVANCED||kind()==NativeSeatKind.COCKPIT;}
    boolean setThrottleCount(int count){
        if(kind()!=NativeSeatKind.COCKPIT||!(level instanceof ServerLevel server)||count<1||count>2)return false;
        if(count!=throttleCount){
            com.vandorlabs.neoforge.redstone.NativeRedstoneChannels.batch(server,()->{
                com.vandorlabs.neoforge.redstone.NativeRedstoneChannels.unregister(right);
                throttleCount=count;
                if(count==2)com.vandorlabs.neoforge.redstone.NativeRedstoneChannels.channelsChanged(right);
            });
            armrestsChanged();
        }
        return true;
    }
    public int armrestMin(int index){return armrest(index).min();}
    public int armrestMax(int index){return armrest(index).max();}
    public int armrestKind(int index){return armrest(index).kind();}
    boolean hasArmrestPulse(){return left.pendingPulse()||right.pendingPulse();}
    boolean tickArmrestPulses(long now){
        if(heldForTransfer())return hasArmrestPulse();
        left.expirePulse(now);right.expirePulse(now);
        return hasArmrestPulse();
    }
    public ChannelList armrestChannels(int index){return armrest(index).selectedChannels();}
    void armrestsChanged(){
        setChanged();publish();
        if(level!=null)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
        reconcileCockpitOutput();
    }
    boolean heldForTransfer(){
        return level instanceof ServerLevel server
                &&(com.vandorlabs.neoforge.vehicle.NativeVehicleTransfer.holdsScreenChannels(server,worldPosition)
                    || com.vandorlabs.neoforge.copier.NativeCopyService.holdsScreenChannels(server,worldPosition));
    }
    public void resumeVehicleChannels(){
        stopTouch();
        registerTouch();
        registerArmrests();
    }
    void registerArmrests(){
        if(!usesArmrests()||NativeSeatBlock.proxy(getBlockState())||inert||heldForTransfer())return;
        com.vandorlabs.neoforge.redstone.NativeRedstoneChannels.queueRegistration(left);
        if(armrestEnabled(right))com.vandorlabs.neoforge.redstone.NativeRedstoneChannels.queueRegistration(right);
        NativeSeatUpdates.trackArmrests(this);
    }
    private void unregisterArmrests(){
        if(!usesArmrests()||NativeSeatBlock.proxy(getBlockState()))return;
        com.vandorlabs.neoforge.redstone.NativeRedstoneChannels.unregister(left);
        com.vandorlabs.neoforge.redstone.NativeRedstoneChannels.unregister(right);
    }
    @Override public void setRemoved(){stopTouch();unregisterArmrests();super.setRemoved();}
    @Override public void onChunkUnloaded(){stopTouch();unregisterArmrests();super.onChunkUnloaded();}
    private boolean readArmrests(CompoundTag tag){
        if(!usesArmrests()||NativeSeatBlock.proxy(getBlockState()))return true;
        if(kind()==NativeSeatKind.COCKPIT){
            if(tag.contains("CockpitThrottles")&&(!tag.contains("CockpitThrottles",Tag.TAG_INT)
                ||tag.getInt("CockpitThrottles")<1||tag.getInt("CockpitThrottles")>2))return false;
            throttleCount=tag.contains("CockpitThrottles")?tag.getInt("CockpitThrottles"):2;
        }
        if(tag.contains(CONTROLS)&&!tag.contains(CONTROLS,Tag.TAG_LIST))return false;
        var rows=tag.getList(CONTROLS,Tag.TAG_COMPOUND);
        return left.read(armrestTag(rows,left.id))&&right.read(armrestTag(rows,right.id));
    }
    private static CompoundTag armrestTag(ListTag rows,String id){
        for(int i=0;i<rows.size();i++)if(rows.getCompound(i).getString("Id").equals(id))return rows.getCompound(i);
        return new CompoundTag();
    }
    private void writeArmrests(CompoundTag target){
        if(!usesArmrests()||NativeSeatBlock.proxy(getBlockState()))return;
        var rows=target.getList(CONTROLS,Tag.TAG_COMPOUND).copy();
        if(kind()==NativeSeatKind.COCKPIT)target.putInt("CockpitThrottles",throttleCount);
        if(rows.isEmpty()&&kind()==NativeSeatKind.ADVANCED){
            for(int index=0;index<3;index++){
                var untouched=new CompoundTag();
                untouched.putString("Id","touch_right_single/"+index);
                rows.add(untouched);
            }
        }
        writeArmrest(rows,left);writeArmrest(rows,right);
        target.put(CONTROLS,rows);
    }
    private static void writeArmrest(ListTag rows,NativeChairArmrest arm){
        for(int i=0;i<rows.size();i++)if(rows.getCompound(i).getString("Id").equals(arm.id)){
            rows.set(i,arm.write(rows.getCompound(i)));return;
        }
        rows.add(arm.write(new CompoundTag()));
    }
    private static java.util.function.DoubleSupplier liftClock=()->0;
    public static void bindLiftClientClock(java.util.function.DoubleSupplier clock){liftClock=clock;}
    private final NativeCockpitTouch cockpitTouch;
    public NativeCockpitTouch cockpitTouch(){return cockpitTouch;}
    private boolean readTouch(CompoundTag tag,boolean client){return cockpitTouch==null||cockpitTouch.read(tag,client);}
    private void writeTouch(CompoundTag tag,boolean item){if(cockpitTouch!=null)cockpitTouch.write(tag,item);}
    void registerTouch(){if(cockpitTouch!=null&&!inert)cockpitTouch.finishLoading();}
    private void stopTouch(){if(cockpitTouch!=null)cockpitTouch.stop();}
    private NativeCockpitLift lift=NativeCockpitLift.DEPLOYED;
    private double liftElapsed=NativeCockpitLift.DURATION;
    private boolean receivedLift;
    private double liftReceivedAt;
    public NativeCockpitLift lift(){return lift;}
    public double liftElapsed(){return liftElapsed;}
    public double liftReceivedAt(){return liftReceivedAt;}
    double liftPosition(){return level==null?0:lift.at(level.getGameTime());}

    boolean pressLift(Player player){
        if(!(level instanceof ServerLevel server)||!server.getServer().isSameThread()||inert||isRemoved()||kind()!=NativeSeatKind.COCKPIT
            ||level.getBlockEntity(worldPosition)!=this||lift.revision()==Long.MAX_VALUE
            ||!((NativeSeatBlock)getBlockState().getBlock()).complete(server,worldPosition))return false;
        var facing=getBlockState().getValue(NativeSeatBlock.FACING);
        if(!NativeCockpitGeometry.clearLift(server,worldPosition,facing,liftPosition(),!lift.retracted())){
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("block.vandorlabs.cockpit.screen_lift_blocked"),true);
            return false;
        }
        lift=lift.toggle(server.getGameTime());
        setChanged();
        server.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
        return true;
    }

    private boolean readLift(CompoundTag tag,boolean update){
        if(kind()!=NativeSeatKind.COCKPIT||NativeSeatBlock.proxy(getBlockState()))return true;
        try{
            var next=NativeCockpitLift.read(tag);
            if(update){
                if(receivedLift&&next.revision()<=lift.revision())return true;
                double elapsed=tag.getDouble("NativeScreenLiftElapsed");
                if(!Double.isFinite(elapsed)||elapsed<0||elapsed>NativeCockpitLift.DURATION)return false;
                liftElapsed=elapsed;
                liftReceivedAt=liftClock.getAsDouble();
                receivedLift=true;
            }
            lift=next;
            return true;
        }catch(IllegalArgumentException malformed){return false;}
    }
    private void writeLift(CompoundTag tag,boolean item){
        if(kind()!=NativeSeatKind.COCKPIT||NativeSeatBlock.proxy(getBlockState()))return;
        if(item)new NativeCockpitLift(lift.retracted(),lift.retracted()?1:0,0,0).write(tag);
        else lift.write(tag);
    }

    private static final String SLIDE_ELAPSED="NativeSeatSlideElapsed";
    private NativeCockpitLift slide=NativeCockpitLift.DEPLOYED;
    private boolean receivedSlide,detachedVisual;
    private double slideFrom,slideStarted,slidePressedAt=Double.NEGATIVE_INFINITY;

    NativeCockpitLift slideTimeline(){return slide;}

    public void prepareDetachedVisual(CompoundTag projection){
        detachedVisual=true;
        if(!readTouch(projection,true))inert=true;
    }

    public double seatPosition(){
        if(level==null)return 0;
        if(detachedVisual)return slide.retracted()?1:0;
        if(!level.isClientSide)return slide.at(level.getGameTime());
        return NativeCockpitLift.interpolate(slideFrom,slide.retracted(),(liftClock.getAsDouble()-slideStarted)/NativeCockpitLift.DURATION);
    }

    public double seatButtonDrop(){
        return .028125*Math.max(0,Math.min(1,(slidePressedAt+8-liftClock.getAsDouble())/4));
    }

    boolean seatNeedsRear(){
        return slide.retracted()||level!=null&&slide.at(level.getGameTime())>1e-8;
    }

    boolean seatReturning(){return !slide.retracted()&&level!=null&&slide.moving(level.getGameTime());}

    boolean pressSeat(Player player){
        if(!(level instanceof ServerLevel server)||!server.getServer().isSameThread()
                ||inert||isRemoved()||kind()!=NativeSeatKind.COCKPIT
                ||level.getBlockEntity(worldPosition)!=this||slide.revision()==Long.MAX_VALUE
                ||!((NativeSeatBlock)getBlockState().getBlock()).complete(server,worldPosition))return false;
        var facing=getBlockState().getValue(NativeSeatBlock.FACING);
        if(!NativeCockpitGeometry.clearSeat(server,worldPosition,facing,seatPosition(),!slide.retracted())
                ||!NativeCockpitRear.claim(this,server,player)){
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("block.vandorlabs.cockpit.seat_slide_blocked"),true);
            return false;
        }
        slide=slide.toggle(server.getGameTime());
        NativeSeatUpdates.trackSlide(this);
        setChanged();
        server.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
        return true;
    }

    private boolean readSlide(CompoundTag tag,boolean update){
        if(kind()!=NativeSeatKind.COCKPIT||NativeSeatBlock.proxy(getBlockState()))return true;
        try{
            var next=NativeCockpitLift.read(tag,NativeCockpitLift.SEAT_KEY);
            if(update){
                if(receivedSlide&&next.revision()<=slide.revision())return true;
                double elapsed=tag.getDouble(SLIDE_ELAPSED);
                if(!Double.isFinite(elapsed)||elapsed<0||elapsed>NativeCockpitLift.DURATION)return false;
                double now=liftClock.getAsDouble();
                slideFrom=receivedSlide?seatPosition():next.from();
                slideStarted=receivedSlide?now:now-elapsed;
                if(receivedSlide)slidePressedAt=now;
                receivedSlide=true;
            }
            slide=next;
            return true;
        }catch(IllegalArgumentException malformed){return false;}
    }

    private void writeSlide(CompoundTag tag,boolean item){
        if(kind()!=NativeSeatKind.COCKPIT||NativeSeatBlock.proxy(getBlockState()))return;
        if(item||slide.revision()==0)tag.remove(NativeCockpitLift.SEAT_KEY);
        else slide.write(tag,NativeCockpitLift.SEAT_KEY);
    }

    private ChairSettings settings=new ChairSettings(0,1,0,true);private int pilotHeight,part,arms;private boolean inert,opaqueProxy;
    private CompoundTag retained=new CompoundTag();private boolean retainedItem;private volatile View view;private ItemStack removalDrop;
    public NativeChairEntity(BlockPos pos,BlockState state){super(NativeSeatBindings.type(state),pos,state);left=new NativeChairArmrest(this,kind()==NativeSeatKind.COCKPIT?"throttle_left":"slider_left");right=new NativeChairArmrest(this,kind()==NativeSeatKind.COCKPIT?"throttle_right":"slider_right");cockpitTouch=(kind()==NativeSeatKind.COCKPIT||kind()==NativeSeatKind.ADVANCED)&&!NativeSeatBlock.proxy(state)?new NativeCockpitTouch(this):null;publish();}
    public NativeSeatKind kind(){return ((NativeSeatBlock)getBlockState().getBlock()).kind;}
    public void prepareRemoval(ItemStack stack){removalDrop=stack.copy();}
    public ItemStack removalDrop(){return removalDrop==null?null:removalDrop.copy();}
    public void placed(){refreshAppearance();changed();registerArmrests();}
    public void refreshAppearance(){if(level==null||NativeSeatBlock.proxy(getBlockState())||isRemoved()||!NativeSeatBlock.loaded(level,worldPosition)||level.getBlockEntity(worldPosition)!=this)return;var face=getBlockState().getValue(NativeSeatBlock.FACING);int nextPart=0,nextArms=0;
        if(kind().connected())nextPart=ChairSettings.part(settings.join,row(worldPosition.relative(face.getCounterClockWise())),row(worldPosition.relative(face.getClockWise())));
        if(kind()==NativeSeatKind.PILOT)nextArms=(solid(worldPosition.relative(face.getCounterClockWise()))?1:0)|(solid(worldPosition.relative(face.getClockWise()))?2:0);
        if(part!=nextPart||arms!=nextArms){part=nextPart;arms=nextArms;setChanged();publish();level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);}
    }
    private boolean row(BlockPos at){if(!NativeSeatBlock.loaded(level,at))return false;var other=level.getBlockState(at);if(!(other.getBlock() instanceof NativeSeatBlock)||!other.is(getBlockState().getBlock())||other.getValue(NativeSeatBlock.UPPER))return false;var neighbor=NativeSeatBlock.owner(level,at);return neighbor!=null&&ChairSettings.connects(true,true,true,other.getValue(NativeSeatBlock.FACING)==getBlockState().getValue(NativeSeatBlock.FACING),settings.height,neighbor.settings.height,neighbor.settings.join);}
    private boolean solid(BlockPos at){if(!NativeSeatBlock.loaded(level,at))return false;var state=level.getBlockState(at);return !(state.getBlock() instanceof NativeSeatBlock)&&net.minecraft.world.level.block.Block.isShapeFullBlock(state.getCollisionShape(level,at));}
    @Override public void onLoad(){super.onLoad();NativeSeatUpdates.queue(this);registerArmrests();}

    void repairUpper(){if(inert||kind()!=NativeSeatKind.PILOT||NativeSeatBlock.proxy(getBlockState())||!(level instanceof ServerLevel server)||!server.getServer().isSameThread()||isRemoved()||!NativeSeatBlock.loaded(server,worldPosition)||server.getBlockEntity(worldPosition)!=this)return;var upper=worldPosition.above();if(!NativeSeatBlock.loaded(server,upper)||server.isOutsideBuildHeight(upper)||!server.getBlockState(upper).isAir()||server.getBlockEntity(upper)!=null||com.vandorlabs.neoforge.ramp.NativeRampHeldOwners.blocked(server,upper))return;server.setBlock(upper,getBlockState().setValue(NativeSeatBlock.UPPER,true),3);}
    public boolean proxyShareable(){return NativeSeatBlock.proxy(getBlockState())&&!inert&&!opaqueProxy&&!hasAttachments()&&components().isEmpty()&&getPersistentData().isEmpty();}
    public boolean taxiMode(){return ChairSettings.taxiOnBoarding(retained.contains("TaxiMode",Tag.TAG_BYTE),retained.getBoolean("TaxiMode"));}
    public ChairSettings settings(){return settings;}public int pilotHeight(){return pilotHeight;}public boolean inert(){return inert;}public View view(){return view;}
    private void publish(){view=inert?new View(kind(),0,1,0,true,0,0,0):new View(kind(),settings.style,settings.height,settings.angle,settings.join,pilotHeight,part,arms,left.level(),right.level(),kind()==NativeSeatKind.COCKPIT&&throttleCount==1);requestModelDataUpdate();}
    public net.minecraft.world.phys.Vec3 cushionOffset(){
        if(kind()==NativeSeatKind.COCKPIT)return NativeCockpitGeometry.cushion(getBlockState().getValue(NativeSeatBlock.FACING),seatPosition());
        return kind()==NativeSeatKind.ADVANCED?NativeAdvancedChairGeometry.cushion(getBlockState().getValue(NativeSeatBlock.FACING),pilotHeight)
            :new net.minecraft.world.phys.Vec3(.5,cushion(),.5);
    }
    public double cushion(){if(kind()==NativeSeatKind.COCKPIT)return cushionOffset().y;if(kind()==NativeSeatKind.ADVANCED)return NativeAdvancedChairGeometry.cushion(getBlockState().getValue(NativeSeatBlock.FACING),pilotHeight).y;return kind()==NativeSeatKind.CHAIR?ChairSettings.cushion(settings.style,settings.height):kind().connected()?ChairSettings.connectedCushion(kind()==NativeSeatKind.LUXURY,settings.height):ChairSettings.pilotCushion(pilotHeight);}
    public double yaw(){return SeatPose.yaw(getBlockState().getValue(NativeSeatBlock.FACING).toYRot(),kind()==NativeSeatKind.CHAIR?settings.angle:0);}
    public boolean configure(Player actor,int style,int height,int angle,boolean join){
        if(kind()==NativeSeatKind.COCKPIT||NativeSeatBlock.proxy(getBlockState())||inert||!(level instanceof ServerLevel server)||!server.getServer().isSameThread()||!NativeConfigurationAccess.canEditDialog(actor,this))return false;
        if(kind().adjustablePilotHeight()){if(height<0||height>3)return false;pilotHeight=height;}else{if(!ChairSettings.valid(style,height,angle))return false;settings=new ChairSettings(style,height,angle,join);}
        changed();return true;
    }
    public boolean configureCopied(ChairSettings next,int nextPilotHeight,Boolean taxi){
        if(inert||NativeSeatBlock.proxy(getBlockState())||!(level instanceof ServerLevel server)||!server.getServer().isSameThread()||isRemoved()||!server.hasChunkAt(worldPosition)||server.getBlockEntity(worldPosition)!=this||com.vandorlabs.neoforge.ramp.NativeRampHeldOwners.blocked(server,worldPosition)||nextPilotHeight<0||nextPilotHeight>3)return false;
        settings=next;pilotHeight=nextPilotHeight;if(kind()==NativeSeatKind.PILOT&&taxi!=null)retained.putBoolean("TaxiMode",taxi);changed();return true;
    }
    private void changed(){refreshAppearance();setChanged();publish();if(level==null)return;level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);var upper=worldPosition.above();if(level.hasChunkAt(upper)){var state=level.getBlockState(upper);level.sendBlockUpdated(upper,state,state,3);}level.updateNeighborsAt(worldPosition,getBlockState().getBlock());
        if(!level.isClientSide)for(var seat:level.getEntitiesOfClass(NativeChairMount.class,new net.minecraft.world.phys.AABB(worldPosition).inflate(2)))if(worldPosition.equals(seat.chairPos()))seat.updatePose(this);
    }
    public CompoundTag configuration(){var tag=new CompoundTag();if(NativeSeatBlock.proxy(getBlockState()))return tag;
        if(usesArmrests()){cockpitOptions.write(tag);cockpitPilot.write(tag);}
        if(kind()==NativeSeatKind.COCKPIT)return tag;
        if(kind().adjustablePilotHeight())tag.putInt(ChairSettings.PILOT_HEIGHT,pilotHeight);
        else{tag.putInt(ChairSettings.STYLE,settings.style);tag.putInt(ChairSettings.HEIGHT,settings.height);if(settings.angle!=0)tag.putInt(ChairSettings.ANGLE,settings.angle);if(kind().connected())tag.putBoolean(ChairSettings.JOIN,settings.join);}
        return tag;
    }
    private CompoundTag itemData(){var root=new CompoundTag();if(inert)root.put("NativeChairRetained",retained.copy());else {root.put(ITEM_SETTINGS,configuration());var preserved=retained.copy();if(usesArmrests())cockpitOptions.replace(preserved);writeArmrests(preserved);writeLift(preserved,true);writeSlide(preserved,true);writeTouch(preserved,true);if(!preserved.isEmpty())root.put("NativeChairPreserved",preserved);}return root;}
    public void writeItem(ItemStack stack){stack.applyComponents(collectComponents());}
    private boolean readSettings(CompoundTag tag){
        if(tag.contains("TaxiMode")&&!tag.contains("TaxiMode",Tag.TAG_BYTE))return false;
        if(usesArmrests()&&!NativeSeatBlock.proxy(getBlockState())){
            cockpitOptions = NativeCockpitOptions.read(tag);
            cockpitPilot = NativeCockpitPilot.read(tag);
        }
        for(String key:List.of(ChairSettings.STYLE,ChairSettings.HEIGHT,ChairSettings.ANGLE,ChairSettings.PILOT_HEIGHT))if(tag.contains(key)&&!tag.contains(key,Tag.TAG_INT))return false;
        if(tag.contains(ChairSettings.JOIN)&&!tag.contains(ChairSettings.JOIN,Tag.TAG_BYTE))return false;
        settings=new ChairSettings(ChairSettings.style(tag.getInt(ChairSettings.STYLE)),ChairSettings.height(tag.contains(ChairSettings.HEIGHT,Tag.TAG_INT),tag.getInt(ChairSettings.HEIGHT)),ChairSettings.angle(tag.getInt(ChairSettings.ANGLE)),!tag.contains(ChairSettings.JOIN)||tag.getBoolean(ChairSettings.JOIN));
        if(tag.contains("SeatRenderPart")&&!tag.contains("SeatRenderPart",Tag.TAG_INT)||tag.contains("PilotArms")&&!tag.contains("PilotArms",Tag.TAG_INT))return false;part=tag.getInt("SeatRenderPart");arms=tag.getInt("PilotArms");if(part<0||part>3||arms<0||arms>3)return false;
        pilotHeight=ChairSettings.pilotHeight(tag.getInt(ChairSettings.PILOT_HEIGHT));return true;
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries){stopTouch();unregisterArmrests();super.loadAdditional(tag,registries);retainedItem=false;retained=tag.copy();for(String key:List.of("id","x","y","z"))retained.remove(key);if(retained.contains("keepPacked",Tag.TAG_BYTE))retained.remove("keepPacked");opaqueProxy=retained.getAllKeys().stream().anyMatch(key->!key.equals("NativeChairSchema")&&!key.equals("NativeChairProxy")&&!(List.of("components","NeoForgeData","neoforge:attachments","ForgeCaps").contains(key)&&retained.contains(key,Tag.TAG_COMPOUND)&&retained.getCompound(key).isEmpty()));try{com.vandorlabs.neoforge.NativePlatformComponents.requireSupported(tag,registries);}catch(IllegalArgumentException unsupported){inert=true;publish();return;}if(tag.contains("NativeChairRetained")){inert=true;if(tag.contains("NativeChairRetained",Tag.TAG_COMPOUND)){retained=tag.getCompound("NativeChairRetained").copy();retainedItem=true;}publish();return;}inert=tag.contains("NativeChairSchema")&&(!tag.contains("NativeChairSchema",Tag.TAG_INT)||tag.getInt("NativeChairSchema")!=1)||!readSettings(tag)||!readArmrests(tag)||!readLift(tag,false)||!readSlide(tag,false)||!readTouch(tag,false);registerArmrests();if(!inert)com.vandorlabs.neoforge.NativePlatformComponents.forgetLoadedFields(retained);publish();}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){if(inert){if(retainedItem){super.saveAdditional(tag,registries);tag.put("NativeChairRetained",retained.copy());}else{com.vandorlabs.neoforge.NativePlatformComponents.clearForInertSave(this);tag.merge(retained);}return;}super.saveAdditional(tag,registries);tag.merge(retained);tag.putInt("NativeChairSchema",1);if(NativeSeatBlock.proxy(getBlockState())){tag.putBoolean("NativeChairProxy",true);return;}if(kind()!=NativeSeatKind.COCKPIT)tag.merge(configuration());if(usesArmrests()){cockpitOptions.replace(tag);cockpitPilot.write(tag);}writeArmrests(tag);writeLift(tag,false);writeSlide(tag,false);writeTouch(tag,false);tag.putInt("SeatRenderPart",part);tag.putInt("PilotArms",arms);if(settings.angle==0)tag.remove(ChairSettings.ANGLE);}
    private void retainItem(CompoundTag raw){retained=raw.copy();retainedItem=true;inert=true;publish();}
    @Override protected void applyImplicitComponents(DataComponentInput input){super.applyImplicitComponents(input);var custom=input.get(DataComponents.CUSTOM_DATA);if(custom==null)return;var root=custom.copyTag();if(root.contains("NativeChairRetained")){retainItem(root.contains("NativeChairRetained",Tag.TAG_COMPOUND)?root.getCompound("NativeChairRetained"):root);return;}if(root.contains("NativeChairPreserved")){if(!root.contains("NativeChairPreserved",Tag.TAG_COMPOUND)){retainItem(root);return;}retained=root.getCompound("NativeChairPreserved").copy();if(retained.contains("components")||retained.contains("neoforge:attachments")||retained.contains("NeoForgeData")){retainItem(root);return;}}
        if((kind()==NativeSeatKind.ADVANCED||kind()==NativeSeatKind.COCKPIT)&&!root.contains(ITEM_SETTINGS)&&root.contains("BlockEntityTag")){
            if(!root.contains("BlockEntityTag",Tag.TAG_COMPOUND)){retainItem(root);return;}
            retained=root.getCompound("BlockEntityTag").copy();
            for(String key:List.of("id","x","y","z"))retained.remove(key);
            if(!readSettings(retained)||!readArmrests(retained)||!readLift(retained,false)||!readSlide(retained,false)||!readTouch(retained,false)){retainItem(root);return;}
        }
        if(root.contains(ITEM_SETTINGS)&&(!root.contains(ITEM_SETTINGS,Tag.TAG_COMPOUND)||!readSettings(root.getCompound(ITEM_SETTINGS)))){retainItem(root);return;}if(usesArmrests()&&!root.contains(ITEM_SETTINGS)&&!retained.isEmpty()){cockpitOptions=NativeCockpitOptions.read(retained);cockpitPilot=NativeCockpitPilot.read(retained);}if(!retained.isEmpty()&&(!readArmrests(retained)||!readLift(retained,false)||!readSlide(retained,false)||!readTouch(retained,false))){retainItem(root);return;}publish();}
    @Override protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder builder){super.collectImplicitComponents(builder);builder.set(DataComponents.CUSTOM_DATA,CustomData.of(itemData()));}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){var tag=configuration();writeArmrests(tag);writeLift(tag,false);writeSlide(tag,false);writeTouch(tag,false);tag.putInt("SeatRenderPart",part);tag.putInt("PilotArms",arms);tag.putBoolean("NativeChairInert",inert);
        if(kind()==NativeSeatKind.COCKPIT&&!NativeSeatBlock.proxy(getBlockState())){
            tag.putDouble(SLIDE_ELAPSED,level==null?NativeCockpitLift.DURATION:Math.clamp(level.getGameTime()-slide.started(),0,NativeCockpitLift.DURATION));
            tag.putDouble("NativeScreenLiftElapsed",level==null?NativeCockpitLift.DURATION:
                Math.max(0,Math.min(NativeCockpitLift.DURATION,level.getGameTime()-lift.started())));
        }
        return tag;}
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider registries){inert=!readSettings(tag)||!readArmrests(tag)||!readLift(tag,true)||!readSlide(tag,true)||!readTouch(tag,true)||tag.getBoolean("NativeChairInert");publish();if(level!=null){level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);var upper=worldPosition.above();if(level.hasChunkAt(upper))level.sendBlockUpdated(upper,level.getBlockState(upper),level.getBlockState(upper),3);}}
    @Override public void onDataPacket(net.minecraft.network.Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider registries){if(packet.getTag()!=null)handleUpdateTag(packet.getTag(),registries);}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override public ModelData getModelData(){return ModelData.builder().with(VIEW,view).with(CASING,cockpitOptions.casing()).build();}
}
