package com.vandorlabs.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.opengl.ARBTimerQuery;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GLContext;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.util.*;

/**
 * Opt-in hardware profile of one stationary camera in an existing save. It keeps the
 * player's graphics settings (except vsync, frame cap and GUI), waits until every chunk in
 * render distance is loaded and compiled, then measures natural frame intervals, GPU frame
 * time, per-type tile renderer CPU time and on/off ablation of the costliest renderers.
 * Never active during ordinary play.
 */
public final class SceneProfile {
    private static final boolean ENABLED=Boolean.getBoolean("vandorlabs.sceneProfile");
    private static final String SAVE=System.getProperty("vandorlabs.sceneProfileSave","benchmark-world");
    private static double[] CAMERA=parse(System.getProperty("vandorlabs.sceneProfileCamera","1317,118,-12147,142.4,4.8"));
    /**
     * Optional camera sequence, "label@x,y,z,yaw,pitch;...": each camera is settled, measured and
     * reported in turn within one client session, writing scene-profile-LABEL.txt per camera.
     */
    private static final List<String[]> CAMERAS=cameras(System.getProperty("vandorlabs.sceneProfileCameras",""));
    private static int cameraIndex;
    private static List<String[]> cameras(String spec){
        List<String[]> out=new ArrayList<>();
        for(String part:spec.split(";")){part=part.trim();if(part.isEmpty())continue;int at=part.indexOf('@');if(at<1)throw new IllegalArgumentException("Camera entries need label@x,y,z,yaw,pitch");out.add(new String[]{part.substring(0,at),part.substring(at+1)});}
        return out;
    }
    private static final long TIME=Long.getLong("vandorlabs.sceneProfileTime",1000);
    private static final int RENDER_DISTANCE=Integer.getInteger("vandorlabs.sceneProfileRenderDistance",0);
    private static final int SECONDS=Integer.getInteger("vandorlabs.sceneProfileSeconds",45);
    private static final int TIMING_SECONDS=Integer.getInteger("vandorlabs.sceneProfileTimingSeconds",20);
    private static final int ABLATE=Integer.getInteger("vandorlabs.sceneProfileAblate",6);
    private static final int ABLATE_SECONDS=Integer.getInteger("vandorlabs.sceneProfileAblateSeconds",8);
    private static final int LEAD_SECONDS=Integer.getInteger("vandorlabs.sceneProfileLeadSeconds",6);
    private static final int SETTLE_SECONDS=Integer.getInteger("vandorlabs.sceneProfileSettleSeconds",20);
    private static final int SETTLE_TIMEOUT=Integer.getInteger("vandorlabs.sceneProfileSettleTimeout",600);
    private static String LABEL=System.getProperty("vandorlabs.sceneProfileLabel","run");
    static {if(!CAMERAS.isEmpty()){LABEL=CAMERAS.get(0)[0];CAMERA=parse(CAMERAS.get(0)[1]);}}

    private enum Stage{MENU,LOADING,SETTLE,LEAD,NATURAL,SAMPLE,TIMING,ABLATION,SHOTS,VEHICLE,DONE}
    /** Optional close-ups after profiling: "cameraX,Y,Z,targetX,Y,Z;..." each captured with door chunk baking on and off. */
    private static final String SHOTS=System.getProperty("vandorlabs.sceneProfileShots","");
    private static double[] camera;
    private static int shot,shotStep;
    private static final int SAMPLE_SECONDS=Integer.getInteger("vandorlabs.sceneProfileSampleSeconds",15);
    private static Stage stage=Stage.MENU;
    private static int menuTicks,serverPlacements;
    private static long stageStart,lastFrame,noUpdatesSince,settleStart,lastQuiet;
    private static File output;
    private static final StringBuilder report=new StringBuilder();
    private static final com.sun.management.ThreadMXBean BEAN=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();

    // Natural window samples.
    private static final List<Long> intervals=new ArrayList<>();
    private static final List<Long> gpuFrames=new ArrayList<>();
    private static long cpuStart,bytesStart;
    private static final long[] gpuStartQ=new long[16],gpuEndQ=new long[16];
    private static int[] queries;
    private static int gpuCursor;
    private static boolean gpuTimers;

    // Ablation schedule: alternating control/omitted windows per group.
    private static final List<String> groupNames=new ArrayList<>();
    private static final List<Set<Object>> groups=new ArrayList<>();
    private static int ablationIndex;
    private static boolean ablationOmitted;
    private static long windowNanos,windowFrames;
    private static final List<double[]> ablationResults=new ArrayList<>();

    public static boolean enabled(){return ENABLED;}

