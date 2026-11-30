package com.vandorlabs.neoforge.seating;

import com.google.gson.JsonParser;
import com.vandorlabs.neoforge.redstone.NativeChannelMember;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.neoforge.screen.NativeScreenControlService;
import com.vandorlabs.neoforge.screen.NativeScreenCatalog;
import com.vandorlabs.neoforge.screen.NativeScreenControls;
import com.vandorlabs.neoforge.screen.NativeScreenPickerPolicy;
import com.vandorlabs.neoforge.screen.NativeScreenRowEdit;
import com.vandorlabs.neoforge.screen.NativeYokeGeometry;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.screen.CockpitArtworkDefaults;
import com.vandorlabs.screen.SpeedAutopilotPanel;
import com.vandorlabs.screen.VehicleInstrument;
import com.vandorlabs.screen.VehicleStatusLayout;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Authored cockpit control surfaces, with an independent row bank and receiver per face. */
public final class NativeCockpitTouch implements NativeScreenControlService.Host {
    public static final int TOUCH=0,CENTER=1;
    private record Surface(String id,String label,boolean monitor,String original) {}
    private static final Surface[] COCKPIT = {
        keyboard("touch_right_keyboard","Right arm keyboard"),
        new Surface("screen_center","Center monitor",true,null),
        new Surface("screen_left","Left monitor",true,"bridge_bare_pilot"),
        new Surface("screen_right","Right monitor",true,"bridge_bare_engineering"),
        keyboard("touch_left_forward","Left touch panel"),
        keyboard("touch_center_keyboard","Center keyboard"),
        keyboard("touch_right_forward","Right touch panel"),
        new Surface("screen_center_bottom","Bottom center monitor",true,null),
        new Surface("screen_left_bottom","Bottom left monitor",true,null),
        new Surface("screen_right_bottom","Bottom right monitor",true,null)
    };
    private static final Surface CHAIR = keyboard("touch_right_single","Right touch panel");
    private static final Surface[] CHAIR_SURFACES = {CHAIR};
    public static final int AUTHORED_SURFACES = 7, MAX_SURFACES = COCKPIT.length;
    private static final String SPLIT = "CockpitSplitMonitors";
    private static final int ALL_MONITORS = 0b111;
    private static final double APRON=10.5/16;
    private static final List<Map<Direction,NativeYokeGeometry.Face>> FACES=faces("cockpit",java.util.Arrays.copyOf(COCKPIT,AUTHORED_SURFACES));
    private static final Map<Direction,List<NativeYokeGeometry.Face>> CHAIR_FACES=chairFaces();
    private final NativeChairEntity owner;
    private final NativeScreenControlService service;
    private final Surface[] surfaces;
    private final NativeScreenControls[] data;
    private final NativeScreenControls[] dormant = new NativeScreenControls[3];
    private final Receiver[] receivers;
    private final NativeCockpitSurfaceEdit[] settings;
    private boolean loaded;
    private int splits;

    NativeCockpitTouch(NativeChairEntity owner){
        this.owner=owner;
        surfaces=owner.kind()==NativeSeatKind.COCKPIT?COCKPIT:CHAIR_SURFACES;
        data=new NativeScreenControls[surfaces.length];
        receivers=new Receiver[surfaces.length];
        settings=new NativeCockpitSurfaceEdit[surfaces.length];
        for(int slot=0;slot<surfaces.length;slot++){
            settings[slot]=defaults(slot);
            receivers[slot]=new Receiver(slot);
            data[slot]=empty(slot);
        }
        service=new NativeScreenControlService(this);
    }

    private static Surface keyboard(String id,String label){
        return new Surface(id,label,false,CockpitArtworkDefaults.keyboard(id));
    }

    private NativeCockpitSurfaceEdit defaults(int slot){
        int artwork=surfaces==COCKPIT&&slot<=CENTER?NativeCockpitSurfaceEdit.REDSTONE
            :slot>=AUTHORED_SURFACES?NativeCockpitSurfaceEdit.BLACK:NativeCockpitSurfaceEdit.ORIGINAL;
        return stockArtwork(artwork);
    }

    private static NativeCockpitSurfaceEdit stockArtwork(int artwork){
        return new NativeCockpitSurfaceEdit(artwork,2,1,0,ChannelList.EMPTY);
    }

