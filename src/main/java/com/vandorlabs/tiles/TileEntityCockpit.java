package com.vandorlabs.tiles;

import com.vandorlabs.cockpit.CockpitData;
import com.vandorlabs.redstone.*;
import com.vandorlabs.vehicle.VehicleWorld;
import net.minecraft.nbt.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import java.util.*;

/** One persistent controller owns every display and independent touch/throttle output. */
public class TileEntityCockpit extends TileEntityVehicleController {
    private String design="cockpit";
    private int sideTexture=-1;
    private int throttleCount=2;
    public int throttleCount(){return throttleCount;}
    public String modelId(){return design.equals("cockpit")&&throttleCount==1?"cockpit_single":design;}
    public void setThrottleCount(int count){if(!design.equals("cockpit")||count<1||count>2||count==throttleCount)return;Control right=control("throttle_right");if(ordinary())RedstoneChannels.unregister(right);throttleCount=count;if(ordinary())RedstoneChannels.register(right);changed();}

    public final com.vandorlabs.cockpit.CockpitActuator screenLift=new com.vandorlabs.cockpit.CockpitActuator(),seatSlide=new com.vandorlabs.cockpit.CockpitActuator();
    private long screenButtonUntil,seatButtonUntil;

    private boolean vehicleMotionWasMoving;
    public boolean motionCompleted(){boolean moving=screenLift.moving(world.getTotalWorldTime())||seatSlide.moving(world.getTotalWorldTime());boolean completed=vehicleMotionWasMoving&&!moving;vehicleMotionWasMoving=moving;return completed;}
    public String seatBlockReason="";
    private double mechanism(boolean screens,float partial){
        if(!design.equals("cockpit")||world==null)return 0;
        if(controlClient()&&com.vandorlabs.VandorLabs.proxy!=null)return com.vandorlabs.VandorLabs.proxy.cockpitMotion(this,screens,partial);
        return (screens?screenLift:seatSlide).sample(world.getTotalWorldTime()+partial);
    }
    public double screens(float partial){return mechanism(true,partial);}
    public double seatSlide(float partial){return mechanism(false,partial);}
    public Vec3d seatLocation(){return seatLocation(0);}
    public Vec3d seatLocation(float partial){return data().seat==null?null:data().seat.addVector(0,0,seatSlide(partial));}
    public double visualDetent(String id,float partial){
        if(id.equals("screen_lift_button")||id.equals("seat_slide_button")){double remaining=(id.equals("screen_lift_button")?screenButtonUntil:seatButtonUntil)-(world.getTotalWorldTime()+partial);return remaining>0?Math.min(1,remaining/4)*3:0;}
        if(id.equals("seat_assembly"))return seatSlide(partial)*3;
        if(id.equals("screen_bank"))return screens(partial)*3;
        Control c=control(id);return c==null?0:c.isThrottle()?c.step():c.level/5D;
    }
    public AxisAlignedBB posedBox(AxisAlignedBB box){int part=data().moving.getOrDefault(box,0);return part==1?box.offset(0,0,seatSlide(0)):part==2?box.offset(0,-.75*screens(0),0):box;}
    private boolean controlClient(){return world==null||(world instanceof VehicleWorld?((VehicleWorld)world).parent.isRemote:world.isRemote);}
    public boolean toggleSeat(net.minecraft.entity.player.EntityPlayer actor){
        seatBlockReason="";if(!design.equals("cockpit")||controlClient())return false;
        if(!com.vandorlabs.cockpit.CockpitReservations.clear(this,actor,seatSlide.target()))return false;
        NBTTagCompound before=writeToNBT(new NBTTagCompound());
        seatSlide.toggle(world.getTotalWorldTime());seatButtonUntil=world.getTotalWorldTime()+8;
        try{com.vandorlabs.cockpit.CockpitReservations.claim(this);if(!(world instanceof VehicleWorld)||((VehicleWorld)world).craft.view.getTileEntity(pos)==this)changed();return true;}catch(IllegalArgumentException blocked){seatBlockReason=blocked.getMessage();readFromNBT(before);changed();if(actor!=null)actor.sendStatusMessage(new net.minecraft.util.text.TextComponentString(blocked.getMessage()),true);return false;}
    }
    public void toggleScreens(){if(design.equals("cockpit")&&!controlClient()){screenLift.toggle(world.getTotalWorldTime());screenButtonUntil=world.getTotalWorldTime()+8;if(world instanceof VehicleWorld)com.vandorlabs.vehicle.VehicleCockpits.refreshGeometry(((VehicleWorld)world).craft);changed();}}

