package com.vandorlabs.client;

import com.vandorlabs.ui.VehicleControllerDialog;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.vehicle.*;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.network.SnapshotReader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.client.renderer.*;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.*;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import java.util.*;
import net.minecraft.entity.player.EntityPlayer;

/** Snapshot reassembly, standard movement keys and an explicit confirmation preview. */
public final class VehicleClient {
    private static final Map<UUID,Incoming> incoming=new HashMap<>();
    private static final Map<UUID,Incoming> completed=new HashMap<>();
    private static final Map<UUID,ArrayDeque<VehicleNetwork.Packet>> deferred=new HashMap<>();
    private static UUID latestPreview;
    private static boolean activeSnapshot(Incoming entry,long now){return entry!=null&&entry.header.type==VehicleNetwork.SNAPSHOT&&now-entry.created<=10000;}
    public static boolean snapshotPending(UUID id){Incoming receiving=incoming.get(id),reading=completed.get(id);if(receiving==null&&reading==null)return false;long now=System.currentTimeMillis();return activeSnapshot(receiving,now)||activeSnapshot(reading,now);}
    /** Retention only: a pending header never admits a packet or changes vehicle scope. */
    static boolean pendingSourceScope(UUID owner,UUID generation){
        if(owner==null||generation==null)return false;
        long now=System.currentTimeMillis();
        return pendingSourceScope(incoming.get(owner),owner,generation,now)||pendingSourceScope(completed.get(owner),owner,generation,now);
    }
    private static boolean pendingSourceScope(Incoming value,UUID owner,UUID generation,long now){
        return activeSnapshot(value,now)
                &&owner.equals(value.header.token)&&owner.equals(value.header.associationOwner)
                &&generation.equals(value.header.associationGeneration);
    }
    private static Preview preview;
    private static int sequence,ticks,lastJump=-100;
    private static boolean jumpDown,cabinGesture;
    private static Entity jumpPlayer,jumpVehicle;
    private static void clearJumpGesture(){jumpDown=false;lastJump=-100;}
    @SubscribeEvent public void hoverSneak(net.minecraftforge.client.event.InputUpdateEvent event){
        Minecraft mc=Minecraft.getMinecraft();
        if(event.getEntityPlayer()==mc.player && mc.player.getRidingEntity() instanceof EntityGroundVehicle
                && (((EntityGroundVehicle)mc.player.getRidingEntity()).flying()&&!((EntityGroundVehicle)mc.player.getRidingEntity()).flightLanded() || ((EntityGroundVehicle)mc.player.getRidingEntity()).hover && !mc.gameSettings.keyBindSprint.isKeyDown()))
            event.getMovementInput().sneak=false;
    }
    private static boolean sendInteraction(boolean reverse) {
        Minecraft mc=Minecraft.getMinecraft();
        if(mc.currentScreen!=null || mc.player==null || mc.world==null || mc.player.isSpectator())return false;
        if(reverse&&(!mc.player.isCreative()||!mc.player.isSneaking()&&!mc.gameSettings.keyBindSneak.isKeyDown()))return false;
        VehicleInteraction.Target target=VehicleInteraction.pointed(mc.player);
        if(reverse?!VehicleInteraction.reversibleThruster(mc.player,target):!VehicleInteraction.supported(mc.player,target))return false;
        VehicleNetwork.Packet packet=new VehicleNetwork.Packet(VehicleNetwork.INTERACT);
        packet.entity=target.craft.getEntityId();packet.token=target.craft.getUniqueID();packet.origin=target.hit.cell.pos;packet.flag=reverse;
        if(!reverse)com.vandorlabs.navigation.NavigationVehicle.predict(mc.player,target.craft,target.hit.cell.pos);
        // Mouse input is processed before the player's normal movement packet. The server
        // retraces the cockpit face, so publish the look used for this click first.
        if(target.hit.action==VehicleSelection.Action.COCKPIT)
            mc.player.connection.sendPacket(new net.minecraft.network.play.client.CPacketPlayer.Rotation(
                    mc.player.rotationYaw,mc.player.rotationPitch,mc.player.onGround));
        PacketHandler.INSTANCE.sendToServer(packet);return true;
    }
    @SubscribeEvent public void cockpitCrosshair(net.minecraftforge.client.event.RenderGameOverlayEvent.Post event){
        if(event.getType()!=net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType.CROSSHAIRS)return;
        Minecraft mc=Minecraft.getMinecraft();
        if(mc.currentScreen!=null||mc.player==null||mc.gameSettings.thirdPersonView!=0||mc.gameSettings.hideGUI
                ||mc.getRenderViewEntity()!=mc.player)return;
        int mode=VehicleInteraction.seatedMode(mc.player);
        if(mode<0)return;
        String label=com.vandorlabs.screen.VehicleStatusLayout.label(mode);
        mc.fontRenderer.drawStringWithShadow(label,(event.getResolution().getScaledWidth()-mc.fontRenderer.getStringWidth(label))/2F,
                event.getResolution().getScaledHeight()/2F+10,0xffffff);
    }
    /** Consume the physical click before vanilla can emit duplicate main/offhand use packets. */
    @SubscribeEvent(priority=net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
    public void interact(net.minecraftforge.client.event.MouseEvent event) {
        Minecraft mc=Minecraft.getMinecraft();
        if(!event.isButtonstate())return;
        if(event.getButton()==mc.gameSettings.keyBindUseItem.getKeyCode()+100&&sendInteraction(false))event.setCanceled(true);
        else if(event.getButton()==mc.gameSettings.keyBindAttack.getKeyCode()+100&&sendInteraction(true))event.setCanceled(true);
    }
    @SubscribeEvent public void attackEmpty(net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickEmpty event){
        if(event.getEntityPlayer()==Minecraft.getMinecraft().player)sendInteraction(true);
    }
    /** Keyboard bindings and controller-generated clicks use Forge's ordinary use events. */
    @SubscribeEvent(priority=net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
    public void use(net.minecraftforge.event.entity.player.PlayerInteractEvent event) {
        if(!(event instanceof net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickEmpty
                || event instanceof net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem
                || event instanceof net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock
                || event instanceof net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract
                || event instanceof net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific))return;
        if(!event.getWorld().isRemote || event.getHand()!=net.minecraft.util.EnumHand.MAIN_HAND
                || event.getEntityPlayer()!=Minecraft.getMinecraft().player)return;
        if(sendInteraction(false) && event.isCancelable()) {
            event.setCanceled(true);event.setCancellationResult(net.minecraft.util.EnumActionResult.SUCCESS);
        }
    }
    private static Object lastWorld;
    private static final class Incoming {
        final VehicleNetwork.Packet header;final byte[] bytes;final long created=System.currentTimeMillis();int next;VehicleStructure structure;net.minecraft.nbt.NBTTagCompound controlData;
        java.util.concurrent.Future<net.minecraft.nbt.NBTTagCompound> parsed;
        // Structure updates already queued when this snapshot started are included in its cells.
        // Keep them available until decoding and ownership validation both succeed.
        final Set<VehicleNetwork.Packet> includedUpdates;
        Incoming(VehicleNetwork.Packet p){
            header=p;bytes=new byte[p.total];
            ArrayDeque<VehicleNetwork.Packet> queued=p.type==VehicleNetwork.SNAPSHOT?deferred.get(p.token):null;
            if(queued==null){includedUpdates=Collections.emptySet();return;}
            includedUpdates=new HashSet<>();
            for(VehicleNetwork.Packet packet:queued)if(packet.type!=VehicleNetwork.STATE)includedUpdates.add(packet);
        }
    }
    public static void receive(VehicleNetwork.Packet p) {
        Minecraft mc=Minecraft.getMinecraft();mc.addScheduledTask(()->{
            if(p.type==VehicleNetwork.TELEPORT_DISMOUNT){
                Entity mount=mc.player==null?null:mc.player.getRidingEntity();
                if(mount instanceof EntityGroundVehicle && mount.getUniqueID().equals(p.token))
                    mc.player.dismountRidingEntity();
                return;
            }
            if(p.type==VehicleNetwork.INSPECTION)latestPreview=null;
            if(mc.world!=null&&(p.type==VehicleNetwork.TILE||p.type==VehicleNetwork.CANOPIES||p.type==VehicleNetwork.DOORS)){
                Entity raw=mc.world.getEntityByID(p.entity);
                if(raw instanceof EntityGroundVehicle&&raw.getUniqueID().equals(p.token)&&((EntityGroundVehicle)raw).couplerScopeReady()&&!snapshotPending(p.token)&&!((EntityGroundVehicle)raw).acceptsCouplerUpdate(p.associationGeneration))return;
            }
            if(mc.world!=null&&(p.type==VehicleNetwork.TILE||p.type==VehicleNetwork.CANOPIES||p.type==VehicleNetwork.DOORS||p.type==VehicleNetwork.STATE)){
                Entity raw=mc.world.getEntityByID(p.entity);
                if(raw instanceof EntityGroundVehicle&&raw.getUniqueID().equals(p.token)&&(((EntityGroundVehicle)raw).structure==null||!((EntityGroundVehicle)raw).couplerScopeReady()||snapshotPending(p.token))){
                    if(deferred.size()<16||deferred.containsKey(p.token)){ArrayDeque<VehicleNetwork.Packet> queue=deferred.computeIfAbsent(p.token,k->new ArrayDeque<>());if(p.type==VehicleNetwork.STATE)queue.removeIf(old->old.type==VehicleNetwork.STATE);if(queue.size()==128)queue.removeFirst();queue.addLast(p);}return;
                }
            }
            if(mc.world==null)return;
            if(p.type==VehicleNetwork.INSPECTION){if(p.forward==1){Incoming received=new Incoming(p);if(p.data.length>0)try{net.minecraft.nbt.NBTTagCompound inspected=net.minecraft.nbt.CompressedStreamTools.readCompressed(new java.io.ByteArrayInputStream(p.data));received.controlData=inspected.getCompoundTag("Seat");received.header.token=inspected.getUniqueId("PreviewToken");}catch(java.io.IOException invalid){return;}preview=new Preview(received);mc.displayGuiScreen(preview);return;}if(mc.currentScreen instanceof GuiRedstoneChannel)((GuiRedstoneChannel)mc.currentScreen).inspection(p.origin,p.text);return;}
            if(p.type==VehicleNetwork.ERROR){
                String summary=p.text;int sentence=summary.indexOf(". ");
                if(summary.length()>110&&sentence>=0)summary=summary.substring(0,sentence+1);
                if(summary.length()>110)summary=summary.substring(0,107)+"...";
                net.minecraft.util.text.TextComponentString message=new net.minecraft.util.text.TextComponentString(summary);
                message.getStyle().setHoverEvent(new net.minecraft.util.text.event.HoverEvent(net.minecraft.util.text.event.HoverEvent.Action.SHOW_TEXT,new net.minecraft.util.text.TextComponentString(p.text)));
                mc.player.sendMessage(message);if(preview!=null && preview.inFlight)preview.failed(p.text);return;
            }
            if(p.type==VehicleNetwork.HEIGHT){if(preview!=null && preview.data.header.token.equals(p.token)){net.minecraft.nbt.NBTTagCompound tag=preview.data.structure.at(preview.data.structure.seat).tileData();tag.setInteger("PilotHeight",p.strafe);preview.data.structure=VehicleSeatSettings.replace(preview.data.structure,tag,BlockPos.ORIGIN); }return;}
            if(p.type==VehicleNetwork.SETTINGS){
                if(p.sequence==2){
                    if(preview!=null && preview.data.header.token.equals(p.token))try{
                        net.minecraft.nbt.NBTTagCompound ack=net.minecraft.nbt.CompressedStreamTools.readCompressed(new java.io.ByteArrayInputStream(p.data));
                        preview.data.header.token=ack.getUniqueId("PreviewToken");
                        if(preview.data.structure==null)preview.data.controlData=ack.getCompoundTag("Seat");else preview.data.structure=VehicleSeatSettings.replaceAt(preview.data.structure,p.origin,ack.getCompoundTag("Seat"),BlockPos.ORIGIN);
                        preview.inFlight=false;
                    }catch(java.io.IOException error){preview.failed("Pilot Seat acknowledgement failed; inspect again.");}
                    return;
                }

                Entity raw=mc.world.getEntityByID(p.entity);
                com.vandorlabs.redstone.ChannelList channels=com.vandorlabs.redstone.ChannelList.parse(p.text);
                if(raw instanceof EntityGroundVehicle && raw.getUniqueID().equals(p.token) && channels!=null) {
                    EntityGroundVehicle craft=(EntityGroundVehicle)raw;
                    if(craft.structure!=null && craft.view.getTileEntity(p.origin) instanceof com.vandorlabs.tiles.TileEntityPilotSeat) {
                        com.vandorlabs.tiles.TileEntityPilotSeat seat=(com.vandorlabs.tiles.TileEntityPilotSeat)craft.view.getTileEntity(p.origin);
                        seat.setVehicleChannels(channels,mc.world);seat.configure(p.forward,p.strafe,mc.world);if(p.sequence==1)seat.setTaxiMode(p.flag);
                        craft.updateSettings(VehicleSeatSettings.replaceAt(craft.structure,p.origin,seat.writeToNBT(new net.minecraft.nbt.NBTTagCompound()),BlockPos.ORIGIN));
                    }
                }
                return;
            }
            if(p.type==VehicleNetwork.TAXI){Entity raw=mc.world.getEntityByID(p.entity);if(raw instanceof EntityGroundVehicle && raw.getUniqueID().equals(p.token) && ((EntityGroundVehicle)raw).structure!=null)VehicleTaxiMode.apply((EntityGroundVehicle)raw,p.flag);return;}
            if(p.type==VehicleNetwork.TILE){Entity raw=mc.world.getEntityByID(p.entity);if(raw instanceof EntityGroundVehicle && raw.getUniqueID().equals(p.token) && ((EntityGroundVehicle)raw).view!=null)VehicleSignals.apply((EntityGroundVehicle)raw,p);return;}
            if(p.type==VehicleNetwork.CANOPIES){Entity raw=mc.world.getEntityByID(p.entity);if(raw instanceof EntityGroundVehicle && raw.getUniqueID().equals(p.token) && ((EntityGroundVehicle)raw).structure!=null)VehicleCanopies.apply((EntityGroundVehicle)raw,p.data);return;}
            if(p.type==VehicleNetwork.DOORS){Entity raw=mc.world.getEntityByID(p.entity);if(raw instanceof EntityGroundVehicle && raw.getUniqueID().equals(p.token) && ((EntityGroundVehicle)raw).structure!=null)VehicleDoors.apply((EntityGroundVehicle)raw,p.data);return;}
            if(p.type==VehicleNetwork.STATE){if(Boolean.getBoolean("vandorlabs.vehicleNetworkChecksOnly"))VehicleNetworkRuntimeChecks.state(p);Entity raw=mc.world.getEntityByID(p.entity);if(raw instanceof EntityGroundVehicle && raw.getUniqueID().equals(p.token) && ((EntityGroundVehicle)raw).structure!=null){EntityGroundVehicle craft=(EntityGroundVehicle)raw;craft.authoritative(p,mc.player);if(!craft.couplerScopeReady()){receive(p);VehicleNetwork.request(craft);}}return;}
            if(p.type!=VehicleNetwork.PREVIEW && p.type!=VehicleNetwork.SNAPSHOT)return;
            if(p.total<=0 || p.total>VehicleStructure.MAX_NBT_BYTES || p.offset<0 || p.data.length==0 || p.offset>p.total-p.data.length)return;
            incoming.values().removeIf(i->System.currentTimeMillis()-i.created>10000);
            if(p.offset==0) {if(incoming.size()>=4)return;if(p.type==VehicleNetwork.PREVIEW)latestPreview=p.token;incoming.put(p.token,new Incoming(p));}
            Incoming i=incoming.get(p.token);
            if(i==null || i.next!=p.offset || i.bytes.length!=p.total || i.header.type!=p.type || i.header.entity!=p.entity || !java.util.Objects.equals(i.header.associationOwner,p.associationOwner) || !java.util.Objects.equals(i.header.associationGeneration,p.associationGeneration) || i.header.associationGeneration!=null&&i.header.serverTick!=p.serverTick){incoming.remove(p.token);return;}
            System.arraycopy(p.data,0,i.bytes,p.offset,p.data.length);i.next+=p.data.length;
            if(i.next==i.bytes.length) {
                incoming.remove(p.token);
                try {
                    if(completed.size()<4){i.parsed=SnapshotReader.read(i.bytes,VehicleStructure.MAX_NBT_BYTES);Incoming old=completed.put(p.token,i);if(old!=null&&old.parsed!=null)old.parsed.cancel(false);}
                }catch(Exception e){com.vandorlabs.VandorLabs.logger.error("Rejected vehicle snapshot",e);}
            }
        });
    }
    private static void apply(Minecraft mc) {
        Iterator<Incoming> iterator=completed.values().iterator();
        while(iterator.hasNext()) {
            Incoming i=iterator.next();
            if(i.header.type==VehicleNetwork.PREVIEW&&!i.header.token.equals(latestPreview)){if(i.parsed!=null)i.parsed.cancel(false);iterator.remove();continue;}
            if(System.currentTimeMillis()-i.created>10000){if(i.parsed!=null)i.parsed.cancel(false);iterator.remove();continue;}
            if(i.structure==null){if(i.parsed==null)i.parsed=SnapshotReader.read(i.bytes,VehicleStructure.MAX_NBT_BYTES);if(i.parsed==null||!i.parsed.isDone())continue;try{i.structure=VehicleStructure.read(i.parsed.get());i.parsed=null;}catch(Exception invalid){com.vandorlabs.VandorLabs.logger.error("Rejected vehicle snapshot",invalid);iterator.remove();continue;}}
            if(i.header.type==VehicleNetwork.PREVIEW){preview=new Preview(i);mc.displayGuiScreen(preview);iterator.remove();continue;}
            Entity e=mc.world.getEntityByID(i.header.entity);
            if(e instanceof EntityGroundVehicle && e.getUniqueID().equals(i.header.token)){
                if(!((EntityGroundVehicle)e).installScopedSnapshot(i.structure,i.header.associationOwner,i.header.associationGeneration,i.header.serverTick)){iterator.remove();VehicleNetwork.request((EntityGroundVehicle)e);continue;}iterator.remove();
                ArrayDeque<VehicleNetwork.Packet> queued=deferred.remove(i.header.token);
                if(queued!=null)for(VehicleNetwork.Packet packet:queued){
                    if(!i.includedUpdates.contains(packet))receive(packet);
                }
                GearMotionClient.installed((EntityGroundVehicle)e);
            }
            else if(System.currentTimeMillis()-i.created>10000)iterator.remove();
        }
    }
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.START)return;Minecraft mc=Minecraft.getMinecraft();
        RenderGroundVehicle.cleanup(mc.world);
        if(mc.world!=lastWorld){renderedSeatPoses.clear();incoming.clear();for(Incoming pending:completed.values())if(pending.parsed!=null)pending.parsed.cancel(false);completed.clear();deferred.clear();GearMotionClient.clear();latestPreview=null;preview=null;lastWorld=mc.world;sequence=0;clearJumpGesture();jumpPlayer=jumpVehicle=null;}
        Entity riding=mc.player==null?null:mc.player.getRidingEntity();
        if(jumpPlayer!=mc.player || jumpVehicle!=riding || mc.currentScreen!=null || !(riding instanceof EntityGroundVehicle))clearJumpGesture();
        if(jumpVehicle!=riding)cabinGesture=false;
        jumpPlayer=mc.player;jumpVehicle=riding;
        PlacedSeatCamera.tick(mc);
        if(mc.world==null || mc.player==null)return;apply(mc);
        Iterator<Map.Entry<UUID,ArrayDeque<VehicleNetwork.Packet>>> delayed=deferred.entrySet().iterator();
        while(delayed.hasNext()){Map.Entry<UUID,ArrayDeque<VehicleNetwork.Packet>> entry=delayed.next();Entity raw=mc.world.getEntityByID(entry.getValue().peek().entity);
            if(!(raw instanceof EntityGroundVehicle)||!raw.getUniqueID().equals(entry.getKey())){delayed.remove();continue;}
            if(((EntityGroundVehicle)raw).structure!=null&&((EntityGroundVehicle)raw).couplerScopeReady()&&!snapshotPending(entry.getKey())){delayed.remove();for(VehicleNetwork.Packet packet:entry.getValue())receive(packet);}
        }
        GearMotionClient.cleanup(mc.world);
        for(Entity raw:mc.world.loadedEntityList)if(raw instanceof EntityGroundVehicle)((EntityGroundVehicle)raw).setLocalDriver(mc.player.getRidingEntity()==raw && raw.getControllingPassenger()==mc.player && !((EntityGroundVehicle)raw).hover && !((EntityGroundVehicle)raw).flying() && !((EntityGroundVehicle)raw).takeoffRoll() && !((EntityGroundVehicle)raw).autopilot.enabled());
        if(!(mc.player.getRidingEntity() instanceof EntityGroundVehicle))return;
        EntityGroundVehicle entity=(EntityGroundVehicle)mc.player.getRidingEntity();
        boolean driver=entity.getControllingPassenger()==mc.player;
        VehicleNetwork.Packet p=new VehicleNetwork.Packet(VehicleNetwork.INPUT);p.entity=entity.getEntityId();p.token=entity.getUniqueID();p.sequence=++sequence;
        // During a stalled Hover/Taxi update the server may still accept inputs. Brake until
        // the pilot can see the craft's position again; keep the dismount gesture available.
        boolean controls=mc.currentScreen==null && (!driver||entity.walkingInCabin(mc.player)
                ||entity.flying()||entity.takeoffRoll()||entity.hasRecentServerPose());
        if(controls){p.forward=(byte)((mc.gameSettings.keyBindForward.isKeyDown()?1:0)-(mc.gameSettings.keyBindBack.isKeyDown()?1:0));p.strafe=(byte)((mc.gameSettings.keyBindRight.isKeyDown()?1:0)-(mc.gameSettings.keyBindLeft.isKeyDown()?1:0));p.flag=mc.gameSettings.keyBindJump.isKeyDown();}
        else p.flag=!entity.walkingInCabin(mc.player);
        boolean jump=controls && mc.gameSettings.keyBindJump.isKeyDown();
        int jumpInterval=mc.player.ticksExisted-lastJump;
        boolean toggle=jump && !jumpDown && jumpInterval>=0 && jumpInterval<=7;
        if(jump && !jumpDown)lastJump=toggle?-100:mc.player.ticksExisted;
        jumpDown=jump;
        VehicleNetwork.Packet flight=new VehicleNetwork.Packet(VehicleNetwork.FLIGHT);flight.entity=p.entity;flight.token=p.token;
        boolean exitGesture=mc.currentScreen==null&&mc.gameSettings.keyBindSprint.isKeyDown()&&mc.gameSettings.keyBindSneak.isKeyDown();
        if(entity.hover && !entity.flying() && exitGesture)flight.sequence=1;
        if(entity.flying() && exitGesture && !cabinGesture)flight.sequence=2;
        cabinGesture=exitGesture;
        flight.strafe=(byte)(driver&&controls&&mc.gameSettings.keyBindSprint.isKeyDown()?1:0);
        flight.flag=driver&&toggle;flight.forward=driver?(byte)((jump?1:0)-(controls && mc.gameSettings.keyBindSneak.isKeyDown()?1:0)):0;
        if(driver||flight.sequence!=0)PacketHandler.INSTANCE.sendToServer(flight);
        if(driver&&!entity.flying()&&!entity.takeoffRoll()){
            entity.predictFlight(flight.strafe==1);
            entity.predict(p.sequence,p.forward,p.strafe,p.flag);
        }
        if(driver||entity.walkingInCabin(mc.player))PacketHandler.INSTANCE.sendToServer(p);
    }
    /** Forge asks the mount a single pose question. Two players on the same deck can need opposite poses. */
    public static boolean riderSits(boolean sitting,net.minecraft.entity.EntityLivingBase rider){
        Entity mount=rider.getRidingEntity();
        return mount instanceof EntityGroundVehicle?!((EntityGroundVehicle)mount).walkingInCabin(rider):sitting;
    }