    // Missing surface data in an existing cockpit still means Redstone.
    void configurePristineArtwork(){
        configure(TOUCH,stockArtwork(NativeCockpitSurfaceEdit.ORIGINAL));
        configure(CENTER,stockArtwork(NativeCockpitSurfaceEdit.choice(VehicleInstrument.STATUS)));
    }

    public int originalArtwork(int slot){
        var surface=surfaces[slot];
        if(surface.original==null)return NativeCockpitSurfaceEdit.BLACK;
        var catalog=NativeScreenCatalog.INSTANCE;
        int choice=surface.monitor?catalog.screenArtwork(surface.original):catalog.inputArtwork(surface.original);
        return choice==0?NativeCockpitSurfaceEdit.BLACK:choice;
    }

    private NativeScreenControls empty(int slot){return new NativeScreenControls(redstone(slot),"",List.of());}
    public NativeScreenControls controls(int slot){return data[slot];}
    public NativeCockpitSurfaceEdit settings(int slot){return settings[slot];}
    public boolean active(int slot){return receivers[slot].active;}
    public boolean monitor(int slot){return surfaces[slot].monitor;}
    public String label(int slot){return surfaces[slot].label;}
    private boolean redstone(int slot){return settings[slot].artwork()==NativeCockpitSurfaceEdit.REDSTONE;}
    @Override public int controlSlots(){return surfaces.length;}
    @Override public int rowCapacity(int slot){return supportsRowSlot(slot)&&monitor(slot)&&slot<AUTHORED_SURFACES?6:3;}
    public int editorCapacity(int slot) { return splitsSurface(slot) ? 3 : rowCapacity(slot); }
    @Override public boolean publishesRows(int slot) { return present(slot); }
    @Override public int activeRowCount(int slot) { return editorCapacity(slot); }

    public static int baseSurface(int slot) { return slot < AUTHORED_SURFACES ? slot : slot - AUTHORED_SURFACES + 1; }
    public static int bottomSurface(int top) { return AUTHORED_SURFACES + top - 1; }
    public static boolean monitorSplit(int splits, int slot) {
        int monitor = baseSurface(slot);
        return monitor >= 1 && monitor <= 3 && (splits & 1 << (monitor - 1)) != 0;
    }
    public static int splitFlags(CompoundTag data) { return data.getInt(SPLIT) & ALL_MONITORS; }
    public boolean splitsSurface(int slot) { return surfaces == COCKPIT && monitorSplit(splits, slot); }
    public static boolean present(int splits, int slot) { return slot < AUTHORED_SURFACES || monitorSplit(splits, slot); }
    private boolean present(int slot) { return present(splits, slot); }

    public NativeScreenControls visibleControls(int slot) {
        var rows = data[slot];
        int limit = Math.min(rows.rows().size(), editorCapacity(slot));
        return limit == rows.rows().size() ? rows : new NativeScreenControls(rows.enabled(),rows.title(),rows.rows().subList(0,limit));
    }

    public List<NativeScreenControls.Row> dormantRows(int slot) {
        if(slot<1||slot>3||dormant[slot-1]==null)return List.of();
        return dormant[slot-1].rows();
    }

    boolean toggleSplit(int top) {
        if (surfaces != COCKPIT || top < 1 || top > 3 || !(owner.getLevel() instanceof ServerLevel world)
                || !NativeRedstoneChannels.open(world) || !isChannelMemberActive() || service.editing()) return false;
        int bottom = bottomSurface(top);
        NativeRedstoneChannels.batch(world, () -> {
            NativeRedstoneChannels.unregister(receivers[bottom]);
            splits ^= 1 << (top - 1);
            if (splitsSurface(top)) separateRows(top);
            else restoreRows(top);
            service.savedChanged();
            if (present(bottom)) NativeRedstoneChannels.queueRegistration(receivers[bottom]);
        });
        owner.setChanged();
        publish();
        return true;
    }

    private void separateRows(int slot){
        var bank=data[slot];
        if(bank.rows().size()<=3)return;
        dormant[slot-1]=new NativeScreenControls(false,bank.title(),bank.rows().subList(3,bank.rows().size()));
        data[slot]=new NativeScreenControls(bank.enabled(),bank.title(),bank.rows().subList(0,3));
    }

    private void restoreRows(int slot){
        var hidden=dormant[slot-1];
        if(hidden==null)return;
        var bank=data[slot];
        var all=new java.util.ArrayList<>(bank.rows());
        all.addAll(hidden.rows());
        data[slot]=new NativeScreenControls(bank.enabled(),bank.title(),all);
        dormant[slot-1]=null;
    }

