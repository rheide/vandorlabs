package com.vandorlabs.tiles;

import com.vandorlabs.render.DoorPanelSplit;
import com.vandorlabs.blocks.BlockConnectingDetailedDoor;
import com.vandorlabs.blocks.BlockSpaceDoor;
import com.vandorlabs.blocks.BlockVandorDoor;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** Appearance belongs to the placed door, not a separate registered block. */
public class TileEntitySpaceDoor extends TileEntitySlidingDoor {
    public final FrameAppearance frameAppearance=new FrameAppearance();
    private DoorGlassAppearance glassAppearance=DoorGlassAppearance.DEFAULT;
    public DoorGlassAppearance glassAppearance(){return glassAppearance;}
    public boolean supportsGlassAppearance(){return ScreenHousingTextures.reactorArtwork(faceTexture)||design==15||design==16||design==29;}
    public boolean hasGlassOverride(){return supportsGlassAppearance()&&glassAppearance.material!=DoorGlassAppearance.ORIGINAL;}
    public boolean opaqueGlass(){return hasGlassOverride()&&GlassMaterials.opaque(glassAppearance.material,glassAppearance.tint);}
    public void setGlassAppearance(DoorGlassAppearance appearance){if(appearance==null||glassAppearance.equals(appearance))return;glassAppearance=appearance;markDirty();if(world!=null)world.notifyBlockUpdate(pos,world.getBlockState(pos),world.getBlockState(pos),3);}


    // Runtime outlet ownership survives chunk reloads, but is excluded from itemSettings.
    private int waterOutlets;
    public int waterOutlets(){return waterOutlets;}
    public void setWaterOutlets(int mask){if(waterOutlets!=mask){waterOutlets=mask;markDirty();}}
    public final com.vandorlabs.blocks.ContainedFluids fluids=new com.vandorlabs.blocks.ContainedFluids(this);
    public static final String[] DESIGNS=com.vandorlabs.render.SpaceDoorModels.DESIGNS;
    public static final int FIRST_DOUBLE_DESIGN=com.vandorlabs.render.SpaceDoorModels.FIRST_DOUBLE_DESIGN,DEFAULT_LARGE_DESIGN=com.vandorlabs.render.SpaceDoorModels.DEFAULT_LARGE_DESIGN;
    public static final String[] DETAILS=com.vandorlabs.render.SpaceDoorModels.DETAILS;
    private static final ResourceLocation[] MOTION_MODELS = new ResourceLocation[4];
    private static final java.util.concurrent.atomic.AtomicReferenceArray<BlockSpaceDoor>
            RESOLVED_MODELS = new java.util.concurrent.atomic.AtomicReferenceArray<>(4);
    static {
        for (int i = 0; i < MOTION_MODELS.length; i++)
            MOTION_MODELS[i] = new ResourceLocation("vandorlabs",
                    modelId(2, (i & 2) != 0, (i & 1) != 0));
    }
    private int design=2, detail=1,faceTexture=-1;
    private boolean tileTexture;
    private int textureLayout=-1;
    public int getTextureLayout(){return textureLayout<0?(tileTexture?1:0):textureLayout;}
    public void setTextureLayout(int mode){if(!com.vandorlabs.render.TextureLayoutMode.valid(mode))throw new IllegalArgumentException("Invalid texture layout");if(getTextureLayout()==mode)return;tileTexture=mode==1;textureLayout=mode;markDirty();if(world!=null)world.notifyBlockUpdate(pos,world.getBlockState(pos),world.getBlockState(pos),3);}
    public boolean isTileTexture(){return tileTexture;}
    public void setTileTexture(boolean value){if(tileTexture==value)return;textureLayout=-1;tileTexture=value;markDirty();if(world!=null)world.notifyBlockUpdate(pos,world.getBlockState(pos),world.getBlockState(pos),2);}
    public int getFaceTexture(){return faceTexture;}
    public void setFaceTexture(int choice){faceTexture=choice<0?-1:ScreenHousingTextures.clamp(choice);markDirty();if(world!=null){IBlockState state=world.getBlockState(pos);world.notifyBlockUpdate(pos,state,state,2);}}

