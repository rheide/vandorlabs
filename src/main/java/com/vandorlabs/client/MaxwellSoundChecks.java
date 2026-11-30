package com.vandorlabs.client;

import com.vandorlabs.drives.DriveSettings;
import com.vandorlabs.drives.MaxwellRuntimeChecks;
import com.vandorlabs.drives.MaxwellSoundSynth;
import com.vandorlabs.tiles.TileEntityConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.FluidStack;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.Future;

/**
 * Maxwell Drive engine sound in a running client: active drives get positional sources that play, the larger
 * drive is louder and carries farther, Sound Off and switching a drive off end its source, and the Engine tab
 * preview plays an idle drive. Also writes short WAV renders of each variant for listening.
 */
final class MaxwellSoundChecks {
    private static final BlockPos SMALL=new BlockPos(260,100,260),LARGE=SMALL.east(10);
    private static Future<?> pending;
    private static int stage,ticks;
    private static int craftId;
    private static float blocksVolume,masterVolume;
    private static String firstMutedSource,secondMutedSource;

    private MaxwellSoundChecks(){}

    static boolean tick(Minecraft mc,File output)throws Exception{
        if(mc.player==null||mc.world==null||mc.getIntegratedServer()==null)return false;
        if(pending!=null){if(!pending.isDone())return false;pending.get();pending=null;ticks=0;}
        require(++ticks<600,"timeout voices="+MaxwellSoundPlayer.describe());
        if(stage==0){
            mc.gameSettings.pauseOnLostFocus=false;
            // The isolated Linux and Windows test profiles start muted.
            blocksVolume=mc.gameSettings.getSoundLevel(SoundCategory.BLOCKS);
            masterVolume=mc.gameSettings.getSoundLevel(SoundCategory.MASTER);
            mc.gameSettings.setSoundLevel(SoundCategory.BLOCKS,1);
            mc.gameSettings.setSoundLevel(SoundCategory.MASTER,1);
            pending=mc.getIntegratedServer().addScheduledTask(()->build(mc));
            writeSamples(output);
            stage=1;return false;
        }
        TileEntityConstructor small=client(mc,SMALL),large=client(mc,LARGE);
        if(small==null||large==null)return false;
        if(stage==1){
            if(ticks<40)return false;
            MaxwellSoundPlayer.Voice a=MaxwellSoundPlayer.voice(small),b=MaxwellSoundPlayer.voice(large);
            if(a==null||b==null||a.synth.level()<.6||b.synth.level()<.6)return false;
            System.out.println("[vandorlabs] maxwell-sound voices "+MaxwellSoundPlayer.describe());
            require(MaxwellSoundPlayer.voices()==2&&a.playing&&b.playing,"both active drives play");
            require(soundSystemPlaying(mc,a.name)&&soundSystemPlaying(mc,b.name),"the sound system reports both sources playing");
            require(b.distance>a.distance&&b.gain>a.gain&&b.width==9&&a.width==3,"the 9 x 9 x 12 is louder and carries farther");
            firstMutedSource=a.name;secondMutedSource=b.name;
            mc.gameSettings.setSoundLevel(SoundCategory.BLOCKS,0);
            ticks=0;stage=7;return false;
        }
        if(stage==7||stage==9||stage==11){
            if(MaxwellSoundPlayer.voices()!=0||soundSystemPlaying(mc,firstMutedSource)||soundSystemPlaying(mc,secondMutedSource))return false;
            mc.gameSettings.setSoundLevel(stage==9?SoundCategory.MASTER:SoundCategory.BLOCKS,1);
            ticks=0;stage++;return false;
        }
        if(stage==8||stage==10){
            MaxwellSoundPlayer.Voice a=MaxwellSoundPlayer.voice(small),b=MaxwellSoundPlayer.voice(large);
            if(a==null||b==null||a.synth.level()<.6||b.synth.level()<.6||!soundSystemPlaying(mc,a.name)||!soundSystemPlaying(mc,b.name))return false;
            require(!a.name.equals(firstMutedSource)&&!b.name.equals(secondMutedSource),"unmuting recreates released sources");
            if(stage==8){
                firstMutedSource=a.name;secondMutedSource=b.name;
                mc.gameSettings.setSoundLevel(SoundCategory.MASTER,0);
                ticks=0;stage=9;return false;
            }
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer world=player(mc).getServerWorld();
                TileEntityConstructor tile=(TileEntityConstructor)world.getTileEntity(SMALL);
                DriveSettings settings=tile.driveSettings();tile.configureDrive(settings.withSound(MaxwellSoundSynth.OFF,settings.tone,settings.rumble,settings.volume));
                world.setBlockToAir(LARGE.down());
            });
            stage=2;return false;
        }
        if(stage==2){
            if(MaxwellSoundPlayer.voice(small)!=null||MaxwellSoundPlayer.voice(large)!=null)return false;
            require(ticks>20,"switching a drive off spools its sound down rather than cutting it: "+ticks);
            // Preview from the Engine tab: the idle large drive plays at full throttle.
            MaxwellSoundPlayer.preview=large;
            stage=3;return false;
        }
        if(stage==3){
            MaxwellSoundPlayer.Voice preview=MaxwellSoundPlayer.voice(large);
            if(preview==null||preview.synth.level()<.6)return false;
            require(preview.playing&&large.maxwellActiveLevel()==0,"preview plays an idle drive");
            firstMutedSource=secondMutedSource=preview.name;
            mc.gameSettings.setSoundLevel(SoundCategory.BLOCKS,0);
            ticks=0;stage=11;return false;
        }
        if(stage==12){
            MaxwellSoundPlayer.Voice preview=MaxwellSoundPlayer.voice(large);
            if(preview==null||preview.synth.level()<.6||!soundSystemPlaying(mc,preview.name))return false;
            require(MaxwellSoundPlayer.preview==large&&!preview.name.equals(firstMutedSource),"muting preserves preview selection and unmuting resumes it");
            MaxwellSoundPlayer.preview=null;
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                TileEntityConstructor tile=(TileEntityConstructor)player(mc).getServerWorld().getTileEntity(SMALL);
                tile.configureDrive(DriveSettings.read(new net.minecraft.nbt.NBTTagCompound()));
                tile.configureMachine(new com.vandorlabs.navigation.NavigationScreenSettings(-1,false,1,false,false),new int[0],false,127,0,com.vandorlabs.redstone.ChannelList.EMPTY);
            });
            stage=4;return false;
        }
        if(stage==4){
            MaxwellSoundPlayer.Voice idle=MaxwellSoundPlayer.voice(small);
            if(idle==null||idle.synth.level()<.29||small.maxwellActiveLevel()!=0)return false;
            require(soundSystemPlaying(mc,idle.name),"fueled block drive with legacy sound defaults has a playing idle source");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                TileEntityConstructor tile=(TileEntityConstructor)player(mc).getServerWorld().getTileEntity(SMALL);
                DriveSettings settings=tile.driveSettings();
                tile.configureDrive(settings.withSound(MaxwellSoundSynth.SCIFI,12,13,settings.volume));
                player(mc).connection.setPlayerLocation(SMALL.getX()+.5,SMALL.getY()+1,SMALL.getZ()-2,0,0);
            });
            stage=6;return false;
        }
        if(stage==6){
            MaxwellSoundPlayer.Voice idle=MaxwellSoundPlayer.voice(small);
            if(idle==null||idle.variant!=MaxwellSoundSynth.SCIFI||idle.synth.level()<.29||!soundSystemPlaying(mc,idle.name))return false;
            require(small.maxwellActiveLevel()==0&&mc.player.getRidingEntity()==null,"Sci-Fi plays in Block mode beside an unoccupied engine");
            require(small.driveSettings().tone==12&&small.driveSettings().rumble==13,"engine settings reach the placed client tile");
            pending=mc.getIntegratedServer().addScheduledTask(()->{
                WorldServer world=player(mc).getServerWorld();
                com.vandorlabs.vehicle.EntityGroundVehicle craft=MaxwellRuntimeChecks.capture(world,(TileEntityConstructor)world.getTileEntity(SMALL));
                craft.setPosition(SMALL.getX()+4,SMALL.getY(),SMALL.getZ()-4);
                require(world.spawnEntity(craft),"spawn a nearby unoccupied Taxi");
                craftId=craft.getEntityId();
            });
            stage=5;return false;
        }
        if(stage==5){
            net.minecraft.entity.Entity entity=mc.world.getEntityByID(craftId);
            if(!(entity instanceof com.vandorlabs.vehicle.EntityGroundVehicle))return false;
            com.vandorlabs.vehicle.EntityGroundVehicle craft=(com.vandorlabs.vehicle.EntityGroundVehicle)entity;
            if(craft.view==null)return false;
            boolean heard=false;
            for(net.minecraft.tileentity.TileEntity tile:craft.view.tiles.values())if(tile instanceof TileEntityConstructor){
                MaxwellSoundPlayer.Voice voice=MaxwellSoundPlayer.voice((TileEntityConstructor)tile);
                heard|=voice!=null&&voice.synth.level()>.28&&soundSystemPlaying(mc,voice.name);
            }
            if(!heard)return false;
            require(mc.player.getRidingEntity()==null,"Taxi engine is audible to a bystander");
            mc.gameSettings.setSoundLevel(SoundCategory.BLOCKS,blocksVolume);
            mc.gameSettings.setSoundLevel(SoundCategory.MASTER,masterVolume);
            System.out.println("[vandorlabs] maxwell-sound PASS two drives play positional sources, mute releases sources and unmute resumes them, larger is louder and farther, Sound Off and shutdown end them, preview plays an idle drive");
            return true;
        }
        return false;
    }

    private static void build(Minecraft mc){
        EntityPlayerMP player=player(mc);WorldServer world=player.getServerWorld();
        player.setGameType(GameType.CREATIVE);player.capabilities.isFlying=true;player.sendPlayerAbilities();
        for(BlockPos p:BlockPos.getAllInBox(SMALL.add(-4,-2,-4),LARGE.add(12,12,14)))if(!world.isAirBlock(p))world.setBlockToAir(p);
        for(BlockPos p:BlockPos.getAllInBox(SMALL.add(-4,-2,-4),LARGE.add(12,-2,14)))world.setBlockState(p,Blocks.STONE.getDefaultState(),2);
        for(BlockPos root:new BlockPos[]{SMALL,LARGE}){
            TileEntityConstructor engine=MaxwellRuntimeChecks.assemble(world,root,root==SMALL?3:9,EnumFacing.NORTH,0,0);
            int part=engine.maxwellCapacity()/2;
            require(MaxwellRuntimeChecks.inlet(engine,EnumFacing.NORTH).fill(new FluidStack(MaxwellRuntimeChecks.testFuel(),part),true)==part,"fuel");
            engine.configureMachine(new com.vandorlabs.navigation.NavigationScreenSettings(-1,false,1,true,false),new int[0],false,127,0,com.vandorlabs.redstone.ChannelList.EMPTY);
            world.setBlockState(root.down(),Blocks.REDSTONE_BLOCK.getDefaultState(),3);
        }
        player.connection.setPlayerLocation(SMALL.getX()+7,SMALL.getY()+3,SMALL.getZ()-8,0,10);
    }

    /** Three-second WAV renders of each variant, small and large, at full throttle. */
    private static void writeSamples(File output){
        for(int variant=MaxwellSoundSynth.ROCKET;variant<=MaxwellSoundSynth.SCIFI;variant++)for(int width:new int[]{3,9}){
            MaxwellSoundSynth synth=new MaxwellSoundSynth(variant,width,width);synth.throttle(1);
            byte[] pcm=new byte[(int)(MaxwellSoundSynth.RATE*3)*2];synth.render(pcm);
            File file=new File(output,"maxwell_sound-"+MaxwellSoundSynth.label(variant).toLowerCase(java.util.Locale.ROOT).replace("-","")+"-"+width+".wav");
            try(FileOutputStream out=new FileOutputStream(file)){out.write(wavHeader(pcm.length));out.write(pcm);}
            catch(IOException failure){throw new IllegalStateException("maxwell-sound sample "+file,failure);}
        }
    }
    private static byte[] wavHeader(int bytes){
        java.nio.ByteBuffer b=java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int rate=(int)MaxwellSoundSynth.RATE;
        b.put("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII)).putInt(36+bytes).put("WAVE".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        b.put("fmt ".getBytes(java.nio.charset.StandardCharsets.US_ASCII)).putInt(16).putShort((short)1).putShort((short)1).putInt(rate).putInt(rate*2).putShort((short)2).putShort((short)16);
        b.put("data".getBytes(java.nio.charset.StandardCharsets.US_ASCII)).putInt(bytes);
        return b.array();
    }
    private static boolean soundSystemPlaying(Minecraft mc,String name){
        try{
            Object manager=net.minecraftforge.fml.relauncher.ReflectionHelper.findField(net.minecraft.client.audio.SoundHandler.class,"sndManager","field_147694_f").get(mc.getSoundHandler());
            paulscode.sound.SoundSystem system=(paulscode.sound.SoundSystem)net.minecraftforge.fml.relauncher.ReflectionHelper.findField(net.minecraft.client.audio.SoundManager.class,"sndSystem","field_148620_e").get(manager);
            return system.playing(name);
        }catch(ReflectiveOperationException failure){throw new IllegalStateException(failure);}
    }
    private static TileEntityConstructor client(Minecraft mc,BlockPos pos){net.minecraft.tileentity.TileEntity tile=mc.world.getTileEntity(pos);return tile instanceof TileEntityConstructor?(TileEntityConstructor)tile:null;}
    private static EntityPlayerMP player(Minecraft mc){return mc.getIntegratedServer().getPlayerList().getPlayers().get(0);}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("maxwell-sound stage="+stage+" "+message);}
}