    private static String dormantKey(int slot){return "CockpitDormantRows"+slot;}
    @Override public boolean supportsRowSlot(int slot){return slot>=0&&slot<surfaces.length;}
    @Override public int rowTransmissionRange(){return owner.cockpitOptions().range();}
    @Override public ChannelList rowChannels(ChannelList selected){return owner.controlTargets(selected);}
    @Override public boolean unwiredRows(){return true;}
    @Override public void reconcileControlOutput(){owner.reconcileCockpitOutput();}
    @Override public BlockEntity channelBlockEntity(){return owner;}
    @Override public ChannelList getRedstoneChannels(){return ChannelList.EMPTY;}
    @Override public void setChannelLevel(int ignored){}
    @Override public boolean isChannelMemberActive(){return NativeScreenControlService.Host.super.isChannelMemberActive()&&!owner.inert()&&!owner.heldForTransfer();}

    @Override public void installControlData(int slot,NativeScreenControls next,boolean notify){
        data[slot]=next;
        owner.setChanged();
        if(notify) publish();
    }

    private void publish(){
        if(owner.getLevel() instanceof ServerLevel){
            owner.getLevel().sendBlockUpdated(owner.getBlockPos(),owner.getBlockState(),owner.getBlockState(),2);
            owner.reconcileCockpitOutput();
        }
    }

    void transmissionChanged(){service.savedChanged();}

    int localOutput(long now){
        int result=0;
        for(int slot=0;slot<surfaces.length;slot++){
            if(!present(slot)||!redstone(slot)||!active(slot))continue;
            var rows=data[slot].rows();
            for(int index=0;index<Math.min(rows.size(),editorCapacity(slot));index++){
                var row=rows.get(index);
                if(!row.status())result=Math.max(result,row.slider()?row.level():row.active(now)?15:0);
            }
        }
        return result;
    }

    void finishLoading(){
        if(!loaded&&owner.getLevel() instanceof ServerLevel&&isChannelMemberActive()){
            loaded=true;
            service.finishLoading();
            for(var receiver:receivers)NativeRedstoneChannels.queueRegistration(receiver);
        }
    }

    void stop(){
        loaded=false;
        service.stop();
        if(owner.getLevel() instanceof ServerLevel)
            for(var receiver:receivers)NativeRedstoneChannels.unregister(receiver);
    }

    private String rowKey(int slot){
        return surfaces==COCKPIT?cockpitRowKey(slot):"NativeSeatRows_"+surfaces[slot].id;
    }

    public static String cockpitRowKey(int slot){
        if(slot<=CENTER)return slot==TOUCH?"NativeCockpitTouchRows":"NativeCockpitCenterRows";
        return "NativeSeatRows_"+COCKPIT[slot].id;
    }

    public static int cockpitRowCapacity(int slot){return COCKPIT[slot].monitor&&slot<AUTHORED_SURFACES?6:3;}

    private String configKey(int slot){return "NativeSeatSurface_"+surfaces[slot].id;}

    public static CompoundTag cockpitSurfaceData(CompoundTag raw,int slot){
        return raw.getCompound("NativeSeatSurface_"+COCKPIT[slot].id);
    }

    /** Only the seat's actual receiver banks and authored rows are eligible for Copy increments. */
    public static void shiftCopiedChannels(CompoundTag raw, boolean cockpit, int delta) {
        var faces = cockpit ? COCKPIT : CHAIR_SURFACES;
        for (int slot = 0; slot < faces.length; slot++) {
            String configKey = "NativeSeatSurface_" + faces[slot].id;
            if (raw.contains(configKey, Tag.TAG_COMPOUND))
                com.vandorlabs.copier.core.CopyChannelFields.shiftBank(
                        new com.vandorlabs.neoforge.ModernHousingTags(raw.getCompound(configKey)), "Channels", delta);
            String rowKey = cockpit ? cockpitRowKey(slot) : "NativeSeatRows_" + faces[slot].id;
            shiftRowChannels(raw.getCompound(rowKey),delta);
            if(cockpit&&slot>=1&&slot<=3)shiftRowChannels(raw.getCompound(dormantKey(slot)),delta);
        }
    }

