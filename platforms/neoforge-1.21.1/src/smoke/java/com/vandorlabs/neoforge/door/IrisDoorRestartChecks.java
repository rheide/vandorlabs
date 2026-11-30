package com.vandorlabs.neoforge.door;

import com.mojang.authlib.GameProfile;
import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.render.IrisShutter;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Opens both placed Iris variants, saves during motion, and verifies fresh server endpoints. */
@EventBusSubscriber(modid="vandorlabs")
public final class IrisDoorRestartChecks {
    private static final BlockPos REGULAR=new BlockPos(968,112,968), LARGE=new BlockPos(988,112,968);

    @SubscribeEvent public static void start(ServerStartedEvent event){
        String phase=System.getProperty("vandorlabs.transmitterPhase","");
        boolean write=phase.equals("door-iris-write");
        if(!write&&!phase.equals("door-iris-read"))return;
        var server=event.getServer();
        try{
            var level=server.overworld();
            for(var center:new BlockPos[]{REGULAR,LARGE}){
                level.getChunkAt(center);
                boolean large=center.equals(LARGE);
                int count=large?8:4;
                int style=finish(large?"iris_blade_pressure_seal":"iris_blade_observation_window");
                int direction=large?SpaceDoorData.IRIS_FULL:SpaceDoorData.IRIS;
                if(write)place(level,center,large,count,style,direction);
                var root=large?NativeLargeDoorLifecycle.root(level,center):NativeDoorLifecycle.root(level,center);
                require(root!=null,"complete loaded door at "+center);
                require(root.settings().irisBlades()==count&&root.settings().door().direction==direction
                        &&root.settings().faceTexture()==style,"configured Iris choices at "+center);
                require(root.getUpdateTag(level.registryAccess()).getInt("IrisBlades")==count
                        &&root.itemSettings().getInt("IrisBlades")==count,"Iris choices published and picked at "+center);
                require(root.getBlockState().getValue(NativeProgrammableDoorBlock.OPEN)!=write,"saved OPEN at "+center);
                int initial=write?0:IrisShutter.STEPS;
                require(root.irisStep(!write)==initial,"restored endpoint at "+center);
                if(large)require(NativeLargeDoorLifecycle.setState(level,(NativeLargeDoorEntity)root,false,write),"toggle Large Iris");
                else NativeDoorLifecycle.toggle(level,center);
                require(root.getBlockState().getValue(NativeProgrammableDoorBlock.OPEN)==write
                        &&root.irisStep(write)==initial,"transition starts at prior endpoint at "+center);
            }
            System.out.println("[vandorlabs][door-iris-restart] "+(write?"write":"read")+" PASS regular inset and Large full");
        }finally{server.halt(false);}
    }

    private static void place(ServerLevel level,BlockPos center,boolean large,int count,int style,int direction){
        for(int x=-2;x<=2;x++)level.setBlock(center.offset(x,-1,0),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
        var actor=new FakePlayer(level,new GameProfile(UUID.fromString("6aad9aa1-a791-457b-bd65-a648012a679f"),"IrisRestart"));
        actor.setGameMode(GameType.SURVIVAL);
        actor.setPos(center.getX()+.5,center.getY(),center.getZ()-2.5);
        actor.setYRot(Direction.SOUTH.toYRot());
        var stack=new ItemStack(large?NativeLargeDoorRegistrations.ITEM.get():NativeDoorRegistrations.ITEM.get());
        var settings=new CompoundTag();
        settings.putInt("SpaceDoorSchema",4);
        settings.putInt("SpaceSlideDirection",direction);
        settings.putBoolean("SpaceDoorSliding",true);
        settings.putInt("IrisBlades",count);
        settings.putInt("DoorFaceTexture",style);
        var item=new CompoundTag();
        item.put("SpaceDoorSettings",settings);
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(item));
        actor.setItemInHand(InteractionHand.MAIN_HAND,stack);
        var click=new BlockHitResult(Vec3.atCenterOf(center.below()).add(0,.5,0),Direction.UP,center.below(),false);
        require(stack.useOn(new UseOnContext(actor,InteractionHand.MAIN_HAND,click)).consumesAction()&&stack.isEmpty(),
                "survival configured Iris placement at "+center);
    }

    private static int finish(String id){
        for(int i=0;i<ModernFinishCatalog.ENTRIES.size();i++)if(ModernFinishCatalog.option(i).id().equals(id))return i;
        throw new AssertionError("Missing Iris catalog entry "+id);
    }

    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
}
