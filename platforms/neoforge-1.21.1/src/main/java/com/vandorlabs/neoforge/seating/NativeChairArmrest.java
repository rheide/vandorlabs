package com.vandorlabs.neoforge.seating;

import com.vandorlabs.neoforge.redstone.NativeChannelLatch;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.persistence.SignalControlData;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Legacy indices 0–2 belong to the touch panel, followed by the two armrest grips. */
final class NativeChairArmrest implements NativeChannelLatch {
    static final int LEFT = 3, RIGHT = 4;
    static final int TOGGLE=0,SLIDER=1,PULSE=2;
    final NativeChairEntity owner;
    final String id;
    private ChannelList channels = ChannelList.EMPTY;
    private final Map<Integer, Integer> levels = new HashMap<>();
    private int min = 5, max = 15, level;
    private int kind=SLIDER;
    private long pulseUntil;

    NativeChairArmrest(NativeChairEntity owner, String id) {
        this.owner = owner;
        this.id = id;
    }

    int level() { return level; }
    int kind(){return kind;}
    int min() { return min; }
    int max() { return max; }
    @Override public BlockEntity channelBlockEntity() { return owner; }
    ChannelList selectedChannels() { return channels; }
    @Override public ChannelList getRedstoneChannels() { return owner.controlTargets(channels); }
    @Override public ChannelList transmittedChannels() { return getRedstoneChannels(); }
    @Override public int transmissionRange() { return owner.cockpitOptions().range(); }
    @Override public boolean isChannelMemberActive() {
        return NativeChannelLatch.super.isChannelMemberActive() && !owner.inert() && !owner.heldForTransfer()
            && owner.armrestEnabled(this) && ((NativeSeatBlock) owner.getBlockState().getBlock()).complete(owner.getLevel(), owner.getBlockPos());
    }
    @Override public boolean isChannelLatch() { return kind!=PULSE; }
    @Override public int latchedLevel(int channel) { return levels.getOrDefault(channel, 0); }
    @Override public int localSignalLevel(int channel) {
        return kind==PULSE?owner.getLevel()!=null&&pulseUntil>owner.getLevel().getGameTime()?15:0:latchedLevel(channel);
    }
    @Override public ChannelList latchedChannels() { return NativeChannelLatch.activeChannels(levels); }
    @Override public boolean latchOn() {
        var targets=getRedstoneChannels();
        return targets.isEmpty()?level>0:latchedChannels().containsAll(targets);
    }
    @Override public void applyLinkedLatch(boolean on) {
        for (int channel : getRedstoneChannels().toArray()) levels.put(channel, on ? 15 : 0);
        owner.setChanged();
    }
    @Override public void applyLinkedLevels(Map<Integer, Integer> next) {
        levels.clear();
        levels.putAll(next);
        owner.setChanged();
    }
    @Override public void setChannelLevel(int value) {
        if(kind==PULSE||getRedstoneChannels().isEmpty())return;
        if(kind==TOGGLE)value=value>0&&allPowered()?15:0;
        if (level != value) {
            level = value;
            owner.armrestsChanged();
        }
    }

    private boolean allPowered(){
        if(!(owner.getLevel() instanceof ServerLevel server))return false;
        for(int channel:getRedstoneChannels().toArray())
            if(NativeRedstoneChannels.level(server,owner.getBlockPos(),channel)==0)return false;
        return true;
    }

    boolean configure(ChannelList next, int low, int high) {
        return configure(next,low,high,kind);
    }

    boolean configure(ChannelList next,int low,int high,int nextKind){
        if (low < 0 || high > 15 || high - low < 2 || nextKind<TOGGLE||nextKind>PULSE
            ||owner.kind()==NativeSeatKind.COCKPIT&&nextKind!=SLIDER||!(owner.getLevel() instanceof ServerLevel server)
            || !NativeRedstoneChannels.open(server) || !isChannelMemberActive()) return false;
        if(next.equals(channels)&&low==min&&high==max&&nextKind==kind)return true;
        NativeRedstoneChannels.batch(server, () -> {
            if(kind!=nextKind){
                NativeRedstoneChannels.unregister(this);
                if(kind==PULSE||nextKind==PULSE){pulseUntil=0;level=0;levels.clear();}
            }
            kind=nextKind;
            channels = next;
            min = low;
            max = high;
            transmissionChanged();
            NativeRedstoneChannels.channelsChanged(this);
            owner.armrestsChanged();
            NativeSeatUpdates.trackArmrests(owner);
        });
        return true;
    }

    void transmissionChanged(){
        var targets=getRedstoneChannels();
        levels.keySet().removeIf(channel->!targets.contains(channel));
    }