    private static void shiftRowChannels(CompoundTag bank,int delta){
        for(var row:bank.getList("Rows",Tag.TAG_COMPOUND)){
            var fields=new com.vandorlabs.neoforge.ModernHousingTags((CompoundTag)row);
            com.vandorlabs.copier.core.CopyChannelFields.shift(fields,delta);
            com.vandorlabs.copier.core.CopyChannelFields.shiftBank(fields,"LevelChannels",delta);
            com.vandorlabs.copier.core.CopyChannelFields.shiftBank(fields,"LatchedChannels",delta);
        }
    }

    static void project(NativeSeatKind kind,CompoundTag raw,CompoundTag output){
        if (kind == NativeSeatKind.COCKPIT && splitFlags(raw) != 0) output.putInt(SPLIT, splitFlags(raw));
        var faces=kind==NativeSeatKind.COCKPIT?COCKPIT:CHAIR_SURFACES;
        for(int slot=0;slot<faces.length;slot++){
            String key="NativeSeatSurface_"+faces[slot].id;
            if(raw.contains(key,Tag.TAG_COMPOUND)){
                var source=raw.getCompound(key);
                var visible=new CompoundTag();
                visible.putInt("Artwork",source.getInt("Artwork"));
                visible.putInt("Playback",source.getInt("Playback"));
                visible.putInt("Speed",source.getInt("Speed"));
                visible.putInt("Activation",0);
                visible.putIntArray("Channels",new int[0]);
                visible.putBoolean("Active",source.getBoolean("Active"));
                output.put(key,visible);
            }
            key=kind==NativeSeatKind.COCKPIT&&slot<=CENTER
                    ?slot==TOUCH?"NativeCockpitTouchRows":"NativeCockpitCenterRows"
                    :"NativeSeatRows_"+faces[slot].id;
            if(!raw.contains(key,Tag.TAG_COMPOUND))continue;
            var controls=NativeScreenControls.read(raw.getCompound(key),
                    kind==NativeSeatKind.COCKPIT?cockpitRowCapacity(slot):3);
            var rows=controls.rows().stream().map(row->new NativeScreenControls.Row(row.label(),ChannelList.EMPTY,
                    row.slider(),row.pulse(),row.min(),row.max(),row.level(),java.util.Map.of(),ChannelList.EMPTY,
                    row.active(),row.pulseUntil(),row.status())).toList();
            var visible=new CompoundTag();
            new NativeScreenControls(controls.enabled(),controls.title(),rows).write(visible);
            output.put(key,visible);
        }
    }

    private boolean validArtwork(int slot,int artwork){
        return artwork<0||NativeScreenPickerPolicy.selectable(artwork,true)
            ||monitor(slot)&&NativeScreenPickerPolicy.selectable(artwork,false);
    }

    boolean read(CompoundTag tag,boolean fromClientUpdate){
        try{
            if (surfaces == COCKPIT) {
                if (tag.contains(SPLIT) && (!tag.contains(SPLIT,Tag.TAG_INT) || tag.getInt(SPLIT) != splitFlags(tag))) return false;
                splits = splitFlags(tag);
                java.util.Arrays.fill(dormant,null);
            }
            for(int slot=0;slot<surfaces.length;slot++){
                settings[slot]=defaults(slot);
                receivers[slot].active=true;
                String key=configKey(slot);
                if(tag.contains(key)){
                    if(!tag.contains(key,Tag.TAG_COMPOUND))return false;
                    var raw=tag.getCompound(key);
                    if(!raw.getAllKeys().equals(Set.of("Artwork","Playback","Speed","Activation","Channels","Active"))
                        ||!raw.contains("Channels",Tag.TAG_INT_ARRAY)||!raw.contains("Active",Tag.TAG_BYTE)
                        ||raw.getByte("Active")<0||raw.getByte("Active")>1)return false;
                    for(String field:List.of("Artwork","Playback","Speed","Activation"))if(!raw.contains(field,Tag.TAG_INT))return false;
                    var config=new NativeCockpitSurfaceEdit(raw.getInt("Artwork"),raw.getInt("Playback"),raw.getInt("Speed"),
                        raw.getInt("Activation"),ChannelList.of(raw.getIntArray("Channels")));
                    if(!validArtwork(slot,config.artwork()))return false;
                    settings[slot]=config;
                    // Hold the serialized state until the installed receiver joins its channel network.
                    receivers[slot].active=raw.getBoolean("Active");
                }
                key=rowKey(slot);
                if(!tag.contains(key)){data[slot]=empty(slot);continue;}
                if(!tag.contains(key,Tag.TAG_COMPOUND))return false;
                var raw=tag.getCompound(key);
                if(!(raw.get("Rows") instanceof net.minecraft.nbt.ListTag rows)
                    ||!rows.isEmpty()&&rows.getElementType()!=Tag.TAG_COMPOUND
                    ||rows.size()>rowCapacity(slot)||!NativeScreenControls.validConfiguration(raw))return false;
                var bank=NativeScreenControls.read(raw,rowCapacity(slot));
                data[slot]=new NativeScreenControls(redstone(slot),bank.title(),bank.rows());
            }
            if(surfaces==COCKPIT)for(int slot=1;slot<=3;slot++){
                String key=dormantKey(slot);
                if(tag.contains(key)){
                    var hidden=tag.getCompound(key);
                    if(!splitsSurface(slot)||data[slot].rows().size()>3||!tag.contains(key,Tag.TAG_COMPOUND)
                        ||hidden.getList("Rows",Tag.TAG_COMPOUND).size()>3||!NativeScreenControls.validConfiguration(hidden))return false;
                    dormant[slot-1]=NativeScreenControls.read(hidden,3);
                }else if(splitsSurface(slot))separateRows(slot);
            }
        }catch(IllegalArgumentException malformed){return false;}
        if(!fromClientUpdate)service.savedChanged();
        return true;
    }

