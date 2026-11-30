package com.vandorlabs.client;

import com.vandorlabs.network.MessageSpaceDoor;
import com.vandorlabs.render.SpaceDoorMotion;
import com.vandorlabs.tiles.TileEntityLargeProgrammableDoor;
import com.vandorlabs.tiles.TileEntitySpaceDoor;
import com.vandorlabs.tiles.TileEntityTokenSlot;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.registry.GameRegistry;

public final class DoorFrameCornersChecks {
 public static void main(String[] args) throws Exception {
  Bootstrap.register();
  GameRegistry.registerTileEntity(TileEntitySpaceDoor.class, new ResourceLocation("minecraft:door_frame_test"));
  GameRegistry.registerTileEntity(TileEntityLargeProgrammableDoor.class, new ResourceLocation("minecraft:door_frame_large_test"));
  GameRegistry.registerTileEntity(TileEntityTokenSlot.class, new ResourceLocation("minecraft:door_frame_reader_test"));
  frameCorners();
 }

 private static void frameCorners() throws Exception {
  int cases = 0;
  for (boolean large : new boolean[]{false, true}) {
   TileEntitySpaceDoor legacy = door(large);
   legacy.readFromNBT(new NBTTagCompound());
   require(!legacy.diagonalFrame() && !legacy.itemSettings().hasKey("DoorDiagonalFrame"), "old doors use square corners");
   for (SpaceDoorMotion motion : SpaceDoorMotion.values()) for (boolean framed : new boolean[]{false, true}) {
    TileEntitySpaceDoor source = door(large);
    if (!source.acceptsSlideDirection(motion.direction)) continue;
    source.configure(source.getDesign(), 1, framed, motion.direction, false, motion.sliding);
    source.setDiagonalFrame(true);
    boolean expected = framed && motion != SpaceDoorMotion.IRIS && motion != SpaceDoorMotion.IRIS_FULL;
    require(source.diagonalFrame() == expected, "effective corners follow frame and motion");
    TileEntitySpaceDoor saved = door(large);
    saved.readFromNBT(source.writeToNBT(new NBTTagCompound()));
    TileEntitySpaceDoor picked = door(large);
    picked.applyItemSettings(source.itemSettings());
    require(saved.diagonalFrame() == expected && picked.diagonalFrame() == expected
         && saved.diagonalFrameCorners() && picked.diagonalFrameCorners(), "world and item remember chosen corners");
    saved.configure(saved.getDesign(), 1, true, 0, false, false);
    require(saved.diagonalFrame(), "framing a non-Iris door restores the saved preference");
    NBTTagCompound invalid = source.itemSettings();
    invalid.setByte("DoorDiagonalFrame", (byte)2);
    picked.applyItemSettings(invalid);
    require(!picked.diagonalFrameCorners(), "malformed saved byte uses square corners");
    cases++;
   }
  }
  TileEntityLargeProgrammableDoor first = new TileEntityLargeProgrammableDoor(), neighbor = new TileEntityLargeProgrammableDoor();
  first.setJoin(true);
  neighbor.setJoin(true);
  first.setDiagonalFrame(true);
  require(!first.joinCompatible(neighbor), "mixed effective corners cannot join");
  neighbor.applyItemSettings(first.itemSettings());
  require(first.joinCompatible(neighbor) && neighbor.diagonalFrame(), "placement inherits the selected joined corners");

  java.lang.reflect.Method apply = MessageSpaceDoor.class.getDeclaredMethod("apply", TileEntitySpaceDoor.class);
  apply.setAccessible(true);
  TileEntitySpaceDoor configured = new TileEntitySpaceDoor();
  for (Boolean diagonal : new Boolean[]{true, null, false}) {
   MessageSpaceDoor packet = settings(true, SpaceDoorMotion.SIDEWAYS);
   if (diagonal != null) packet.withFrameCorners(diagonal);
   ByteBuf bytes = Unpooled.buffer(), encoded = Unpooled.buffer();
   try {
    packet.toBytes(bytes);
    MessageSpaceDoor decoded = new MessageSpaceDoor();
    decoded.fromBytes(bytes.duplicate());
    decoded.toBytes(encoded);
    require(decoded.getRedstoneChannels() != null && bytes.equals(encoded), "legacy and optional frame packet roundtrip");
    apply.invoke(decoded, configured);
    require(configured.diagonalFrame() == (diagonal != Boolean.FALSE), "apply diagonal, preserve legacy, and restore square");
   } finally {
    bytes.release();
    encoded.release();
   }
  }
  for (SpaceDoorMotion forbidden : new SpaceDoorMotion[]{SpaceDoorMotion.IRIS, SpaceDoorMotion.IRIS_FULL})
   require(!valid(settings(true, forbidden).withFrameCorners(true)), "Iris cannot receive a frame corners edit");
  require(!valid(settings(false, SpaceDoorMotion.SIDEWAYS).withFrameCorners(true)), "bare door cannot receive a frame corners edit");

  ByteBuf malformed = Unpooled.buffer();
  try {
   settings(true, SpaceDoorMotion.SIDEWAYS).withFrameCorners(true).toBytes(malformed);
   int options = 41;
   malformed.setByte(options, malformed.getUnsignedByte(options) & ~4);
   MessageSpaceDoor decoded = new MessageSpaceDoor();
   decoded.fromBytes(malformed);
   require(decoded.getRedstoneChannels() == null, "corner value without its presence bit is malformed");
  } finally {
   malformed.release();
  }
  System.out.println("door-frame-corners-data PASS cases=" + cases + " legacy world/item, frame and Iris gating, joined placement, bounded wire");
 }

 private static TileEntitySpaceDoor door(boolean large) {
  return large ? new TileEntityLargeProgrammableDoor() : new TileEntitySpaceDoor();
 }

 private static MessageSpaceDoor settings(boolean framed, SpaceDoorMotion motion) {
  return new MessageSpaceDoor(BlockPos.ORIGIN, 2, 1, framed, 0, motion.direction, 1, motion.sliding, false, 0, false);
 }

 private static boolean valid(MessageSpaceDoor packet) {
  ByteBuf bytes = Unpooled.buffer();
  try {
   packet.toBytes(bytes);
   MessageSpaceDoor decoded = new MessageSpaceDoor();
   decoded.fromBytes(bytes);
   return decoded.getRedstoneChannels() != null;
  } finally {
   bytes.release();
  }
 }

 private static void require(boolean condition, String message) {
  if (!condition) throw new AssertionError("Frame corners: " + message);
 }

}
