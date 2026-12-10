package com.vandorlabs.vehicle;

import com.vandorlabs.client.VehicleClient;
import com.vandorlabs.config.BlockAvailability;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import java.io.File;
import java.util.List;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.NetworkSystem;
import net.minecraft.network.Packet;
import java.net.InetAddress;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketChat;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** Both riders connect and send normal keyboard and interaction packets through their own Minecraft clients. */
@net.minecraftforge.fml.relauncher.SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid="vandorlabs",value=Side.CLIENT)
public final class CabinCrewChecks {
    static final BlockPos CHAIR=new BlockPos(4,1,0), SPARE=new BlockPos(3,1,3);
    private static final boolean PHYSICAL=!"anchored".equals(System.getenv("VANDOR_LABS_REENTRY_MODE"));
    private static final String PEER="CrewPeer", PREFIX="[VLCrewFixture] ";
    private static EntityGroundVehicle craft;
    private static EntityPlayerMP host,peer;
    private static int stage,ticks,actionTicks;
    private static String action="";
    private static Vec3d hostStart,peerStart;
    private static boolean jumped;
    private static java.util.UUID orbitCraft;
    private static double orbitGroundX, orbitGroundZ, orbitAnchorX, orbitAnchorZ;
    private static VehicleCouplingRuntimeChecks.Fixture docking;
    private static void settleOrbit(EntityGroundVehicle previous){
        // Drive the regular asynchronous journal and Anvil checkpoints while measuring the exact arrival pose.
        long deadline=System.nanoTime()+15_000_000_000L;
        while(OrbitTransfer.pending(previous.getUniqueID())&&System.nanoTime()<deadline){
            net.minecraft.world.WorldServer overworld=previous.world.getMinecraftServer().getWorld(0);
            overworld.getWorldInfo().setWorldTotalTime(overworld.getTotalWorldTime()+1);
            OrbitTransfer.tick(overworld);
            try{Thread.sleep(5);}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new IllegalStateException(ex);}
        }
        need(!OrbitTransfer.pending(previous.getUniqueID()),"orbit checkpoints retired");
    }
    private static net.minecraft.entity.item.EntityMinecartEmpty orbitCart;
    private static net.minecraft.entity.item.EntityFallingBlock orbitSand;
    private static net.minecraft.entity.item.EntityItem orbitItem;
    private static net.minecraft.entity.projectile.EntityArrow orbitArrow;
    private static double exitZ;
    private static long deadline;
    private static Future<?> pending;

    private static Vec3d dockOperatorPosition(){
        return new Vec3d(docking.chest).addVector(.5,.875,.5);
    }
    private static void moveDockOperator(){
        Vec3d at=dockOperatorPosition();
        host.motionX=host.motionY=host.motionZ=0;
        host.connection.setPlayerLocation(at.x,at.y,at.z,host.rotationYaw,0);
    }

    private static void profileCrossing(Thread server){
        Thread sampler=new Thread(()->{
            java.util.Map<String,Integer> stacks=new java.util.HashMap<>();
            long start=System.nanoTime();
            while(System.nanoTime()-start<3_000_000_000L){
                StackTraceElement[] frames=server.getStackTrace();
                StringBuilder trace=new StringBuilder();
                for(int i=0;i<Math.min(14,frames.length);i++)trace.append(frames[i].getClassName()).append('.').append(frames[i].getMethodName()).append(' ');
                stacks.merge(trace.toString(),1,Integer::sum);
                try{Thread.sleep(10);}catch(InterruptedException done){return;}
            }
            stacks.entrySet().stream().sorted(java.util.Map.Entry.<String,Integer>comparingByValue().reversed()).limit(12).forEach(e->
                    System.out.println("[vandorlabs] orbit crossing samples "+e.getValue()+" "+e.getKey()));
        },"Orbit crossing fixture sampler");
        sampler.setDaemon(true);sampler.start();
    }
    private static void need(boolean good,String message){
        if(!good)throw new IllegalStateException("Cabin crew stage="+stage+" ticks="+ticks+" "+message);
    }
    private static void next(int n){
        if(n>2)System.out.println("[vandorlabs] crew fixture stage "+n);
        stage=n;ticks=0;
    }
    private static void order(String text){peer.connection.sendPacket(new SPacketChat(new TextComponentString(PREFIX+text)));}
    private static void forward(Minecraft mc,boolean held){CabinWalkChecks.key(mc.gameSettings.keyBindForward,held);}
    private static EntityGroundVehicle local(Minecraft mc){
        if(mc.player==null)return null;
        Entity e=mc.player.getRidingEntity();
        return e instanceof EntityGroundVehicle&&((EntityGroundVehicle)e).view!=null?(EntityGroundVehicle)e:null;
    }
    private static boolean seatClick(Minecraft mc,EntityGroundVehicle vehicle,BlockPos seat)throws Exception{
        Vec3d feet=vehicle.cabin.position(mc.player,1);
        if(feet==null)return false;
        Vec3d delta=new Vec3d(seat).addVector(.5,.45,.5).subtract(feet.addVector(0,mc.player.getEyeHeight(),0));
        CabinWalkChecks.look(mc,(float)Math.toDegrees(Math.atan2(-delta.x,delta.z)),(float)-Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z))));
        VehicleInteraction.Target hit=VehicleInteraction.pointed(mc.player);
        if(hit==null||hit.hit.action!=VehicleSelection.Action.BOARD||!VehicleSeats.lower(hit.hit.cell.state,hit.hit.cell.pos).equals(seat)){
            if((ticks+actionTicks)%50==0)System.out.println("[vandorlabs] crew seat ray from "+feet+" target "+seat+" hit "+(hit==null?"none":hit.hit.cell.pos+" "+hit.hit.action));
            return false;
        }
        CabinWalkChecks.click(mc);
        return true;
    }
    private static void setup(Minecraft mc)throws Exception{
        mc.gameSettings.pauseOnLostFocus=false;
        mc.gameSettings.thirdPersonView=1;
        mc.displayGuiScreen(null);
        Configuration cfg=new Configuration(new File(mc.mcDataDir,"config/crew-test.cfg"));
        cfg.load();cfg.get("vehicles","cruiseCoordinates","anchored").set(PHYSICAL?"physical":"anchored");cfg.save();
        BlockAvailability.load(cfg.getConfigFile());
        mc.getIntegratedServer().setOnlineMode(false);
        mc.getIntegratedServer().getNetworkSystem().addLanEndpoint(InetAddress.getLoopbackAddress(),Integer.getInteger("vandorlabs.cabinCrewPort"));
        // The vanilla LAN switch also disables pausing the integrated server while a menu is open.
        // Bind only the loopback endpoint instead of broadcasting a LAN game to the local network.
        ReflectionHelper.setPrivateValue(IntegratedServer.class,mc.getIntegratedServer(),true,"isPublic","field_71346_p");
        prepareLoopback(mc.getIntegratedServer().getNetworkSystem());
        deadline=System.nanoTime()+300_000_000_000L;
        System.out.println("[vandorlabs] cabin crew READY");
    }

    // Forge can advance a TCP channel to PLAY on the server thread before Netty has written
    // the queued LOGIN packets. Encode them with the LOGIN table on this test endpoint.
    private static void prepareLoopback(NetworkSystem network){
        List<ChannelFuture> endpoints=ReflectionHelper.getPrivateValue(NetworkSystem.class,network,"endpoints","field_151274_e");
        endpoints.get(endpoints.size()-1).channel().pipeline().addFirst(new ChannelInboundHandlerAdapter(){
            @Override public void channelRead(ChannelHandlerContext context,Object message)throws Exception{
                if(message instanceof Channel)((Channel)message).pipeline().addFirst(new ChannelInboundHandlerAdapter(){
                    @Override public void channelActive(ChannelHandlerContext child)throws Exception{
                        child.pipeline().addAfter("encoder","crewLoginOrdering",new ChannelOutboundHandlerAdapter(){
                            @Override public void write(ChannelHandlerContext out,Object packet,ChannelPromise promise)throws Exception{
                                if(!(packet instanceof Packet)||EnumConnectionState.getFromPacket((Packet<?>)packet)!=EnumConnectionState.LOGIN){
                                    super.write(out,packet,promise);
                                    return;
                                }
                                Packet<?> login=(Packet<?>)packet;
                                PacketBuffer bytes=new PacketBuffer(out.alloc().buffer());
                                try{
                                    bytes.writeVarInt(EnumConnectionState.LOGIN.getPacketId(EnumPacketDirection.CLIENTBOUND,login));
                                    login.writePacketData(bytes);
                                }catch(Exception failure){
                                    bytes.release();
                                    throw failure;
                                }
                                // The following handlers apply vanilla framing and negotiated compression.
                                out.write(bytes,promise);
                            }
                        });
                        super.channelActive(child);
                    }
                });
                super.channelRead(context,message);
            }
        });
    }

    static boolean host(Minecraft mc)throws Exception{
        need(++ticks<1400&&(deadline==0||System.nanoTime()<deadline),"timeout; host="+local(mc)+" feet="+(local(mc)==null?null:local(mc).cabin.position(mc.player,1))+" action="+action+" passengerPose="+(host==null?null:VehicleClient.renderedRiderSitting(host.getUniqueID()))+" pilotPose="+(peer==null?null:VehicleClient.renderedRiderSitting(peer.getUniqueID())));
        if(pending!=null){if(!pending.isDone())return false;pending.get();pending=null;}
        EntityGroundVehicle vehicle=local(mc);
        if(stage==0){setup(mc);next(1);}
        else if(stage==1){
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                peer=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(PEER);
                if(peer==null)return;
                host=mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());
                craft=CabinWalkChecks.aircraft(host,true);
                peer.connection.setPlayerLocation(host.posX,host.posY,host.posZ,0,0);
                need(craft.board(host,CHAIR)&&craft.board(peer)&&craft.getControllingPassenger()==peer,"pilot boards second, passenger boards first");
            });
            next(2);
        }else if(stage==2&&peer==null){stage=1;}
        else if(stage==2&&vehicle!=null&&vehicle.getPassengers().size()==2&&ticks>15){
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                craft.requestFlight(peer);
                craft.setPosition(craft.posX,craft.cruise.handoffAltitude()+2,craft.posZ);
                need(craft.cruise.move(0,1,0)&&!craft.cruise.projected(),"physical configuration falls back for two connected riders");
                need(craft.cruise.move(0,64,8192),"remote route");VehicleNetwork.state(craft);
            });
            next(3);
        }else if(stage==3&&vehicle!=null&&vehicle.cruise.active()&&vehicle.flying()){
            if(Boolean.getBoolean("vandorlabs.orbitChecks")){
                pending=mc.getIntegratedServer().addScheduledTask(()->{
                    craft.cruise.move(0,10000-craft.flightAltitude(),0);
                    orbitGroundX=craft.cruise.x(); orbitGroundZ=craft.cruise.z();
                    orbitAnchorX=craft.posX;orbitAnchorZ=craft.posZ;
                    orbitCraft=craft.getUniqueID();
                    if(Boolean.getBoolean("vandorlabs.profileOrbitCrossing"))profileCrossing(Thread.currentThread());
                    need(craft.moveFlight(0,3,0,craft.rotationYaw,craft.flightPitch(),craft.flightBank())==VehicleFlightMotion.Result.MOVED,"cross upper boundary");
                    settleOrbit(craft);
                    craft=(EntityGroundVehicle)peer.getRidingEntity();
                    need(craft!=null && craft.cruise.orbit() && Math.abs(craft.posY+125)<.001,"negative orbit entry with overshoot");
                    need(Math.abs(craft.cruise.x()-orbitGroundX)<.00001 && Math.abs(craft.cruise.z()-orbitGroundZ)<.00001,"geographic alignment at crossing");
                    need(host.getRidingEntity()==craft && craft.getControllingPassenger()==peer && orbitCraft.equals(craft.getUniqueID()),"same craft and seats in orbit");
                    orbitItem=new net.minecraft.entity.item.EntityItem(craft.world,craft.posX+6,-128,craft.posZ,new net.minecraft.item.ItemStack(net.minecraft.init.Items.APPLE));
                    orbitItem.motionX=orbitItem.motionY=orbitItem.motionZ=0;
                    orbitArrow=new net.minecraft.entity.projectile.EntityTippedArrow(craft.world);
                    orbitArrow.setPosition(craft.posX+8,-160,craft.posZ);
                    orbitCart=new net.minecraft.entity.item.EntityMinecartEmpty(craft.world,craft.posX+9,-128,craft.posZ);
                    orbitSand=new net.minecraft.entity.item.EntityFallingBlock(craft.world,craft.posX+10,-128,craft.posZ,net.minecraft.init.Blocks.SAND.getDefaultState());
                    orbitSand.fallTime=101;
                    craft.world.spawnEntity(orbitCart);craft.world.spawnEntity(orbitSand);
                    craft.world.spawnEntity(orbitItem);craft.world.spawnEntity(orbitArrow);
                });next(20);return false;
            }
            CabinWalkChecks.chord(mc,true);next(4);
        }else if(stage==20 && vehicle!=null && vehicle.cruise.orbit() && ticks>30){
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                need(!orbitCart.isDead && orbitCart.ticksExisted>5 && !orbitSand.isDead && orbitSand.fallTime>106,"orbit preserves minecarts and falling blocks below -64");
                need(!orbitItem.isDead && !orbitArrow.isDead && orbitItem.ticksExisted>5 && orbitArrow.ticksExisted>5,"void preserves ticking items and arrows");
                need(Math.abs(orbitItem.posY+128)<.01 && Math.abs(orbitArrow.posY+160)<.01,"co-orbiting item and arrow remain in free fall: "+orbitItem.posY+", "+orbitArrow.posY);
                need(Math.sqrt(craft.motionX*craft.motionX+craft.motionY*craft.motionY+craft.motionZ*craft.motionZ)<=VehicleFlightReadout.HIGH_FLIGHT_SPEED_LIMIT+.001,"powered orbit speed limit");
                need(!craft.withinOrbitBuildBand(),"negative orbit park disabled");
                craft.leaveFlight(2);
                for(int i=0;i<120 && craft.flying();i++)craft.onUpdate();
                need(craft.hover && !craft.flying() && craft.posY<0,"switch to Hover at negative Y");
                double held=craft.posY;
                for(int i=0;i<8;i++)craft.onUpdate();
                need(Math.abs(craft.posY-held)<.01,"negative Y hover holds height");
                craft.requestFlight(peer);
                while(craft.posY<1024)need(craft.moveFlight(0,Math.min(12,1024-craft.posY),0,craft.rotationYaw,0,0)==VehicleFlightMotion.Result.MOVED,"orbit climb through zero and build height at "+craft.posY);
                VehicleNetwork.state(craft,true);
            });next(21);
        }else if(stage==21 && vehicle!=null && vehicle.posY>512){
            mc.gameSettings.hideGUI=true;
            mc.player.rotationPitch=mc.player.prevRotationPitch=35;
            if(ticks<50 || !com.vandorlabs.client.OrbitSurface.covered())return false;
            javax.imageio.ImageIO.write(net.minecraft.util.ScreenShotHelper.createScreenshot(mc.displayWidth,mc.displayHeight,mc.getFramebuffer()),
                    "png",new File(mc.mcDataDir.getParentFile(),"orbit-view.png"));
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                need(!craft.withinOrbitBuildBand(),"orbit park disabled above the build band");
                craft.setPosition(craft.posX,80,craft.posZ);
                craft.updatePassenger(host);craft.updatePassenger(peer);
                try{
                    craft.teleportingPassenger=host;
                    host.dismountRidingEntity();
                    craft.teleportingPassenger=null;
                    docking=new VehicleCouplingRuntimeChecks.Fixture(peer.getServerWorld(),host,new BlockPos(craft.posX+12,80,craft.posZ));
                    need(docking.craft.setHover(true),"station fixture hovers");
                    docking.submit(docking.attachPlan());
                    docking.submit(docking.detachPlan());
                    need(docking.world.getTileEntity(docking.chest) instanceof net.minecraft.tileentity.TileEntityChest,"released cargo remains in block mode");
                    net.minecraft.tileentity.TileEntityChest cargo=(net.minecraft.tileentity.TileEntityChest)docking.world.getTileEntity(docking.chest);
                    need(!cargo.getStackInSlot(0).isEmpty() && "Coupled cargo".equals(cargo.getName()),"detached station inventory preserved");
                    moveDockOperator();
                }catch(Exception failure){throw new IllegalStateException("Orbit docking fixture",failure);}
            });next(25);
        }else if(stage==25 && ticks>10){
            Vec3d station=dockOperatorPosition();
            boolean clientAtStation=!mc.player.isRiding() && mc.player.getPositionVector().squareDistanceTo(station)<1;
            if(clientAtStation || ticks%20==0){
                pending=mc.getIntegratedServer().addScheduledTask(()->{
                    if(!clientAtStation || host.isRiding() || host.getPositionVector().squareDistanceTo(station)>=1){
                        moveDockOperator();
                        return;
                    }
                    VehicleService.screenMode(host,docking.craft.structure.controller().pos,docking.craft,0);
                    next(24);
                });
            }
        }else if(stage==24 && ticks>20){
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                if(VehicleTransfer.busy(docking.world))return;
                try{
                    need(docking.craft.isDead && docking.world.getBlockState(docking.base.east().up(2)).getBlock()==com.vandorlabs.blocks.ModBlocks.VEHICLE_CONTROLLER,"orbit Park publishes real controller blocks; operator="+host.getPositionVector()+" craft="+docking.craft.getPositionVector()+" blocked="+docking.craft.ownershipBlocked);
                }catch(Exception failure){throw new IllegalStateException("Orbit docking fixture",failure);}
                finally{if(docking!=null)docking.close();}
                need(host.startRiding(craft,true),"dock operator returns to crew");
                craft.setPosition(craft.posX,-128,craft.posZ);
                need(craft.moveFlight(0,-4,0,craft.rotationYaw,craft.flightPitch(),craft.flightBank())==VehicleFlightMotion.Result.MOVED,"return descent");
                settleOrbit(craft);
                craft=(EntityGroundVehicle)peer.getRidingEntity();
                need(craft!=null && craft.dimension==0 && craft.cruise.active() && Math.abs(craft.flightAltitude()-9996)<.01,"cruise return overshoot");
                need(Math.abs(craft.posX-orbitAnchorX)<.01 && Math.abs(craft.posZ-orbitAnchorZ)<.01,"return uses existing surface tracking anchor");
                need(craft==host.getRidingEntity() && peer==craft.getControllingPassenger() && orbitCraft.equals(craft.getUniqueID()),"crew and vehicle restored");
                next(22);
            });
        }else if(stage==22 && vehicle!=null && vehicle.dimension==0 && vehicle.getPassengers().size()==2 && ticks>30){
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                final EntityGroundVehicle before=craft;
                final boolean[] refused={false};
                Object veto=new Object(){
                    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent public void mount(net.minecraftforge.event.entity.EntityMountEvent event){
                        if(event.isMounting() && event.getEntityMounting()==peer && event.getEntityBeingMounted() instanceof EntityGroundVehicle
                                && event.getEntityBeingMounted().dimension!=0){refused[0]=true;event.setCanceled(true);}
                    }
                };
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(veto);
                try{
                    craft.cruise.move(0,10000-craft.flightAltitude(),0);
                    craft.moveFlight(0,3,0,craft.rotationYaw,craft.flightPitch(),craft.flightBank());
                    settleOrbit(craft);
                    need(refused[0] && host.getRidingEntity()==before && peer.getRidingEntity()==before
                            && !before.isDead && !before.transferInProgress,"late mount veto restored both crew to their original hull");
                }finally{net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(veto);}
                order("pass");
            });next(23);
        }else if(stage==23 && ticks>30){
            System.out.println("[vandorlabs] cruise-physical PASS orbit crew round trip, negative-Y item and arrow, altitude 1024");
            return true;
        }else if(stage==4&&vehicle!=null&&vehicle.walkingInCabin(mc.player)){
            CabinWalkChecks.chord(mc,false);
            hostStart=vehicle.cabin.position(mc.player,1);
            CabinWalkChecks.look(mc,0,0);forward(mc,true);CabinWalkChecks.key(mc.gameSettings.keyBindJump,true);
            next(5);
        }else if(stage==5&&vehicle!=null){
            Vec3d current=vehicle.cabin.position(mc.player,1);
            jumped|=current.y>hostStart.y+.3;
            if(ticks>=4)CabinWalkChecks.key(mc.gameSettings.keyBindJump,false);
            if(current.z-hostStart.z>.9)forward(mc,false);
            if(!jumped||current.z-hostStart.z<.9||Math.abs(current.y-hostStart.y)>.02||ticks<16)return false;
            if(!Boolean.FALSE.equals(VehicleClient.renderedRiderSitting(mc.player.getUniqueID()))
                    ||!Boolean.TRUE.equals(VehicleClient.renderedRiderSitting(peer.getUniqueID())))return false;
            System.out.println("[vandorlabs] cabin crew mixed render PASS standing passenger and seated pilot");
            // The real host is the passenger, so these inputs must not pitch the craft.
            need(Math.abs(vehicle.flightPitch())<.05&&Math.abs(vehicle.flightBank())<.05,"walking passenger steered seated pilot's aircraft");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                need(craft.getControllingPassenger()==peer&&!craft.board(host,craft.structure.seat),"occupied cockpit cannot be taken");
                order("walk");
            });
            next(6);
        }else if(stage==6&&vehicle!=null){
            Entity actor=mc.world.getPlayerEntityByUUID(peer.getUniqueID());
            if(actor==null||!vehicle.walkingInCabin(actor))return false;
            if(!Boolean.FALSE.equals(VehicleClient.renderedRiderSitting(peer.getUniqueID())))return false;
            if(peerStart==null){peerStart=vehicle.cabin.position(actor,1);return false;}
            if(vehicle.cabin.position(actor,1).z-peerStart.z<.55)return false;
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                need(craft.cabin.walking(host)&&craft.cabin.walking(peer),"both connected riders standing");
                Vec3d a=craft.cabin.position(host,1),b=craft.cabin.position(peer,1);
                need(a.distanceTo(b)>.6,"independent local feet");
                EntityGroundVehicle restored=new EntityGroundVehicle(craft.world);
                NBTTagCompound saved=craft.writeToNBT(new NBTTagCompound());
                restored.readFromNBT(saved);
                need(restored.cabin.position(host,1).distanceTo(a)<1e-5&&restored.cabin.position(peer,1).distanceTo(b)<1e-5,"two persisted walkers");
                NBTTagCompound legacy=saved.getCompoundTag("FlightCabin").getTagList("Walkers",10).getCompoundTagAt(0);
                saved.setTag("FlightCabin",legacy);restored.readFromNBT(saved);
                need(restored.cabin.walking(host)!=restored.cabin.walking(peer),"original single walker NBT restores exactly one");
                restored.setDead();order("hold");
            });
            next(7);
        }else if(stage==7&&vehicle!=null){
            if(vehicle.walkingInCabin(mc.player)){if(ticks%5==0)seatClick(mc,vehicle,vehicle.structure.seat);return false;}
            need(vehicle.getControllingPassenger()==mc.player,"passenger takes unoccupied pilot seat");
            pending=mc.getIntegratedServer().addScheduledTask(()->order("spare"));next(8);
        }else if(stage==8&&vehicle!=null){
            Entity actor=mc.world.getPlayerEntityByUUID(peer.getUniqueID());
            if(actor==null||vehicle.walkingInCabin(actor)||!vehicle.seatForPassenger(actor).equals(SPARE))return false;
            if(!Boolean.TRUE.equals(VehicleClient.renderedRiderSitting(peer.getUniqueID())))return false;
            need(vehicle.getControllingPassenger()==mc.player,"peer sat in spare chair while host retains controls");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                need(!craft.board(host,SPARE)&&craft.getControllingPassenger()==host,"occupied spare chair preserved");
                exitZ=craft.cruise.z();order("exit");
            });next(9);
        }else if(stage==9&&vehicle!=null&&vehicle.getPassengers().size()==1&&vehicle.cruise.projected()==PHYSICAL){
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                need(peer.getRidingEntity()==null&&Math.abs(peer.posZ-exitZ)<150&&peer.posY<craft.flightAltitude()+5,"walked off at geographic position");
                need(craft.getControllingPassenger()==host&&craft.poweredFlight(),"remaining pilot continues in Physical");
                order("pass");
            });next(10);
        }else if(stage==10&&ticks>30){
            System.out.println("[vandorlabs] cruise-physical PASS two connected clients walk, jump, exchange pilot/passenger seats, occupy independently, save both feet, and resume selected cruise mode after edge exit");
            return true;
        }
        return false;
    }

    @SubscribeEvent public static void command(ClientChatReceivedEvent event){
        if(!Boolean.getBoolean("vandorlabs.cabinCrewPeer"))return;
        String message=event.getMessage().getUnformattedText();
        if(message.startsWith(PREFIX)){action=message.substring(PREFIX.length());actionTicks=0;event.setCanceled(true);}
    }
    @SubscribeEvent public static void peerTick(TickEvent.ClientTickEvent event)throws Exception{
        if(event.phase!=TickEvent.Phase.END||!Boolean.getBoolean("vandorlabs.cabinCrewPeer"))return;
        Minecraft mc=Minecraft.getMinecraft();mc.gameSettings.pauseOnLostFocus=false;
        if(action.equals("pass")){
            System.out.println("[vandorlabs] cruise-physical PASS connected crew peer packet controls, chair click, geographic edge exit");mc.shutdown();action="";return;
        }
        EntityGroundVehicle vehicle=local(mc);
        if(vehicle==null){if(action.equals("exit"))forward(mc,false);return;}
        if(mc.currentScreen!=null){mc.displayGuiScreen(null);mc.setIngameFocus();}
        boolean walking=vehicle.walkingInCabin(mc.player);
        if(action.equals("walk")||action.equals("exit")){
            CabinWalkChecks.chord(mc,!walking);
            if(walking){
                CabinWalkChecks.look(mc,action.equals("exit")?180:0,0);forward(mc,action.equals("exit")||++actionTicks<=9);
            }
        }else if(action.equals("hold")){forward(mc,false);CabinWalkChecks.chord(mc,false);}
        else if(action.equals("spare")){
            forward(mc,false);
            if(walking&&++actionTicks%5==0)seatClick(mc,vehicle,SPARE);
        }
    }
    private CabinCrewChecks(){}
}