    void write(CompoundTag tag,boolean item){
        if (surfaces == COCKPIT) {
            if (splits != 0) tag.putInt(SPLIT, splits);
            else tag.remove(SPLIT);
            for(int slot=1;slot<=3;slot++){
                var hidden=dormant[slot-1];
                if(hidden==null)tag.remove(dormantKey(slot));
                else if(item)tag.put(dormantKey(slot),hidden.configuration());
                else{
                    var saved=tag.getCompound(dormantKey(slot)).copy();
                    hidden.write(saved);
                    tag.put(dormantKey(slot),saved);
                }
            }
        }
        for(int slot=0;slot<surfaces.length;slot++){
            var config=settings[slot];
            String key=configKey(slot);
            if(!config.equals(defaults(slot))||!active(slot)){
                var written=new CompoundTag();
                written.putInt("Artwork",config.artwork());
                written.putInt("Playback",config.playback());
                written.putInt("Speed",config.speed());
                written.putInt("Activation",config.activation());
                written.putIntArray("Channels",config.channels().toArray());
                written.putBoolean("Active",!item&&active(slot));
                tag.put(key,written);
            }else tag.remove(key);
            key=rowKey(slot);
            if((surfaces!=COCKPIT||slot>CENTER)&&data[slot].rows().isEmpty()&&data[slot].title().isEmpty()&&!tag.contains(key))
                continue;
            if(item)tag.put(key,data[slot].configuration());
            else{
                var saved=tag.getCompound(key).copy();
                data[slot].write(saved);
                tag.put(key,saved);
            }
        }
    }

    public boolean configure(int slot,NativeScreenRowEdit edit){
        finishLoading();
        if (!supportsRowSlot(slot) || !present(slot) || edit.rows().size() > editorCapacity(slot)) return false;
        var previous=settings[slot];
        settings[slot]=new NativeCockpitSurfaceEdit(NativeCockpitSurfaceEdit.REDSTONE,
            previous.playback(),previous.speed(),previous.activation(),previous.channels());
        if(service.configure(slot,edit,redstone(slot)))return true;
        settings[slot]=previous;
        return false;
    }
    public boolean configure(int slot,NativeCockpitSurfaceEdit edit){
        finishLoading();
        if(!supportsRowSlot(slot)||!present(slot)||!loaded||!isChannelMemberActive()||!validArtwork(slot,edit.artwork()))return false;
        var previous=settings[slot];
        settings[slot]=edit;
        if(!service.setEnabled(slot,redstone(slot))){
            settings[slot]=previous;
            return false;
        }
        NativeRedstoneChannels.channelsChanged(receivers[slot]);
        owner.setChanged();
        publish();
        return true;
    }
    public boolean editing(){return service.editing();}
    boolean statusRow(int slot,int row){
        return visibleRow(slot,row)&&data[slot].rows().get(row).status();
    }
    boolean usesRow(int slot,int row){
        return visibleRow(slot,row)&&!data[slot].rows().get(row).status();
    }
    private boolean visibleRow(int slot,int row){
        return redstone(slot)&&active(slot)&&settings[slot].playback()!=0&&row>=0&&row<data[slot].rows().size();
    }
    void use(int slot,int row,int segment){
        if(!usesRow(slot,row))return;
        finishLoading();
        if(data[slot].rows().get(row).slider())service.select(slot,row,segment);
        else service.toggle(slot,row);
    }

