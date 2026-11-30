package com.vandorlabs.client;
import com.vandorlabs.tiles.*;
import com.vandorlabs.network.MessageDoorGlass;
import com.vandorlabs.network.MessageSpaceDoor;
import com.vandorlabs.render.SpaceDoorMotion;
import net.minecraft.util.math.BlockPos;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import io.netty.buffer.*;
public final class DoorGlassDataChecks {
 public static void main(String[] args)throws Exception{net.minecraft.init.Bootstrap.register();golden();run();frameCorners();}
 static void golden()throws Exception{java.security.MessageDigest hash=java.security.MessageDigest.getInstance("SHA-256");int cases=0;String[] keys={"Material","Shade","Tint","Layout"};
  for(int code=0;code<4096;code++){NBTTagCompound root=new NBTTagCompound(),child=new NBTTagCompound();root.setString("ForeignDoor","opaque");child.setString("ForeignGlass","opaque");int value=code;for(String key:keys){int kind=value&7;value>>>=3;switch(kind){case 0:break;case 1:child.setInteger(key,-2);break;case 2:child.setInteger(key,0);break;case 3:child.setInteger(key,1);break;case 4:child.setInteger(key,19);break;case 5:child.setByte(key,(byte)1);break;case 6:child.setString(key,"1");break;default:child.setLong(key,1L);}}root.setTag("DoorGlass",child);NBTTagCompound before=root.copy();DoorGlassAppearance actual=DoorGlassAppearance.read(root);if(!root.equals(before))throw new AssertionError("read changed original glass data");hash.update((actual.material+","+actual.shade+","+actual.tint+","+actual.layout+";").getBytes(java.nio.charset.StandardCharsets.UTF_8));actual.write(root);if(!root.getString("ForeignDoor").equals("opaque"))throw new AssertionError("write touched unrelated field");hash.update(root.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));cases++;}
  StringBuilder text=new StringBuilder();for(byte b:hash.digest())text.append(String.format("%02x",b&255));if(!text.toString().equals("4fdc6a588ce927922f2a82f831fd00b509670d9281bd512baedbd016dcafde19"))throw new AssertionError("Actual DoorGlass codec changed "+text);System.out.println("Actual DoorGlass saved codec PASS cases="+cases+" golden="+text);
 }
 static void run(){
  net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(TileEntitySpaceDoor.class,new net.minecraft.util.ResourceLocation("minecraft:door_glass_data_normal"));
  net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(TileEntityLargeProgrammableDoor.class,new net.minecraft.util.ResourceLocation("minecraft:door_glass_data_large"));
  net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(TileEntityTokenSlot.class,new net.minecraft.util.ResourceLocation("minecraft:door_glass_data_reader"));
  int cases=0;
  for(boolean large:new boolean[]{false,true})for(int design:new int[]{15,16,29})for(int material:new int[]{-2,-1,0})for(int tint=0;tint<GlassTextures.TINT_COUNT;tint++)for(int layout=0;layout<3;layout++){
   TileEntitySpaceDoor tile=large?new TileEntityLargeProgrammableDoor():new TileEntitySpaceDoor();tile.configure(design,1,true);DoorGlassAppearance a=new DoorGlassAppearance(material,18,tint,layout);tile.setGlassAppearance(a);
   NBTTagCompound saved=tile.writeToNBT(new NBTTagCompound());TileEntitySpaceDoor loaded=large?new TileEntityLargeProgrammableDoor():new TileEntitySpaceDoor();loaded.readFromNBT(saved);
   DoorGlassAppearance expected=material==-2?DoorGlassAppearance.DEFAULT:a;if(!loaded.glassAppearance().equals(expected))throw new AssertionError("door glass NBT lost finish");
   TileEntitySpaceDoor item=large?new TileEntityLargeProgrammableDoor():new TileEntitySpaceDoor();item.applyItemSettings(tile.itemSettings());if(!item.glassAppearance().equals(expected))throw new AssertionError("door glass item lost finish");
   ByteBuf bytes=Unpooled.buffer();new MessageDoorGlass(net.minecraft.util.math.BlockPos.ORIGIN,a).toBytes(bytes);if(bytes.readableBytes()!=15)throw new AssertionError("door glass packet not fixed-size");MessageDoorGlass message=new MessageDoorGlass();ByteBuf input=bytes.copy();message.fromBytes(input);input.release();ByteBuf round=Unpooled.buffer();message.toBytes(round);if(!bytes.equals(round))throw new AssertionError("door glass packet roundtrip");bytes.release();round.release();cases++;
  }
  for(int length:new int[]{0,14,16,1024}){ByteBuf b=Unpooled.buffer(length).writeZero(length);boolean rejected=false;try{new MessageDoorGlass().fromBytes(b);}catch(io.netty.handler.codec.DecoderException e){rejected=true;}finally{b.release();}if(!rejected)throw new AssertionError("unbounded door glass packet");}
  NBTTagCompound legacy=new NBTTagCompound();TileEntitySpaceDoor old=new TileEntitySpaceDoor();old.readFromNBT(legacy);if(old.glassAppearance()!=DoorGlassAppearance.DEFAULT||old.itemSettings().hasKey("DoorGlass"))throw new AssertionError("legacy door acquired a glass override");
  if(GlassMaterials.opaque(0,2)||!GlassMaterials.opaque(0,3)||GlassMaterials.opacity(0,2)>=GlassMaterials.opacity(0,3)||GlassTextures.validTint(4))throw new AssertionError("Strong/Opaque policy");
  System.out.println("door-glass-data PASS cases="+cases+" normal large light/dark all tints layouts save reload item packet15bytes malformed lengths legacy defaults");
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
