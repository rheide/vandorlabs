package com.vandorlabs.neoforge.door;
import com.vandorlabs.neoforge.gear.NativeGearSeatedSection;
import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.render.TextureLayoutMode;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
/** Stage all nine identities and roles before ownership transfer or neighbor publication. */
public final class NativeLargeDoorPlacement {
 private NativeLargeDoorPlacement(){}
 private record Scope(Level level,BlockPos anchor,Direction face,boolean horizontal){}
 private static final ThreadLocal<Scope> ACTIVE=new ThreadLocal<>();
 public static boolean mutating(Level level,BlockPos pos){
  var scope=ACTIVE.get();if(scope==null||scope.level()!=level)return false;
  var anchor=scope.anchor();var face=scope.face();
  int column=NativeLargeDoorLifecycle.distance(anchor,pos,face.getCounterClockWise());
  int row=NativeLargeDoorLifecycle.distance(anchor,pos,NativeLargeDoorLifecycle.rows(face,scope.horizontal()));
  return column>=0&&column<3&&row>=0&&row<3&&pos.equals(NativeLargeDoorLifecycle.cell(anchor,face,scope.horizontal(),column,row));
 }
 public static NativeDoorSettings choices(CompoundTag configured,int depth){var s=configured==null?NativeDoorSettings.fresh(true,false):NativeDoorSettings.read(configured);int layout=configured==null?0:configured.contains("DoorTextureLayout",Tag.TAG_INT)?configured.getInt("DoorTextureLayout"):configured.getBoolean("DoorTileTexture")?1:0;if(!TextureLayoutMode.valid(layout))throw new IllegalArgumentException("Invalid configured Large Door texture layout");var d=s.door();int panel=s.rawPanelMode();if(depth!=0&&panel==2)panel=1;return new NativeDoorSettings(new SpaceDoorData(d.design,d.detail,d.framed,d.direction,depth==0,d.sliding,d.hinges,d.trigger,d.panel),s.faceTexture(),layout,layout==1,depth,panel,s.securityMode(),s.securityAllowed(),s.frames(),s.glass(),s.irisBlades(),s.diagonalFrameCorners());}
 static ChannelList channels(CompoundTag t){if(t==null)return ChannelList.EMPTY;var fallback=ChannelList.of(Math.max(0,t.getInt("SpaceDoorChannel")));try{return t.contains("RedstoneChannels",Tag.TAG_INT_ARRAY)?ChannelList.of(t.getIntArray("RedstoneChannels")):fallback;}catch(IllegalArgumentException malformed){return fallback;}}
 static boolean install(BlockPlaceContext context,NativeLargeDoorBlock block,BlockPos anchor,Direction facing,NativeDoorSettings settings,ChannelList channels,CompoundTag recovery,Runnable transfer){
  return install(context,block,anchor,facing,false,settings,channels,recovery,transfer);
 }
 static boolean install(BlockPlaceContext context,NativeLargeDoorBlock block,BlockPos anchor,Direction facing,boolean horizontal,NativeDoorSettings settings,ChannelList channels,CompoundTag recovery,Runnable transfer){
  return install(context,block,anchor,facing,horizontal,settings,channels,recovery,transfer,false);
 }
 static boolean install(BlockPlaceContext context,NativeLargeDoorBlock block,BlockPos anchor,Direction facing,boolean horizontal,NativeDoorSettings settings,ChannelList channels,CompoundTag recovery,Runnable transfer,boolean join){
  if (!(context.getLevel() instanceof ServerLevel level)) return false;
  var state = block.defaultBlockState().setValue(NativeLargeDoorBlock.FACING, facing);
  var normal = horizontal ? Direction.Axis.Y : facing.getAxis();
  var cells = new BlockPos[9];
  var previous = new BlockState[9];
  var owners = new NativeLargeDoorEntity[9];
  var sections = new NativeGearSeatedSection[9];
  for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) {
   int index = x * 3 + y;
   var pos = NativeLargeDoorLifecycle.cell(anchor, facing, horizontal, x, y);
   cells[index] = pos;
   previous[index] = level.getBlockState(pos);
   if (previous[index].getBlock() instanceof com.vandorlabs.neoforge.gear.NativeGearBlock) {
    try { sections[index] = NativeGearSeatedSection.capture(level, pos, normal); }
    catch (IllegalArgumentException changed) { return false; }
   }
  }
  Scope old = ACTIVE.get();
  ACTIVE.set(new Scope(level, anchor, facing, horizontal));
  boolean success = false;
  Throwable original = null;
  try {
   for (int i = 0; i < cells.length; i++) {
    var pos = cells[i];
    var section = sections[i];
    boolean written = section == null ? block.stagePart(level, pos, state)
            : section.placeDoor(level, state, () -> block.stagePart(level, pos, state));
    if (!written || level.getBlockState(pos) != state || !(level.getBlockEntity(pos) instanceof NativeLargeDoorEntity part)) return false;
    owners[i] = part;
    part.assign(anchor, horizontal);
    if (section != null) part.seatArm(section);
    if (i == 0) {
     part.setJoin(join);
     part.installPlacement(settings, channels);
    }
   }
   for (int i = 0; i < cells.length; i++) if (level.getBlockEntity(cells[i]) != owners[i]) return false;
   if (join) {
    var group = NativeLargeDoorJoins.group(owners[0]);
    for (var member : group.members) {
     if (member != owners[0] && !NativeLargeDoorLifecycle.permitted(level, member, context.getPlayer())) return false;
    }
   }
   if (recovery != null && !owners[0].restoreOpaqueCredentialRecovery(recovery, level.registryAccess())) return false;
   transfer.run();
   success = true;
  } catch (RuntimeException | Error failure) {
   original = failure;
   throw failure;
  } finally {
   Throwable rollbackFailure = null;
   try {
    if (!success) {
     for (int i = cells.length - 1; i >= 0; i--) {
      var pos = cells[i];
      try {
       if (!level.getBlockState(pos).is(block)
               || (owners[i] == null ? level.getBlockState(pos) != state : level.getBlockEntity(pos) != owners[i])) continue;
       if (!block.restorePart(level, pos, previous[i]) && level.getBlockState(pos) != previous[i])
        throw new IllegalStateException("Large Door placement rollback refused at " + pos);
       if (sections[i] != null) sections[i].restoreTile(level);
      } catch (RuntimeException | Error failure) {
       if (rollbackFailure == null) rollbackFailure = failure;
       else rollbackFailure.addSuppressed(failure);
      }
     }
     if (level.getBlockState(anchor).is(block) && level.getBlockEntity(anchor) instanceof NativeLargeDoorEntity root
             && (owners[0] == null || root == owners[0])) {
      root.assign(anchor, horizontal);
      root.setJoin(join);
      root.installPlacement(settings, channels);
      if (recovery != null && root.opaqueCredentialRecovery().isEmpty()) root.restoreOpaqueCredentialRecovery(recovery, level.registryAccess());
      root.retainPlacementRecovery();
     }
    }
   } finally {
    if (old == null) ACTIVE.remove(); else ACTIVE.set(old);
   }
   if (rollbackFailure != null) {
    if (original != null) original.addSuppressed(rollbackFailure);
    else throw new IllegalStateException("Large Door rollback failed; surviving root retains ownership", rollbackFailure);
   }
  }
  if (success) {
   for (var section : sections) if (section != null) section.updateController(level, true);
   NativeLargeDoorJoins.invalidate(owners[0]);
   NativeLargeDoorJoins.flush(level);
   for (var owner : owners) owner.refreshFluidGeometry();
   for (var cell : cells) block.publishPart(level, cell, state);
  }
  return success;
 }
}