    private int detent(int step) {
        return owner.kind()==NativeSeatKind.COCKPIT ? SignalControlData.levelForStep(step,min,max)
            : step == 0 ? 0 : min + (max - min) * (step - 1) / 2;
    }

    int step() {
        if(owner.kind()==NativeSeatKind.COCKPIT)return SignalControlData.stepForLevel(level,min,max);
        int step = 0;
        for (int i = 1; i < 4; i++) {
            if (Math.abs(detent(i) - level) < Math.abs(detent(step) - level)) step = i;
        }
        return step;
    }

    void cycle() { cycle(1); }
    void cycle(int direction) {
        if(kind==PULSE){
            if(!(owner.getLevel() instanceof ServerLevel server)||!isChannelMemberActive())return;
            pulseUntil=server.getGameTime()+20;
            level=15;
            NativeRedstoneChannels.outputChanged(this);
            owner.armrestsChanged();
            NativeSeatUpdates.trackArmrests(owner);
            return;
        }
        if(kind==TOGGLE){
            boolean connected=!getRedstoneChannels().isEmpty();
            publish((connected?allPowered():level>0)?0:15,connected);
            return;
        }
        int step = step();
        int next = detent(Math.floorMod(step + direction, 4));
        if (next == detent(step)) next = detent(Math.floorMod(step + 2 * direction, 4));
        publish(next,!getRedstoneChannels().isEmpty());
    }

    private void publish(int next,boolean connected){
        if(!connected){
            level = next;
            owner.armrestsChanged();
        } else {
            NativeRedstoneChannels.latchLevelChanged(this, next);
        }
    }

    boolean pendingPulse(){return kind==PULSE&&pulseUntil>0;}
    void expirePulse(long now){
        if(!pendingPulse()||now<pulseUntil)return;
        pulseUntil=0;level=0;
        NativeRedstoneChannels.outputChanged(this);
        owner.armrestsChanged();
    }

    boolean read(CompoundTag tag) {
        try {
            if ((tag.contains("RedstoneChannels") && !tag.contains("RedstoneChannels", Tag.TAG_INT_ARRAY))
                || (tag.contains("LevelChannels") && !tag.contains("LevelChannels", Tag.TAG_INT_ARRAY))
                || (tag.contains("Levels") && !tag.contains("Levels", Tag.TAG_INT_ARRAY))) return false;
            int low = tag.contains("Min", Tag.TAG_INT) ? tag.getInt("Min") : 5;
            int high = tag.contains("Max", Tag.TAG_INT) ? tag.getInt("Max") : 15;
            int value = tag.getInt("Level");
            if (low < 0 || high > 15 || high - low < 2 || value < 0 || value > 15) return false;
            ChannelList next = tag.contains("RedstoneChannels")
                ? ChannelList.of(tag.getIntArray("RedstoneChannels")) : ChannelList.of(tag.getInt("Channel"));
            var targets=owner.controlTargets(next);
            int[] keys = tag.contains("LevelChannels") ? tag.getIntArray("LevelChannels") : targets.toArray();
            int[] saved = tag.getIntArray("Levels");
            if (keys.length > ChannelList.MAX_CHANNELS || saved.length > ChannelList.MAX_CHANNELS) return false;
            Map<Integer, Integer> bank = new HashMap<>();
            for (int i = 0; i < keys.length; i++) {
                int stored = i < saved.length ? saved[i] : value;
                if (stored < 0 || stored > 15) return false;
                if (targets.contains(keys[i])) bank.put(keys[i], stored);
            }
            channels = next;
            levels.clear();
            levels.putAll(bank);
            min = low;
            max = high;
            level = value;
            kind=owner.kind()==NativeSeatKind.COCKPIT||!tag.contains("Kind",Tag.TAG_INT)?SLIDER:Math.clamp(tag.getInt("Kind"),TOGGLE,PULSE);
            pulseUntil=kind==PULSE?Math.max(0,tag.getLong("Until")):0;
            if(kind==PULSE){levels.clear();if(pulseUntil==0)level=0;}
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    CompoundTag write(CompoundTag tag) {
        tag.putString("Id", id);
        tag.putInt("Kind",kind);
        if(pendingPulse())tag.putLong("Until",pulseUntil);else tag.remove("Until");
        tag.putInt("Min", min);
        tag.putInt("Max", max);
        tag.putInt("Level", level);
        int[] keys = getRedstoneChannels().toArray();
        int[] saved = new int[keys.length];
        for (int i = 0; i < saved.length; i++) saved[i] = latchedLevel(keys[i]);
        tag.putIntArray("RedstoneChannels", channels.toArray());
        tag.putIntArray("LevelChannels", keys);
        tag.putIntArray("Levels", saved);
        return tag;
    }
}