    private final class Receiver implements NativeChannelMember {
        final int slot;
        boolean active=true;
        Receiver(int slot){this.slot=slot;}
        @Override public BlockEntity channelBlockEntity(){return owner;}
        @Override public ChannelList getRedstoneChannels(){return settings[slot].channels();}
        @Override public boolean isChannelMemberActive(){return loaded&&present(slot)&&NativeCockpitTouch.this.isChannelMemberActive();}
        @Override public void setChannelLevel(int signal){
            var config=settings[slot];
            boolean next=config.activation()==0||config.channels().isEmpty()||(signal>0)==(config.activation()==1);
            if(active!=next){
                active=next;
                publish();
            }
        }
    }

    public NativeYokeGeometry.Face surface(Direction facing,int slot,double lift){return surface(facing,slot,lift,0);}
    public NativeYokeGeometry.Face surface(Direction facing,int slot,double lift,double slide){
        return surfaces==COCKPIT?cockpitFace(facing,slot,lift,slide,splits):CHAIR_FACES.get(facing).get(owner.pilotHeight());
    }

    public static NativeYokeGeometry.Face cockpitFace(Direction facing,int slot,double lift,double slide){
        return cockpitFace(facing,slot,lift,slide,0);
    }

    public static NativeYokeGeometry.Face cockpitFace(Direction facing,int slot,double lift,double slide,int splits){
        int base = baseSurface(slot);
        if (slot >= AUTHORED_SURFACES && !monitorSplit(splits, slot)) return null;
        var face=face(facing,base,lift);
        if (face != null && monitorSplit(splits,slot)) {
            var down = face.down().scale(.5);
            var top = slot == base ? face.topLeft() : face.topLeft().add(down);
            if (Math.max(top.y,top.y+face.right().y) <= APRON) return null;
            face = new NativeYokeGeometry.Face(top,face.right(),down,face.normal(),face.height()/2);
        }
        if(slot!=TOUCH||slide==0)return face;
        var travel=Vec3.atLowerCornerOf(facing.getOpposite().getNormal())
                .scale(slide*com.vandorlabs.animation.CockpitTimeline.SEAT_TRAVEL);
        return new NativeYokeGeometry.Face(face.topLeft().add(travel),face.right(),face.down(),face.normal(),face.height());
    }

    public static NativeYokeGeometry.Face.Sample cockpitSample(NativeYokeGeometry.Face face,int slot,Vec3 start,Vec3 end,int rows){
        if(face==null)return null;
        var sample=face.sample(start,end,rows);
        if(sample==null||COCKPIT[slot].monitor&&start.lerp(end,sample.time()).y<APRON)return null;
        return sample;
    }

    public static NativeYokeGeometry.Face face(Direction facing){return face(facing,TOUCH,0);}
    public static NativeYokeGeometry.Face face(Direction facing,int slot,double lift){
        var face=FACES.get(slot).get(facing);
        if(!COCKPIT[slot].monitor||lift==0)return face;
        var top=face.topLeft().add(0,-NativeCockpitLift.TRAVEL*lift,0);
        if(Math.max(top.y,top.y+face.right().y)<=APRON)return null;
        return new NativeYokeGeometry.Face(top,face.right(),face.down(),face.normal(),face.height());
    }

    public static int visiblePixels(NativeYokeGeometry.Face face,int slot){
        return !COCKPIT[slot].monitor?face.height():Math.min(face.height(),
            Math.max(0,(int)Math.floor(face.height()*(face.topLeft().y+Math.min(0,face.right().y)-APRON)/-face.down().y)));
    }

    public int visibleHeight(NativeYokeGeometry.Face face,int slot){return surfaces==COCKPIT?visiblePixels(face,slot):face.height();}