    public int sideTexture(){return sideTexture;}
    public void setSideTexture(int value){
        if(value< -1 || value>=ScreenHousingTextures.IDS.length)return;
        sideTexture=value;changed();
    }
    public final List<Display> displays=new ArrayList<>();
    public final List<Control> controls=new ArrayList<>();
    public TileEntityCockpit(){initializeControls();}
    public TileEntityCockpit(String design){this();this.design=design;prepare();}
    public String design(){return design;}
    public CockpitData data(){return CockpitData.get(modelId(),getHeight());}
    private EnumFacing lastFacing=EnumFacing.NORTH;
    /** Removal and replacement can precede the renderer's final queued bounds query. */
    public boolean hasLiveBlock(){
        if(world==null || isInvalid() || !world.isBlockLoaded(pos) || world.getTileEntity(pos)!=this)return false;
        net.minecraft.block.Block block=world.getBlockState(pos).getBlock();
        return block instanceof com.vandorlabs.blocks.BlockCockpit && design.equals(((com.vandorlabs.blocks.BlockCockpit)block).design)
            || block instanceof com.vandorlabs.blocks.BlockCockpitPeripheral && design.equals(((com.vandorlabs.blocks.BlockCockpitPeripheral)block).design);
    }
    public EnumFacing facing(){
        if(hasLiveBlock())lastFacing=world.getBlockState(pos).getValue(com.vandorlabs.blocks.BlockVandorDirectional.FACING);
        return lastFacing;
    }
    public double seatHeight(){
        double height=data().riderY+.725;
        if(world==null||data().seat==null||design.equals("chair_siderests"))return height;
        // The seat straddles the seam of a two-wide cockpit. Either canopy column can cover the head.
        Vec3d seat=CockpitData.rotate(seatLocation(),facing());
        int y=pos.getY()+1;
        int left=net.minecraft.util.math.MathHelper.floor(pos.getX()+seat.x-.25);
        int right=net.minecraft.util.math.MathHelper.floor(pos.getX()+seat.x+.25);
        int front=net.minecraft.util.math.MathHelper.floor(pos.getZ()+seat.z-.25);
        int back=net.minecraft.util.math.MathHelper.floor(pos.getZ()+seat.z+.25);
        double closed=0;
        for(int x=left;x<=right;x++)for(int z=front;z<=back;z++){
            TileEntityCanopy glass=TileEntityCanopy.at(world,new BlockPos(x,y,z));
            if(glass==null||glass.block()==null||!"long_canopy".equals(glass.block().kind))continue;
            TileEntityCanopy owner=glass.owner();
            if(owner.large.angle==2)closed=Math.max(closed,1-owner.progress);
        }
        return height-closed*2/16D;
    }
    private void prepare(){
        if(!displays.isEmpty())return;
        for(CockpitData.Surface surface:data().surfaces){
            Display display=new Display(surface.id,surface.role);
            display.texture=defaultTexture(surface);
            displays.add(display);
            for(int row=0;row<3;row++){Control c=new Control(surface.id+"/"+row);controls.add(c);}
        }
        for(String part:CockpitData.get(design,getHeight()).controls){Control c=new Control(part);c.kind=1;controls.add(c);}
        // Append extra rows after the legacy controls to preserve existing control indices.
        for(Display d:displays)for(int row=3;row<d.maxRows();row++)controls.add(new Control(d.id+"/"+row));
    }
    private int defaultTexture(CockpitData.Surface surface){
        if("touch".equals(surface.role))return ScreenHousingTextures.screenIndex("console_inputs/"+com.vandorlabs.screen.CockpitArtworkDefaults.keyboard(surface.id)+"_static");
        return design.equals("yoke_screen")||surface.id.equals("screen_center")?TileEntityAnimatedScreenSelector.VEHICLE_SURFACE:ScreenHousingTextures.screenIndex(surface.id.equals("screen_left")?"bridge_bare_pilot_static":"bridge_bare_engineering_static");
    }
    public boolean configureRows(int index,NBTTagList rows){
        return configureRows(index,rows,false);
    }
    public boolean configureRows(int index,NBTTagList rows,boolean bottom){
        if(index<0||index>=displays.size())return false;Display d=displays.get(index);
        if(bottom&&!d.split||rows.tagCount()>d.panelCapacity())return false;
        int base=bottom?3:0;
        for(int i=0;i<rows.tagCount();i++){NBTTagCompound row=rows.getCompoundTagAt(i);int kind=row.getInteger("Kind"),min=row.getInteger("Min"),max=row.getInteger("Max");if(row.getString("Label").length()>24||kind<0||kind>3||min<0||min>13||max<min+2||max>15)return false;ChannelData.read(row,0);}
        boolean placed=ordinary();if(placed)RedstoneChannels.beginTransfer(world);
        try{
            if(placed)for(int i=0;i<d.panelCapacity();i++)RedstoneChannels.unregister(control(d.id+"/"+(base+i)));
            if(bottom)d.bottomRows=rows.tagCount();else d.rows=rows.tagCount();
            int count=rows.tagCount();
            for(int i=0;i<d.panelCapacity();i++){
                Control c=control(d.id+"/"+(base+i));NBTTagCompound row=i<count?rows.getCompoundTagAt(i):new NBTTagCompound();int previousKind=c.kind;c.kind=row.getInteger("Kind");c.label=row.getString("Label");c.min=i<count?row.getInteger("Min"):5;c.max=i<count?row.getInteger("Max"):15;
                if(i>=count||previousKind!=c.kind){c.level=0;c.until=0;c.levels.clear();}
                c.setRedstoneChannels(i<count?ChannelData.read(row,0):ChannelList.EMPTY);
                if(placed)RedstoneChannels.register(c);
            }
            d.setChoice(bottom,TileEntityAnimatedScreenSelector.REDSTONE_SURFACE);changed();return true;
        }finally{if(placed)RedstoneChannels.endTransfer(world);}
    }
    public void sharedTransmitterChanged(){
        if(world instanceof VehicleWorld){VehicleWorld view=(VehicleWorld)world;if(view.craft!=null&&!view.parent.isRemote)view.craft.signals.cockpitChanged(this);}
        else if(world!=null&&!world.isRemote){RedstoneChannels.beginTransfer(world);try{for(Control control:controls)RedstoneChannels.unregister(control);for(Control control:controls)RedstoneChannels.register(control);}finally{RedstoneChannels.endTransfer(world);}}
        changed();
    }
    public Control control(String id){prepare();for(Control c:controls)if(c.id.equals(id))return c;return null;}
    public Display display(String id){prepare();for(Display d:displays)if(d.id.equals(id))return d;return null;}
    private int publishedLocalOutput;
    public void changed(){
        markDirty();if(world==null)return;
        net.minecraft.block.state.IBlockState state=world.getBlockState(pos);world.notifyBlockUpdate(pos,state,state,3);
        if(!world.isRemote){int next=com.vandorlabs.redstone.TransmitterSlots.localOutput(world,pos);if(next!=publishedLocalOutput){publishedLocalOutput=next;com.vandorlabs.redstone.TransmitterSlots.notifyLocalOutput(this);}}
    }
    private boolean ordinary(){return world!=null && !world.isRemote && !(world instanceof VehicleWorld);}
    @Override public void onLoad(){super.onLoad();prepare();if(ordinary())DeferredTileLoad.schedule(this,()->{for(Control c:controls)RedstoneChannels.register(c);});}
    @Override public void invalidate(){if(ordinary())for(Control c:controls)RedstoneChannels.unregister(c);super.invalidate();}
    @Override public void onChunkUnload(){if(ordinary())for(Control c:controls)RedstoneChannels.unregister(c);super.onChunkUnload();}
    public boolean expire(long now){boolean changed=false;for(Control c:controls)if(c.until>0 && now>=c.until){c.until=0;c.level=0;if(ordinary())RedstoneChannels.inputChanged(c);changed=true;}if(changed)changed();return changed;}
    public void updatePower(){boolean dirty=false;for(Display d:displays){boolean powered=false;ChannelList channels=d.receiveChannels();if(d.activation()!=0)for(int i=0;i<channels.size();i++)if(RedstoneChannels.level(world,pos,channels.get(i))>0){powered=true;break;}boolean active=channels.isEmpty()||d.activation()==0||powered==(d.activation()==1);if(active!=d.active){d.active=active;dirty=true;}}if(dirty)changed();}
    @Override public void update(){prepare();if(world==null || world.isRemote)return;expire(world.getTotalWorldTime());updatePower();if(design.equals("cockpit")){com.vandorlabs.cockpit.CockpitReservations.tick(this);}if(data().seat!=null)super.update();}
    public boolean use(Vec3d start,Vec3d end){return use(start,end,null);}
    public boolean use(Vec3d start,Vec3d end,net.minecraft.entity.player.EntityPlayer actor){
        return use(start,end,actor,false);
    }
    public boolean useEmergencyPark(Vec3d start,Vec3d end,net.minecraft.entity.player.EntityPlayer actor){
        return com.vandorlabs.vehicle.VehicleStatus.offersEmergencyPark(world,actor)&&use(start,end,actor,true);
    }
    private boolean use(Vec3d start,Vec3d end,net.minecraft.entity.player.EntityPlayer actor,boolean emergencyOnly){
        prepare();start=CockpitData.unrotate(start,facing());end=CockpitData.unrotate(end,facing());
        int button=emergencyOnly?0:mechanismButton(start,end);
        if(button==1){toggleScreens();return true;}
        if(button==2){toggleSeat(actor);return true;}
        Touch hit=touch(start,end);
        if(hit==null)return false;
        if(hit.lever!=null){
            if(emergencyOnly)return false;
            Control c=control(hit.lever.id);c.activate(c.nextColumn());return true;
        }
        CockpitData.Surface nearest=hit.plane;
        Display screen=display(nearest.id);
        int choice=hit.choice;
        if(com.vandorlabs.screen.VehicleInstrument.interactive(choice)){
            int action=hit.action;
            if(emergencyOnly!=(action==com.vandorlabs.vehicle.VehicleStatus.EMERGENCY_PARK_ACTION))return false;
            if(action>=0)com.vandorlabs.vehicle.VehicleStatus.activate(world,pos,actor,action);
            return true;
        }
        if(com.vandorlabs.screen.VehicleInstrument.includes(choice))return !emergencyOnly;
        if(!emergencyOnly&&(choice==TileEntityAnimatedScreenSelector.REDSTONE_SURFACE||"touch".equals(nearest.role)&&choice>=0)){
            com.vandorlabs.cockpit.CockpitScreenLayout layout=new com.vandorlabs.cockpit.CockpitScreenLayout(nearest,screen.count(hit.bottom));
            if(layout.rows==0)return true;
            Control c=control(nearest.id+"/"+((hit.bottom?3:0)+layout.row(hit.v)));
            c.activate(c.kind==1?layout.sliderColumn(hit.u):hit.u);
            return true;
        }
        return false;
    }
    private int mechanismButton(Vec3d start,Vec3d end){
        if(!design.equals("cockpit"))return 0;
        double slide=seatSlide(0);
        Vec3d a=start.addVector(0,0,-slide),b=end.addVector(0,0,-slide);
        if(new AxisAlignedBB(26.35/16,10.45/16,1.3/16,28.65/16,11.0/16,2.8/16).calculateIntercept(a,b)!=null)return 1;
        return new AxisAlignedBB(2.8/16,10.45/16,9.6/16,5.1/16,11.0/16,11.1/16).calculateIntercept(a,b)!=null?2:0;
    }
    private static final class Touch {
        CockpitData.Surface plane;
        ControlHit lever;
        boolean bottom;
        double u,v;
        int choice,action=-1;
    }
    /** Resolve the same visible control for the pilot's crosshair and for activation. */
    private Touch touch(Vec3d start,Vec3d end){
        CockpitData.Surface nearest=null;
        double[] uv=null;
        for(CockpitData.Surface plane:data().surfaces){
            Display d=display(plane.id);
            boolean touch="touch".equals(plane.role);
            if(!d.active||!(d.split||touch&&d.texture>=0||d.texture<=TileEntityAnimatedScreenSelector.REDSTONE_SURFACE))continue;
            double lift="screen".equals(plane.role)?-.75*screens(0):0;
            double slide=design.equals("cockpit")&&plane.id.equals("touch_right_keyboard")?seatSlide(0):0;
            double[] candidate=plane.hit(start.addVector(0,-lift,-slide),end.addVector(0,-lift,-slide));
            if(candidate==null||uv!=null&&candidate[2]>=uv[2])continue;
            if("screen".equals(plane.role)&&plane.origin.y+plane.u.y*candidate[0]+plane.v.y*candidate[1]+lift<10.5/16)continue;
            nearest=plane;uv=candidate;
        }
        ControlHit lever=controlHitLocal(start,end);
        if(lever!=null&&(uv==null||lever.distance<start.squareDistanceTo(end)*uv[2]*uv[2])){
            Touch hit=new Touch();hit.lever=lever;return hit;
        }
        if(nearest==null)return null;
        Touch hit=new Touch();
        Display d=display(nearest.id);
        hit.bottom=d.split&&uv[1]<.5;
        hit.plane=d.split?nearest.half(hit.bottom):nearest;
        hit.u=uv[0];hit.v=d.split?uv[1]*2-(hit.bottom?0:1):uv[1];
        hit.choice=d.choice(hit.bottom);
        if(com.vandorlabs.screen.VehicleInstrument.interactive(hit.choice)){
            int height=com.vandorlabs.screen.VehicleInstrument.forChoice(hit.choice).cockpitHeight(d.split,"touch".equals(nearest.role),0);
            hit.action=com.vandorlabs.vehicle.VehicleStatus.panelAction(hit.choice,height,hit.u*128,(1-hit.v)*height);
        }
        return hit;
    }
    public int pointedMode(Vec3d start,Vec3d end){
        prepare();start=CockpitData.unrotate(start,facing());end=CockpitData.unrotate(end,facing());
        if(mechanismButton(start,end)!=0)return -1;
        Touch hit=touch(start,end);
        if(hit==null||hit.plane==null||com.vandorlabs.screen.VehicleInstrument.forChoice(hit.choice)!=com.vandorlabs.screen.VehicleInstrument.STATUS)return -1;
        return com.vandorlabs.vehicle.VehicleStatus.modeForAction(hit.action);
    }
    /** Cosmetic dialog navigation uses the same posed screen planes and grip rays as interaction. */
    public int configurationPage(Vec3d start,Vec3d end){
        prepare();start=CockpitData.unrotate(start,facing());end=CockpitData.unrotate(end,facing());
        int base=(data().seat==null?0:1)+1,index=-1;double distance=Double.POSITIVE_INFINITY;
        for(int i=0;i<data().surfaces.size();i++){
            CockpitData.Surface surface=data().surfaces.get(i);double lift="screen".equals(surface.role)?-.75*screens(0):0,slide=design.equals("cockpit")&&surface.id.equals("touch_right_keyboard")?seatSlide(0):0;
            double[] hit=surface.hit(start.addVector(0,-lift,-slide),end.addVector(0,-lift,-slide));
            if(hit!=null&&("screen".equals(surface.role)&&surface.origin.y+surface.u.y*hit[0]+surface.v.y*hit[1]+lift<10.5/16))continue;
            if(hit!=null){double d=start.squareDistanceTo(start.add(end.subtract(start).scale(hit[2])));if(d<distance){distance=d;index=i;}}
        }
        ControlHit grip=controlHitLocal(start,end);
        if(grip!=null&&grip.distance<distance){for(int i=0;i<controls.size();i++)if(controls.get(i).id.equals(grip.id))return base+displays.size()+i;}
        return index<0?0:base+index;
    }
    private static final class ControlHit {String id;Vec3d point;double distance;ControlHit(String id,Vec3d point,double distance){this.id=id;this.point=point;this.distance=distance;}}
    private ControlHit controlHitLocal(Vec3d start,Vec3d end){
        ControlHit nearest=null;
        for(Map.Entry<String,Vec3d> part:data().pivots.entrySet()){
            boolean throttle=part.getKey().startsWith("throttle_");
            Vec3d p=part.getValue().addVector(0,0,seatSlide(0)-(throttle?0:control(part.getKey()).level/5D/16)),a=start.subtract(p),b=end.subtract(p);
            double angle=throttle?Math.toRadians(22.5-control(part.getKey()).step()*22.5):0,c=Math.cos(angle),s=Math.sin(angle);
            if(throttle){a=new Vec3d(a.x,a.y*c+a.z*s,a.z*c-a.y*s);b=new Vec3d(b.x,b.y*c+b.z*s,b.z*c-b.y*s);}
            AxisAlignedBB bounds=throttle?new AxisAlignedBB(-.075,-.025,-.078,.075,.335,.078):new AxisAlignedBB(-.04,-.03,-.047,.04,.15,.047);RayTraceResult hit=bounds.calculateIntercept(a,b);
            if(hit!=null){Vec3d v=hit.hitVec;Vec3d point=(throttle?new Vec3d(v.x,v.y*c-v.z*s,v.y*s+v.z*c):v).add(p);double distance=start.squareDistanceTo(point);if(nearest==null||distance<nearest.distance)nearest=new ControlHit(part.getKey(),point,distance);}
        }
        return nearest;
    }
    /** Actual grip targeting is shared with activation, including from a seated eye. */
    public RayTraceResult controlRay(Vec3d start,Vec3d end){ControlHit hit=controlHitLocal(CockpitData.unrotate(start,facing()),CockpitData.unrotate(end,facing()));return hit==null?null:new RayTraceResult(CockpitData.rotate(hit.point,facing()),EnumFacing.UP,pos);}
    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag){
        super.writeToNBT(tag);screenLift.write(tag,"CockpitScreenLift");seatSlide.write(tag,"CockpitSeatSlide");tag.setLong("CockpitScreenButton",screenButtonUntil);tag.setLong("CockpitSeatButton",seatButtonUntil);tag.setString("CockpitDesign",design);tag.setInteger("CockpitThrottles",throttleCount);tag.setInteger("CockpitSideTexture",sideTexture);prepare();
        NBTTagList screens=new NBTTagList();for(Display d:displays)screens.appendTag(d.write());tag.setTag("CockpitDisplays",screens);
        NBTTagList outputs=new NBTTagList();for(Control c:controls)outputs.appendTag(c.write());tag.setTag("CockpitControls",outputs);return tag;
    }
    @Override public void readFromNBT(NBTTagCompound tag){
        tag=com.vandorlabs.redstone.TransmitterSlots.normalize(tag);
        if(ordinary())for(Control c:controls)RedstoneChannels.unregister(c);
        super.readFromNBT(tag);design=tag.hasKey("CockpitDesign",8)?tag.getString("CockpitDesign"):design;CockpitData.get(design);
        screenLift.read(tag,"CockpitScreenLift");seatSlide.read(tag,"CockpitSeatSlide");screenButtonUntil=tag.getLong("CockpitScreenButton");seatButtonUntil=tag.getLong("CockpitSeatButton");
        sideTexture=tag.hasKey("CockpitSideTexture",3)?tag.getInteger("CockpitSideTexture"):-1;
        if(sideTexture< -1 || sideTexture>=ScreenHousingTextures.IDS.length)sideTexture=-1;
        throttleCount=tag.hasKey("CockpitThrottles",3)&&tag.getInteger("CockpitThrottles")==1?1:2;
        displays.clear();controls.clear();prepare();
        NBTTagList screens=tag.getTagList("CockpitDisplays",10);for(int i=0;i<Math.min(32,screens.tagCount());i++){NBTTagCompound saved=screens.getCompoundTagAt(i);Display d=display(saved.getString("Id"));if(d!=null)d.read(saved);}
        NBTTagList outputs=tag.getTagList("CockpitControls",10);for(int i=0;i<Math.min(64,outputs.tagCount());i++){NBTTagCompound saved=outputs.getCompoundTagAt(i);Control c=control(saved.getString("Id"));if(c!=null)c.read(saved);}
        initializeControls();if(ordinary() && world.getTileEntity(pos)==this)for(Control c:controls)RedstoneChannels.register(c);
    }
    @Override public AxisAlignedBB getRenderBoundingBox(){return hasLiveBlock()?CockpitData.rotate(data().bounds,facing()).offset(pos).grow(.05):new AxisAlignedBB(pos);}
    public final class Control implements RedstoneChannelLatch {
        public final String id;
        public String label="";
        public ChannelList channels=ChannelList.EMPTY;
        public int kind,level,min=5,max=15;
        public long until;
        private final Map<Integer,Integer> levels=new HashMap<>();
        Control(String id){this.id=id;}
        public String transmitterSlot(){return "main";}
        /** Explicit targets stay independent; an empty target uses the shared module defaults. */
        public ChannelList targets(){return channels.isEmpty()?com.vandorlabs.redstone.TransmitterSlots.channels(this):channels;}
        public ChannelList transmittedChannels(){return kind==3?ChannelList.EMPTY:targets();}
        public TileEntity channelTile(){return TileEntityCockpit.this;}
        public int getRedstoneChannel(){return targets().first();}
        public ChannelList getRedstoneChannels(){return targets();}
        public void setRedstoneChannel(int channel){setRedstoneChannels(ChannelList.of(channel));}
        public void setRedstoneChannels(ChannelList next){ChannelList before=targets();channels=next;ChannelList effective=targets();levels.keySet().removeIf(channel->!effective.contains(channel));for(int i=0;i<effective.size();i++)levels.putIfAbsent(effective.get(i),0);if(ordinary())RedstoneChannels.channelChanged(this,before);changed();}
        public void setKind(int value){if(isThrottle())value=1;if(value<0||value>(id.contains("/")?3:2)||kind==value)return;if(ordinary())RedstoneChannels.unregister(this);boolean pulse=kind>=2||value>=2;kind=value;if(pulse){level=0;until=0;levels.clear();for(int i=0;i<targets().size();i++)levels.put(targets().get(i),0);}if(ordinary())RedstoneChannels.register(this);changed();}
        public boolean active(){int slash=id.lastIndexOf('/');if(slash>=0){Display display=display(id.substring(0,slash));return display!=null&&display.rowActive(Integer.parseInt(id.substring(slash+1)));}return !id.equals("throttle_right")||throttleCount==2;}
        public boolean hasLocalRedstoneSignal(){if(!active()||kind==3)return false;if(kind==2||targets().isEmpty())return level>0;for(int i=0;i<targets().size();i++)if(latchedLevel(targets().get(i))>0)return true;return false;}
        public boolean hasLocalRedstoneSignal(int channel){return localSignalLevel(channel)>0;}
        public int localSignalLevel(int channel){return active()&&kind!=3?(kind==2?level:latchedLevel(channel)):0;}
        public boolean isChannelLatch(){return active()&&kind<2;}
        public int latchedLevel(int channel){return levels.getOrDefault(channel,level);}
        public ChannelList latchedChannels(){int[] active=new int[targets().size()];int count=0;for(int i=0;i<targets().size();i++)if(latchedLevel(targets().get(i))>0)active[count++]=targets().get(i);return ChannelList.of(Arrays.copyOf(active,count));}
        public boolean latchOn(){if(targets().isEmpty())return level>0;for(int i=0;i<targets().size();i++)if(latchedLevel(targets().get(i))==0)return false;return true;}
        public void applyLinkedLatch(boolean on){applyLinkedChannels(on?targets():ChannelList.EMPTY);}
        public void applyLinkedChannels(ChannelList active){Map<Integer,Integer> next=new HashMap<>();for(int i=0;i<targets().size();i++)next.put(targets().get(i),active.contains(targets().get(i))?15:0);applyLinkedLevels(next);}
        public void applyLinkedLevels(Map<Integer,Integer> next){if(!levels.equals(next)){levels.clear();levels.putAll(next);markDirty();}}
        public void setChannelSignal(boolean ignored){int strongest=0;for(int i=0;i<targets().size();i++)strongest=Math.max(strongest,RedstoneChannels.level(world,pos,targets().get(i)));setChannelLevel(strongest);}
        public void setChannelLevel(int aggregate){if(kind==2||kind!=3&&targets().isEmpty())return;int next=kind==1||kind==3?aggregate:RedstoneChannels.allPowered(world,pos,targets())?15:0;if(level!=next){level=next;changed();}}
        public boolean isThrottle(){return id.startsWith("throttle_");}
        public boolean isArmrest(){return id.startsWith("slider_");}
        public int step(){return com.vandorlabs.tiles.TileEntitySignalControl.stepForLevel(level,min,max);}
        public int sliderLevel(int segment){if(isThrottle())return TileEntitySignalControl.levelForStep(segment,min,max);return segment==0?0:min+(max-min)*(Math.max(1,Math.min(3,segment))-1)/2;}
        public double nextColumn(){int segment=0;for(int i=1;i<4;i++)if(Math.abs(sliderLevel(i)-level)<Math.abs(sliderLevel(segment)-level))segment=i;return ((segment+1)%4)/3D;}
        /** Set the owned state before consumers can clone a carried mechanism's snapshot. */
        public void setLocalLevel(int next){level=Math.max(0,Math.min(15,next));until=kind==2?world.getTotalWorldTime()+20:0;if(kind!=2)for(int i=0;i<targets().size();i++)levels.put(targets().get(i),level);}
        public void activate(double column){
            if(kind==3)return;
            int next=(kind==1||isThrottle())?sliderLevel(Math.max(0,Math.min(3,(int)Math.round(column*3)))):kind==2?15:(targets().isEmpty()?level>0:RedstoneChannels.allPowered(world,pos,targets()))?0:15;
            if(world instanceof VehicleWorld&&!((VehicleWorld)world).parent.isRemote&&((VehicleWorld)world).craft!=null){((VehicleWorld)world).craft.signals.activateCockpit(this,next);return;}
            setLocalLevel(next);if(ordinary()){if(isChannelLatch())RedstoneChannels.latchLevelChanged(this,next);else RedstoneChannels.inputChanged(this);}changed();
        }
        public NBTTagCompound write(){NBTTagCompound tag=new NBTTagCompound();tag.setString("Id",id);tag.setString("Label",label);ChannelData.write(tag,channels);tag.setInteger("Min",min);tag.setInteger("Max",max);tag.setInteger("Kind",kind);tag.setInteger("Level",level);tag.setLong("Until",until);ChannelList bank=targets();tag.setIntArray("LevelChannels",bank.toArray());int[] saved=new int[bank.size()];for(int i=0;i<saved.length;i++)saved[i]=latchedLevel(bank.get(i));tag.setIntArray("Levels",saved);return tag;}
        public void read(NBTTagCompound tag){label=tag.getString("Label");if(label.length()>32)label=label.substring(0,32);channels=ChannelData.read(tag,0);min=tag.hasKey("Min",3)?Math.max(0,Math.min(13,tag.getInteger("Min"))):5;max=tag.hasKey("Max",3)?Math.max(min+2,Math.min(15,tag.getInteger("Max"))):15;kind=Math.max(0,Math.min(id.contains("/")?3:2,tag.getInteger("Kind")));level=Math.max(0,Math.min(15,tag.getInteger("Level")));until=Math.max(0,tag.getLong("Until"));levels.clear();int[] saved=tag.getIntArray("Levels");ChannelList bank=ChannelData.read(tag,"LevelChannels",channels);for(int i=0;i<bank.size();i++)levels.put(bank.get(i),i<saved.length?Math.max(0,Math.min(15,saved[i])):level);if(isThrottle()){kind=1;until=0;if(!TileEntitySignalControl.validLimits(min,max)){min=5;max=15;}}}
    }
    public static final class Display {
        public final String id,role;
        public int texture=-1,bottomTexture=-1,speed=1,gate,rows=3,bottomRows=3;
        // Preserve the representation of old captured cockpit displays until edited.
        private boolean bottomRowsPresent=true;
        public boolean split;
        public int panelCapacity(){return split?3:maxRows();}
        public int count(boolean bottom){return Math.min(panelCapacity(),bottom?bottomRows:rows);}
        public int choice(boolean bottom){return bottom?bottomTexture:texture;}
        public void setChoice(boolean bottom,int value){if(bottom)bottomTexture=value;else texture=value;}
        public boolean rowActive(int row){
            boolean bottom=split&&row>=3;
            return choice(bottom)==TileEntityAnimatedScreenSelector.REDSTONE_SURFACE&&(bottom?row-3:row)<count(bottom);
        }
        private static int validChoice(int choice){
            return choice>=TileEntityAnimatedScreenSelector.REDSTONE_SURFACE&&choice<ScreenHousingTextures.IDS.length
                ||com.vandorlabs.screen.VehicleInstrument.includes(choice)?choice:-1;
        }
        public boolean animated=true,inverted,active=true;
        private ChannelList receiveChannels;
        private int receiverGate=-1;
        private int activation=-1;
        public ChannelList receiveChannels(){if(receiveChannels==null||receiverGate!=gate){receiveChannels=ChannelList.of(gate);receiverGate=gate;}return receiveChannels;}
        public int activation(){return activation<0?(gate==0?0:inverted?2:1):activation;}
        public void receiver(ChannelList channels,int mode){if(channels==null||mode<0||mode>2)throw new IllegalArgumentException("Invalid cockpit receiver");gate=channels.first();receiveChannels=channels;receiverGate=gate;inverted=mode==2;activation=mode;}

        Display(String id,String role){this.id=id;this.role=role;}
        public int maxRows(){return "screen".equals(role)?6:3;}
        public NBTTagCompound write(){NBTTagCompound tag=new NBTTagCompound();tag.setString("Id",id);tag.setInteger("Texture",texture);if(split)tag.setBoolean("Split",true);if(bottomTexture!=-1)tag.setInteger("BottomTexture",bottomTexture);if(bottomRowsPresent||bottomRows!=3)tag.setInteger("BottomRows",bottomRows);tag.setInteger("Rows",rows);tag.setInteger("Speed",speed);tag.setInteger("Gate",gate);tag.setBoolean("Animated",animated);tag.setBoolean("Inverted",inverted);tag.setBoolean("Active",active);if(receiveChannels().size()>1)tag.setIntArray("ReceiveChannels",receiveChannels().toArray());if(activation()!=(gate==0?0:inverted?2:1))tag.setInteger("Activation",activation());return tag;}
        public void read(NBTTagCompound tag){rows=tag.hasKey("Rows",3)?Math.max(0,Math.min(maxRows(),tag.getInteger("Rows"))):3;texture=validChoice(tag.getInteger("Texture"));split="screen".equals(role)&&tag.getBoolean("Split");bottomTexture=tag.hasKey("BottomTexture",3)?validChoice(tag.getInteger("BottomTexture")):-1;bottomRowsPresent=tag.hasKey("BottomRows");bottomRows=tag.hasKey("BottomRows",3)?Math.max(0,Math.min(3,tag.getInteger("BottomRows"))):3;speed=com.vandorlabs.animation.ScreenBehavior.clampSpeedIndex(tag.hasKey("Speed",3)?tag.getInteger("Speed"):1);gate=Math.max(0,tag.getInteger("Gate"));animated=tag.getBoolean("Animated");inverted=tag.getBoolean("Inverted");receiveChannels=tag.hasKey("ReceiveChannels",11)?ChannelData.read(tag,"ReceiveChannels",ChannelList.of(gate)):null;receiverGate=gate;activation=tag.hasKey("Activation",3)?Math.max(0,Math.min(2,tag.getInteger("Activation"))):-1;active=gate==0||activation()==0 || tag.getBoolean("Active");}
    }
}
