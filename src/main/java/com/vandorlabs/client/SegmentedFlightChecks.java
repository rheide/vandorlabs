package com.vandorlabs.client;

import com.vandorlabs.redstone.ChannelData;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.segmented.SegmentedDoorTile;
import com.vandorlabs.tiles.TileEntityRedstoneChannel;
import com.vandorlabs.vehicle.EntityGroundVehicle;
import com.vandorlabs.vehicle.VehicleStructure;
import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Future;
import java.util.function.Supplier;

/** Operate a carried switch in powered Flight and observe the replicated leaf poses. */
final class SegmentedFlightChecks {
    static final BlockPos SWITCH=new BlockPos(1,2,3);
    private static final BlockPos TOP=new BlockPos(1,3,4);
    private static int step,wait;
    private static long sequence;
    private static Future<Boolean> click;

    static void install(List<VehicleStructure.Cell> cells){
        ChannelList channel=ChannelList.of(142);
        TileEntityRedstoneChannel control=new TileEntityRedstoneChannel();
        control.setPos(SWITCH);
        NBTTagCompound data=control.writeToNBT(new NBTTagCompound());
        ChannelData.write(data,channel);
        cells.add(new VehicleStructure.Cell(SWITCH,Block.getBlockFromName("vandorlabs:rocker_switch").getDefaultState(),data));
        SegmentedDoorTile local=new SegmentedDoorTile();
        local.setPos(SWITCH.north());
        local.formed=true;
        local.settings=local.settings.activation(1);
        cells.add(new VehicleStructure.Cell(local.getPos(),Block.getBlockFromName("vandorlabs:segmented_door").getDefaultState(),local.writeToNBT(new NBTTagCompound())));
        for(int col=0;col<2;col++)for(int row=0;row<2;row++){
            BlockPos at=TOP.east(col).down(row);
            SegmentedDoorTile tile=new SegmentedDoorTile();
            tile.setPos(at);
            tile.localRedstone=false;
            tile.formed=true;
            tile.height=tile.columns=2;
            tile.column=col;
            tile.topOffset=row;
            tile.ticksPerSection=5;
            tile.settings=tile.settings.activation(1);
            data=tile.writeToNBT(new NBTTagCompound());
            ChannelData.write(data,channel);
            cells.add(new VehicleStructure.Cell(at,Block.getBlockFromName("vandorlabs:segmented_door").getDefaultState(),data));
        }
    }

    static boolean tick(EntityGroundVehicle craft,Supplier<Future<Boolean>> toggle)throws Exception{
        if(!craft.flying())throw new IllegalStateException("Segmented Door fixture left Flight at step "+step);
        if(click==null){click=toggle.get();wait=0;return false;}
        if(!click.isDone())return false;
        if(!click.get())throw new IllegalStateException("Pilot could not operate the carried switch at step "+step);
        boolean open=step!=1;
        UUID motion=null;
        for(int col=0;col<2;col++)for(int row=0;row<2;row++){
            BlockPos at=TOP.east(col).down(row);
            SegmentedDoorTile tile=SegmentedDoorTile.at(craft.view,at);
            if(tile==null||tile.targetOpen!=open||tile.sequence<=sequence||tile.pose(0)!=(open?1:0)){
                if(++wait>90)throw new IllegalStateException("Missing Flight door pose at "+at+" step="+step+" tile="+tile+" target="+(tile!=null&&tile.targetOpen));
                return false;
            }
            if(tile.motionIdentity==null||motion!=null&&!motion.equals(tile.motionIdentity))
                throw new IllegalStateException("Carried sections have different motion identities");
            motion=tile.motionIdentity;
        }
        SegmentedDoorTile local=SegmentedDoorTile.at(craft.view,SWITCH.north());
        if(local==null||local.targetOpen!=open||local.pose(0)!=(open?1:0)){
            if(++wait>90)throw new IllegalStateException("Adjacent redstone did not move the unchannelled section at step "+step);
            return false;
        }
        sequence=SegmentedDoorTile.at(craft.view,TOP).sequence;
        click=null;
        if(++step<3)return false;
        System.out.println("[vandorlabs][reprolab] vehicle-segmented-flight PASS carried switch open/close/reopen four synchronized sections");
        return true;
    }
}