    private int slideDirection;
    private int irisBlades=5;
    // Old captured structures must round-trip without inventing a new default field.
    private boolean irisBladesPresent=true;
    public int irisBlades(){return irisBlades;}
    public boolean fullIris(){return slideDirection==com.vandorlabs.persistence.SpaceDoorData.IRIS_FULL;}
    public void setIrisBlades(int count){
        if(count<4||count>8||count==irisBlades)return;
        irisBlades=count;markDirty();
        if(world!=null){IBlockState state=world.getBlockState(pos);world.notifyBlockUpdate(pos,state,state,2);}
    }
    private int savedDirection(NBTTagCompound tag,int direction){
        if(direction==com.vandorlabs.persistence.SpaceDoorData.IRIS&&tag.getInteger("SpaceDoorSchema")<4&&tag.hasKey("DoorFaceTexture",3)){
            int choice=tag.getInteger("DoorFaceTexture");
            if(ScreenHousingTextures.irisArtwork(choice)&&ScreenHousingTextures.IDS[choice].endsWith("_full"))
                return com.vandorlabs.persistence.SpaceDoorData.IRIS_FULL;
        }
        return direction;
    }
    private void readIrisBlades(NBTTagCompound tag){
        irisBladesPresent=tag.hasKey("IrisBlades");
        int saved=tag.getInteger("IrisBlades");
        irisBlades=saved>=4&&saved<=8?saved:5;
    }
    private static final String FRAME_CORNERS_TAG = "DoorDiagonalFrame";
    private boolean framed=true, sliding;
    private boolean diagonalFrameCorners;
    private boolean middle, hinges=true, panel=true;
    /** 0 centre, 1 near edge, 2 far edge. */
    private int placementDepth = 1;
    private int panelMode=1,securityMode;
    private boolean securityToggled;
    public static int securityBehavior(int mode){return mode==1?3:mode==3?1:mode==4?2:0;}
    public static String securityLabel(int mode){return mode==0?"Off":TileEntityTokenSlot.behaviorName(securityBehavior(mode));}
    public boolean securityToggle(){return securityToggled;}
    void toggleCredential(){securityToggled=!securityToggled;BlockPos other=mate();net.minecraft.tileentity.TileEntity raw=other==null?null:world.getTileEntity(other);if(raw instanceof TileEntitySpaceDoor&&((TileEntitySpaceDoor)raw).securityMode()==4){TileEntitySpaceDoor paired=(TileEntitySpaceDoor)raw;paired.securityToggled=securityToggled;paired.securityChanged();}securityChanged();}
    private final TileEntityTokenSlot keyReader=new TileEntityTokenSlot(false).forDoor(this,0),rearKeyReader=new TileEntityTokenSlot(false).forDoor(this,1);
    boolean usableReader(net.minecraft.entity.player.EntityPlayer player){
        if(player==null||player.isDead||player.isSpectator())return false;
        if(world instanceof com.vandorlabs.vehicle.VehicleWorld){
            com.vandorlabs.vehicle.VehicleWorld view=(com.vandorlabs.vehicle.VehicleWorld)world;
            com.vandorlabs.vehicle.EntityGroundVehicle craft=view.craft;
            if(craft==null||craft.view!=view||craft.world!=view.parent||craft.isDead||craft.ownershipBlocked
                    ||craft.transferInProgress||player.world!=craft.world||view.getTileEntity(pos)!=this||!isSecurityRoot())return false;
            net.minecraft.util.math.Vec3d center=craft.toWorld(new net.minecraft.util.math.Vec3d(pos).addVector(.5,.5,.5),pos);
            return player.getDistanceSq(center.x,center.y,center.z)<=64;
        }
        return player.world==world&&usable(player);
    }
    public int panelMode(){return panel?panelMode==2&&getPlacementDepth()==0?2:1:0;}
    public void setPanelMode(int value){panelMode=Math.max(0,Math.min(getPlacementDepth()==0?2:1,value));panel=panelMode>0;markDirty();}
    public int securityMode(){return securityMode;}
    public boolean isSecurityRoot(){return isLowerDoor();}
    public TileEntityTokenSlot keyReader(){return keyReader(0);}
    public TileEntityTokenSlot keyReader(int side){TileEntityTokenSlot reader=side==1?rearKeyReader:keyReader;if(world!=null){reader.setWorld(world);reader.setPos(pos);}return reader;}
    public boolean hasReturningCredential(){return keyReader.returning()||rearKeyReader.returning();}
    public void tickReaders(){keyReader(0).scheduledTick();keyReader(1).scheduledTick();}
    private boolean readerOpen(){return panelMode()>0&&keyReader(0).getOutputLevel()>0||panelMode()==2&&keyReader(1).getOutputLevel()>0;}
    public int readerIndex(net.minecraft.util.math.Vec3d hit){
        if(panelMode()!=2)return 0;net.minecraft.util.EnumFacing front=world.getBlockState(pos).getValue(BlockVandorDoor.FACING);
        double x=hit.x-pos.getX(),z=hit.z-pos.getZ(),normal=front==net.minecraft.util.EnumFacing.SOUTH?z:front==net.minecraft.util.EnumFacing.NORTH?1-z:front==net.minecraft.util.EnumFacing.EAST?x:1-x;
        double first=(com.vandorlabs.render.SpaceDoorControlPanel.z0(isSliding(),getPlacementDepth()==2)+1.5)/16+positionOffset();return Math.abs(normal-first)<=Math.abs(normal-(1-first))?0:1;
    }
    public boolean readerHit(net.minecraft.util.math.Vec3d hit,net.minecraft.util.EnumFacing face){
        if(!hasPanel()||world==null)return false;
        IBlockState state=world.getBlockState(pos);if(!(state.getBlock() instanceof com.vandorlabs.blocks.BlockConfigurableSpaceDoor))return false;
        state=state.getBlock().getActualState(state,world,pos);net.minecraft.util.EnumFacing front=state.getValue(BlockVandorDoor.FACING);
        com.vandorlabs.render.SpaceDoorControlPanel.Side side=this instanceof TileEntityLargeProgrammableDoor?(isSliding()?com.vandorlabs.render.SpaceDoorControlPanel.Side.RIGHT:com.vandorlabs.render.SpaceDoorControlPanel.Side.LEFT):com.vandorlabs.blocks.BlockConfigurableSpaceDoor.panelSide(world,pos,state);
        if(side==com.vandorlabs.render.SpaceDoorControlPanel.Side.NONE||face!=(side==com.vandorlabs.render.SpaceDoorControlPanel.Side.RIGHT?front.rotateY():front.rotateYCCW()))return false;
        double x=hit.x-pos.getX(),z=hit.z-pos.getZ(),normal=front==net.minecraft.util.EnumFacing.SOUTH?z:front==net.minecraft.util.EnumFacing.NORTH?1-z:front==net.minecraft.util.EnumFacing.EAST?x:1-x;
        return com.vandorlabs.blocks.BlockConfigurableSpaceDoor.panelContains(this,normal,hit.y-pos.getY(),this instanceof TileEntityLargeProgrammableDoor?1.5:1);
    }
    public static int singleCompany(int mask){mask&=127;return (mask&1)!=0?127:Integer.lowestOneBit(mask);}
    public void configureSecurity(int mode,int mask){mask=singleCompany(mask);if(securityMode!=mode||keyReader.effectiveAllowed()!=(mask&127))securityToggled=false;securityMode=Math.max(0,Math.min(4,mode));if(securityMode>0&&panelMode()==0)setPanelMode(1);keyReader(0).configure(false,mask,securityBehavior(securityMode));keyReader(1).configure(false,mask,securityBehavior(securityMode));securityChanged();}
    public boolean securityOpen(){
        if(readerOpen())return true;BlockPos other=mate();net.minecraft.tileentity.TileEntity tile=other==null?null:world.getTileEntity(other);
        return tile instanceof TileEntitySpaceDoor&&((TileEntitySpaceDoor)tile).securityMode()>0&&((TileEntitySpaceDoor)tile).readerOpen();
    }
    void securityChanged(){
        markDirty();if(world==null||!keyReader().authoritative()||world.getTileEntity(pos)!=this)return;
        net.minecraft.block.state.IBlockState state=world.getBlockState(pos);
        if(world instanceof com.vandorlabs.vehicle.VehicleWorld){com.vandorlabs.vehicle.VehicleWorld view=(com.vandorlabs.vehicle.VehicleWorld)world;if(view.craft!=null)view.craft.signals.changed(pos);return;}
        if(state.getBlock() instanceof com.vandorlabs.blocks.BlockConfigurableSpaceDoor){((com.vandorlabs.blocks.BlockConfigurableSpaceDoor)state.getBlock()).updateRedstoneState(world,pos,state);BlockPos other=mate();if(other!=null){net.minecraft.block.state.IBlockState paired=world.getBlockState(other);if(paired.getBlock() instanceof com.vandorlabs.blocks.BlockConfigurableSpaceDoor)((com.vandorlabs.blocks.BlockConfigurableSpaceDoor)paired.getBlock()).updateRedstoneState(world,other,paired);}}
        world.notifyBlockUpdate(pos,state,state,2);
    }
    public boolean holdingCredential(net.minecraft.entity.player.EntityPlayer player,net.minecraft.util.EnumHand hand){return keyReader().accepts(player.getHeldItem(hand))||inventoryCredential(player,keyReader())!=null;}
    private net.minecraft.item.ItemStack inventoryCredential(net.minecraft.entity.player.EntityPlayer player,TileEntityTokenSlot reader){
        for(net.minecraft.item.ItemStack stack:player.inventory.mainInventory)if(reader.authorized(stack))return stack;
        net.minecraft.item.ItemStack off=player.getHeldItemOffhand();return reader.authorized(off)?off:null;
    }
    public boolean useSecurity(net.minecraft.entity.player.EntityPlayer player,net.minecraft.util.EnumHand hand){return useSecurity(player,hand,0);}
    public boolean useSecurity(net.minecraft.entity.player.EntityPlayer player,net.minecraft.util.EnumHand hand,int side){
        if(securityMode==0||side<0||side>1||side==1&&panelMode()!=2)return true;
        TileEntityTokenSlot reader=keyReader(side);if(!reader.authoritative()||!reader.isUsableByPlayer(player))return true;net.minecraft.item.ItemStack held=player.getHeldItem(hand);
        if(reader.isEmpty()&&!reader.authorized(held)){net.minecraft.item.ItemStack found=inventoryCredential(player,reader);if(found!=null)held=found;}
        if(held.isEmpty()){if(reader.isEmpty())reader.cycleLogo();else{net.minecraft.item.ItemStack item=reader.removeStackFromSlot(0);if(!player.inventory.addItemStackToInventory(item)&&!item.isEmpty())player.dropItem(item,false);}player.inventory.markDirty();player.inventoryContainer.detectAndSendChanges();return true;}
        if(!reader.accepts(held))return true;if(!reader.authorized(held)){reader.reject();return true;}if(!reader.isEmpty())return true;
        if(reader.behavior>=2)reader.insertToggle(player,held);else{net.minecraft.item.ItemStack inserted=held.copy();inserted.setCount(1);reader.setInventorySlotContents(0,inserted);if(!player.capabilities.isCreativeMode)held.shrink(1);}
        player.inventory.markDirty();player.inventoryContainer.detectAndSendChanges();return true;
    }
    private void writeSecurity(NBTTagCompound tag,boolean contents){tag.setInteger("DoorPanelMode",panelMode());tag.setInteger("DoorSecurityMode",securityMode);if(contents)tag.setBoolean("DoorSecurityToggled",securityToggled);tag.setInteger("DoorSecurityAllowed",keyReader.effectiveAllowed());if(contents){tag.setTag("DoorKeyReader",keyReader.writeToNBT(new NBTTagCompound()));tag.setTag("DoorRearKeyReader",rearKeyReader.writeToNBT(new NBTTagCompound()));}}
    private void readSecurity(NBTTagCompound tag){panelMode=tag.hasKey("DoorPanelMode",3)?Math.max(0,Math.min(2,tag.getInteger("DoorPanelMode"))):panel?1:0;securityMode=Math.max(0,Math.min(4,tag.getInteger("DoorSecurityMode")));securityToggled=tag.getBoolean("DoorSecurityToggled");if(tag.hasKey("DoorKeyReader",10))keyReader.readFromNBT(tag.getCompoundTag("DoorKeyReader"));else keyReader.configure(false,tag.hasKey("DoorSecurityAllowed",3)?tag.getInteger("DoorSecurityAllowed")&127:127,securityBehavior(securityMode));if(tag.hasKey("DoorRearKeyReader",10))rearKeyReader.readFromNBT(tag.getCompoundTag("DoorRearKeyReader"));else rearKeyReader.configure(false,tag.hasKey("DoorSecurityAllowed",3)?tag.getInteger("DoorSecurityAllowed")&127:127,securityBehavior(securityMode));keyReader.configure(false,singleCompany(keyReader.effectiveAllowed()),securityBehavior(securityMode));rearKeyReader.configure(false,singleCompany(rearKeyReader.effectiveAllowed()),securityBehavior(securityMode));}
    private int trigger=com.vandorlabs.persistence.SpaceDoorData.TRIGGER_DISABLED;
    public int getTrigger() { return trigger; }
    public boolean hasHinges() { return hinges; }
    public boolean hasPanel() { return panel; }
    private boolean migrateLegacyMotion;
    public boolean isMiddle() { migrateLegacyMotion(); return middle; }
    public static final double MIDDLE_OFFSET = -5.24/16.0;
    public int getDesign() { return design; }
    public int getDetail() { return detail; }
    public boolean isFramed() { return framed; }
    public boolean diagonalFrame() {
        return diagonalFrameCorners && acceptsDiagonalFrame(framed, isSliding(), slideDirection);
    }
    public boolean diagonalFrameCorners() { return diagonalFrameCorners; }
    public static boolean acceptsDiagonalFrame(boolean framed, boolean sliding, int direction) {
        return framed && (!sliding || DoorPanelSplit.forDirection(direction) != DoorPanelSplit.IRIS);
    }
    public void setDiagonalFrame(boolean diagonal) {
        if (diagonalFrameCorners == diagonal) return;
        diagonalFrameCorners = diagonal;
        if (this instanceof TileEntityLargeProgrammableDoor)
            ((TileEntityLargeProgrammableDoor)this).invalidateJoin();
        dropChunkState();
        markDirty();
        if (world != null) {
            IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    private void writeFrameCorners(NBTTagCompound tag) {
        if (diagonalFrameCorners) tag.setBoolean(FRAME_CORNERS_TAG, true);
        else tag.removeTag(FRAME_CORNERS_TAG);
    }
    private static boolean readFrameCorners(NBTTagCompound tag) {
        return tag.hasKey(FRAME_CORNERS_TAG, 1) && tag.getByte(FRAME_CORNERS_TAG) == 1;
    }
    public boolean isSliding() { migrateLegacyMotion(); return sliding; }
    public int getSlideDirection() { return slideDirection; }
    public static boolean validSlideDirection(int value) { return com.vandorlabs.persistence.SpaceDoorData.validDirection(value,true); }
    private com.vandorlabs.animation.DoorAnimation irisMotion;
    public int closingTicks(){return openingTicks();}
    public int openingTicks(){
        int ordinary=this instanceof TileEntityLargeProgrammableDoor?12:9;
        if(panelSplit()!=DoorPanelSplit.IRIS)return ordinary;
        return fullIris()?ordinary*4:ordinary*3/2;
    }
    public int irisStep(boolean open){
        if(irisMotion==null||irisMotion.duration()!=openingTicks())irisMotion=new com.vandorlabs.animation.DoorAnimation(openingTicks(),closingTicks());
        return (int)Math.round(com.vandorlabs.render.IrisShutter.STEPS*irisMotion.sample(open,world.getTotalWorldTime()));
    }
    public void irisTarget(boolean previous,boolean next){
        if(previous!=next&&panelSplit()==DoorPanelSplit.IRIS){irisStep(previous);irisStep(next);}
    }
    public java.util.List<com.vandorlabs.render.LargeDoorGeometry.Box> irisCollision(EnumFacing face,int width,int height,int column,int row,int columns,int rows,int step){
        java.util.List<com.vandorlabs.render.LargeDoorGeometry.Box> boxes=new java.util.ArrayList<>();
        int w=width*columns,h=height*rows,d=Math.min(w,h);
        boolean frame=diagonalFrame();
        int[] occupied=frame?null:com.vandorlabs.render.IrisShutter.rows(fullIris(),irisBlades,step,w,h);
        for(int y=0;y<32;y++)for(int x=0;x<32;){
            int strip=frame?com.vandorlabs.render.IrisShutter.frameRow(y):occupied[y];
            int start=x++;
            if((strip&(1<<start))==0)continue;
            while(x<32&&(strip&(1<<x))!=0)x++;
            double x0=(frame?com.vandorlabs.render.IrisShutter.frameCoordinate(start,w,d):com.vandorlabs.render.IrisShutter.coordinate(start,w,fullIris()?w:d))/columns-column;
            double x1=(frame?com.vandorlabs.render.IrisShutter.frameCoordinate(x,w,d):com.vandorlabs.render.IrisShutter.coordinate(x,w,fullIris()?w:d))/columns-column;
            double y0=(frame?com.vandorlabs.render.IrisShutter.frameCoordinate(y,h,d):com.vandorlabs.render.IrisShutter.coordinate(y,h,fullIris()?h:d))/rows-row;
            double y1=(frame?com.vandorlabs.render.IrisShutter.frameCoordinate(y+1,h,d):com.vandorlabs.render.IrisShutter.coordinate(y+1,h,fullIris()?h:d))/rows-row;
            if(width<3){x0=Math.max(0,x0);y0=Math.max(0,y0);x1=Math.min(1,x1);y1=Math.min(1,y1);}
            if(x0<x1&&y0<y1)com.vandorlabs.render.LargeDoorGeometry.irisStrip(boxes,x0,y0,x1,y1,positionOffset()+(frame&&!isSliding()?5.24/16:0),face.getHorizontalIndex());
        }
        return boxes;
    }
    public boolean isXSplit(){return panelSplit()==DoorPanelSplit.DIAGONAL;}
    public DoorPanelSplit panelSplit(){return isSliding()&&(this instanceof TileEntityLargeProgrammableDoor||slideDirection==com.vandorlabs.persistence.SpaceDoorData.IRIS||fullIris())?DoorPanelSplit.forDirection(slideDirection):null;}
    public boolean acceptsSlideDirection(int direction){return com.vandorlabs.persistence.SpaceDoorData.validDirection(direction,this instanceof TileEntityLargeProgrammableDoor);}
    public double verticalTravel() {
        return com.vandorlabs.persistence.SpaceDoorData.verticalTravel(framed,slideDirection);
    }
    /** Model-space depth offset for centre and flush near/far edge placement. */
    public double positionOffset() {
        return com.vandorlabs.persistence.SpaceDoorData.positionOffset(isSliding(),framed,hinges,placementDepth);
    }
    public int getPlacementDepth() { return placementDepth; }
    public void setPlacementDepth(int depth) {
        if (depth < 0 || depth > 2) return;
        placementDepth = depth;
        if(depth!=0&&panelMode==2)panelMode=1;
        middle = depth == 0;
        markDirty();
        if (world != null && pos != null) {
            IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }
    public boolean acceptsDesign(int design) { return design<FIRST_DOUBLE_DESIGN || design==29 || this instanceof TileEntityLargeProgrammableDoor; }
    public static boolean valid(int design,int detail) { return design>=0 && design<DESIGNS.length && detail>=0 && detail<3; }

    public BlockSpaceDoor model(boolean sliding) {
        int key = (sliding ? 2 : 0) | (framed ? 1 : 0);
        BlockSpaceDoor resolved = RESOLVED_MODELS.get(key);
        if (resolved != null) return resolved;
        resolved = com.vandorlabs.blocks.ModBlocks.doorMotionTemplate(MOTION_MODELS[key].getResourcePath());
        if (resolved != null) RESOLVED_MODELS.compareAndSet(key, null, resolved);
        return resolved;
    }
    public static String modelId(int design,boolean sliding,boolean framed){return com.vandorlabs.render.SpaceDoorModels.modelId(design,sliding,framed);}
    public static int metadata(int design,int detail,boolean framed,boolean paired,boolean right,int part){return com.vandorlabs.render.SpaceDoorModels.metadata(design,detail,framed,paired,right,part);}
    public static int metadata(int design,int detail,boolean framed,boolean paired,boolean right,int part,boolean sliding){return com.vandorlabs.render.SpaceDoorModels.metadata(design,detail,framed,paired,right,part,sliding);}
    public int metadata(boolean paired,boolean right,int part) {
        return metadata(design,detail,framed,paired,right,part,isSliding())+(!isSliding() && !hinges?2160:0);
    }
    public BlockPos mate() {
        if (world==null) return null;
        IBlockState state=world.getBlockState(pos);
        if (!(state.getBlock() instanceof BlockConnectingDetailedDoor)) return null;
        state=state.getBlock().getActualState(state,world,pos);
        if (!state.getValue(BlockConnectingDetailedDoor.PAIRED)) return null;
        return pos.offset(state.getValue(BlockVandorDoor.HINGE)==BlockDoor.EnumHingePosition.LEFT
                ?state.getValue(BlockVandorDoor.FACING).rotateY():state.getValue(BlockVandorDoor.FACING).rotateYCCW());
    }
    public void configure(int design,int detail,boolean framed) {
        configure(design,detail,framed,slideDirection);
    }
    public void configure(int design,int detail,boolean framed,int direction) {
        configure(design,detail,framed,direction,middle);
    }
    public void configure(int design,int detail,boolean framed,int direction,boolean middle) {
        configure(design,detail,framed,direction,middle,sliding);
    }
    public void configure(int design,int detail,boolean framed,int direction,boolean middle,boolean sliding) {
        configure(design,detail,framed,direction,middle,sliding,hinges);
    }
    public void configure(int design,int detail,boolean framed,int direction,boolean middle,boolean sliding,boolean hinges) {
        configure(design,detail,framed,direction,middle,sliding,hinges,trigger);
    }
    public void configure(int design,int detail,boolean framed,int direction,boolean middle,boolean sliding,boolean hinges,int trigger) {
        configure(design,detail,framed,direction,middle,sliding,hinges,trigger,panel);
    }
    public void configure(int design,int detail,boolean framed,int direction,boolean middle,boolean sliding,boolean hinges,int trigger,boolean panel) {
        if (!valid(design,detail) || !acceptsDesign(design) || !acceptsSlideDirection(direction)
                || !com.vandorlabs.persistence.SpaceDoorData.validTrigger(trigger)) return;
        this.design=design; this.detail=Math.min(detail,1); this.framed=framed;
        this.slideDirection=direction;
        if (this.middle != middle) placementDepth = middle ? 0 : 1;
        this.middle=middle; this.sliding=sliding; this.migrateLegacyMotion=false;
        this.hinges=hinges;
        this.trigger=trigger;
        this.panel=panel;
        markDirty();
        if (world!=null) {
            IBlockState state=world.getBlockState(pos);
            if (!world.isRemote && state.getBlock() instanceof BlockSpaceDoor)
                ((BlockSpaceDoor)state.getBlock()).updateRedstoneState(world,pos,state);
            world.notifyBlockUpdate(pos,state,state,2);
        }
    }
    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        migrateLegacyMotion();
        super.writeToNBT(tag);frameAppearance.write(tag);glassAppearance.write(tag);
        new com.vandorlabs.persistence.SpaceDoorData(design,detail,framed,slideDirection,middle,sliding,hinges,trigger,panel)
                .write(new com.vandorlabs.persistence.NbtPrimitiveData(tag));
        writeFrameCorners(tag);
        if(irisBladesPresent||irisBlades!=5)tag.setInteger("IrisBlades",irisBlades);else tag.removeTag("IrisBlades");
        tag.setInteger("DoorFaceTexture",faceTexture);tag.setBoolean("DoorTileTexture",tileTexture);tag.setInteger("DoorTextureLayout",getTextureLayout());
        tag.setInteger("SpaceDoorPlacementDepth", placementDepth);
        writeSecurity(tag,true);fluids.write(tag);tag.setInteger("DoorWaterOutlets",waterOutlets);return tag;
    }
    /** Copy user choices only, not tile coordinates, power or animation state. */
    public NBTTagCompound itemSettings() {
        migrateLegacyMotion();
        NBTTagCompound tag=new NBTTagCompound();frameAppearance.write(tag);glassAppearance.write(tag);
        new com.vandorlabs.persistence.SpaceDoorData(design,detail,framed,slideDirection,middle,sliding,hinges,trigger,panel)
                .write(new com.vandorlabs.persistence.NbtPrimitiveData(tag));
        writeFrameCorners(tag);
        tag.setInteger("IrisBlades",irisBlades);tag.setInteger("DoorFaceTexture",faceTexture);tag.setBoolean("DoorTileTexture",tileTexture);tag.setInteger("DoorTextureLayout",getTextureLayout());
        tag.setInteger("SpaceDoorChannel",getRedstoneChannel());
        com.vandorlabs.redstone.ChannelData.write(tag,getRedstoneChannels());
        tag.setInteger("SpaceDoorPlacementDepth",placementDepth);writeSecurity(tag,false);return tag;
    }
    public void applyItemSettings(NBTTagCompound tag) {readIrisBlades(tag);setDiagonalFrame(readFrameCorners(tag));frameAppearance.read(tag);glassAppearance=DoorGlassAppearance.read(tag);
        setTextureLayout(tag.hasKey("DoorTextureLayout",3)?tag.getInteger("DoorTextureLayout"):tag.getBoolean("DoorTileTexture")?1:0);
        setFaceTexture(tag.hasKey("DoorFaceTexture",3)?tag.getInteger("DoorFaceTexture"):-1);
        com.vandorlabs.persistence.SpaceDoorData data=com.vandorlabs.persistence.SpaceDoorData.read(
                new com.vandorlabs.persistence.NbtPrimitiveData(tag));
        configure(data.design,data.detail,data.framed,savedDirection(tag,data.direction),data.middle,data.sliding,data.hinges,data.trigger,data.panel);
        setRedstoneChannels(com.vandorlabs.redstone.ChannelData.read(tag,tag.getInteger("SpaceDoorChannel")));
        if(tag.hasKey("SpaceDoorPlacementDepth",3))setPlacementDepth(tag.getInteger("SpaceDoorPlacementDepth"));readSecurity(tag);
    }
    /** Client-only rest-pose chunk geometry; any synced change returns the door to its tile renderer. */
    public volatile com.vandorlabs.blocks.DoorChunkState chunkState;
    public void dropChunkState(){
        if(chunkState==null)return;chunkState=null;
        if(world!=null&&world.isRemote)world.markBlockRangeForRenderUpdate(pos,pos);
    }
    @Override public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);readIrisBlades(tag);diagonalFrameCorners=readFrameCorners(tag);dropChunkState();frameAppearance.read(tag);glassAppearance=DoorGlassAppearance.read(tag);fluids.read(tag);waterOutlets=tag.getInteger("DoorWaterOutlets")&255;
        tileTexture=tag.getBoolean("DoorTileTexture");
        textureLayout=tag.hasKey("DoorTextureLayout",3) && com.vandorlabs.render.TextureLayoutMode.valid(tag.getInteger("DoorTextureLayout"))?tag.getInteger("DoorTextureLayout"):-1;
        faceTexture=tag.hasKey("DoorFaceTexture",3) && tag.getInteger("DoorFaceTexture")>=0?ScreenHousingTextures.clamp(tag.getInteger("DoorFaceTexture")):-1;
        com.vandorlabs.persistence.SpaceDoorData data=com.vandorlabs.persistence.SpaceDoorData.read(
                new com.vandorlabs.persistence.NbtPrimitiveData(tag));
        design=data.design; detail=data.detail; framed=data.framed; slideDirection=!acceptsSlideDirection(data.direction)?0:savedDirection(tag,data.direction);
        middle=data.middle; sliding=data.sliding;
        placementDepth = tag.hasKey("SpaceDoorPlacementDepth", 3)
                ? Math.max(0, Math.min(2, tag.getInteger("SpaceDoorPlacementDepth")))
                : (middle ? 0 : 1);
        hinges=data.hinges;
        trigger=data.trigger;
        panel=data.panel;readSecurity(tag);
        migrateLegacyMotion=!tag.hasKey("SpaceDoorSchema");
    }
    private void migrateLegacyMotion() {
        if (!migrateLegacyMotion || world==null) return;
        net.minecraft.block.Block block=world.getBlockState(pos).getBlock();
        if (block instanceof com.vandorlabs.blocks.BlockDetailedDoor) {
            sliding=((com.vandorlabs.blocks.BlockDetailedDoor)block).isSlidingModel();
            // The old sliding block's native placement was the centre track.
            if (sliding) { middle=true; placementDepth=0; }
        }
        migrateLegacyMotion=false;
        if (!world.isRemote) markDirty();
    }
    @Override public void invalidate(){MovedDoorInteractions.INDEX.remove(this);super.invalidate();}
    @Override public void onChunkUnload(){MovedDoorInteractions.INDEX.remove(this);super.onChunkUnload();}
    @Override public void onLoad() { super.onLoad(); MovedDoorInteractions.INDEX.add(this); if(world!=null&&world.isRemote)migrateLegacyMotion();else DeferredTileLoad.schedule(this,()->{com.vandorlabs.blocks.DoorWaterGush.schedule(world,pos);migrateLegacyMotion();if(isLowerDoor()&&(securityMode>0||hasReturningCredential()))tickReaders();}); }
    public static boolean hasGlassDesign(int design) { return design==0 || design==5 || design==6 || design==11 || design==15 || design==16 || design==29; }
    public boolean hasCompanyGlass(){return ScreenHousingTextures.companyLight(faceTexture);}
    public boolean hasGlass() { return ScreenHousingTextures.reactorArtwork(faceTexture)||faceTexture<0 && hasGlassDesign(design); }
    @Override
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    public boolean hasFastRenderer() {
        return com.vandorlabs.client.OpaqueDoorBatch.available(this);
    }
    @Override public boolean shouldRenderInPass(int pass) {
        if(pass!=0&&pass!=1)return false;
        if(pass==1){
            if(world!=null&&com.vandorlabs.blocks.RenderFluidPresence.wet(this))return true;
            if(!hasCompanyGlass()&&(!hasGlass()||opaqueGlass()))return false;
        }
        if(world==null||pos==null)return false;
        // Native chunks invalidate TileEntity's cached block and metadata
        // when a block changes. Synthetic vehicle views retain tiles across
        // snapshot edits, so keep their live-state path, as well as overrides
        // supplied by subclasses with different root/metadata conventions.
        if(world.isRemote&&!(world instanceof com.vandorlabs.vehicle.VehicleWorld)){
            Block block=getBlockType();
            if(getClass()==TileEntitySpaceDoor.class
                    &&block.getClass()==com.vandorlabs.blocks.BlockConfigurableSpaceDoor.class){
                // A door at rest whose geometry is already in its chunk section needs no
                // opaque tile pass, and no per-tile shader overhead with it.
                com.vandorlabs.blocks.DoorChunkState prepared=chunkState;
                if(prepared!=null&&(pass==0||prepared.translucent!=null)&&prepared.settled()&&prepared.open==((getBlockMetadata()&4)!=0))return false;
                return (getBlockMetadata()&8)==0;
            }
            if(getClass()==TileEntityLargeProgrammableDoor.class
                    &&block.getClass()==com.vandorlabs.blocks.BlockLargeProgrammableDoor.class){
                com.vandorlabs.blocks.DoorChunkState prepared=chunkState;
                if(prepared!=null&&pass==0&&prepared.settled()&&prepared.open==((getBlockMetadata()&4)!=0))return false;
                return ((TileEntityLargeProgrammableDoor)this).isAnchor();
            }
        }
        return isLowerDoor();
    }
    /** Keep frames and moving leaves visible throughout the loaded chunk render distance. */
    @Override public double getMaxRenderDistanceSquared(){return Double.MAX_VALUE;}
    private BlockPos renderBoundsPos;
    private boolean renderBoundsVertical,renderBoundsIris;
    private net.minecraft.util.math.AxisAlignedBB renderBounds;
    @Override public net.minecraft.util.math.AxisAlignedBB getRenderBoundingBox() {
        boolean vertical=slideDirection!=0;
        boolean iris=panelSplit()==DoorPanelSplit.IRIS;
        if(renderBounds==null||iris!=renderBoundsIris||vertical!=renderBoundsVertical||!pos.equals(renderBoundsPos)){
            renderBoundsPos=pos.toImmutable();renderBoundsVertical=vertical;renderBoundsIris=iris;
            renderBounds=new net.minecraft.util.math.AxisAlignedBB(pos.getX()-1,pos.getY()+(vertical?-2:0),pos.getZ()-1,
                    pos.getX()+2,pos.getY()+(vertical?4:2),pos.getZ()+2);
            if(iris)renderBounds=renderBounds.grow(3);
        }
        return renderBounds;
    }
}