    public static int instrumentAction(VehicleInstrument instrument,boolean split,boolean touch,
                                       NativeYokeGeometry.Face face,NativeYokeGeometry.Face.Sample sample){
        if(instrument==null||sample==null)return -1;
        int height=instrument.cockpitHeight(split,touch,face.height());
        double column=sample.column()*VehicleStatusLayout.WIDTH,line=sample.line()*height;
        if(instrument==VehicleInstrument.STATUS)return VehicleStatusLayout.forHeight(height).target(column,line);
        return instrument==VehicleInstrument.AUTOPILOT?SpeedAutopilotPanel.action(height,column,line):-1;
    }

    record Pick(BlockHitResult hit,int slot,int row,int segment,VehicleInstrument instrument,int action){}
    static Pick pick(BlockPos root,Direction facing,BlockPos clicked,Vec3 start,Vec3 end,int rows){
        return pick(root,clicked,start,end,face(facing),TOUCH,rows,false,false,null);
    }
    private static Pick pick(BlockPos root,BlockPos clicked,Vec3 start,Vec3 end,NativeYokeGeometry.Face face,
                             int slot,int rows,boolean monitor,boolean split,VehicleInstrument instrument){
        if(face==null)return null;
        Vec3 origin=Vec3.atLowerCornerOf(root);
        var sample=face.sample(start.subtract(origin),end.subtract(origin),Math.max(1,rows));
        if(sample==null)return null;
        var point=start.lerp(end,sample.time());
        if(!BlockPos.containing(point).equals(clicked)||monitor&&point.y-root.getY()<APRON)return null;
        int action=instrumentAction(instrument,split,!monitor,face,sample);
        return new Pick(new BlockHitResult(point,Direction.UP,clicked,false),slot,rows==0?-1:sample.row(),sample.sliderStep(),instrument,action);
    }

    Pick pick(BlockPos clicked,Vec3 start,Vec3 end){
        var root=owner.getBlockPos();
        var facing=owner.getBlockState().getValue(NativeSeatBlock.FACING);
        double lift=surfaces==COCKPIT?owner.liftPosition():0;
        Pick nearest=null;
        for(int slot=0;slot<surfaces.length;slot++){
            var instrument=active(slot)&&settings[slot].playback()!=0?settings[slot].instrument():null;
            var hit=pick(root,clicked,start,end,surface(facing,slot,lift,owner.seatPosition()),slot,
                    Math.min(data[slot].rows().size(),editorCapacity(slot)),monitor(slot),splitsSurface(slot),instrument);
            if(hit!=null&&(nearest==null||hit.hit().getLocation().distanceToSqr(start)<nearest.hit().getLocation().distanceToSqr(start)))
                nearest=hit;
        }
        return nearest;
    }

    private static Map<Direction,List<NativeYokeGeometry.Face>> chairFaces(){
        var result=new EnumMap<Direction,List<NativeYokeGeometry.Face>>(Direction.class);
        faces("chair_siderests",CHAIR).getFirst().forEach((facing,face)->{
            var forms=new java.util.ArrayList<NativeYokeGeometry.Face>(4);
            for(int step=0;step<4;step++){
                var p=face.topLeft();
                var top=new Vec3(p.x,NativeAdvancedChairGeometry.height(p.y,step),p.z);
                forms.add(new NativeYokeGeometry.Face(top,face.right(),face.down(),face.normal(),face.height()));
            }
            result.put(facing,List.copyOf(forms));
        });
        return Map.copyOf(result);
    }

    private static List<Map<Direction,NativeYokeGeometry.Face>> faces(String design,Surface... surfaces){
        String path="/assets/vandorlabs/cockpits/"+design+"/surfaces.json";
        try(var stream=NativeCockpitTouch.class.getResourceAsStream(path)){
            if(stream==null)throw new IllegalStateException("Missing authored surfaces for "+design);
            var list=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonArray("surfaces");
            var result=new java.util.ArrayList<Map<Direction,NativeYokeGeometry.Face>>();
            for(var spec:surfaces){
                var byFacing=new EnumMap<Direction,NativeYokeGeometry.Face>(Direction.class);
                for(var entry:list){
                    var face=entry.getAsJsonObject();
                    if(!face.get("id").getAsString().equals(spec.id))continue;
                    for(var direction:Direction.Plane.HORIZONTAL)byFacing.put(direction,NativeYokeGeometry.authoredFace(face,direction));
                    break;
                }
                if(byFacing.isEmpty())throw new IllegalStateException("Missing authored surface "+spec.id);
                result.add(Map.copyOf(byFacing));
            }
            return List.copyOf(result);
        }catch(java.io.IOException failure){throw new ExceptionInInitializerError(failure);}
    }
}
