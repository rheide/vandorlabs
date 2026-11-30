package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.screen.NativeScreenControls;
import com.vandorlabs.neoforge.screen.NativeScreenEntity;
import com.vandorlabs.neoforge.screen.NativeScreenSplitRows;
import com.vandorlabs.neoforge.transfer.NativeRawCell;
import com.vandorlabs.neoforge.transfer.NativeTransferSnapshot;
import com.vandorlabs.redstone.ChannelList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

public final class NativeSplitScreenVehicleChecks {
    public static void check(NativeScreenEntity screen, CompoundTag data, int topChannel, int bottomChannel) {
        var at=BlockPos.ZERO;
        var limits=NativeVehicleStructure.LIMITS;
        var snapshot=new NativeTransferSnapshot(List.of(new NativeRawCell(at,screen.getBlockState(),data,limits.tileBytes())),limits);
        var registry=screen.getLevel().registryAccess();
        var visual=NativeVehicleVisual.read(NativeVehicleVisual.project(snapshot,registry),registry);
        var authority=NativeVehicleMeters.server(snapshot,screen.getLevel().getGameTime());
        var presentation=NativeVehicleMeters.client(visual);
        int top=NativeScreenSplitRows.TOP, bottom=NativeScreenSplitRows.BOTTOM;
        var frame=screen.visual().frames();
        double inset=frame.front>=0&&!frame.bare?1D/16:0;
        var first=hit(authority,64,12,inset);
        var second=hit(authority,82,76,inset);
        need(first!=null&&first.surface()==top&&first.row()==0,"carried upper toggle target");
        need(second!=null&&second.surface()==bottom&&second.row()==0&&second.segment()==1,"carried lower slider target");
        presentation.receive(authority.publicData());
        need(presentation.surface(at,top)==15&&presentation.surface(at,bottom)==10,"separate packed presentation");
        authority.activate(at,first,screen.getLevel().getGameTime());
        need(authority.channelOutput(at,ChannelList.of(topChannel))==0
                &&authority.channelOutput(at,ChannelList.of(bottomChannel))==10,"upper toggle preserves lower output");
        authority.activate(at,second,screen.getLevel().getGameTime());
        var parked=authority.snapshot(snapshot).cells().getFirst().tile();
        need(NativeScreenControls.read(parked.getCompound(NativeScreenSplitRows.key(bottom)),4)
                .rows().getFirst().latchedLevel(bottomChannel)==5,"carried lower slider level is available for parking");
    }

    private static NativeVehicleMeters.Click hit(NativeVehicleMeters meters,int column,int line,double inset){
        double x=.5-inset-(1-2*inset)*column/128;
        double y=1-inset-(1-2*inset)*line/128;
        return meters.hit(BlockPos.ZERO,new Vec3(x,y,-2),new Vec3(x,y,0));
    }

    private static void need(boolean value,String detail){if(!value)throw new IllegalStateException(detail);}
    private NativeSplitScreenVehicleChecks(){}
}
