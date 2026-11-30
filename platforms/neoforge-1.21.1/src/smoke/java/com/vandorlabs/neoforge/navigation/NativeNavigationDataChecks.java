package com.vandorlabs.neoforge.navigation;
import com.vandorlabs.neoforge.builders.*;
import com.vandorlabs.neoforge.credentials.*;
import com.vandorlabs.neoforge.rack.*;
import com.vandorlabs.navigation.*;
import net.minecraft.core.*;import net.minecraft.core.registries.BuiltInRegistries;import net.minecraft.server.level.*;import net.minecraft.world.*;import net.minecraft.world.item.*;import net.minecraft.world.level.block.Blocks;import net.neoforged.bus.api.SubscribeEvent;import net.neoforged.fml.common.EventBusSubscriber;
/** Dedicated gameplay adapter checks, including actual asynchronously formed Press production. */
@EventBusSubscriber(modid="vandorlabs")
public final class NativeNavigationDataChecks {
 private static ServerLevel world;private static net.neoforged.neoforge.common.util.FakePlayer actor;private static BlockPos pos=new BlockPos(30,120,30);private static int stage,ticks,checks,recipe=3;
 private static final BlockPos FINISH_FRAME=new BlockPos(30,120,31);
 private static net.minecraft.nbt.CompoundTag savedFrame;private static NativeBuilderEntity press(){return (NativeBuilderEntity)world.getBlockEntity(pos);}private static void need(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 @SubscribeEvent public static void started(net.neoforged.neoforge.event.server.ServerStartedEvent e){if(!Boolean.getBoolean("vandorlabs.navigationDataChecks"))return;try{world=e.getServer().overworld();for(int x=1;x<=2;x++)for(int z=1;z<=2;z++){world.setChunkForced(x,z,true);world.getChunk(x,z);}actor=new net.neoforged.neoforge.common.util.FakePlayer(world,new com.mojang.authlib.GameProfile(new java.util.UUID(0,211100),"NativeNavigationData"));actor.setPos(30.5,120,26.5);actor.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);data();packets();var block=NativeBuilderBindings.CORES.get("assembly_press");world.setBlock(pos,block.defaultBlockState(),3);var d=press().design();var layout=new com.vandorlabs.machines.CoreLayout(d.width(),d.height(),d.depth(),Direction.NORTH.get3DDataValue(),0,0);var matter=BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("vandorlabs","programmable_block"));for(int x=0;x<d.width();x++)for(int y=0;y<d.height();y++)for(int z=0;z<d.depth();z++){var at=pos.offset(layout.x(x,z),y,layout.z(x,z));if(!at.equals(pos))world.setBlock(at,layout.frame(x,y,z)?matter.defaultBlockState():Blocks.AIR.defaultBlockState(),3);}var frame=(com.vandorlabs.neoforge.ProgrammableBlockEntity)world.getBlockEntity(FINISH_FRAME);
 world.setBlock(FINISH_FRAME,frame.getBlockState().setValue(com.vandorlabs.neoforge.ProgrammableBlock.FACING,Direction.WEST),3);
 frame=(com.vandorlabs.neoforge.ProgrammableBlockEntity)world.getBlockEntity(FINISH_FRAME);
 frame.apply(new com.vandorlabs.ui.ProgrammableBlockDialog.State(0,2,true,new int[]{1,2,3,4,5,6},-1));
 savedFrame=frame.saveWithFullMetadata(world.registryAccess());
 need(NativeBuilderTransactions.request(press(),actor,true),"Press uses actual async native formation with mixed frame finishes");stage=1;}catch(Throwable bad){fail(bad);}}
 private static void data(){chipAppearance();var module=new ItemStack(NativeNavigationItems.MODULE);var a=new NativeNavigationModuleData.Area(100,200,500);need(NativeNavigationModuleData.record(module,world,java.util.List.of(a)),"first source binds module");need(NativeNavigationModuleData.count(module)==1,"one compact circle");need(!NativeNavigationModuleData.record(module,world,java.util.List.of(new NativeNavigationModuleData.Area(100,200,125))),"contained circle dedup");need(NativeNavigationModuleData.record(module,world,java.util.List.of(new NativeNavigationModuleData.Area(100,200,1000))),"larger replaces contained source");need(NativeNavigationModuleData.count(module)==1,"larger replacement remains one");var other=world.getServer().getLevel(net.minecraft.world.level.Level.NETHER);if(other!=null)need(!NativeNavigationModuleData.record(module,other,java.util.List.of(a)),"dimension remains bound");var privateModule=module.copy();var privateTag=privateModule.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();privateTag.putString("PrivateSurveyNote","not broadcast");privateModule.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(privateTag));need(!NativeNavigationModuleData.summary(privateModule).get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag().contains("PrivateSurveyNote"),"public projection allowlist hides opaque private data");var large=new ItemStack(NativeNavigationItems.MODULE);need(NativeNavigationModuleData.record(large,world,java.util.List.of(new NativeNavigationModuleData.Area(0,0,10000)))&&NativeNavigationModuleData.areas(large,world).getFirst().radius()==10000,"scaled maximum10000 persists");var largeIndex=new NavigationCoverage(new int[]{0,0,10000});need(largeIndex.contains(10000,0)&&!largeIndex.contains(10001,0),"scaled source exact circle boundary");var before=module.copy();var summary=NativeNavigationModuleData.summary(module);need(NativeNavigationModuleData.count(summary)==1&&summary.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag().getCompound("NavigationAreas").getIntArray("Circles").length==0,"public update strips authoritative circles");need(ItemStack.matches(before,module),"public projection does not mutate item");for(int fault=0;fault<4;fault++){var broken=module.copy();var tag=broken.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();var payload=tag.getCompound("NavigationAreas");if(fault==0)payload.putInt("Version",99);if(fault==1)payload.putIntArray("Circles",new int[]{1,2});if(fault==2)payload.putString("DimensionKey","Bad Dimension");if(fault==3)payload.putInt("FutureOwnership",17);tag.put("NavigationAreas",payload);broken.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag));var exact=broken.copy();need(!NativeNavigationModuleData.record(broken,world,java.util.List.of(a))&&ItemStack.matches(exact,broken),"malformed/future module retained fault="+fault);}var copy=ItemStack.parse(world.registryAccess(),module.save(world.registryAccess())).orElseThrow();need(ItemStack.matches(module,copy),"full saved item round trip");int[] circles={100,200,1000};var coverage=new NavigationCoverage(circles);need(coverage.contains(1100,200)&&!coverage.contains(1101,200),"square index exact block edge");var areas=new java.util.ArrayList<NativeNavigationModuleData.Area>();for(int i=0;i<1024;i++)areas.add(new NativeNavigationModuleData.Area(-200000+i*100,90000,1));var full=new ItemStack(NativeNavigationItems.MODULE);need(NativeNavigationModuleData.record(full,world,areas)&&NativeNavigationModuleData.count(full)==1024,"full1024 area capacity");int fullBytes=bytes(full),publicBytes=bytes(NativeNavigationModuleData.summary(full));need(fullBytes>12000&&publicBytes<500,"module update summary byte reduction "+fullBytes+"->"+publicBytes);System.out.println("[vandorlabs][navigation-data] module bytes full="+fullBytes+" public="+publicBytes);var old=full.copy();need(!NativeNavigationModuleData.record(full,world,java.util.List.of(a))&&ItemStack.matches(old,full),"capacity never discards old data");var chip=NativeChipTypes.variant("navigation");NativeNavigationChip.write(chip,world,33,44);need(NativeNavigationChip.programmed(chip)&&NativeNavigationChip.location(chip).getInt("Y")==64,"programmed exact XYZ chip");var chipData=chip.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();chipData.getCompound("NavigationLocation").putInt("Y",123);chip.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(chipData));NativeNavigationChip.write(chip,world,34,45);need(NativeNavigationChip.inDimension(chip,world)&&NativeNavigationChip.location(chip).getInt("Y")==123,"chip dimension key and retainedY roundtrip");NativeNavigationTableChecks.run(world,actor,new BlockPos(40,120,40),module,chip);var pinPos=new BlockPos(43,120,43);world.setBlock(pinPos,NativeNavigationTableBindings.FLAT.defaultBlockState(),3);var pinTable=(NativeNavigationTableEntity)world.getBlockEntity(pinPos);pinTable.setChip(chip);need(NativeNavigationRuntime.view(pinTable).x==34,"initial pin centers view");var replacement=chip.copy();NativeNavigationChip.write(replacement,world,900,800);pinTable.setChip(replacement);need(NativeNavigationRuntime.view(pinTable).x==900&&NativeNavigationRuntime.view(pinTable).z==800,"new inserted pin recenters existing view");world.setBlock(pinPos.east(),NativeNavigationTableBindings.FLAT.defaultBlockState(),3);NativeNavigationTableAssemblies.rebuild(pinTable,new java.util.HashSet<>());pinTable.setChip(ItemStack.EMPTY);var bay=pinTable.hasModuleBay()?pinTable:(NativeNavigationTableEntity)world.getBlockEntity(pinPos.east());var offline=new ItemStack(NativeNavigationItems.MODULE);NativeNavigationModuleData.record(offline,world,java.util.List.of(new NativeNavigationModuleData.Area(-4200,2700,1000)));need(bay.installModule(offline)&&NativeNavigationRuntime.view(pinTable).x==-4200,"inserted offline module centers saved area");bay.takeModule();var nextModule=new ItemStack(NativeNavigationItems.MODULE);NativeNavigationModuleData.record(nextModule,world,java.util.List.of(new NativeNavigationModuleData.Area(7000,-1000,1000)));need(bay.installModule(nextModule)&&NativeNavigationRuntime.view(pinTable).x==7000,"different saved module recenters existing view");long samples=NativeNavigationRuntime.terrainSamples(),hits=NativeNavigationRuntime.terrainHits();int color=NativeNavigationRuntime.color(world,900000,800000,1);need(color!=NavigationMap.ERROR,"pure seed source native color");need(color==NativeNavigationRuntime.color(world,900000,800000,1)&&NativeNavigationRuntime.terrainSamples()==samples+1&&NativeNavigationRuntime.terrainHits()==hits+1,"immutable geographic color cache reuse");long contexts=NativeNavigationRuntime.terrainContextsCreated;for(int repeat=0;repeat<1000;repeat++)need(NativeNavigationRuntime.color(world,900000,800000,1)==color,"cached color stable");need(NativeNavigationRuntime.terrainContextsCreated==contexts,"one retained sampler context avoids per-pixel sampler allocation");need(world.getChunkSource().getChunkNow(900000>>4,800000>>4)==null,"seed sampling never requests chunks");}
 private static void chipAppearance(){
  var key=net.minecraft.core.component.DataComponents.CUSTOM_DATA;
  for(boolean legacy:new boolean[]{false,true}){var chip=NativeCredentialItems.dataChip(0);var data=new net.minecraft.nbt.CompoundTag();data.putString("ChipType","navigation");data.putByteArray("OpaqueMap",new byte[65536]);var root=data;
   if(legacy){root=new net.minecraft.nbt.CompoundTag();var archive=new net.minecraft.nbt.CompoundTag();archive.put("tag",data);root.put(NativeCredentialItems.LEGACY_KEY,archive);}
   chip.set(key,net.minecraft.world.item.component.CustomData.of(root));var component=chip.get(key);var before=component.copyTag();
   for(int i=0;i<1000;i++)need(NativeChipTypes.type(chip).equals("navigation")&&NativeChipTypes.appearance(chip)==3,"stable chip type/model predicate legacy="+legacy);
   var editable=NativeChipTypes.data(chip);editable.putString("ChipType","catalog");editable.getByteArray("OpaqueMap")[0]=37;
   need(chip.get(key)==component&&component.copyTag().equals(before)&&NativeChipTypes.type(chip).equals("navigation"),"type reads and editable data copy preserve original chip legacy="+legacy);
  }
 }
 private static net.minecraft.network.RegistryFriendlyByteBuf buffer(){return new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),world.registryAccess());}
 private static void packets(){
  var stationary=new NativeNavigationPayload(pos,0,2,8,3);
  var carried=new NativeNavigationPayload(pos,0,3,0,4,15);
  for(var request:java.util.List.of(stationary,carried)){
   var b=buffer();
   NativeNavigationPayload.CODEC.encode(b,request);
   need(b.readableBytes()==25&&NativeNavigationPayload.CODEC.decode(b).equals(request),"bounded stationary and carried request roundtrip");
   b.release();
  }
  var b=buffer();
  b.writeBlockPos(pos).writeByte(0).writeInt(3).writeInt(5).writeInt(4).writeInt(15);
  boolean rejected=false;
  try{NativeNavigationPayload.CODEC.decode(b);}catch(IllegalArgumentException expected){rejected=true;}
  need(rejected,"carried actions require the authoritative world interaction");
  b.release();

  var c=new NavigationCanvas(192,192,true);
  int[] pixels=new int[c.gridWidth(4)*c.gridHeight(4)];
  java.util.Arrays.fill(pixels,0xff334455);
  var image=new NativeNavigationImage(pos,0,1,0,0,4,192,192,c.mapTop,c.mapBottom,c.gridWidth(4),c.gridHeight(4),1,false,false,true,false,0,0,pixels);
  b=buffer();
  NativeNavigationImage.CODEC.encode(b,image);
  int full=b.readableBytes();
  var decoded=NativeNavigationImage.CODEC.decode(b);
  need(java.util.Arrays.equals(pixels,decoded.pixels())&&decoded.craftId()==0,"bounded stationary raster roundtrip");
  b.release();

  var meta=new NativeNavigationImage(pos,0,2,0,0,4,192,192,c.mapTop,c.mapBottom,c.gridWidth(4),c.gridHeight(4),1,false,false,false,false,0,0,null,NavigationOverlay.EMPTY,true,15);
  b=buffer();
  NativeNavigationImage.CODEC.encode(b,meta);
  need(b.readableBytes()==63&&full==63+pixels.length*4,"known revision metadata63 bytes vs full="+full);
  var status=NativeNavigationImage.CODEC.decode(b);
  need(status.pixels()==null&&status.noPower()&&!status.unlinked()&&status.craftId()==15,"carried map metadata address roundtrip");
  b.release();

  b=buffer();
  b.writeZero(64);
  rejected=false;
  try{NativeNavigationImage.CODEC.decode(b);}catch(RuntimeException expected){rejected=true;}
  need(rejected,"malformed bounded image refused before raster allocation");
  b.release();
 }
 @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){if(world==null)return;try{if(!NativeNavigationTableChecks.completeDrops(world))return;if(++ticks>3000)throw new AssertionError("navigation data timeout stage="+stage);var press=press();if(stage==1){if(!press.formed()||!press.available())return;var ingot=BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("vandorlabs","programmable_matter_ingot"));need(press.canPlaceItem(0,new ItemStack(ingot)),"Press input accepts one Matter Ingot");press.configureRedstone(0,com.vandorlabs.redstone.ChannelList.EMPTY);press.selectDesign(0);
 need(press.selectedDesign()!=0&&(press.pressChoices()&1)==0,"unavailable Module recipe cannot be selected before inserting its Catalog Chip");
 var battery=new ItemStack(NativeRackBindings.BATTERY);NativeBatteryModule.transfer(battery,10000,false,true);press.setItem(2,battery);stage=2;}else if(stage==2){if(ticks<20)return;need(!press.processing()&&press.getItem(0).isEmpty()&&press.batteryEnergy()==10000,"empty Press keeps RF before Module job");
 press.setItem(3,NativeChipTypes.variant("catalog"));
 press.selectDesign(0);
 need(press.selectedDesign()==0,"Catalog Chip permits Module recipe selection");
 press.setItem(0,new ItemStack(com.vandorlabs.neoforge.VandorLabsBootstrap.MATTER_INGOT.get()));
 stage=3;}else if(stage==3){if(press.processing()||press.getItem(1).isEmpty())return;need(press.getItem(0).isEmpty()&&NativeNavigationModuleData.item(press.getItem(1))&&press.batteryEnergy()==2000,"manufacture one Module from1Ingot/8000RF");var raw=press.saveWithFullMetadata(world.registryAccess());var copy=new NativeBuilderEntity(pos,press.getBlockState());copy.setLevel(world);copy.loadWithComponents(raw,world.registryAccess());need(!copy.inert()&&NativeBuilderData.sameSnapshots(raw,copy.saveWithFullMetadata(world.registryAccess())),"Press saved module inventory strict roundtrip");startPlate(press);stage=6;}else if(stage==6){if(press.processing()||press.getItem(1).isEmpty())return;
  need(press.getItem(0).isEmpty()&&press.getItem(1).is(com.vandorlabs.neoforge.VandorLabsBootstrap.PROGRAMMABLE_PLATE.get())
          &&press.getItem(1).getCount()==1&&press.batteryEnergy()==2000,"default Plate costs one Ingot and 8000 RF without a Catalog Chip");
  armorRecipes(press.getItem(1));need(NativeBuilderTransactions.request(press,actor,false),"Press queues real asynchronous dismantling");stage=7;
 }else if(stage==7){
  if(press.formed()||!press.available())return;
  var frame=(com.vandorlabs.neoforge.ProgrammableBlockEntity)world.getBlockEntity(FINISH_FRAME);
  need(frame.getBlockState().getValue(com.vandorlabs.neoforge.ProgrammableBlock.FACING)==Direction.WEST
          &&savedFrame.equals(frame.saveWithFullMetadata(world.registryAccess())),"mixed frame appearance and facing restored exactly");
  System.out.println("[vandorlabs][navigation-data] plate PASS default 1 Ingot / 8000 RF, four armor recipes and exact mixed frame restoration");
  if(Boolean.getBoolean("vandorlabs.plateOnly")){world=null;e.getServer().halt(false);return;}
  setupTower();stage=4;
 }else if(stage==4){if(!press.formed()||!press.available())return;press.setItem(3,NativeChipTypes.variant("catalog"));press.selectDesign(recipe);need(press.selectedDesign()==recipe,"Catalog permits Tower observer layout "+recipe);press.setItem(0,new ItemStack(BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("vandorlabs","programmable_block"))));var battery=new ItemStack(NativeRackBindings.BATTERY);NativeBatteryModule.transfer(battery,10000,false,true);press.setItem(2,battery);press.setItem(NativeBuilderEntity.batterySlot(1),battery.copy());press.configureRedstone(0,com.vandorlabs.redstone.ChannelList.EMPTY);stage=5;}else if(stage==5){if(press.processing()||press.getItem(1).isEmpty())return;need(ItemStack.isSameItemSameComponents(press.getItem(1),NativeBuilderProducts.result(recipe))&&press.batteryEnergy()==4000,"Tower observer output exact16000RF recipe="+recipe);press.removeItem(1,1);if(++recipe<5){stage=4;return;}System.out.println("[vandorlabs][navigation-data] PASS checks="+checks+" actualAsyncPressAndTowerFormation/Catalog/1Ingot/Press8000RF/DefaultPlate/ArmorRecipes/MixedFrameRestore/Tower16000RF/ObserverCores/1024Circles/ExactEdges/DimensionBind/OfflinePayload/NoChunks/25ByteStationaryCarriedRequest/63ByteKnownRevision/AuthoritativeCarriedActions");world=null;e.getServer().halt(false);}}catch(Throwable bad){fail(bad);}}
 private static int bytes(ItemStack stack){try{var out=new java.io.ByteArrayOutputStream();net.minecraft.nbt.NbtIo.write((net.minecraft.nbt.CompoundTag)stack.save(world.registryAccess()),new java.io.DataOutputStream(out));return out.size();}catch(java.io.IOException error){throw new IllegalStateException(error);}}
 private static void startPlate(NativeBuilderEntity press){
  press.removeItem(1,1);
  press.removeItem(3,1);
  int index=NativeBuilderProducts.PRESS.indexOf("programmable_plate");
  need(index==5&&NativeBuilderProducts.partDefault("assembly_press",index),"Plate appends native recipe index");
  press.selectDesign(index);
  var battery=new ItemStack(NativeRackBindings.BATTERY);
  NativeBatteryModule.transfer(battery,10000,false,true);
  press.setItem(2,battery);
  press.setItem(0,new ItemStack(com.vandorlabs.neoforge.VandorLabsBootstrap.MATTER_INGOT.get()));
 }
 private static void armorRecipes(ItemStack plate){
  var shapes=java.util.Map.of("helmet",new String[]{"###","# #"},"chestplate",new String[]{"# #","###","###"},
          "leggings",new String[]{"###","# #","# #"},"boots",new String[]{"# #","# #"});
  shapes.forEach((piece,rows)->{
   var id=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("vandorlabs","programmable_"+piece);
   var recipe=(net.minecraft.world.item.crafting.CraftingRecipe)world.getRecipeManager().byKey(id).orElseThrow().value();
   var items=new java.util.ArrayList<ItemStack>();
   for(String row:rows)for(int x=0;x<3;x++)items.add(row.charAt(x)=='#'?plate.copy():ItemStack.EMPTY);
   var input=net.minecraft.world.item.crafting.CraftingInput.of(3,rows.length,items);
   need(recipe.matches(input,world)&&recipe.assemble(input,world.registryAccess()).is(BuiltInRegistries.ITEM.get(id)),
           "Programmable "+piece+" crafts from Plates");
   items.replaceAll(stack->stack.isEmpty()?stack:new ItemStack(com.vandorlabs.neoforge.VandorLabsBootstrap.MATTER_INGOT.get()));
   need(!recipe.matches(net.minecraft.world.item.crafting.CraftingInput.of(3,rows.length,items),world),
           "Programmable "+piece+" refuses Ingots");
  });
 }
 private static void setupTower(){pos=new BlockPos(40,120,30);actor.setPos(40.5,120,26.5);var block=NativeBuilderBindings.CORES.get("synthesis_tower");world.setBlock(pos,block.defaultBlockState(),3);var d=press().design();var layout=new com.vandorlabs.machines.CoreLayout(d.width(),d.height(),d.depth(),Direction.NORTH.get3DDataValue(),0,0);var matter=BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("vandorlabs","programmable_block"));for(int x=0;x<d.width();x++)for(int y=0;y<d.height();y++)for(int z=0;z<d.depth();z++){var at=pos.offset(layout.x(x,z),y,layout.z(x,z));if(!at.equals(pos))world.setBlock(at,layout.frame(x,y,z)?matter.defaultBlockState():Blocks.AIR.defaultBlockState(),3);}need(NativeBuilderTransactions.request(press(),actor,true),"Tower uses actual async formation");}
 private static void fail(Throwable bad){bad.printStackTrace();System.out.println("[vandorlabs][navigation-data] FAIL "+bad);var server=world==null?net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer():world.getServer();world=null;if(server!=null)server.halt(false);}
}
