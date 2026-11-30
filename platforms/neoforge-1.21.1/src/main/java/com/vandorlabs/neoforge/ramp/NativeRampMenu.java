package com.vandorlabs.neoforge.ramp;

import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Dedicated editor session. The owning runtime must supply its actual command and immutable status. */
public final class NativeRampMenu extends AbstractContainerMenu {
 public record Status(String text,boolean error,boolean pending,boolean moving,long revision){public Status{java.util.Objects.requireNonNull(text);if(text.length()>256||revision<0)throw new IllegalArgumentException("Ramp status bounds");}}
 public record Outcome(NativeRampSettings choices,Status status,boolean admitted,boolean choicesCommitted,boolean actionPending,boolean activationRefused){public Outcome{java.util.Objects.requireNonNull(choices);java.util.Objects.requireNonNull(status);}}
 @FunctionalInterface public interface Commands {Outcome configure(ServerPlayer player,NativeRampSettings choices);}
 public final BlockPos pos;
 private final NativeRampEntity tile;
 private final NativeRampDraft initial;
public final Direction scanFacing,horizontalFacing;
 private final Commands commands;private final Supplier<Status> status;
 public NativeRampMenu(MenuType<?> type,int id,NativeRampEntity tile,Direction scan,Direction horizontal,Commands commands,Supplier<Status> status){
  this(type,id,tile.getBlockPos(),new NativeRampDraft(tile.settings(),scan,horizontal),tile,commands,status);
 }
 private NativeRampMenu(MenuType<?> type,int id,BlockPos pos,NativeRampDraft initial,NativeRampEntity tile,Commands commands,Supplier<Status> status){
  super(type,id);
  this.pos=pos.immutable();
  this.initial=initial;
  this.scanFacing=initial.scanFacing();
  this.horizontalFacing=initial.horizontalFacing();
  this.tile=tile;
  this.commands=commands;
  this.status=java.util.Objects.requireNonNull(status);
 }
 static void writeOpening(RegistryFriendlyByteBuf buffer,NativeRampEntity tile){
  var draft=new NativeRampDraft(tile.settings(),tile.scanFacing(),tile.horizontalFacing());
  buffer.writeBlockPos(tile.getBlockPos());
  buffer.writeEnum(draft.scanFacing());
  buffer.writeEnum(draft.horizontalFacing());
  NativeRampEdit.writeSettings(buffer,draft.settings());
 }
 static NativeRampMenu readOpening(MenuType<?> type,int id,RegistryFriendlyByteBuf buffer){
  var pos=buffer.readBlockPos();
  var scan=buffer.readEnum(Direction.class);
  var horizontal=buffer.readEnum(Direction.class);
  var draft=new NativeRampDraft(NativeRampEdit.readSettings(buffer),scan,horizontal);
  return new NativeRampMenu(type,id,pos,draft,null,null,()->new Status("Ready",false,false,false,0));
 }
 public Status status(){return java.util.Objects.requireNonNull(status.get());}
 public NativeRampDraft draft(){return initial;}
 @Override public boolean stillValid(Player player){if(tile==null)return player.level().isClientSide;return !tile.inert()&&(!(tile.getLevel() instanceof ServerLevel server)||server.getServer().isSameThread()&&NativeRedstoneChannels.open(server))&&NativeConfigurationAccess.canEditDialog(player,tile);}
 @Override public ItemStack quickMoveStack(Player player,int index){return ItemStack.EMPTY;}
 /** Null rejects an unbound or unauthorized session; it never substitutes a successful runtime receipt. */
 public Outcome apply(ServerPlayer player,NativeRampEdit edit){if(!player.getServer().isSameThread()||commands==null||player.containerMenu!=this||containerId!=edit.window()||!tile.getBlockPos().equals(edit.pos())||!stillValid(player))return null;return java.util.Objects.requireNonNull(commands.configure(player,edit.settings()));}
}