    private static final boolean CHECK_CREW_POSE=Boolean.getBoolean("vandorlabs.cabinCrewChecks");
    private static final Map<UUID,Boolean> renderedSeatPoses=new HashMap<>();
    public static Boolean renderedRiderSitting(UUID rider){return renderedSeatPoses.get(rider);}

    private static UUID cameraCraft;
    private static int cruisePilotDraws;
    private static final Set<Entity> drawnCrew=Collections.newSetFromMap(new IdentityHashMap<>());
    public static int cruisePilotDraws(){return cruisePilotDraws;}
    private static boolean aboveRenderSections(EntityGroundVehicle craft){
        return craft.dimension==0&&craft.flying()&&craft.flightAltitude()>com.vandorlabs.physics.FlightEnvelope.WORLD_CEILING;
    }

    @SubscribeEvent(priority=net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST) public void rider(net.minecraftforge.client.event.RenderPlayerEvent.Pre event) {
        if(event.getEntityPlayer().getRidingEntity() instanceof com.vandorlabs.entity.EntityChairSeat){
            com.vandorlabs.entity.EntityChairSeat seat=(com.vandorlabs.entity.EntityChairSeat)event.getEntityPlayer().getRidingEntity();Vec3d at=seat.cockpitRiderPosition(event.getEntityPlayer(),event.getPartialRenderTick());if(at!=null){Entity r=event.getEntityPlayer();float p=event.getPartialRenderTick();GlStateManager.pushMatrix();GlStateManager.translate(at.x-(r.lastTickPosX+(r.posX-r.lastTickPosX)*p),at.y-(r.lastTickPosY+(r.posY-r.lastTickPosY)*p),at.z-(r.lastTickPosZ+(r.posZ-r.lastTickPosZ)*p));}return;
        }
        if(!(event.getEntityPlayer().getRidingEntity() instanceof EntityGroundVehicle))return;
        EntityGroundVehicle craft=(EntityGroundVehicle)event.getEntityPlayer().getRidingEntity();
        if(craft.structure==null)return;
        float partial=event.getPartialRenderTick();
        VehiclePose pose=craft.visualPose(partial);
        Vec3d at=craft.seatPosition(pose,event.getEntityPlayer(),partial);
        Entity rider=event.getEntityPlayer();
        GlStateManager.pushMatrix();
        GlStateManager.translate(at.x-(rider.lastTickPosX+(rider.posX-rider.lastTickPosX)*partial),
                at.y-(rider.lastTickPosY+(rider.posY-rider.lastTickPosY)*partial),
                at.z-(rider.lastTickPosZ+(rider.posZ-rider.lastTickPosZ)*partial));
        float referenceYaw=craft.pilotViewReference(pose);
        if(pose.tilted()||referenceYaw!=pose.yaw){
            GlStateManager.translate(event.getX(),event.getY(),event.getZ());
            GlStateManager.rotate(-pose.yaw,0,1,0);
            GlStateManager.rotate(pose.pitch,-pose.facing.getFrontOffsetZ(),0,pose.facing.getFrontOffsetX());
            GlStateManager.rotate(pose.bank,pose.facing.getFrontOffsetX(),0,pose.facing.getFrontOffsetZ());
            GlStateManager.rotate(referenceYaw,0,1,0);
            GlStateManager.translate(-event.getX(),-event.getY(),-event.getZ());
        }
    }
    @SubscribeEvent public void rider(net.minecraftforge.client.event.RenderPlayerEvent.Post event) {
        if(event.getEntityPlayer().getRidingEntity() instanceof com.vandorlabs.entity.EntityChairSeat && ((com.vandorlabs.entity.EntityChairSeat)event.getEntityPlayer().getRidingEntity()).cockpitRiderPosition(event.getEntityPlayer(),event.getPartialRenderTick())!=null){GlStateManager.popMatrix();return;}
        if(event.getEntityPlayer().getRidingEntity() instanceof EntityGroundVehicle){
            EntityGroundVehicle craft=(EntityGroundVehicle)event.getEntityPlayer().getRidingEntity();
            if(craft.structure!=null)GlStateManager.popMatrix();
            if(CHECK_CREW_POSE)
                renderedSeatPoses.put(event.getEntityPlayer().getUniqueID(),event.getRenderer().getMainModel().isRiding);
            if(aboveRenderSections(craft)&&!VehicleRenderPass.shadow()){
                drawnCrew.add(event.getEntityPlayer());
                if(event.getEntityPlayer()==Minecraft.getMinecraft().player)cruisePilotDraws++;
            }
        }
    }
    private static double cameraDistance=4;
    public static double cameraDistance(){return cameraDistance;}
    private static void cameraFor(EntityGroundVehicle e) {
        if(!e.getUniqueID().equals(cameraCraft)){cameraCraft=e.getUniqueID();cameraDistance=Math.min(96,Math.max(6,Math.hypot(e.structure.bounds.maxX,e.structure.bounds.maxZ)*.8+4));}
    }
    @SubscribeEvent public void wheel(net.minecraftforge.client.event.MouseEvent event) {
        Minecraft mc=Minecraft.getMinecraft();
        if(PlacedSeatCamera.wheel(event))return;
        if(event.getDwheel()==0 || mc.currentScreen!=null || mc.player==null || mc.gameSettings.thirdPersonView==0 || !(mc.player.getRidingEntity() instanceof EntityGroundVehicle))return;
        EntityGroundVehicle e=(EntityGroundVehicle)mc.player.getRidingEntity();if(e.structure==null)return;cameraFor(e);
        cameraDistance=MathHelper.clamp(cameraDistance+(event.getDwheel()<0?2:-2),4,96);event.setCanceled(true);
    }
    @SubscribeEvent public void camera(net.minecraftforge.client.event.EntityViewRenderEvent.CameraSetup event) {
        if(PlacedSeatCamera.camera(event))return;
        Minecraft mc=Minecraft.getMinecraft();
        if(mc.gameSettings.debugCamEnable||mc.player==null || !(mc.player.getRidingEntity() instanceof EntityGroundVehicle))return;
        EntityGroundVehicle e=(EntityGroundVehicle)mc.player.getRidingEntity();if(e.structure==null)return;cameraFor(e);
        float partial=(float)event.getRenderPartialTicks();
        VehiclePose pose=e.visualPose(partial);
        Vec3d eye=e.seatEye(pose,mc.player,partial);
        Vec3d vanillaEye=new Vec3d(mc.player.lastTickPosX+(mc.player.posX-mc.player.lastTickPosX)*partial,
                mc.player.lastTickPosY+(mc.player.posY-mc.player.lastTickPosY)*partial+mc.player.getEyeHeight(),
                mc.player.lastTickPosZ+(mc.player.posZ-mc.player.lastTickPosZ)*partial);
        Vec3d look=Vec3d.fromPitchYaw(event.getPitch(),event.getYaw()-180);
        com.vandorlabs.physics.RigidTransform tilt=e.pilotView(pose);
        if(tilt!=com.vandorlabs.physics.RigidTransform.IDENTITY){
            double rawYaw=Math.toRadians(event.getYaw()),rawPitch=Math.toRadians(event.getPitch());
            double[] up=tilt.vector(Math.sin(rawYaw)*Math.sin(rawPitch),Math.cos(rawPitch),-Math.cos(rawYaw)*Math.sin(rawPitch));
            double[] forward=tilt.vector(look.x,look.y,look.z);
            look=new Vec3d(forward[0],forward[1],forward[2]);
            float adjustedYaw=(float)Math.toDegrees(Math.atan2(-look.x,look.z))+180;
            float adjustedPitch=(float)-Math.toDegrees(Math.atan2(look.y,Math.hypot(look.x,look.z)));
            Vec3d cameraUp=cameraAxes(new Vec3d(up[0],up[1],up[2]),adjustedYaw,adjustedPitch);
            event.setYaw(adjustedYaw);
            event.setPitch(adjustedPitch);
            event.setRoll(event.getRoll()+(float)Math.toDegrees(Math.atan2(cameraUp.x,cameraUp.y)));
        }
        // CameraSetup precedes vanilla's rotations. Convert the displaced seat eye into the full view basis.
        Vec3d delta=cameraAxes(eye.subtract(vanillaEye),event.getYaw(),event.getPitch());
        double roll=Math.toRadians(event.getRoll()),sin=Math.sin(roll),cos=Math.cos(roll);
        GlStateManager.translate(-(cos*delta.x-sin*delta.y),-(sin*delta.x+cos*delta.y),-delta.z);
        if(mc.gameSettings.thirdPersonView==0)return;
        // Vanilla mouse look already orbits the pilot; extend its camera arm and clip it against terrain.
        boolean front=mc.gameSettings.thirdPersonView==2;
        Vec3d away=look.scale(front?1:-1);
        double distance=cameraDistance;
        for(int n=0;n<8;n++) {
            Vec3d start=eye.addVector((n%2==0?-.1:.1),(n/2%2==0?-.1:.1),(n/4==0?-.1:.1));
            RayTraceResult hit=mc.world.rayTraceBlocks(start,start.add(away.scale(cameraDistance)),false,true,false);
            if(hit!=null)distance=Math.min(distance,Math.max(0,start.distanceTo(hit.hitVec)-.1));
        }
        double adjustment=tilt!=com.vandorlabs.physics.RigidTransform.IDENTITY?distance-PlacedSeatCamera.vanillaArm(mc,vanillaEye,front):Math.max(0,distance-4);
        GlStateManager.translate(0,0,(front?1:-1)*adjustment);
    }
    private static Vec3d cameraAxes(Vec3d direction,float heading,float elevation){
        double yaw=Math.toRadians(heading),pitch=Math.toRadians(elevation);
        double x=Math.cos(yaw)*direction.x+Math.sin(yaw)*direction.z;
        double z=-Math.sin(yaw)*direction.x+Math.cos(yaw)*direction.z;
        return new Vec3d(x,Math.cos(pitch)*direction.y-Math.sin(pitch)*z,Math.sin(pitch)*direction.y+Math.cos(pitch)*z);
    }
    @SubscribeEvent public void frame(TickEvent.RenderTickEvent event){if(event.phase==TickEvent.Phase.START){cruisePilotDraws=0;drawnCrew.clear();GlazingRenderOrder.begin(Minecraft.getMinecraft().world);com.vandorlabs.circuit.CircuitRenderer.beginFrame();RenderGroundVehicle.beginFrame();RenderTurntable.beginFrame();VehicleDynamicLights.frame(Minecraft.getMinecraft(),event.renderTickTime);}else GlazingRenderOrder.end();}
    @SubscribeEvent public void outline(RenderWorldLastEvent event) {
        RenderGroundVehicle.renderMissing(event.getPartialTicks());
        Minecraft mc=Minecraft.getMinecraft();
        if(mc.player==null||mc.getRenderViewEntity()!=mc.player||!(mc.player.getRidingEntity() instanceof EntityGroundVehicle))return;
        EntityGroundVehicle craft=(EntityGroundVehicle)mc.player.getRidingEntity();
        if(craft.structure==null||!aboveRenderSections(craft)||VehicleRenderPass.shadow())return;

        // Above terrain render sections vanilla or OptiFine may miss riders entirely.
        // Preserve first-person visibility and render each missing crewmate once.
        for(Entity rider:craft.getPassengers()){
            if(!(rider instanceof EntityPlayer)||drawnCrew.contains(rider)
                    ||rider==mc.player&&mc.gameSettings.thirdPersonView==0)continue;
            try(TurntableRenderState saved=new TurntableRenderState()){
                RenderHelper.enableStandardItemLighting();
                mc.entityRenderer.enableLightmap();
                try{mc.getRenderManager().renderEntityStatic(rider,event.getPartialTicks(),false);}
                finally{mc.entityRenderer.disableLightmap();}
            }
        }
    }
    private static final class Preview extends GuiScreen {
        final Incoming data;private com.vandorlabs.vehicle.VehicleShape previewShape;private GuiTextField vehicleName;private boolean security;private int acceptedCard;private String sentDesign,weightLabel="";
        private GuiTextField channels;private int pilotMode,pilotHeight;private boolean taxiDraft,inFlight,closing;
        private com.vandorlabs.vehicle.VehicleFlightReadout parkedFlight;
        private final GuiTextField[] modeChannels=new GuiTextField[3];private String sentModes;private int selectedMode=-1;
        private String observed,sent,error="";private int delay,page;
        Preview(Incoming data){
            this.data=data;if(!hasSettings())return;
            net.minecraft.nbt.NBTTagCompound settings=settingsData();weightLabel="Weight: not scanned";
            if(data.structure!=null&&settings.hasKey("VehicleWeight",99)){
                double mass=settings.getDouble("VehicleWeight");
                weightLabel=com.vandorlabs.physics.FlightEnvelope.weightEquation(mass,
                        com.vandorlabs.vehicle.VehicleFlightReadout.effectiveWeight(data.structure,mass))
                        +(settings.getBoolean("VehicleWeightIncomplete")?" (partial)":"");
            }
            previewShape=data.structure!=null?VehicleShapeRenderer.shape(data.structure):VehicleShapeRenderer.shape(settings);
            security=settings.getBoolean("VehicleSecurity");acceptedCard=MathHelper.clamp(settings.getInteger("VehicleCard"),0,6);sentDesign=settings.getString("VehicleName")+"|"+security+"|"+acceptedCard;
            pilotHeight=settings.getInteger("PilotHeight");
            pilotMode=settings.hasKey("PilotRedstoneMode",3)?settings.getInteger("PilotRedstoneMode"):1;
            taxiDraft=!settings.hasKey("TaxiMode",1)||settings.getBoolean("TaxiMode");
            sent=controller()?key(com.vandorlabs.redstone.ChannelData.read(settings,0)):"";sentModes=savedModes();
        }
        private boolean controller(){return data.header.forward==1;}
        private boolean canSafePark(){return data.header.entity>=0&&mc.player!=null&&mc.player.capabilities.isCreativeMode&&mc.player.getHeldItemMainhand().getItem() instanceof com.vandorlabs.items.ItemConfigurizer;}
        private boolean hasSettings(){return data.structure!=null||data.controlData!=null;}
        private net.minecraft.util.math.BlockPos settingsPos(){return data.structure==null?data.header.origin:settingsCell().pos;}
        private VehicleStructure.Cell settingsCell(){VehicleStructure.Cell control=data.structure.controller();return controller()&&control!=null?control:data.structure.at(data.structure.seat);}
        private net.minecraft.nbt.NBTTagCompound settingsData(){net.minecraft.nbt.NBTTagCompound tag=data.structure==null?data.controlData:settingsCell().tileData();return tag==null?new net.minecraft.nbt.NBTTagCompound():tag;}
        private String key(com.vandorlabs.redstone.ChannelList list){return list+"|"+pilotMode;}
        private int left(){return (width-256)/2;}private int top(){return (height-160)/2;}
        private int panelWidth(){return VehicleControllerDialog.width(width);}
        private int panelHeight(){return VehicleControllerDialog.height(height);}
        private int panelLeft(){return (width-panelWidth())/2;}
        private int panelTop(){return (height-panelHeight())/2;}
        private String savedModes(){net.minecraft.nbt.NBTTagCompound n=settingsData();return com.vandorlabs.redstone.ChannelData.read(n.getCompoundTag("VehicleModeChannels0"),0)+"|"+com.vandorlabs.redstone.ChannelData.read(n.getCompoundTag("VehicleModeChannels1"),0)+"|"+com.vandorlabs.redstone.ChannelData.read(n.getCompoundTag("VehicleModeChannels2"),0);}
        private String draftKey(){String text=channels.getText();for(GuiTextField f:modeChannels)text+="|"+f.getText();return text;}
        @Override public void initGui(){
            buttonList.clear();
            if(!controller()){
                buttonList.add(new GuiButton(5,left()+14,top()+48,126,20,heightLabel()));
                buttonList.add(new GuiButton(2,left()+14,top()+76,126,20,"Taxi Mode: "+(taxiDraft?"ON":"OFF")));
                int footer=canSafePark()?132:112;
                buttonList.add(new GuiButton(1,left()+14,top()+footer,126,20,"Done"));
                if(canSafePark())buttonList.add(new GuiButton(33,left()+148,top()+footer,94,20,"Safe Park"));return;
            }
            int l=panelLeft(),t=panelTop(),w=panelWidth(),h=panelHeight();
            for(int id=0;id<4;id++)buttonList.add(ForgeDialogWidgets.button(VehicleControllerDialog.tab(l,t,w,id,id,4,page)));
            if(hasSettings()){
                String name=vehicleName==null?settingsData().getString("VehicleName"):vehicleName.getText();
                vehicleName=ForgeDialogWidgets.field(VehicleControllerDialog.name(l,t,w,name),fontRenderer,VehicleControllerDialog.NAME_MAX_LENGTH);
                vehicleName.setVisible(page==VehicleControllerDialog.VEHICLE);
                buttonList.add(ForgeDialogWidgets.button(VehicleControllerDialog.write(l,t,w,true)));
                buttonList.add(ForgeDialogWidgets.button(VehicleControllerDialog.security(l,t,w,security,true)));
                String draft=channels==null?com.vandorlabs.redstone.ChannelData.read(settingsData(),0).toString():channels.getText();
                channels=ForgeDialogWidgets.field(VehicleControllerDialog.receive(l,t,w,draft),fontRenderer,ChannelList.MAX_TEXT_LENGTH);
                ChannelFields.configure(channels);channels.setVisible(page==VehicleControllerDialog.REDSTONE);channels.setFocused(false);
                buttonList.add(RedstoneActivationButton.from(ForgeDialogWidgets.button(VehicleControllerDialog.activation(l,t,w,pilotMode)),pilotMode));
                for(int i=0;i<3;i++){
                    String value=modeChannels[i]==null?com.vandorlabs.redstone.ChannelData.read(settingsData().getCompoundTag("VehicleModeChannels"+i),0).toString():modeChannels[i].getText();
                    modeChannels[i]=ForgeDialogWidgets.field(VehicleControllerDialog.modeChannels(l,t,w,i,value),fontRenderer,ChannelList.MAX_TEXT_LENGTH);
                    ChannelFields.configure(modeChannels[i]);modeChannels[i].setVisible(page==VehicleControllerDialog.REDSTONE);modeChannels[i].setFocused(false);
                    buttonList.add(ForgeDialogWidgets.button(VehicleControllerDialog.mode(l,t,w,h,i)));
                }
                observed=draftKey();
            }
            buttonList.add(ForgeDialogWidgets.button(VehicleControllerDialog.done(l,t,w,h,canSafePark())));
            if(canSafePark())buttonList.add(ForgeDialogWidgets.button(VehicleControllerDialog.safePark(l,t,w,h,false)));
            org.lwjgl.input.Keyboard.enableRepeatEvents(true);refreshButtons();
        }