    public static void tick(Minecraft mc,File directory){
        if(!ENABLED)return;
        output=directory;
        mc.gameSettings.pauseOnLostFocus=false;
        mc.gameSettings.hideGUI=true;
        if(mc.gameSettings.enableVsync||mc.gameSettings.limitFramerate!=260){
            mc.gameSettings.enableVsync=false;mc.gameSettings.limitFramerate=260;Display.setVSyncEnabled(false);
        }
        if(RENDER_DISTANCE>0)mc.gameSettings.renderDistanceChunks=RENDER_DISTANCE;
        if(mc.world==null){
            if(stage==Stage.MENU&&++menuTicks>60&&mc.getIntegratedServer()==null){
                stage=Stage.LOADING;
                System.out.println("[vandorlabs] scene-profile loading save "+SAVE);
                mc.launchIntegratedServer(SAVE,SAVE,null);
            }
            return;
        }
        if(mc.player==null||mc.getIntegratedServer()==null)return;
        if(mc.currentScreen!=null){mc.displayGuiScreen(null);mc.setIngameFocus();}
        if(stage==Stage.LOADING){
            install();
            stage=Stage.SETTLE;settleStart=stageStart=System.nanoTime();
            System.out.println("[vandorlabs] scene-profile settling renderDistance="+mc.gameSettings.renderDistanceChunks+" display="+mc.displayWidth+"x"+mc.displayHeight);
            String renderer=String.valueOf(org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER)),required=System.getProperty("vandorlabs.sceneProfileRenderer","");
            System.out.println("[vandorlabs] scene-profile renderer="+renderer);
            if(!required.isEmpty()&&!renderer.contains(required)){System.out.println("[vandorlabs] scene-profile FAIL renderer "+renderer+" does not contain "+required);stage=Stage.DONE;mc.shutdown();return;}
            int minWidth=Integer.getInteger("vandorlabs.sceneProfileMinWidth",0);
            if(mc.displayWidth<minWidth){System.out.println("[vandorlabs] scene-profile FAIL display "+mc.displayWidth+"x"+mc.displayHeight+" is narrower than "+minWidth);stage=Stage.DONE;mc.shutdown();return;}
        }
        if(stage==Stage.VEHICLE){vehicleTick(mc);return;}
        // Re-send the camera to the integrated server until the player has arrived there.
        if(stage==Stage.SETTLE&&(serverPlacements==0||mc.player.getDistanceSq(CAMERA[0],CAMERA[1],CAMERA[2])>1&&serverPlacements<40&&mc.world.getTotalWorldTime()%20==0))place(mc);
        double[] c=camera==null?CAMERA:camera;
        mc.player.setLocationAndAngles(c[0],c[1],c[2],(float)c[3],(float)c[4]);
        mc.player.prevRotationYaw=mc.player.rotationYaw;mc.player.prevRotationPitch=mc.player.rotationPitch;
        mc.player.motionX=mc.player.motionY=mc.player.motionZ=0;
        if(mc.playerController.getCurrentGameType()!=GameType.SPECTATOR)mc.playerController.setGameType(GameType.SPECTATOR);
    }

    private static void place(Minecraft mc){
        serverPlacements++;
        mc.getIntegratedServer().addScheduledTask(()->{
            net.minecraft.world.World world=mc.getIntegratedServer().getWorld(0);
            world.getGameRules().setOrCreateGameRule("doDaylightCycle","false");
            world.getGameRules().setOrCreateGameRule("doWeatherCycle","false");
            world.getGameRules().setOrCreateGameRule("doMobSpawning","false");
            world.setWorldTime(TIME);world.getWorldInfo().setRaining(false);world.getWorldInfo().setThundering(false);
            EntityPlayerMP player=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
            double[] c=camera==null?CAMERA:camera;
            if(player!=null){player.setGameType(GameType.SPECTATOR);player.connection.setPlayerLocation(c[0],c[1],c[2],(float)c[3],(float)c[4]);}
        });
    }

    public static void render(TickEvent.RenderTickEvent event){
        if(!ENABLED||stage.ordinal()<Stage.SETTLE.ordinal()||stage==Stage.DONE)return;
        Minecraft mc=Minecraft.getMinecraft();
        if(mc.world==null)return;
        if(event.phase==TickEvent.Phase.START){
            if((stage==Stage.NATURAL||vehicleGpuWindow())&&gpuTimers&&queries!=null){int slot=gpuCursor%16;ARBTimerQuery.glQueryCounter(queries[slot*2],ARBTimerQuery.GL_TIMESTAMP);}
            return;
        }
        long now=System.nanoTime();
        long interval=lastFrame==0?0:now-lastFrame;lastFrame=now;
        switch(stage){
            case SETTLE:settle(mc,now);break;
            case LEAD:if(now-stageStart>LEAD_SECONDS*1_000_000_000L)beginNatural(now);break;
            case NATURAL:natural(mc,now,interval);break;
            case SAMPLE:if(now-stageStart>SAMPLE_SECONDS*1_000_000_000L){Sampler.stop(output,LABEL);stage=Stage.TIMING;stageStart=System.nanoTime();Timed.STATS.clear();Timed.frames=0;Timed.timing=true;}break;
            case TIMING:Timed.frames++;if(now-stageStart>TIMING_SECONDS*1_000_000_000L)finishTiming(now);break;
            case ABLATION:ablation(mc,now,interval);break;
            case SHOTS:shots(mc,now);break;
            case VEHICLE:vehicleFrame(mc,now,interval);break;
            default:break;
        }
    }

    private static void settle(Minecraft mc,long now){
        int missing=missingChunks(mc);
        boolean quiet=missing==0&&mc.renderGlobal.hasNoChunkUpdates();
        if(!quiet)noUpdatesSince=0;else{if(noUpdatesSince==0)noUpdatesSince=now;lastQuiet=now;}
        if(now-stageStart>10_000_000_000L){
            stageStart=now;
            System.out.println("[vandorlabs] scene-profile settle missingChunks="+missing+" chunkUpdatesPending="+!mc.renderGlobal.hasNoChunkUpdates()+" "+mc.renderGlobal.getDebugInfoRenders()+" fps="+Minecraft.getDebugFPS()+" "+WallChunkBake.diagnostics()+" "+DoorChunkBake.diagnostics());
        }
        // Periodic block updates (redstone clocks, lamps) can keep re-dirtying one section; after
        // 90 seconds a scene whose chunks were quiet within the last two seconds counts as settled.
        boolean steady=quiet&&now-noUpdatesSince>5_000_000_000L||missing==0&&now-settleStart>90_000_000_000L&&now-lastQuiet<2_000_000_000L;
        if(steady&&now-settleStart>SETTLE_SECONDS*1_000_000_000L&&Boolean.getBoolean("vandorlabs.sceneProfileVehiclesOnly")&&!VEHICLES.isEmpty()){startVehicle(mc);return;}
        if(steady&&now-settleStart>SETTLE_SECONDS*1_000_000_000L){
            stage=Stage.LEAD;stageStart=now;
            String pid=ManagementFactory.getRuntimeMXBean().getName().split("@")[0];
            line("label",LABEL);
            line("settle_seconds",String.format(Locale.ROOT,"%.1f",(now-settleStart)/1E9));
            line("render_distance",String.valueOf(mc.gameSettings.renderDistanceChunks));
            line("renders",mc.renderGlobal.getDebugInfoRenders());
            line("entities",mc.renderGlobal.getDebugInfoEntities());
            line("gl_renderer",org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER));
            line("display",mc.displayWidth+"x"+mc.displayHeight);
            System.out.println("[vandorlabs] scene-profile settled pid="+pid+" label="+LABEL+" lead="+LEAD_SECONDS+" natural="+SECONDS);
        }
        if(now-settleStart>SETTLE_TIMEOUT*1_000_000_000L){
            System.out.println("[vandorlabs] scene-profile FAIL settle timeout missingChunks="+missing+" "+mc.renderGlobal.getDebugInfoRenders());
            stage=Stage.DONE;mc.shutdown();
        }
    }

    private static int missingChunks(Minecraft mc){
        int r=mc.gameSettings.renderDistanceChunks-1,cx=(int)Math.floor(CAMERA[0])>>4,cz=(int)Math.floor(CAMERA[2])>>4,missing=0;
        for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
            Chunk chunk=mc.world.getChunkProvider().getLoadedChunk(cx+dx,cz+dz);
            if(chunk==null||chunk.isEmpty())missing++;
        }
        return missing;
    }

    private static void beginNatural(long now){
        stage=Stage.NATURAL;stageStart=now;intervals.clear();gpuFrames.clear();
        if(BEAN.isThreadCpuTimeSupported())BEAN.setThreadCpuTimeEnabled(true);
        if(BEAN.isThreadAllocatedMemorySupported())BEAN.setThreadAllocatedMemoryEnabled(true);
        cpuStart=BEAN.getCurrentThreadCpuTime();bytesStart=bytes();
        gpuTimers=GLContext.getCapabilities().GL_ARB_timer_query;
        if(gpuTimers&&queries==null){queries=new int[32];for(int i=0;i<32;i++)queries[i]=GL15.glGenQueries();}
        gpuCursor=0;
        System.out.println("[vandorlabs] scene-profile natural window start");
    }

    /** Ends this frame's GPU timestamp pair and reads the oldest available pair; never waits. */
    private static void gpuEnd(List<Long> sink){
        if(!gpuTimers||queries==null)return;
        int slot=gpuCursor%16;ARBTimerQuery.glQueryCounter(queries[slot*2+1],ARBTimerQuery.GL_TIMESTAMP);
        gpuStartQ[slot]=1;gpuCursor++;
        int old=gpuCursor%16;
        if(gpuCursor>=16&&gpuStartQ[old]==1&&GL15.glGetQueryObjecti(queries[old*2+1],GL15.GL_QUERY_RESULT_AVAILABLE)!=0){
            long a=ARBTimerQuery.glGetQueryObjectui64(queries[old*2],GL15.GL_QUERY_RESULT),b=ARBTimerQuery.glGetQueryObjectui64(queries[old*2+1],GL15.GL_QUERY_RESULT);
            sink.add(b-a);gpuStartQ[old]=0;
        }
    }
    private static boolean vehicleGpuWindow(){return stage==Stage.VEHICLE&&(vstep==VStep.STOPPED||vstep==VStep.MOVING||vstep==VStep.NATIVE);}
    private static void natural(Minecraft mc,long now,long interval){
        if(interval>0)intervals.add(interval);
        gpuEnd(gpuFrames);
        if(now-stageStart<SECONDS*1_000_000_000L)return;
        long cpu=BEAN.getCurrentThreadCpuTime()-cpuStart,allocated=bytes()-bytesStart;
        double seconds=(now-stageStart)/1E9;
        long[] sorted=sorted(intervals);
        line("natural_seconds",String.format(Locale.ROOT,"%.1f",seconds));
        line("natural_frames",String.valueOf(intervals.size()));
        line("fps_mean",String.format(Locale.ROOT,"%.2f",intervals.size()/seconds));
        line("frame_ms_p50",ms(pct(sorted,.5)));line("frame_ms_p90",ms(pct(sorted,.9)));
        line("frame_ms_p99",ms(pct(sorted,.99)));line("frame_ms_max",ms(sorted.length==0?0:sorted[sorted.length-1]));
        line("client_cpu_ms_per_frame",String.format(Locale.ROOT,"%.3f",cpu/1E6/Math.max(1,intervals.size())));
        line("client_alloc_kb_per_frame",String.format(Locale.ROOT,"%.1f",allocated/1024.0/Math.max(1,intervals.size())));
        if(!gpuFrames.isEmpty()){long[] g=sorted(gpuFrames);line("gpu_frame_ms_p50",ms(pct(g,.5)));line("gpu_frame_ms_p90",ms(pct(g,.9)));}
        double server=0;for(long t:mc.getIntegratedServer().tickTimeArray)server+=t/1E6;
        line("server_tick_ms_mean",String.format(Locale.ROOT,"%.3f",server/mc.getIntegratedServer().tickTimeArray.length));
        line("renders_end",mc.renderGlobal.getDebugInfoRenders());
        line("door_chunk",DoorChunkBake.diagnostics());
        line("wall_chunk",WallChunkBake.diagnostics());
        line("housing_filter",HousingTileFilter.diagnostics());
        net.minecraft.util.ScreenShotHelper.saveScreenshot(output,"scene-"+LABEL+".png",mc.displayWidth,mc.displayHeight,mc.getFramebuffer());
        System.out.println("[vandorlabs] scene-profile natural fps="+String.format(Locale.ROOT,"%.2f",intervals.size()/seconds)+" p50="+ms(pct(sorted,.5)));
        // Stack sampling forces safepoints, so it gets its own window after the frame-rate one.
        stage=Stage.SAMPLE;stageStart=System.nanoTime();Sampler.start(Thread.currentThread());
    }

    private static void finishTiming(long now){
        Timed.timing=false;
        double frames=Math.max(1,Timed.frames);
        List<Map.Entry<Object,long[]>> entries=new ArrayList<>(Timed.STATS.entrySet());
        entries.sort((a,b)->Long.compare(b.getValue()[0],a.getValue()[0]));
        report.append("\n[tile renderer CPU, ").append(TIMING_SECONDS).append(" s, ").append((long)frames).append(" frames]\n");
        report.append(String.format(Locale.ROOT,"%-70s %10s %12s %10s%n","renderer (Vandor Labs by block)","ms/frame","calls/frame","us/call"));
        for(Map.Entry<Object,long[]> e:entries){
            long[] v=e.getValue();
            report.append(String.format(Locale.ROOT,"%-70s %10.3f %12.1f %10.2f%n",name(e.getKey()),v[0]/1E6/frames,v[1]/frames,v[1]==0?0:v[0]/1E3/v[1]));
        }
        // Ablate the costliest Vandor Labs renderer types, then every Vandor and every modded type.
        Set<Object> vandor=new LinkedHashSet<>(),modded=new LinkedHashSet<>();
        for(Map.Entry<Object,long[]> e:entries){
            modded.add(e.getKey());
            if(e.getKey() instanceof net.minecraft.block.Block){
                vandor.add(e.getKey());
                if(groups.size()<ABLATE){groups.add(Collections.singleton(e.getKey()));groupNames.add(name(e.getKey()));}
            }
        }
        if(!vandor.isEmpty()){groups.add(vandor);groupNames.add("all-vandorlabs-tiles");}
        // Atlas animation uploads: Vandor Labs' animated sprites are paused while this group is omitted.
        groups.add(Collections.<Object>singleton(ANIMATIONS));groupNames.add("vandorlabs-animated-sprites");
        if(!modded.isEmpty()){groups.add(modded);groupNames.add("all-modded-tiles");}
        stage=Stage.ABLATION;ablationIndex=0;ablationOmitted=false;stageStart=now;windowNanos=windowFrames=0;
        System.out.println("[vandorlabs] scene-profile timing done groups="+groupNames);
    }

    private static void ablation(Minecraft mc,long now,long interval){
        if(ablationIndex>=groups.size()){if(SHOTS.isEmpty()||shotsDone)finish(mc);else{stage=Stage.SHOTS;shot=0;shotStep=0;stageStart=now;}return;}
        // Skip the first half second of each window so cached geometry settles.
        if(now-stageStart>500_000_000L&&interval>0){windowNanos+=interval;windowFrames++;}
        if(now-stageStart<ABLATE_SECONDS*1_000_000_000L)return;
        double meanMs=windowFrames==0?0:windowNanos/1E6/windowFrames;
        if(!ablationOmitted){
            ablationResults.add(new double[]{meanMs,0});
            Timed.OMITTED.addAll(groups.get(ablationIndex));ablationOmitted=true;
            if(groups.get(ablationIndex).contains(ANIMATIONS))pauseVandorAnimations(mc,true);
        }else{
            ablationResults.get(ablationIndex)[1]=meanMs;
            Timed.OMITTED.clear();ablationOmitted=false;pauseVandorAnimations(mc,false);ablationIndex++;
        }
        stageStart=now;windowNanos=windowFrames=0;
    }

    /** Each close-up: settle, capture baked, return doors to their renderer, capture again. */
    private static void shots(Minecraft mc,long now){
        String[] specs=SHOTS.split(";");
        if(shot>=specs.length){DoorChunkBake.setEnabled(true);WallChunkBake.setEnabled(true);camera=null;finish(mc);return;}
        long waited=now-stageStart;
        // Report progress while a close-up waits for quiet chunks; never wait indefinitely.
        if(shotStep>0&&waited>10_000_000_000L&&now-lastShotLog>10_000_000_000L){lastShotLog=now;
            System.out.println("[vandorlabs] scene-profile shot "+shot+" waiting "+mc.renderGlobal.getDebugInfoRenders()+" "+WallChunkBake.diagnostics()+" "+DoorChunkBake.diagnostics());}
        boolean quiet=mc.renderGlobal.hasNoChunkUpdates()||waited>40_000_000_000L;
        if(shotStep==0){
            double[] v=new double[6];
            cycleDoor=specs[shot].startsWith("cycle:")?specs[shot]:null;
            if(specs[shot].startsWith("near:")||specs[shot].startsWith("at:")||cycleDoor!=null){
                // near:<block id>:<n> views the n-th nearest such block to the benchmark camera; at:x:y:z one block.
                String spec=specs[shot].substring(specs[shot].indexOf(':')+1);int split=spec.lastIndexOf(':');
                BlockPos target;
                if(!specs[shot].startsWith("near:")){String[] xyz=spec.split(":");target=new BlockPos(Integer.parseInt(xyz[0]),Integer.parseInt(xyz[1]),Integer.parseInt(xyz[2]));}
                else target=nearest(mc,spec.substring(0,split),Integer.parseInt(spec.substring(split+1)));
                if(target==null){line("shot_"+shot,"no "+spec);shot++;return;}
                line("shot_"+shot+"_target",target.toString());
                net.minecraft.util.EnumFacing front=null;
                for(net.minecraft.block.properties.IProperty<?> property:mc.world.getBlockState(target).getPropertyKeys())
                    if(property.getName().equals("facing")&&property.getValueClass()==net.minecraft.util.EnumFacing.class){
                        net.minecraft.util.EnumFacing f=(net.minecraft.util.EnumFacing)mc.world.getBlockState(target).getValue(property);
                        if(f.getAxis().isHorizontal())front=f;
                    }
                // Face the block's front from 2.6 blocks at eye level; otherwise view it diagonally from above.
                v=front==null?new double[]{target.getX()+3.5,target.getY()+2.5,target.getZ()+3.5,target.getX()+.5,target.getY()+.5,target.getZ()+.5}
                        :new double[]{target.getX()+.5+front.getFrontOffsetX()*2.6,target.getY()+.4,target.getZ()+.5+front.getFrontOffsetZ()*2.6,target.getX()+.5,target.getY()+1,target.getZ()+.5};
            }else{String[] p=specs[shot].split(",");for(int i=0;i<6;i++)v[i]=Double.parseDouble(p[i].trim());}
            double dx=v[3]-v[0],dy=v[4]-v[1],dz=v[5]-v[2];
            camera=new double[]{v[0],v[1],v[2],Math.toDegrees(Math.atan2(-dx,dz)),Math.toDegrees(-Math.atan2(dy,Math.sqrt(dx*dx+dz*dz)))};
            place(mc);shotStep=1;stageStart=now;return;
        }
        if(cycleDoor!=null){cycle(mc,now,waited);return;}
        if(shotStep==1&&waited>6_000_000_000L&&quiet){shot(mc,"baked");DoorChunkBake.setEnabled(false);WallChunkBake.setEnabled(false);shotStep=2;stageStart=now;return;}
        if(shotStep==2&&waited>4_000_000_000L&&quiet){shot(mc,"tesr");DoorChunkBake.setEnabled(true);WallChunkBake.setEnabled(true);shotStep=0;shot++;stageStart=now;}
    }
    /**
     * cycle:x:y:z opens and closes a door through the integrated server, capturing it at rest,
     * while moving, settled open (after its tile renderer hands back to chunk geometry) and closed.
     */
    private static String cycleDoor;
    private static long lastShotLog;
    private static void cycle(Minecraft mc,long now,long waited){
        String[] xyz=cycleDoor.substring(6).split(":");BlockPos pos=new BlockPos(Integer.parseInt(xyz[0]),Integer.parseInt(xyz[1]),Integer.parseInt(xyz[2]));
        long[] at={6_000_000_000L,150_000_000L,3_000_000_000L,150_000_000L,3_000_000_000L};
        String[] names={"rest","opening","open","closing","closed"};
        int step=shotStep-1;
        if(step>=names.length){shotStep=0;shot++;stageStart=now;return;}
        if(waited<at[step]||step==0&&!mc.renderGlobal.hasNoChunkUpdates()&&waited<40_000_000_000L)return;
        shot(mc,names[step]);
        if(step==0||step==2){boolean open=step==0;mc.getIntegratedServer().addScheduledTask(()->{
            net.minecraft.world.WorldServer world=mc.getIntegratedServer().getWorld(0);net.minecraft.block.state.IBlockState state=world.getBlockState(pos);
            if(state.getBlock() instanceof com.vandorlabs.blocks.BlockVandorDoor)((com.vandorlabs.blocks.BlockVandorDoor)state.getBlock()).toggleDoor(world,pos,open);
            com.vandorlabs.segmented.SegmentedDoorTile segmented=com.vandorlabs.segmented.SegmentedDoorTile.at(world,pos);
            EntityPlayerMP player=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
            if(segmented!=null&&player!=null)try{segmented.operate(player,open);}catch(RuntimeException refused){System.out.println("[vandorlabs] scene-profile cycle refused: "+refused.getMessage());}
        });}
        shotStep++;stageStart=now;
    }
    private static BlockPos nearest(Minecraft mc,String id,int n){
        net.minecraft.block.Block block=net.minecraft.block.Block.getBlockFromName(id);if(block==null)return null;
        List<BlockPos> found=new ArrayList<>();int r=48;
        BlockPos centre=new BlockPos(CAMERA[0],CAMERA[1],CAMERA[2]);
        for(BlockPos p:BlockPos.getAllInBox(centre.add(-r,-r,-r),centre.add(r,r,r)))if(mc.world.getBlockState(p).getBlock()==block)found.add(p.toImmutable());
        found.sort(Comparator.comparingDouble(p->p.distanceSq(centre)));
        return n<found.size()?found.get(n):null;
    }

    // ---- Vehicle stage: Block -> Taxi conversion, riding still and moving, parking, native view ----
    /** "name@x,y,z;..." Vehicle Controllers profiled after the cameras, each in a fresh run of steps. */
    private static final List<String[]> VEHICLES=cameras(System.getProperty("vandorlabs.sceneProfileVehicles",""));
    private static final int VEHICLE_WINDOW=Integer.getInteger("vandorlabs.sceneProfileVehicleSeconds",20);
    private enum VStep{APPROACH,CONVERT,CONVERT_SETTLE,BOARD,STOPPED,STOPPED_SAMPLE,COMPARE_SHOTS,MOVING,MOVING_SAMPLE,STOPPING,PARK,PARK_SETTLE,NATIVE,NATIVE_SAMPLE,DONE}
    private static int vehicleIndex;
    private static VStep vstep;
    private static String vname;
    private static BlockPos vcontroller;
    private static long vstart,vconvertStart;
    private static double vmaxTick,vmoveX,vmoveZ;
    private static boolean vreverse,vrequested;
    private static double[] veye;
    private static final List<Long> vintervals=new ArrayList<>();
    /** Crafts present before this vehicle's conversion; only a new craft belongs to it. */
    private static final Set<Integer> vbefore=new HashSet<>();
    private static long vparkRequested;

    private static void startVehicle(Minecraft mc){
        uninstall();
        gpuTimers=GLContext.getCapabilities().GL_ARB_timer_query;if(gpuTimers&&queries==null){queries=new int[32];for(int i=0;i<32;i++)queries[i]=GL15.glGenQueries();}
        String[] entry=VEHICLES.get(vehicleIndex);vname=entry[0];
        String[] p=entry[1].split(",");vcontroller=new BlockPos(Integer.parseInt(p[0].trim()),Integer.parseInt(p[1].trim()),Integer.parseInt(p[2].trim()));
        report.setLength(0);line("vehicle",vname+" controller="+vcontroller);
        stage=Stage.VEHICLE;vstep=VStep.APPROACH;vstart=System.nanoTime();vrequested=false;vintervals.clear();vmaxTick=0;
        vbefore.clear();for(com.vandorlabs.vehicle.EntityGroundVehicle e:com.vandorlabs.vehicle.VehicleLookup.loaded(mc.world))vbefore.add(e.getEntityId());
        EntityPlayerMP player=serverPlayer(mc);
        mc.getIntegratedServer().addScheduledTask(()->{
            EntityPlayerMP actor=serverPlayer(mc);if(actor==null)return;
            actor.setGameType(GameType.CREATIVE);actor.capabilities.isFlying=true;actor.sendPlayerAbilities();
            actor.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND,new net.minecraft.item.ItemStack(com.vandorlabs.items.ModItems.CONFIGURIZER));actor.sendContainerToPlayer(actor.inventoryContainer);
            actor.connection.setPlayerLocation(vcontroller.getX()+.5,vcontroller.getY()+2,vcontroller.getZ()+.5,mc.player.rotationYaw,20);
        });
        System.out.println("[vandorlabs] scene-profile vehicle "+vname+" approach"+(player==null?" (no server player)":""));
    }
    private static EntityPlayerMP serverPlayer(Minecraft mc){
        return mc.getIntegratedServer()==null?null:mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
    }
    private static com.vandorlabs.vehicle.EntityGroundVehicle craft(net.minecraft.world.World world){
        com.vandorlabs.vehicle.EntityGroundVehicle best=null;double nearest=Double.MAX_VALUE;
        for(com.vandorlabs.vehicle.EntityGroundVehicle e:com.vandorlabs.vehicle.VehicleLookup.loaded(world)){
            if(e.isDead||e.structure==null||world.isRemote&&vbefore.contains(e.getEntityId()))continue;double d=e.getDistanceSq(vcontroller);if(d<nearest){nearest=d;best=e;}
        }
        return best;
    }
    private static void vline(String key,String value){line(key,value);System.out.println("[vandorlabs] scene-profile vehicle "+vname+" "+key+"="+value);}
    private static final List<Long> vgpu=new ArrayList<>();private static long vcpuStart;
    private static void vnext(VStep step,long now){vstep=step;vstart=now;vintervals.clear();vmaxTick=0;vgpu.clear();gpuCursor=0;java.util.Arrays.fill(gpuStartQ,0);vcpuStart=BEAN.getCurrentThreadCpuTime();}
    private static double serverTickMax(Minecraft mc){double m=0;for(long t:mc.getIntegratedServer().tickTimeArray)m=Math.max(m,t/1E6);return m;}
    private static String frames(){long[] a=sorted(vintervals);double secs=0;for(long v:vintervals)secs+=v/1E9;
        String gpu=vgpu.isEmpty()?"":" gpu_p50="+ms(pct(sorted(vgpu),.5))+" gpu_p90="+ms(pct(sorted(vgpu),.9));
        String cpu=String.format(Locale.ROOT," client_cpu_ms_per_frame=%.2f",(BEAN.getCurrentThreadCpuTime()-vcpuStart)/1E6/Math.max(1,a.length));
        return String.format(Locale.ROOT,"fps=%.2f p50=%s p90=%s p99=%s frames=%d",vintervals.size()/Math.max(1e-9,secs),ms(pct(a,.5)),ms(pct(a,.9)),ms(pct(a,.99)),a.length)+gpu+cpu;}

    /** Client tick during the vehicle stage: driving input and the native-view camera. */
    private static void vehicleTick(Minecraft mc){
        boolean moving=vstep==VStep.MOVING||vstep==VStep.MOVING_SAMPLE;
        com.vandorlabs.vehicle.EntityGroundVehicle e=craft(mc.world);
        if(moving&&e!=null){
            double yaw=Math.toRadians(e.rotationYaw),fx=e.structure.facing.getFrontOffsetX(),fz=e.structure.facing.getFrontOffsetZ();
            double along=(e.posX-vmoveX)*(fx*Math.cos(yaw)-fz*Math.sin(yaw))+(e.posZ-vmoveZ)*(fx*Math.sin(yaw)+fz*Math.cos(yaw));
            if(!vreverse&&along>8)vreverse=true;else if(vreverse&&along<1)vreverse=false;
        }
        net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(),moving&&!vreverse);
        net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindBack.getKeyCode(),moving&&vreverse);
        if((vstep==VStep.NATIVE||vstep==VStep.NATIVE_SAMPLE)&&veye!=null){
            mc.player.setLocationAndAngles(veye[0],veye[1]-mc.player.getEyeHeight(),veye[2],(float)veye[3],(float)veye[4]);
            mc.player.prevRotationYaw=mc.player.rotationYaw;mc.player.prevRotationPitch=mc.player.rotationPitch;mc.player.motionX=mc.player.motionY=mc.player.motionZ=0;
        }
    }

    /** Render-frame driver of the vehicle steps; every server action is scheduled, never awaited. */
    private static void vehicleFrame(Minecraft mc,long now,long interval){
        long waited=now-vstart;
        if(interval>0)vintervals.add(interval);
        if(vehicleGpuWindow())gpuEnd(vgpu);
        vmaxTick=Math.max(vmaxTick,serverTickMax(mc));
        com.vandorlabs.vehicle.EntityGroundVehicle client=craft(mc.world);
        switch(vstep){
            case APPROACH:
                if(waited>6_000_000_000L&&mc.renderGlobal.hasNoChunkUpdates()||waited>30_000_000_000L){
                    vline("native_before",frames());
                    vnext(VStep.CONVERT,now);vconvertStart=now;Sampler.start(Thread.currentThread());
                    mc.getIntegratedServer().addScheduledTask(()->{EntityPlayerMP actor=serverPlayer(mc);if(actor!=null)
                        try{com.vandorlabs.vehicle.VehicleService.screenMode(actor,vcontroller,null,1);}catch(RuntimeException refused){System.out.println("[vandorlabs] scene-profile vehicle "+vname+" refused: "+refused.getMessage());}});
                }
                break;
            case CONVERT:
                if(client!=null&&!client.transferInProgress){
                    vline("convert_ms",String.format(Locale.ROOT,"%.0f",(now-vconvertStart)/1E6));
                    vline("convert_frames",frames()+" server_tick_max_ms="+String.format(Locale.ROOT,"%.1f",vmaxTick));
                    vline("craft",client.structure.cells.size()+" cells, "+client.view.tiles.size()+" tiles");
                    vnext(VStep.CONVERT_SETTLE,now);
                }else if(waited>90_000_000_000L){vline("convert_ms","TIMEOUT");Sampler.stop(output,"convert-"+vname);finishVehicle(mc);}
                break;
            case CONVERT_SETTLE:
                if(mc.renderGlobal.hasNoChunkUpdates()&&waited>1_000_000_000L||waited>30_000_000_000L){
                    vline("convert_settled_ms",String.format(Locale.ROOT,"%.0f",(now-vconvertStart)/1E6));
                    Sampler.stop(output,"convert-"+vname);
                    vnext(VStep.BOARD,now);vrequested=false;
                }
                break;
            case BOARD:
                if(!vrequested){vrequested=true;mc.getIntegratedServer().addScheduledTask(()->{EntityPlayerMP actor=serverPlayer(mc);com.vandorlabs.vehicle.EntityGroundVehicle server=craft(actor.world);
                    if(server==null||!server.board(actor))System.out.println("[vandorlabs] scene-profile vehicle "+vname+" could not board");});}
                if(mc.player.isRiding()&&waited>4_000_000_000L){
                    net.minecraft.util.math.Vec3d eye=mc.player.getPositionEyes(1);veye=new double[]{eye.x,eye.y,eye.z,mc.player.rotationYaw,mc.player.rotationPitch};
                    vnext(VStep.STOPPED,now);
                }else if(waited>30_000_000_000L){vline("board","FAILED");finishVehicle(mc);}
                break;
            case STOPPED:
                if(vintervals.size()==1)VehicleRenderProfile.begin();
                if(waited>VEHICLE_WINDOW*1_000_000_000L){vline("taxi_stopped",frames()+" animated_sprites_paused="+AnimatedSpriteGate.paused());writeVehicleProfile("stopped");vnext(VStep.STOPPED_SAMPLE,now);Sampler.start(Thread.currentThread());}
                break;
            case STOPPED_SAMPLE:
                if(waited>10_000_000_000L){Sampler.stop(output,"stopped-"+vname);vnext(VStep.COMPARE_SHOTS,now);}
                break;
            case COMPARE_SHOTS:{
                // Batched tile artwork against live tile renderers, from the seat and from behind;
                // the repeated batched third-person shot shows any camera drift between shots.
                long[] at={1_000_000_000L,2_000_000_000L,3_000_000_000L,4_000_000_000L,5_000_000_000L,6_000_000_000L,7_000_000_000L,8_000_000_000L};
                if(vshot<at.length&&waited>at[vshot]){
                    switch(vshot){
                        case 0:vehicleShot(mc,"seat-batched");batching(false);break;
                        case 1:vehicleShot(mc,"seat-live");batching(true);mc.gameSettings.thirdPersonView=1;break;
                        case 3:vehicleShot(mc,"third-batched");batching(false);break;
                        case 5:vehicleShot(mc,"third-live");batching(true);break;
                        case 7:vehicleShot(mc,"third-batched-again");mc.gameSettings.thirdPersonView=0;break;
                        default:break;
                    }
                    vshot++;
                }else if(vshot>=at.length){vshot=0;if(client!=null){vmoveX=client.posX;vmoveZ=client.posZ;}vreverse=false;vnext(VStep.MOVING,now);VehicleRenderProfile.begin();}
                break;}
            case MOVING:
                if(waited>(VEHICLE_WINDOW+10)*1_000_000_000L){
                    double travel=client==null?0:Math.hypot(client.posX-vmoveX,client.posZ-vmoveZ);
                    vline("taxi_moving",frames()+" server_tick_max_ms="+String.format(Locale.ROOT,"%.1f",vmaxTick)+" offset_blocks="+String.format(Locale.ROOT,"%.1f",travel)+" predictions_confirmed="+com.vandorlabs.vehicle.EntityGroundVehicle.confirmedPredictions+" replayed="+com.vandorlabs.vehicle.EntityGroundVehicle.replayedPredictions);
                    writeVehicleProfile("moving");
                    vnext(VStep.MOVING_SAMPLE,now);Sampler.start(Thread.currentThread());
                }
                break;
            case MOVING_SAMPLE:
                if(waited>10_000_000_000L){Sampler.stop(output,"moving-"+vname);vnext(VStep.STOPPING,now);}
                break;
            case STOPPING:
                if(client!=null&&client.stopped()&&waited>3_000_000_000L||waited>20_000_000_000L){
                    vnext(VStep.PARK,now);vconvertStart=now;vrequested=false;vparkRequested=0;
                }
                break;
            case PARK:
                // Parking is refused while the craft still creeps; ask again every five seconds.
                if(client!=null&&now-vparkRequested>5_000_000_000L){
                    vparkRequested=now;
                    mc.getIntegratedServer().addScheduledTask(()->{EntityPlayerMP actor=serverPlayer(mc);com.vandorlabs.vehicle.EntityGroundVehicle craft=craft(actor.world);
                        if(craft==null||craft.structure.controller()==null){System.out.println("[vandorlabs] scene-profile vehicle "+vname+" park: no craft/controller");return;}
                        try{com.vandorlabs.vehicle.VehicleService.screenMode(actor,craft.structure.controller().pos,craft,0);}catch(RuntimeException refused){System.out.println("[vandorlabs] scene-profile vehicle "+vname+" park refused: "+refused.getMessage());}});
                }
                if(client==null){vline("park_ms",String.format(Locale.ROOT,"%.0f",(now-vconvertStart)/1E6)+" server_tick_max_ms="+String.format(Locale.ROOT,"%.1f",vmaxTick));vnext(VStep.PARK_SETTLE,now);}
                else if(waited>120_000_000_000L){vline("park_ms","TIMEOUT");finishVehicle(mc);}
                break;
            case PARK_SETTLE:
                if(mc.renderGlobal.hasNoChunkUpdates()&&waited>1_000_000_000L||waited>30_000_000_000L){
                    vline("park_settled_ms",String.format(Locale.ROOT,"%.0f",(now-vconvertStart)/1E6));
                    mc.getIntegratedServer().addScheduledTask(()->{EntityPlayerMP actor=serverPlayer(mc);if(actor!=null){actor.dismountRidingEntity();actor.setGameType(GameType.SPECTATOR);}});
                    vnext(VStep.NATIVE,now);
                }
                break;
            case NATIVE:
                if(waited<5_000_000_000L){vintervals.clear();vgpu.clear();vcpuStart=BEAN.getCurrentThreadCpuTime();break;}
                if(waited>(VEHICLE_WINDOW+5)*1_000_000_000L){vline("native_seat_view",frames());vnext(VStep.NATIVE_SAMPLE,now);Sampler.start(Thread.currentThread());}
                break;
            case NATIVE_SAMPLE:
                if(waited>10_000_000_000L){Sampler.stop(output,"native-"+vname);finishVehicle(mc);}
                break;
            default:break;
        }
    }
    private static int vshot;
    private static void batching(boolean on){
        VehicleOpaqueTileBatch.batchLights=on&&!Boolean.getBoolean("vandorlabs.vehicleLightBatchOff");
        VehicleOpaqueTileBatch.batchDoors=on&&!Boolean.getBoolean("vandorlabs.vehicleDoorBatchOff");
    }
    private static void vehicleShot(Minecraft mc,String kind){
        net.minecraft.util.ScreenShotHelper.saveScreenshot(output,"vehicle-"+vname+"-"+kind+".png",mc.displayWidth,mc.displayHeight,mc.getFramebuffer());
    }
    private static void writeVehicleProfile(String window){
        try{VehicleRenderProfile.write(output,vname+"-"+window,Math.max(1,vintervals.size()));}catch(IOException failure){System.out.println("[vandorlabs] scene-profile vehicle render profile: "+failure);}
        VehicleRenderProfile.begin();
    }
    private static void finishVehicle(Minecraft mc){
        net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(),false);
        net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindBack.getKeyCode(),false);
        try(PrintWriter out=new PrintWriter(new File(output,"scene-profile-vehicle-"+vname+".txt"),"UTF-8")){out.print(report);}
        catch(IOException e){throw new IllegalStateException(e);}
        vstep=VStep.DONE;
        if(++vehicleIndex<VEHICLES.size()){startVehicle(mc);return;}
        System.out.println("[vandorlabs] scene-profile PASS vehicles "+new File(output,"scene-profile-vehicle-"+vname+".txt").getAbsolutePath());
        stage=Stage.DONE;
        if(!Boolean.getBoolean("vandorlabs.sceneProfileStay"))mc.shutdown();
    }

    private static void shot(Minecraft mc,String kind){
        line("shot_"+shot+"_"+kind,DoorChunkBake.diagnostics());
        net.minecraft.util.ScreenShotHelper.saveScreenshot(output,"shot-"+shot+"-"+kind+".png",mc.displayWidth,mc.displayHeight,mc.getFramebuffer());
    }

    private static void finish(Minecraft mc){
        report.append("\n[ablation: mean frame ms with the group rendered vs omitted, ").append(ABLATE_SECONDS).append(" s windows]\n");
        report.append(String.format(Locale.ROOT,"%-40s %10s %10s %10s%n","group","on_ms","off_ms","saved_ms"));
        for(int i=0;i<ablationResults.size();i++){
            double[] r=ablationResults.get(i);
            report.append(String.format(Locale.ROOT,"%-40s %10.3f %10.3f %10.3f%n",groupNames.get(i),r[0],r[1],r[0]-r[1]));
        }
        inventory(mc);
        if(cameraIndex==0)animatedSprites(mc);
        try(PrintWriter out=new PrintWriter(new File(output,"scene-profile-"+LABEL+".txt"),"UTF-8")){out.print(report);}
        catch(IOException e){throw new IllegalStateException(e);}
        if(++cameraIndex<CAMERAS.size()){nextCamera(mc);return;}
        if(!VEHICLES.isEmpty()&&vehicleIndex<VEHICLES.size()){startVehicle(mc);return;}
        System.out.println("[vandorlabs] scene-profile PASS "+new File(output,"scene-profile-"+LABEL+".txt").getAbsolutePath());
        stage=Stage.DONE;
        if(!Boolean.getBoolean("vandorlabs.sceneProfileStay"))mc.shutdown();
    }
    /** Reset per-camera measurements and settle at the next camera of the sequence. */
    private static void nextCamera(Minecraft mc){
        System.out.println("[vandorlabs] scene-profile camera done "+LABEL);
        LABEL=CAMERAS.get(cameraIndex)[0];CAMERA=parse(CAMERAS.get(cameraIndex)[1]);
        report.setLength(0);intervals.clear();gpuFrames.clear();groups.clear();groupNames.clear();ablationResults.clear();
        ablationIndex=0;ablationOmitted=false;Timed.STATS.clear();Timed.OMITTED.clear();Timed.frames=0;Timed.timing=false;
        serverPlacements=0;noUpdatesSince=0;lastFrame=0;camera=null;shotsDone=true;
        settleStart=stageStart=System.nanoTime();stage=Stage.SETTLE;place(mc);
        System.out.println("[vandorlabs] scene-profile settling "+LABEL);
    }
    private static boolean shotsDone;

    private static final Object ANIMATIONS=new Object();
    private static final List<net.minecraft.client.renderer.texture.TextureAtlasSprite> PAUSED=new ArrayList<>();
    /** Diagnostic only: remove (or restore) Vandor Labs sprites from the atlas animation list. */
    private static void pauseVandorAnimations(Minecraft mc,boolean pause){
        try{
            java.lang.reflect.Field field=net.minecraftforge.fml.relauncher.ReflectionHelper.findField(net.minecraft.client.renderer.texture.TextureMap.class,"listAnimatedSprites","field_94258_i");
            @SuppressWarnings("unchecked") List<net.minecraft.client.renderer.texture.TextureAtlasSprite> sprites=(List<net.minecraft.client.renderer.texture.TextureAtlasSprite>)field.get(mc.getTextureMapBlocks());
            if(pause){for(Iterator<net.minecraft.client.renderer.texture.TextureAtlasSprite> it=sprites.iterator();it.hasNext();){net.minecraft.client.renderer.texture.TextureAtlasSprite sprite=it.next();if(sprite.getIconName().startsWith("vandorlabs:")){PAUSED.add(sprite);it.remove();}}}
            else{sprites.addAll(PAUSED);PAUSED.clear();}
        }catch(ReflectiveOperationException|RuntimeException failure){System.out.println("[vandorlabs] scene-profile animation pause unavailable: "+failure);}
    }
    /** Animated atlas sprites per mod: each one is uploaded every tick unless culled by OptiFine Smart Animations. */
    private static void animatedSprites(Minecraft mc){
        try{
            java.lang.reflect.Field field=net.minecraftforge.fml.relauncher.ReflectionHelper.findField(net.minecraft.client.renderer.texture.TextureMap.class,"listAnimatedSprites","field_94258_i");
            @SuppressWarnings("unchecked") List<net.minecraft.client.renderer.texture.TextureAtlasSprite> sprites=(List<net.minecraft.client.renderer.texture.TextureAtlasSprite>)field.get(mc.getTextureMapBlocks());
            Map<String,long[]> mods=new TreeMap<>();
            for(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite:sprites){
                String name=sprite.getIconName();int colon=name.indexOf(':');String mod=colon<0?"minecraft":name.substring(0,colon);
                long[] v=mods.computeIfAbsent(mod,k->new long[2]);v[0]++;v[1]+=(long)sprite.getIconWidth()*sprite.getIconHeight();
            }
            report.append("\n[animated atlas sprites: count, pixels per frame]\n");
            mods.entrySet().stream().sorted((x,y)->Long.compare(y.getValue()[1],x.getValue()[1])).limit(20)
                    .forEach(e->report.append(String.format(Locale.ROOT,"%-32s %8d %12d%n",e.getKey(),e.getValue()[0],e.getValue()[1])));
        }catch(ReflectiveOperationException|RuntimeException failure){report.append("\n[animated atlas sprites unavailable: ").append(failure).append("]\n");}
    }

    /** Vandor Labs block and tile counts within render distance of the camera. */
    private static void inventory(Minecraft mc){
        int r=mc.gameSettings.renderDistanceChunks,cx=(int)Math.floor(CAMERA[0])>>4,cz=(int)Math.floor(CAMERA[2])>>4;
        Map<String,int[]> blocks=new TreeMap<>();
        for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
            Chunk chunk=mc.world.getChunkProvider().getLoadedChunk(cx+dx,cz+dz);
            if(chunk==null)continue;
            for(ExtendedBlockStorage section:chunk.getBlockStorageArray()){
                if(section==null||section.isEmpty())continue;
                for(int y=0;y<16;y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                    net.minecraft.block.Block block=section.get(x,y,z).getBlock();
                    if(block.getRegistryName()!=null&&"vandorlabs".equals(block.getRegistryName().getResourceDomain()))
                        blocks.computeIfAbsent(block.getRegistryName().getResourcePath(),k->new int[1])[0]++;
                }
            }
        }
        Map<String,int[]> tiles=new TreeMap<>();
        double limit=r*16.0;
        for(TileEntity tile:mc.world.loadedTileEntityList){
            BlockPos p=tile.getPos();
            if(Math.abs(p.getX()-CAMERA[0])>limit||Math.abs(p.getZ()-CAMERA[2])>limit)continue;
            int[] count=tiles.computeIfAbsent(tile.getClass().getName(),k->new int[1]);count[0]++;
        }
        report.append("\n[vandorlabs blocks within render distance]\n");
        blocks.entrySet().stream().sorted((a,b)->b.getValue()[0]-a.getValue()[0]).forEach(e->report.append(String.format(Locale.ROOT,"%-60s %8d%n",e.getKey(),e.getValue()[0])));
        report.append("\n[tile entities within render distance]\n");
        tiles.entrySet().stream().sorted((a,b)->b.getValue()[0]-a.getValue()[0]).limit(60).forEach(e->report.append(String.format(Locale.ROOT,"%-70s %8d%n",e.getKey(),e.getValue()[0])));
    }

    /**
     * Samples the client and integrated-server thread stacks at a fixed rate during the
     * natural window and writes collapsed stacks (root first). It runs on any Java 8 runtime,
     * unlike Flight Recorder, which older bundled runtimes cannot record in a readable format.
     */
    private static final class Sampler implements Runnable {
        private static final int HZ=Integer.getInteger("vandorlabs.sceneProfileSampleHz",100);
        private static Sampler active;
        private final Thread client;private Thread server;
        private final Map<String,int[]> clientStacks=new HashMap<>(),serverStacks=new HashMap<>();
        private volatile boolean running=true;
        private Sampler(Thread client){this.client=client;}
        static void start(Thread client){
            active=new Sampler(client);
            for(Thread t:Thread.getAllStackTraces().keySet())if("Server thread".equals(t.getName()))active.server=t;
            Thread worker=new Thread(active,"vandorlabs-scene-sampler");worker.setDaemon(true);worker.start();
        }
        static void stop(File directory,String label){
            Sampler s=active;if(s==null)return;s.running=false;active=null;
            synchronized(s){write(new File(directory,"stacks-client-"+label+".txt"),s.clientStacks);write(new File(directory,"stacks-server-"+label+".txt"),s.serverStacks);}
        }
        @Override public void run(){
            long period=1_000_000_000L/HZ,next=System.nanoTime();
            while(running){
                synchronized(this){record(client,clientStacks);if(server!=null)record(server,serverStacks);}
                next+=period;long wait=next-System.nanoTime();
                if(wait>0)try{Thread.sleep(wait/1_000_000L,(int)(wait%1_000_000L));}catch(InterruptedException e){return;}
                else next=System.nanoTime();
            }
        }
        private static void record(Thread thread,Map<String,int[]> stacks){
            StackTraceElement[] frames=thread.getStackTrace();if(frames.length==0)return;
            StringBuilder b=new StringBuilder(frames.length*48);
            for(int i=frames.length-1;i>=0;i--){if(b.length()>0)b.append(';');b.append(frames[i].getClassName()).append('.').append(frames[i].getMethodName());}
            int[] count=stacks.get(b.toString());if(count==null)stacks.put(b.toString(),count=new int[1]);count[0]++;
        }
        private static void write(File file,Map<String,int[]> stacks){
            try(PrintWriter out=new PrintWriter(file,"UTF-8")){for(Map.Entry<String,int[]> e:stacks.entrySet())out.println(e.getKey()+" "+e.getValue()[0]);}
            catch(IOException e){throw new IllegalStateException(e);}
        }
    }

    /** Wrap every non-vanilla tile renderer so its CPU time can be measured or omitted. */
    private static void install(){
        TileEntityRendererDispatcher dispatcher=TileEntityRendererDispatcher.instance;
        int wrapped=0;
        for(Map.Entry<Class<? extends TileEntity>,TileEntitySpecialRenderer<? extends TileEntity>> e:dispatcher.renderers.entrySet()){
            if(e.getValue() instanceof Timed||e.getKey().getName().startsWith("net.minecraft."))continue;
            @SuppressWarnings("unchecked") TileEntitySpecialRenderer<TileEntity> delegate=(TileEntitySpecialRenderer<TileEntity>)e.getValue();
            Timed timed=new Timed(delegate);timed.setRendererDispatcher(dispatcher);e.setValue(timed);wrapped++;
        }
        System.out.println("[vandorlabs] scene-profile wrapped "+wrapped+" tile renderers");
    }

    /** Vehicle rendering selects batching and canopy paths by renderer type, so it must see the original renderers. */
    private static void uninstall(){
        int restored=0;
        for(Map.Entry<Class<? extends TileEntity>,TileEntitySpecialRenderer<? extends TileEntity>> e:TileEntityRendererDispatcher.instance.renderers.entrySet())
            if(e.getValue() instanceof Timed){e.setValue(((Timed)e.getValue()).delegate);restored++;}
        System.out.println("[vandorlabs] scene-profile restored "+restored+" tile renderers");
    }

    static final class Timed extends TileEntitySpecialRenderer<TileEntity> {
        static final Map<Object,long[]> STATS=new HashMap<>();
        static final Set<Object> OMITTED=new HashSet<>();
        static boolean timing;
        static long frames;
        private final TileEntitySpecialRenderer<TileEntity> delegate;
        Timed(TileEntitySpecialRenderer<TileEntity> delegate){this.delegate=delegate;}
        /** Vandor Labs tiles are keyed by block, because one tile class serves many block families. */
        private static Object key(TileEntity te){return te.getClass().getName().startsWith("com.vandorlabs.")?te.getBlockType():te.getClass();}
        private static void record(Object type,long nanos){
            long[] v=STATS.get(type);if(v==null)STATS.put(type,v=new long[2]);v[0]+=nanos;v[1]++;
        }
        @Override public void render(TileEntity te,double x,double y,double z,float partialTicks,int destroyStage,float alpha){
            if(!OMITTED.isEmpty()&&OMITTED.contains(key(te)))return;
            if(!timing){delegate.render(te,x,y,z,partialTicks,destroyStage,alpha);return;}
            long start=System.nanoTime();delegate.render(te,x,y,z,partialTicks,destroyStage,alpha);record(key(te),System.nanoTime()-start);
        }
        @Override public void renderTileEntityFast(TileEntity te,double x,double y,double z,float partialTicks,int destroyStage,float partial,BufferBuilder buffer){
            if(!OMITTED.isEmpty()&&OMITTED.contains(key(te)))return;
            if(!timing){delegate.renderTileEntityFast(te,x,y,z,partialTicks,destroyStage,partial,buffer);return;}
            long start=System.nanoTime();delegate.renderTileEntityFast(te,x,y,z,partialTicks,destroyStage,partial,buffer);record(key(te),System.nanoTime()-start);
        }
        @Override public void setRendererDispatcher(TileEntityRendererDispatcher dispatcher){super.setRendererDispatcher(dispatcher);delegate.setRendererDispatcher(dispatcher);}
        @Override public boolean isGlobalRenderer(TileEntity te){return delegate.isGlobalRenderer(te);}
        @Override public FontRenderer getFontRenderer(){return delegate.getFontRenderer();}
    }

    private static String name(Object key){
        if(key instanceof net.minecraft.block.Block){Object id=((net.minecraft.block.Block)key).getRegistryName();return "block "+id;}
        return key instanceof Class?((Class<?>)key).getName():String.valueOf(key);
    }
    private static void line(String key,String value){report.append(key).append('=').append(value).append('\n');}
    private static long[] sorted(List<Long> values){long[] a=new long[values.size()];for(int i=0;i<a.length;i++)a[i]=values.get(i);Arrays.sort(a);return a;}
    private static long pct(long[] sorted,double p){return sorted.length==0?0:sorted[(int)Math.floor((sorted.length-1)*p)];}
    private static String ms(long nanos){return String.format(Locale.ROOT,"%.3f",nanos/1E6);}
    private static long bytes(){return BEAN.isThreadAllocatedMemorySupported()?BEAN.getThreadAllocatedBytes(Thread.currentThread().getId()):0;}
    private static double[] parse(String value){String[] p=value.split(",");if(p.length!=5)throw new IllegalArgumentException("Camera requires x,y,z,yaw,pitch");double[] c=new double[5];for(int i=0;i<5;i++)c[i]=Double.parseDouble(p[i].trim());return c;}
    private SceneProfile(){}
}
