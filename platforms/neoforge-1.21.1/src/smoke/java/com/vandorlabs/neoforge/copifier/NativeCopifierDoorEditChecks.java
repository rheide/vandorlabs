package com.vandorlabs.neoforge.copifier;
import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.neoforge.door.DoorSettingsPayload;
import com.vandorlabs.neoforge.door.NativeDoorEdit;
import com.vandorlabs.neoforge.door.NativeDoorSettings;
import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.redstone.ChannelList;
import com.google.gson.*;
import io.netty.buffer.Unpooled;
import java.nio.file.*;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
/** Actual Forge ordinary Door callbacks, independent of installed world authority. */
public final class NativeCopifierDoorEditChecks {
 public static void main(String[] args)throws Exception{byte[] raw;try(var in=new GZIPInputStream(Files.newInputStream(Path.of(args[0])))){raw=in.readAllBytes();}boolean large=args.length>1&&args[1].equals("large");if(!java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(raw)).equals(large?"3d742e47189c1d3c79e5dc348664243163e692c0bcefaadfd6daad72af8541da":"fd5ddea41ed7d2dfed3bd042a3b1f6df917367447620c531fef38cfcf6e1ec07"))throw new AssertionError("Wrong Source Door reference");int captures=0,cases=0;
  for(var element:JsonParser.parseString(new String(raw,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonArray()){var row=element.getAsJsonObject();String id=row.get("id").getAsString();if(row.has("input")){var current=NativeCopifierDoorEdit.read(id,TagParser.parseTag(row.get("input").getAsString()));var expected=TagParser.parseTag(row.get("capture").getAsString());var actual=NativeCopifierDoorEdit.capture(current);if(!expected.equals(actual))throw new AssertionError("Door capture="+captures+" id="+id+" expected="+expected+" actual="+actual);captures++;}
   var state=NativeCopifierDoorEdit.read(id,TagParser.parseTag(row.get("target").getAsString()));var values=TagParser.parseTag(row.get("values").getAsString());var original=values.copy();boolean applied=false;try{var plan=NativeCopifierDoorEdit.prepare(state,large,values);applied=plan.applicable();if(applied)state=plan.state();}catch(IllegalArgumentException malformed){/* Source preflight rejects before all applicable setters. */}var expected=TagParser.parseTag(row.get("after").getAsString());var actual=NativeCopifierDoorEdit.capture(state);if(applied!=row.get("applied").getAsBoolean()||!expected.equals(actual))throw new AssertionError("Door application="+cases+" id="+id+" values="+values+" applied="+applied+" expected="+expected+" actual="+actual);if(!values.equals(original))throw new AssertionError("Clipboard mutated");cases++;
  }irisSettings(large);System.out.println("Native Door copied policy PASS captures="+captures+" applications="+cases);
 }
 private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
 private static int choice(String id){for(int i=0;i<ModernFinishCatalog.ENTRIES.size();i++)if(ModernFinishCatalog.option(i).id().equals(id))return i;throw new AssertionError("Missing Iris catalog entry "+id);}
 private static void irisSettings(boolean large){
  var baseline=NativeDoorSettings.fresh(large,true);
  var tags=new CompoundTag();baseline.write(tags);
  var savedBaseline=NativeDoorSettings.read(tags);
  require(!tags.contains("IrisBlades")&&savedBaseline.irisBlades()==5,"legacy saves default to five blades");
  int oldFull=choice("iris_door_industrial_full"), current=choice("iris_blade_hazard_shutter");
  tags.putInt("SpaceDoorSchema",2);tags.putInt("SpaceSlideDirection",SpaceDoorData.IRIS);
  tags.putInt("DoorFaceTexture",oldFull);tags.putInt("IrisBlades",7);tags.putBoolean("DoorDiagonalFrame",true);
  var migrated=NativeDoorSettings.read(tags);
  require(migrated.iris()&&migrated.fullIris()&&migrated.faceTexture()==current&&migrated.irisBlades()==7,
          "early Full Iris alias migrates before material canonicalization");
  require(migrated.diagonalFrameCorners()&&!migrated.diagonalFrame(),"Iris keeps the independent corner preference dormant");
  require(migrated.openingTicks(large)==(large?48:36)&&migrated.closingTicks(large)==migrated.openingTicks(large),"symmetric full stroke timing");
  tags.putInt("SpaceDoorSchema",4);
  var inset=NativeDoorSettings.read(tags);
  require(inset.iris()&&!inset.fullIris()&&inset.openingTicks(large)==(large?18:13),"explicit inset ignores retired Full artwork alias");
  tags.putInt("IrisBlades",9);require(NativeDoorSettings.read(tags).irisBlades()==5,"malformed persisted blade count falls back");
  var use=new CompoundTag();migrated.write(use);
  require(migrated.same(NativeDoorSettings.read(use)),"Iris choices round-trip through public NBT");
  var target=new NativeCopifierDoorEdit.State(savedBaseline,ChannelList.of(8));
  var clipboard=NativeCopifierDoorEdit.capture(new NativeCopifierDoorEdit.State(migrated,ChannelList.of(6,7)));
  var planned=NativeCopifierDoorEdit.prepare(target,large,clipboard);
  require(planned.applicable()&&migrated.same(planned.state().settings())&&planned.state().channels().equals(ChannelList.of(6,7)),"Copifier transfers both Iris variant and blade count");
  var edit=new NativeDoorEdit(baseline.door().design,1,true,SpaceDoorData.IRIS,0,true,true,0,true,1,0,127,current,0,4,true);
  var legacy=new NativeDoorEdit(baseline.door().design,1,true,SpaceDoorData.IRIS,0,true,true,0,true,1,0,127,current,0);
  require(legacy.apply(migrated).irisBlades()==7&&legacy.apply(migrated).diagonalFrameCorners(),"legacy edits preserve newer preferences");
  for(var body:new NativeDoorEdit[]{legacy,edit}){
   int[] channels=new int[ChannelList.MAX_CHANNELS];for(int i=0;i<channels.length;i++)channels[i]=i+1;
   var payload=new DoorSettingsPayload(BlockPos.ZERO,17,body,ChannelList.of(channels));
   var wire=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
   try{
    DoorSettingsPayload.CODEC.encode(wire,payload);
    int size=wire.readableBytes();
    require(size==(body==edit?32:30)+4*channels.length,"both bounded Door settings layouts");
    require(DoorSettingsPayload.CODEC.decode(wire).equals(payload),"full-width Door wire round-trip");
    if(body==edit){
     wire.readerIndex(0);wire.setByte(size-2,9);reject(wire);
     wire.readerIndex(0);wire.setByte(size-2,4);wire.setByte(size-1,2);reject(wire);
    }
   }finally{wire.release();}
  }
 }
 private static void reject(RegistryFriendlyByteBuf wire){
  try{DoorSettingsPayload.CODEC.decode(wire);}catch(IllegalArgumentException expected){return;}
  throw new AssertionError("Malformed Iris wire suffix accepted");
 }
}