        private boolean hasMount(boolean chip){
            if(data.header.entity<0){BlockPos at=data.structure==null?data.header.origin:data.header.origin.add(settingsPos());return com.vandorlabs.vehicle.VehicleMounts.find(mc.world,at,chip)!=null;}
            if(data.structure==null)return false;
            for(net.minecraft.util.EnumFacing side:net.minecraft.util.EnumFacing.values()){
                VehicleStructure.Cell cell=data.structure.at(settingsPos().offset(side));
                if(cell!=null&&cell.state.getBlock() instanceof com.vandorlabs.blocks.BlockTokenSlot&&((com.vandorlabs.blocks.BlockTokenSlot)cell.state.getBlock()).chip==chip&&cell.state.getValue(com.vandorlabs.blocks.BlockTokenSlot.FACING)==side)return true;
            }return false;
        }
        private String designKey(){return vehicleName.getText()+"|"+security+"|"+acceptedCard;}
        private String heightLabel(){return "Height: "+(pilotHeight==0?"Base":"+"+(pilotHeight*2)+" px");}
        @Override public boolean doesGuiPauseGame(){return false;}
        private void refreshButtons(){for(GuiButton b:buttonList){if(b.id==33){b.visible=canSafePark()&&(!controller()||page==0);b.enabled=!inFlight;}if(b.id>=10&&b.id<=12){int mode=b.id-10;boolean orbit=mc.world!=null && mc.world.provider instanceof com.vandorlabs.orbit.OrbitProvider && mc.world.getEntityByID(data.header.entity) instanceof EntityGroundVehicle;
            boolean orbitMode=orbit&&(mode==2||mode==0&&((EntityGroundVehicle)mc.world.getEntityByID(data.header.entity)).withinOrbitBuildBand());
            b.enabled=data.structure!=null&&mode!=data.header.strafe&&(orbitMode||data.header.strafe!=3&&!inFlight)&&(mode!=0||(orbit?orbitMode:data.header.sequence!=-1))&&(mode!=1||!data.structure.hasNonWheeledGear);b.visible=page==0;b.displayString=VehicleControllerDialog.modeButtonLabel(mode)+(mode==data.header.strafe?" (current)":"");}if(b.id==4){((RedstoneActivationButton)b).setMode(pilotMode);b.visible=page==1;}if(b.id>=90&&b.id<=93)b.enabled=b.id!=90+page;if(b.id==31){b.visible=page==0&&hasMount(true);b.enabled=data.structure!=null&&!inFlight;}if(b.id==32){b.visible=page==2;b.displayString=VehicleControllerDialog.securityLabel(security);b.enabled=hasMount(false)||security;}if(b.id==5)b.displayString=heightLabel();if(b.id==2)b.displayString="Taxi Mode: "+(taxiDraft?"ON":"OFF");}}
        private void failed(String message){inFlight=false;error=message;if(vehicleName!=null)sentDesign=designKey();if(controller()&&channels!=null){com.vandorlabs.redstone.ChannelList value=ChannelFields.parse(channels);if(value!=null)sent=key(value);}else sent=pilotHeight!=settingsData().getInteger("PilotHeight")?"H|"+pilotHeight:"T|"+taxiDraft;closing=false;selectedMode=-1;sentModes=modeChannels[0]==null?savedModes():modeChannels[0].getText()+"|"+modeChannels[1].getText()+"|"+modeChannels[2].getText();}
        private void apply(boolean controls){
            if(inFlight||!hasSettings())return;
            VehicleNetwork.Packet setting;
            if(controller()){
                if(vehicleName!=null&&!designKey().equals(sentDesign)){
                    setting=new VehicleNetwork.Packet(VehicleNetwork.DESIGN);setting.text=vehicleName.getText();setting.flag=security;setting.forward=(byte)acceptedCard;sentDesign=designKey();
                    setting.token=data.header.token;setting.entity=data.header.entity;setting.origin=settingsPos();inFlight=true;PacketHandler.INSTANCE.sendToServer(setting);return;
                }
                com.vandorlabs.redstone.ChannelList list=ChannelFields.parse(channels);if(list==null){if(!controls)return;list=com.vandorlabs.redstone.ChannelData.read(settingsData(),0);}
                String next=key(list);
                if(next.equals(sent)){
                    com.vandorlabs.redstone.ChannelList[] values=new com.vandorlabs.redstone.ChannelList[3];for(int i=0;i<3;i++){values[i]=ChannelFields.parse(modeChannels[i]);if(values[i]==null)return;}
                    String modes=values[0]+"|"+values[1]+"|"+values[2];if(modes.equals(sentModes))return;
                    inFlight=true;error="";sentModes=modes;PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessagePilotModes(settingsPos(),values,data.header.token,data.header.entity));return;
                }
                setting=new VehicleNetwork.Packet(VehicleNetwork.SETTINGS);setting.sequence=0;setting.text=list.toString();setting.forward=(byte)pilotMode;sent=next;
            }else{
                net.minecraft.nbt.NBTTagCompound saved=settingsData();
                if(pilotHeight!=saved.getInteger("PilotHeight")){
                    String next="H|"+pilotHeight;if(next.equals(sent))return;sent=next;setting=new VehicleNetwork.Packet(VehicleNetwork.HEIGHT);setting.strafe=(byte)pilotHeight;
                }else{
                    boolean savedTaxi=!saved.hasKey("TaxiMode",1)||saved.getBoolean("TaxiMode");if(taxiDraft==savedTaxi)return;
                    String next="T|"+taxiDraft;if(next.equals(sent))return;sent=next;setting=new VehicleNetwork.Packet(VehicleNetwork.TAXI);setting.flag=taxiDraft;
                }
            }
            setting.token=data.header.token;setting.entity=data.header.entity;setting.origin=settingsPos();
            inFlight=true;error="";PacketHandler.INSTANCE.sendToServer(setting);
        }
        @Override public void updateScreen(){
            if(vehicleName!=null){vehicleName.setVisible(page==0);vehicleName.updateCursorCounter();}
            if(channels!=null){channels.updateCursorCounter();for(GuiTextField f:modeChannels)f.updateCursorCounter();String current=draftKey()+(vehicleName==null?"":designKey());if(!current.equals(observed)){observed=current;delay=VehicleControllerDialog.TYPING_DELAY;error="";}if(delay>0)delay--;else apply(false);}
            else if(!controller())apply(false);
            refreshButtons();if(closing||selectedMode>=0){apply(true);if(!inFlight){if(selectedMode>=0){VehicleNetwork.Packet p=new VehicleNetwork.Packet(selectedMode==3?VehicleNetwork.SAFE_PARK:VehicleNetwork.MODE_SELECT);p.token=data.header.token;p.entity=data.header.entity;p.origin=settingsPos();p.sequence=selectedMode;PacketHandler.INSTANCE.sendToServer(p);}mc.displayGuiScreen(null);}}
        }
        @Override protected void mouseClicked(int x,int y,int button)throws java.io.IOException{if(GuiOptionCycle.rightClick(mc,buttonList,x,y,button,this::actionPerformed,2,4,5))return;super.mouseClicked(x,y,button);if(vehicleName!=null&&page==0)vehicleName.mouseClicked(x,y,button);if(channels!=null&&page==1){channels.mouseClicked(x,y,button);for(GuiTextField f:modeChannels)f.mouseClicked(x,y,button);}}
        @Override protected void keyTyped(char key,int code)throws java.io.IOException{if(code==1){closing=true;apply(true);return;}boolean used=vehicleName!=null&&page==0&&vehicleName.textboxKeyTyped(key,code);used|=channels!=null&&page==1&&channels.textboxKeyTyped(key,code);if(channels!=null&&page==1)for(GuiTextField f:modeChannels)used|=f.textboxKeyTyped(key,code);if(!used)super.keyTyped(key,code);}
        @Override public void drawScreen(int x,int y,float partial){
            if(controller()){
                drawDefaultBackground();int l=panelLeft(),t=panelTop(),w=panelWidth(),h=panelHeight();
                drawRect(l,t,l+w,t+h,VehicleControllerDialog.SHELL.body);drawRect(l,t,l+w,t+VehicleControllerDialog.SHELL.headerHeight,VehicleControllerDialog.SHELL.header);DialogHeader.logo(l,t,w,VehicleControllerDialog.SHELL.logoHeaderHeight);
                fontRenderer.drawString(VehicleControllerDialog.TITLE,l+VehicleControllerDialog.SHELL.titleX,t+VehicleControllerDialog.SHELL.titleY,0xffffff);
                VehicleStructure structure=data.structure;
                if(page==0){
                    fontRenderer.drawString(VehicleControllerDialog.NAME_LABEL,l+VehicleControllerDialog.TEXT_X,t+VehicleControllerDialog.NAME_LABEL_Y,0xdae8f0);
                    if(!hasMount(true))fontRenderer.drawSplitString(VehicleControllerDialog.CHIP_HELP,l+VehicleControllerDialog.TEXT_X,t+VehicleControllerDialog.CHIP_HELP_Y,VehicleControllerDialog.contentWidth(w)/2-4,0xaabbcc);
                    fontRenderer.drawString("Mode: "+VehicleControllerDialog.modeLabel(MathHelper.clamp(data.header.strafe,0,3)),l+VehicleControllerDialog.TEXT_X,t+VehicleControllerDialog.MODE_Y,0xdae8f0);
                    if(structure!=null){fontRenderer.drawString(structure.cells.size()+" blocks / "+structure.pilotSeats().size()+" Pilot Seats / "+structure.gearCount+" supports",l+VehicleControllerDialog.TEXT_X,t+VehicleControllerDialog.COUNT_Y,0xc4d0d8);fontRenderer.drawString(weightLabel,l+VehicleControllerDialog.TEXT_X,t+VehicleControllerDialog.WEIGHT_Y,0xc4d0d8);}
                    VehicleShapeRenderer.draw(previewShape,l+w*3/4F,t+100,w/2F-24,72);
                    String status=!error.isEmpty()?error:structure==null||data.header.sequence==-1?data.header.text:"Choose Taxi or Hover to assemble. Park restores native blocks.";
                    java.util.List<String> lines=fontRenderer.listFormattedStringToWidth(status==null?"Selection unavailable":status,w-28);
                    for(int i=0;i<Math.min(lines.size(),Math.max(0,(h-232)/10));i++)fontRenderer.drawString(lines.get(i),l+VehicleControllerDialog.TEXT_X,t+VehicleControllerDialog.STATUS_Y+i*10,0xffdd88);
                }else if(page==3){
                    drawFlightTab(l+VehicleControllerDialog.TEXT_X,t+VehicleControllerDialog.FLIGHT_Y,VehicleControllerDialog.contentWidth(w));
                }else if(page==2){
                    fontRenderer.drawString(hasMount(false)?"Access Card Mount attached":"Attach an Access Card Mount to enable security",l+VehicleControllerDialog.TEXT_X,t+VehicleControllerDialog.SECURITY_LABEL_Y,0xdae8f0);
                    fontRenderer.drawSplitString(VehicleControllerDialog.SECURITY_HELP,l+VehicleControllerDialog.TEXT_X,t+VehicleControllerDialog.SECURITY_HELP_Y,VehicleControllerDialog.contentWidth(w),0xaabbcc);
                }else if(channels!=null){
                    fontRenderer.drawString("Receive: toggle channels (0 = none)",l+14,t+60,0xdae8f0);
                    fontRenderer.drawString("Receive: mode channels (0 = none)",l+14,t+120,0xdae8f0);
                    for(int i=0;i<3;i++)fontRenderer.drawString(VehicleControllerDialog.modeButtonLabel(i),l+VehicleControllerDialog.TEXT_X,t+VehicleControllerDialog.modeLabelY(i),0xc4d0d8);
                    if(h>=250)fontRenderer.drawString(inFlight?"Applying...":!error.isEmpty()?fontRenderer.trimStringToWidth(error,w-28):"Valid changes apply automatically.",l+14,t+h-48,0xaabbcc);
                }
            }else{
                drawDefaultBackground();int l=left(),t=top();drawRect(l,t,l+256,t+160,0xdd171b23);drawRect(l+6,t+6,l+250,t+154,0xff343c49);
                fontRenderer.drawString("Pilot Seat",l+14,t+11,0xffffff);drawRect(l+151,t+26,l+243,t+135,0xff111820);fontRenderer.drawString("Preview",l+159,t+33,0xdddddd);
                net.minecraft.item.ItemStack model=new net.minecraft.item.ItemStack(com.vandorlabs.blocks.ModBlocks.PILOT_SEAT);net.minecraft.nbt.NBTTagCompound tag=new net.minecraft.nbt.NBTTagCompound();tag.setInteger("PilotHeight",pilotHeight);model.setTagInfo("BlockEntityTag",tag);
                GlStateManager.pushMatrix();GlStateManager.translate(l+169,t+57,0);GlStateManager.scale(3.5F,3.5F,1);RenderHelper.enableGUIStandardItemLighting();itemRender.renderItemAndEffectIntoGUI(model,0,0);RenderHelper.disableStandardItemLighting();GlStateManager.popMatrix();
                if(!error.isEmpty())fontRenderer.drawSplitString(error,l+14,t+98,126,0xffdd88);
            }
            super.drawScreen(x,y,partial);if(vehicleName!=null)vehicleName.drawTextBox();if(channels!=null){channels.drawTextBox();for(GuiTextField f:modeChannels)f.drawTextBox();}
        }
        private void drawFlightTab(int x,int y,int width){
            Entity raw=data.header.entity<0?null:mc.world.getEntityByID(data.header.entity);
            com.vandorlabs.vehicle.VehicleFlightReadout readout;
            if(raw instanceof EntityGroundVehicle)readout=((EntityGroundVehicle)raw).flightReadout();
            else{
                net.minecraft.nbt.NBTTagCompound tag=settingsData();
                if(parkedFlight==null)parkedFlight=com.vandorlabs.vehicle.VehicleFlightReadout.preview(data.structure,mc.world,
                        Math.max(0,tag.getDouble("VehicleWeight")),tag.getBoolean("VehicleWeightIncomplete"));
                readout=parkedFlight;
            }
            VehicleStructure liftStructure=raw instanceof EntityGroundVehicle?((EntityGroundVehicle)raw).structure:data.structure;
            String hoverLimit=liftStructure==null?null:"Hover lift capacity: "+com.vandorlabs.vehicle.VehicleFlight.hoverCapacity(liftStructure)+" weight units";
            if(readout.drives==0&&readout.thrusters==0){
                if(data.structure==null) {
                    fontRenderer.drawString("Complete and inspect the vehicle to measure its flight envelope.",x,y,0xc4d0d8);
                } else {
                    fontRenderer.drawString("Theoretical Max Takeoff Weight: 0 units",x,y,0xc4d0d8);
                    fontRenderer.drawString("Install a Maxwell Drive or vehicle thrusters to fly.",x,y+16,0xc4d0d8);
                    if(hoverLimit!=null)fontRenderer.drawString(hoverLimit,x,y+32,0xc4d0d8);
                }
                return;
            }
            fontRenderer.drawString("Maxwell Drives: "+readout.drives+"   Thrusters: "+readout.thrusters+(readout.thrusterOnly()?" (below Y 320, 72 kb/h)":""),x,y,0xdae8f0);
            String partial=readout.partialMass?" (partial)":"";
            fontRenderer.drawString(com.vandorlabs.physics.FlightEnvelope.weightEquation(readout.mass,readout.effectiveMass)+partial,x,y+16,0xc4d0d8);
            fontRenderer.drawString("Theoretical Max Takeoff Weight: "+weightLimit(readout.ratedThrust),x,y+30,0xc4d0d8);
            fontRenderer.drawString("Current takeoff limit: "+weightLimit(readout.thrust),x,y+44,0xc4d0d8);
            double dimensionCeiling=mc.world.provider.getDimension()==0?com.vandorlabs.physics.FlightEnvelope.MAX_ALTITUDE
                    :mc.world.getActualHeight()-(data.structure==null?1:data.structure.bounds.maxY+1);
            double projectedAltitude=readout.projectedAltitude(dimensionCeiling);
            String altitude=projectedAltitude>0?String.format(java.util.Locale.ROOT,"Y %,.0f",projectedAltitude):"Unavailable";
            double projectedSpeed=readout.projectedSpeed(dimensionCeiling);
            String speed=projectedSpeed>0?String.format(java.util.Locale.ROOT,"%,.1f kb/h",projectedSpeed*72):"Unavailable";
            fontRenderer.drawString("Projected max altitude: "+altitude,x,y+58,0xc4d0d8);
            fontRenderer.drawString("Projected max speed: "+speed,x,y+72,0xc4d0d8);
            if(!readout.canFly() && readout.thrust>0)haiku(x,y+89,0xffdd88,"The runway waits still","Laden wings cannot take flight","Let the cargo go");
            else if(readout.canFly() && readout.maximumAltitude()<com.vandorlabs.physics.FlightEnvelope.MAX_ALTITUDE)haiku(x,y+89,0x9fc8ff,"The thin heavens wait","Thrust fades as the air grows thin","Clouds keep their distance");
            fontRenderer.drawSplitString(hoverLimit==null?"Select Flight on the Status screen.":hoverLimit,x,y+120,width,0xaabbcc);
        }
        private static String weightLimit(double thrust) {
            return String.format(java.util.Locale.ROOT,"%,d units",(long)Math.floor(com.vandorlabs.physics.FlightEnvelope.takeoffMass(thrust)));
        }
        private void haiku(int x,int y,int color,String first,String second,String third){
            fontRenderer.drawString(first,x,y,color);
            fontRenderer.drawString(second,x,y+10,color);
            fontRenderer.drawString(third,x,y+20,color);
        }

        @Override protected void actionPerformed(GuiButton button){
            if(button.id==33&&button.enabled&&canSafePark()){selectedMode=3;return;}
            if(button.id>=90&&button.id<=93){page=button.id-90;initGui();return;}
            if(button.id==31&&button.enabled){apply(true);if(!inFlight){VehicleNetwork.Packet p=new VehicleNetwork.Packet(VehicleNetwork.DESIGN);p.sequence=1;p.token=data.header.token;p.entity=data.header.entity;p.origin=settingsPos();inFlight=true;PacketHandler.INSTANCE.sendToServer(p);}return;}
            if(button.id==32){security=!security;apply(true);refreshButtons();return;}
            if(button.id>=10&&button.id<=12&&button.enabled){selectedMode=button.id-10;return;}
            if(button.id==4)pilotMode=GuiOptionCycle.next(pilotMode,3);else if(button.id==5)pilotHeight=GuiOptionCycle.next(pilotHeight,4);else if(button.id==2)taxiDraft=!taxiDraft;else if(button.id==1)closing=true;
            apply(true);refreshButtons();
        }
        @Override public void onGuiClosed(){org.lwjgl.input.Keyboard.enableRepeatEvents(false);if(preview==this)preview=null;}
    }
}
