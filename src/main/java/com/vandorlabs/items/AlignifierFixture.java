package com.vandorlabs.items;

import com.vandorlabs.blocks.BlockBridgeChair;
import com.vandorlabs.blocks.BlockCockpit;
import com.vandorlabs.blocks.BlockCockpitPart;
import com.vandorlabs.blocks.BlockConnectedSeat;
import com.vandorlabs.blocks.BlockIndustrialLever;
import com.vandorlabs.blocks.BlockPushButton;
import com.vandorlabs.blocks.BlockRockerSwitch;
import com.vandorlabs.blocks.BlockSignalControl;
import com.vandorlabs.blocks.BlockTokenSlot;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.cockpit.CockpitAssembly;
import com.vandorlabs.display.AlignifierMotion;
import com.vandorlabs.display.AlignifierMotion.Fixture;
import com.vandorlabs.display.AlignifierMotion.FixtureDrag;
import com.vandorlabs.tiles.TileEntityCockpit;
import com.vandorlabs.tiles.TileEntityConnectedSeat;
import com.vandorlabs.tiles.TileEntityPilotSeat;
import com.vandorlabs.tiles.TileEntityProgrammableChair;
import com.vandorlabs.tiles.TileEntityRedstoneChannel;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.function.Consumer;

/** Stationary fixtures with an existing configurable pose. */
final class AlignifierFixture {
    final TileEntity tile;
    final Fixture kind;

    private AlignifierFixture(TileEntity tile,Fixture kind){
        this.tile=tile;
        this.kind=kind;
    }

    static AlignifierFixture find(World world,BlockPos pos){
        if(!world.isBlockLoaded(pos))return null;
        IBlockState state=world.getBlockState(pos);
        Block block=state.getBlock();
        if(block==ModBlocks.PROGRAMMABLE_CHAIR||block instanceof BlockConnectedSeat||block==ModBlocks.PILOT_SEAT){
            if(state.getValue(BlockBridgeChair.UPPER))pos=pos.down();
            if(!world.isBlockLoaded(pos)||world.getBlockState(pos).getBlock()!=block
                    ||world.getBlockState(pos).getValue(BlockBridgeChair.UPPER))return null;
            TileEntity tile=world.getTileEntity(pos);
            if(block==ModBlocks.PROGRAMMABLE_CHAIR&&tile instanceof TileEntityProgrammableChair)
                return new AlignifierFixture(tile,Fixture.CHAIR);
            if(block instanceof BlockConnectedSeat&&tile instanceof TileEntityConnectedSeat)
                return new AlignifierFixture(tile,Fixture.SEAT);
            if(block==ModBlocks.PILOT_SEAT&&tile instanceof TileEntityPilotSeat)
                return new AlignifierFixture(tile,Fixture.PILOT);
            return null;
        }
        if(block instanceof BlockCockpitPart||block instanceof BlockCockpit){
            TileEntityCockpit cockpit=CockpitAssembly.root(world,pos);
            if(cockpit!=null&&"chair_siderests".equals(cockpit.design())&&world.isBlockLoaded(cockpit.getPos())){
                Block anchor=world.getBlockState(cockpit.getPos()).getBlock();
                if(anchor instanceof BlockCockpit&&"chair_siderests".equals(((BlockCockpit)anchor).design))
                    return new AlignifierFixture(cockpit,Fixture.PILOT);
            }
            return null;
        }
        if(block instanceof BlockIndustrialLever||block instanceof BlockRockerSwitch
                ||block instanceof BlockPushButton||block instanceof BlockTokenSlot
                ||block instanceof BlockSignalControl&&((BlockSignalControl)block).hasAdjustableBase()){
            TileEntity tile=world.getTileEntity(pos);
            if(tile instanceof TileEntityRedstoneChannel)return new AlignifierFixture(tile,Fixture.MOUNT);
        }
        return null;
    }

    Consumer<EntityPlayer> motion(FixtureDrag motion,int mode){
        switch(kind){
            case CHAIR:
            case SEAT:
                TileEntityProgrammableChair chair=(TileEntityProgrammableChair)tile;
                if(mode==AlignifierMotion.AIM){
                    int angle=chair.getAngle();
                    return player->chair.setAngle(motion.direction(angle,kind,player.rotationYaw));
                }
                int chairHeight=chair.getHeight();
                return player->chair.setHeight(height(motion,chairHeight,player));
            case PILOT:
                TileEntityPilotSeat pilot=(TileEntityPilotSeat)tile;
                int pilotHeight=pilot.getHeight();
                return player->{
                    int height=height(motion,pilotHeight,player);
                    if(height!=pilot.getHeight())pilot.setHeight(height);
                };
            case MOUNT:
                TileEntityRedstoneChannel control=(TileEntityRedstoneChannel)tile;
                int mountHeight=control.getBaseHeight(),mountTilt=control.getBaseTilt(),mountDirection=control.getTiltDirection();
                return player->{
                    int height=mode==AlignifierMotion.POSITION?height(motion,mountHeight,player):control.getBaseHeight();
                    int tilt=mode==AlignifierMotion.AIM?motion.tilt(mountTilt,player.rotationPitch):control.getBaseTilt();
                    int direction=mode==AlignifierMotion.AIM?motion.direction(mountDirection,kind,player.rotationYaw):control.getTiltDirection();
                    if(height!=control.getBaseHeight()||tilt!=control.getBaseTilt()||direction!=control.getTiltDirection())
                        control.configureMount(height,tilt,direction);
                };
            default:
                throw new IllegalArgumentException("Invalid fixture kind "+kind);
        }
    }

    private int height(FixtureDrag motion,int start,EntityPlayer player){
        return motion.height(start,kind,ItemAlignifier.vector(player.getPositionEyes(1)),player.rotationPitch);
    }
}
