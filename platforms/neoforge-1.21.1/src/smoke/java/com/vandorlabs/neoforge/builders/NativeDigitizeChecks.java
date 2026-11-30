package com.vandorlabs.neoforge.builders;
import com.vandorlabs.neoforge.credentials.*;
import com.vandorlabs.neoforge.rack.*;
import com.vandorlabs.redstone.ChannelList;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
/** Actual async formation, completion-owned scans, cold partial work and dynamic product ownership. */
@EventBusSubscriber(modid="vandorlabs")
public final class NativeDigitizeChecks {
 private static NativeTower31Checks tower31;
 private static final BlockPos P=new BlockPos(31,120,31);private static ServerLevel world;private static ServerPlayer actor;private static int stage,ticks,checks;private static ItemStack input,chip,catalog;private static float savedProgress;private static ItemStack oversized;private static long oversizedSerializations,oversizedTotalSerializations,validReplacementSerializations;private static int oversizedTicks,pressTrial,pressEnergy;
 private static NativeBuilderEntity root(){return (NativeBuilderEntity)world.getBlockEntity(P);}private static void need(boolean value,String why){checks++;if(!value)throw new AssertionError("Digitize stage="+stage+" ticks="+ticks+": "+why);}
 private static boolean read(){return System.getProperty("vandorlabs.digitizePhase","save").equals("read");}
 private static ItemStack input(){var item=new ItemStack(Items.OAK_SLAB);item.set(DataComponents.BLOCK_STATE,new BlockItemStateProperties(Map.of("type","top")));item.set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Calibrated top slab"));return item;}
 private static ItemStack chip(){var item=NativeCredentialItems.dataChip(4);com.vandorlabs.neoforge.screen.NativeChipJournal.write(item,true,"Before scan",new String[]{"Unchanged until completion"});var tag=item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();tag.putString("PrivateDigitizeProbe","never public");item.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));return item;}
 private static void charge(){for(int bay=0;bay<4;bay++){var battery=new ItemStack(NativeRackBindings.BATTERY);NativeBatteryModule.transfer(battery,2500,false,true);root().setItem(NativeBuilderEntity.batterySlot(bay),battery);}}
 @SubscribeEvent public static void start(net.neoforged.neoforge.event.server.ServerStartedEvent event){if(!Boolean.getBoolean("vandorlabs.digitizeChecks"))return;try{world=event.getServer().overworld();for(int x=1;x<=2;x++)for(int z=1;z<=2;z++){world.setChunkForced(x,z,true);world.getChunk(x,z);}actor=new net.neoforged.neoforge.common.util.FakePlayer(world,new com.mojang.authlib.GameProfile(new UUID(0,211130),"NativeDigitize"));actor.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);actor.setPos(31.5,120,27.5);actor.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));input=input();chip=chip();if(!Boolean.getBoolean("vandorlabs.tower31Optional"))NativeBlockRecipeChecks.run(world);packets();if(read()){need(root()!=null&&!root().inert()&&root().formed()&&root().mode()==1&&root().processing(),"actual cold partial digitize owner");need(ItemStack.matches(input,root().getItem(0))&&ItemStack.matches(chip,root().getItem(3)),"cold original input/chip exact");need(root().buildProgress()>0&&root().buildProgress()<1,"cold partial RF restored");savedProgress=root().buildProgress();stage=2;return;}var block=NativeBuilderBindings.CORES.get("synthesis_tower");world.setBlock(P,block.defaultBlockState(),3);var d=root().design();var layout=new com.vandorlabs.machines.CoreLayout(d.width(),d.height(),d.depth(),Direction.NORTH.get3DDataValue(),0,0);for(int x=0;x<d.width();x++)for(int y=0;y<d.height();y++)for(int z=0;z<d.depth();z++){var at=P.offset(layout.x(x,z),y,layout.z(x,z));if(!at.equals(P))world.setBlock(at,layout.frame(x,y,z)?NativeBuilderFormation.matter().defaultBlockState():Blocks.AIR.defaultBlockState(),3);}need(NativeBuilderTransactions.request(root(),actor,true),"real async Tower formation requested");stage=1;}catch(Throwable bad){fail(bad);}}
 private static void packets(){var buffer=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),world.registryAccess());var edit=new NativeBuilderEdit(3,P,0,5,ChannelList.EMPTY);NativeBuilderPayload.CODEC.encode(buffer,new NativeBuilderPayload(edit));need(buffer.readableBytes()==15&&NativeBuilderPayload.CODEC.decode(buffer).edit().equals(edit),"unchanged native15-byte settings roundtrip/dynamicindex5");buffer.release();boolean rejected=false;try{new NativeBuilderEdit(3,P,0,Math.max(NativeBuilderProducts.MAX_TOWER_PRODUCT,NativeBuilderProducts.GANTRY.size()-1)+1,ChannelList.EMPTY);}catch(IllegalArgumentException yes){rejected=true;}need(rejected,"selection upper bound before allocation");}
 private static void malformed(){var idle=root().saveWithoutMetadata(world.registryAccess());var explicit=idle.copy();explicit.getCompound("Synthesis").putInt("Mode",0);var old=new NativeBuilderEntity(P,root().getBlockState());old.setLevel(world);old.loadWithComponents(explicit,world.registryAccess());need(!old.inert()&&NativeBuilderData.sameSnapshots(explicit,old.saveWithoutMetadata(world.registryAccess())),"absent/explicitdefaultmode compatibility");for(int fault=0;fault<8;fault++){var tag=idle.copy();var work=tag.getCompound("Synthesis");switch(fault){case 0->work.putInt("Mode",2);case 1->work.putString("Mode","1");case 2->{work.putInt("Mode",1);work.putBoolean("Active",true);work.putInt("Work",100);work.put("DigitizeBlock",input.save(world.registryAccess()));work.putByteArray("DigitizeChipHash",new byte[31]);}case 3->work.put("DigitizeBlock",input.save(world.registryAccess()));case 4->{work.putInt("Mode",1);work.putBoolean("Active",true);work.putInt("Work",100);work.put("DigitizeBlock",new ItemStack(Items.CHEST).save(world.registryAccess()));work.putByteArray("DigitizeChipHash",new byte[32]);}case 5->work.put("ProductionTemplate",input.save(world.registryAccess()));case 6->work.putInt("FutureOwnership",1);case 7->tag.put("BuilderInput",input.save(world.registryAccess()));}var copy=new NativeBuilderEntity(P,root().getBlockState());copy.setLevel(world);copy.loadWithComponents(tag,world.registryAccess());need(copy.inert(),"malformed job inert fault="+fault);var retained=copy.saveWithoutMetadata(world.registryAccess());for(String key:tag.getAllKeys())need(Objects.equals(tag.get(key),retained.get(key)),"full original retained "+fault+"/"+key);}}
 private static void oversizedStart(NativeBuilderEntity owner){
  need(owner.batteryCapacity()==0&&owner.batteryEnergy()==0,"oversized probe has no batteries");oversized=NativeCredentialItems.ownedCopy(chip);var tag=oversized.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();tag.putByteArray("OversizedAdmissionProbe",new byte[70*1024]);oversized.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));need(NativeCredentialItems.accepts(oversized,true),"oversized probe is accepted credential, not invalid chip type");need(oversized.save(world.registryAccess()).sizeInBytes()>64*1024,"encoded probe exceeds Digitize admission bound");owner.configureRedstone(0,ChannelList.EMPTY);owner.setItem(0,input.copy());oversizedTotalSerializations=oversizedSerializations=NativeSynthesisRuntime.admissionSerializations;owner.setItem(3,NativeCredentialItems.ownedCopy(oversized));oversizedTicks=0;
 }
 private static void oversizedProbes(NativeBuilderEntity owner)throws Exception{for(int probe=0;probe<128;probe++){need(owner.runtime.energy.receiveEnergy(NativeSynthesisRuntime.RATE,true)==0,"simulated RF refuses oversized chip");need(owner.runtime.energy.receiveEnergy(NativeSynthesisRuntime.RATE,false)==0,"real RF matches simulated oversized refusal");}need(!owner.processing()&&owner.buildProgress()==0&&owner.batteryEnergy()==0&&ItemStack.matches(owner.getItem(0),input)&&ItemStack.matches(owner.getItem(3),oversized),"oversized admission consumes no RF/input/chip");var cache=NativeSynthesisRuntime.class.getDeclaredField("admissionChip");cache.setAccessible(true);var cached=(ItemStack)cache.get(owner.runtime);need(cached.get(DataComponents.CUSTOM_DATA)==owner.getItem(3).get(DataComponents.CUSTOM_DATA),"failed admission cache shares immutable CustomData rather than copying70KiB payload");need(NativeSynthesisRuntime.admissionSerializations-oversizedSerializations==1,"unchanged oversized chip serialization bounded across real ticks and repeated FE probes count="+(NativeSynthesisRuntime.admissionSerializations-oversizedSerializations));}
 private static void restoredIdentity(CompoundTag valid){for(int fault=0;fault<2;fault++){var tag=valid.copy();if(fault==0){var hash=tag.getCompound("Synthesis").getByteArray("DigitizeChipHash").clone();need(hash.length==32,"valid control identity length");hash[0]^=1;tag.getCompound("Synthesis").putByteArray("DigitizeChipHash",hash);}else{var entries=tag.getCompound("Inventory").getList("Items",Tag.TAG_COMPOUND);boolean replaced=false;for(Tag value:entries){var entry=(CompoundTag)value;if(entry.getInt("Slot")==0){entry.put("Stack",new ItemStack(Items.STONE).save(world.registryAccess()));replaced=true;}}need(replaced,"valid eligible input mismatch staged");}var copy=new NativeBuilderEntity(P,root().getBlockState());copy.setLevel(world);copy.loadWithComponents(tag,world.registryAccess());need(copy.inert(),"restored identity mismatch is inert fault="+fault);need(tag.equals(copy.saveWithFullMetadata(world.registryAccess())),"restored identity mismatch retains exact original job/inventory fault="+fault);}}
 @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event){if(world==null)return;try{need(++ticks<2800,"bounded actual runtime completion");var owner=root();if(stage==5){if(!world.isEmptyBlock(P)||com.vandorlabs.neoforge.transfer.NativeTransferHolds.active(world))return;int stone=0,matter=0,chips=0,cores=0,batteries=0;for(var item:world.getEntitiesOfClass(ItemEntity.class,new AABB(P).inflate(8))){var stack=item.getItem();if(stack.is(Items.STONE))stone+=stack.getCount();if(stack.is(NativeBuilderFormation.matter().asItem()))matter+=stack.getCount();if(NativeCredentialItems.accepts(stack,true))chips+=stack.getCount();if(stack.is(NativeBuilderBindings.CORES.get("synthesis_tower").asItem()))cores+=stack.getCount();if(NativeBatteryModule.valid(stack))batteries+=stack.getCount();}need(stone==1&&matter==0&&chips==1&&cores==1&&batteries==4,"digitize mining originalinput+chip once/no production escrow refund");for(var drop:world.getEntitiesOfClass(ItemEntity.class,new AABB(P).inflate(8)))drop.discard();setupPress();return;}if(stage==8){if(!world.isEmptyBlock(P)||com.vandorlabs.neoforge.transfer.NativeTransferHolds.active(world))return;int ingots=0,matter=0,chips=0,cores=0;var ingot=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("vandorlabs:programmable_matter_ingot"));for(var item:world.getEntitiesOfClass(ItemEntity.class,new AABB(P).inflate(8))){var stack=item.getItem();if(stack.is(ingot))ingots+=stack.getCount();if(stack.is(NativeBuilderFormation.matter().asItem()))matter+=stack.getCount();if(NativeCredentialItems.accepts(stack,true))chips+=stack.getCount();if(stack.is(NativeBuilderBindings.CORES.get("assembly_press").asItem()))cores+=stack.getCount();}need(ingots==1&&matter==0&&chips==1&&cores==1,"activePress mining refunds exactIngot notMatterBlock");finish("read");return;}if(owner==null||!owner.available()||!owner.formed()||!owner.synthesisReady())return;
  if(Boolean.getBoolean("vandorlabs.tower31Checks")){
   if(tower31==null)tower31=new NativeTower31Checks(actor,owner);
   else if(tower31.tick())finish("tower31");
   return;
  }
  if(stage==6){startPressRecipes(owner);return;}
  if(stage==60){runPressRecipes(owner);return;}
  if(stage==7){if(!owner.processing())return;need(owner.getItem(0).isEmpty()&&owner.batteryEnergy()==0,"Press owns active ingotescrow atzeroRF");owner.configureRedstone(1,ChannelList.EMPTY);need(!actor.gameMode.destroyBlock(P)&&owner.transactionBlocked(),"actual activePress durablemining request");stage=8;return;}
  if(stage==1){NativeMachinePlacementChecks.run(world,actor,owner);malformed();need(owner.setMode(1),"mode entersDigitize with emptyinput/output");var master=NativeChipTypes.variant("catalog");
   owner.configureRedstone(0,ChannelList.EMPTY);
   owner.setItem(0,input.copy());owner.setItem(3,master.copy());
   need(owner.runtime.energy.receiveEnergy(20,true)==0&&owner.runtime.energy.receiveEnergy(20,false)==0&&!owner.processing(),"Master Catalog cannot start Digitize");
   need(ItemStack.matches(owner.getItem(0),input)&&ItemStack.matches(owner.getItem(3),master),"Master Catalog and sample retained");
   boolean refused=false;try{NativeBlockRecipeData.write(master,input,world.registryAccess());}catch(IllegalArgumentException expected){refused=true;}
   need(refused&&ItemStack.matches(master,NativeChipTypes.variant("catalog")),"direct write protects Master Catalog");
   oversizedStart(owner);stage=9;return;}
  if(stage==9){oversizedProbes(owner);oversizedTicks++;if(oversizedTicks==4){var actual=owner.getItem(3);var replacement=actual.get(DataComponents.CUSTOM_DATA).copyTag();replacement.putInt("OversizeReplacement",1);actual.set(DataComponents.CUSTOM_DATA,CustomData.of(replacement));oversized=NativeCredentialItems.ownedCopy(actual);oversizedSerializations=NativeSynthesisRuntime.admissionSerializations;owner.setChanged();need(!owner.processing(),"legal oversized CUSTOM_DATA replacement remains idle until rechecked");}if(oversizedTicks<8)return;need(NativeSynthesisRuntime.admissionSerializations-oversizedTotalSerializations==2,"two oversized values each serialize at most once");System.out.println("[vandorlabs][digitize] oversized admission PASS ticks="+oversizedTicks+" simulated+realProbes="+(oversizedTicks*256)+" serializations="+(NativeSynthesisRuntime.admissionSerializations-oversizedTotalSerializations));owner.setItem(0,ItemStack.EMPTY);validReplacementSerializations=NativeSynthesisRuntime.admissionSerializations;owner.setItem(3,chip.copy());owner.setItem(0,input.copy());charge();owner.configureRedstone(0,ChannelList.EMPTY);stage=10;return;}
  if(stage==10){need(owner.processing(),"valid chip replacement invalidates oversized admission cache and starts real work");need(NativeSynthesisRuntime.admissionSerializations-validReplacementSerializations==1,"valid replacement serialized once and warm active work reuses admission");need(ItemStack.matches(owner.getItem(0),input)&&ItemStack.matches(owner.getItem(3),chip),"input/chip remain original during work");if(owner.buildProgress()<.3)return;need(owner.processing()&&!owner.setMode(0),"active mode cannot switch");owner.configureRedstone(1,ChannelList.EMPTY);var tag=owner.saveWithFullMetadata(world.registryAccess());need(tag.getCompound("Synthesis").getByteArray("DigitizeChipHash").length==32,"bounded private identity");need(!owner.getUpdateTag(world.registryAccess()).toString().contains("DigitizeChipHash")&&!owner.getUpdateTag(world.registryAccess()).toString().contains("PrivateDigitizeProbe"),"public preview excludes private job/chip data");var detached=new NativeBuilderEntity(P,owner.getBlockState());detached.loadWithComponents(tag,world.registryAccess());need(!detached.inert()&&NativeBuilderData.sameSnapshots(tag,detached.saveWithFullMetadata(world.registryAccess())),"detached partialjob exact roundtrip");restoredIdentity(tag);world.getServer().saveEverything(false,true,true);finish("save");return;}
  if(stage==2){need(owner.buildProgress()==savedProgress,"paused cold progress retained beforeenable");owner.configureRedstone(0,ChannelList.EMPTY);stage=20;return;}
  if(stage==20){if(owner.processing())return;need(owner.getItem(0).isEmpty()&&owner.getItem(1).isEmpty()&&owner.batteryEnergy()==2000,"Digitize completesinputonly/8000RF/fourbank");catalog=owner.getItem(3).copy();need(ItemStack.matches(NativeBlockRecipeData.read(catalog,world.registryAccess()),input)&&NativeCredentialItems.company(catalog)==4,"exact topSlab template andcompany");need(catalog.getHoverName().getString().contains("Calibrated top slab"),"chiplabelscannedblock");need(owner.setMode(0),"switchbackProduction");owner.selectDesign(5);need(owner.selectedDesign()==5,"appended dynamic recipe selected");charge();owner.setItem(0,new ItemStack(NativeBuilderFormation.matter()));stage=21;return;}
  if(stage==21){if(!owner.processing())return;var tag=owner.saveWithFullMetadata(world.registryAccess());var detached=new NativeBuilderEntity(P,owner.getBlockState());detached.loadWithComponents(tag,world.registryAccess());need(!detached.inert()&&NativeBuilderData.sameSnapshots(tag,detached.saveWithFullMetadata(world.registryAccess())),"dynamicproduction snapshot roundtrip beforechipchange");var other=NativeCredentialItems.dataChip(2);NativeBlockRecipeData.write(other,new ItemStack(Items.STONE),world.registryAccess());owner.setItem(3,other);stage=22;return;}
  if(stage==22){if(owner.processing())return;need(ItemStack.matches(owner.getItem(1),input)&&owner.getItem(0).isEmpty()&&owner.batteryEnergy()==2000,"productionusesimmutable initialtemplate/oneMatter/8000RF");owner.removeItem(1,1);startRampRecipe(owner);return;}
  if(stage==23){if(!owner.processing()||owner.buildProgress()<.5F)return;verifyRampSnapshot(owner);stage=24;return;}
  if(stage==24){if(owner.processing())return;verifyRampResult(owner);owner.removeItem(1,1);need(owner.setMode(1),"canceltest entersmode");owner.setItem(3,chip.copy());owner.setItem(0,new ItemStack(Items.STONE));charge();stage=30;return;}
  if(stage==30){if(!owner.processing()||owner.buildProgress()<.1)return;var removed=owner.removeItem(0,1);need(removed.is(Items.STONE)&&removed.getCount()==1,"usercanrecoveroriginaltocancel");var immediate=owner.saveWithoutMetadata(world.registryAccess());need(!owner.processing()&&!immediate.getCompound("Synthesis").getBoolean("Active")&&immediate.getCompound("Synthesis").getInt("Work")==0&&!immediate.getCompound("Synthesis").contains("DigitizeBlock")&&!immediate.getCompound("Synthesis").contains("DigitizeChipHash"),"legitimate input removal cancels immediately before any tick/save");var restored=new NativeBuilderEntity(P,owner.getBlockState());restored.loadWithComponents(immediate,world.registryAccess());need(!restored.inert()&&!restored.processing(),"immediately saved legitimate cancellation reloads healthy");stage=31;return;}
  if(stage==31){need(!owner.processing()&&owner.getItem(0).isEmpty()&&ItemStack.matches(owner.getItem(3),chip),"changedinput cancelswithoutrewritingchip");owner.configureRedstone(1,ChannelList.EMPTY);owner.setItem(0,new ItemStack(Items.STONE));owner.configureRedstone(0,ChannelList.EMPTY);stage=33;return;}
  if(stage==33){if(!owner.processing()||owner.buildProgress()<.1)return;var current=owner.getItem(3);current.get(DataComponents.CUSTOM_DATA).getUnsafe().putInt("DirectMutableProbe",1);owner.setChanged();var immediate=owner.saveWithoutMetadata(world.registryAccess());need(!owner.processing()&&!immediate.getCompound("Synthesis").getBoolean("Active")&&!immediate.getCompound("Synthesis").contains("DigitizeChipHash")&&owner.getItem(0).is(Items.STONE)&&owner.getItem(0).getCount()==1,"direct mutable chip plus setChanged cancels synchronously without consuming input");var restored=new NativeBuilderEntity(P,owner.getBlockState());restored.loadWithComponents(immediate,world.registryAccess());need(!restored.inert()&&!restored.processing(),"immediately saved direct-mutation cancellation reloads healthy");owner.configureRedstone(1,ChannelList.EMPTY);owner.setItem(3,chip.copy());owner.configureRedstone(0,ChannelList.EMPTY);stage=32;return;}
  if(stage==32){if(!owner.processing())return;owner.configureRedstone(1,ChannelList.EMPTY);need(!actor.gameMode.destroyBlock(P),"realSurvival activeDigitize mining defersremoval");need(owner.transactionBlocked(),"actual durable mining request queued");stage=5;}
 }catch(Throwable bad){fail(bad);}}
 private static void startRampRecipe(NativeBuilderEntity owner){
  int ramp=NativeBuilderProducts.RAMP;
  owner.selectDesign(ramp);
  need(owner.selectedDesign()==NativeSynthesisRuntime.DYNAMIC&&(owner.choices()&(1<<ramp))==0,
        "digitized single-block catalog does not grant the fixed Ramp blueprint");
  owner.setItem(3,NativeChipTypes.variant("catalog"));
  need((owner.choices()&(1<<ramp))!=0,"Master Catalog advertises the fixed Ramp blueprint");
  owner.selectDesign(ramp);
  need(owner.selectedDesign()==ramp,"Tower accepts unlocked appended Ramp recipe");
  var edit=new NativeBuilderEdit(3,P,0,ramp,ChannelList.EMPTY);
  var bytes=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),world.registryAccess());
  try{
   NativeBuilderPayload.CODEC.encode(bytes,new NativeBuilderPayload(edit));
   need(bytes.readableBytes()==15&&NativeBuilderPayload.CODEC.decode(bytes).edit().equals(edit),
         "Ramp selection preserves the 15-byte builder packet");
  }finally{bytes.release();}
  charge();
  owner.setItem(0,new ItemStack(NativeBuilderFormation.matter()));
  stage=23;
 }
 private static void verifyRampSnapshot(NativeBuilderEntity owner){
  var saved=owner.saveWithoutMetadata(world.registryAccess());
  need(!saved.getCompound("Synthesis").contains("ProductionTemplate")&&!saved.getCompound("Synthesis").contains("WorkCost"),
        "fixed Ramp job stores its index and uses the default 8000 RF");
  var loaded=new NativeBuilderEntity(P,owner.getBlockState());
  loaded.loadWithComponents(saved,world.registryAccess());
  need(!loaded.inert()&&loaded.processing()&&loaded.buildDesign()==NativeBuilderProducts.RAMP
        &&NativeBuilderData.sameSnapshots(saved,loaded.saveWithoutMetadata(world.registryAccess())),
        "fixed Ramp job roundtrips independently of Digitize");
  owner.setItem(3,ItemStack.EMPTY);
 }
 private static void verifyRampResult(NativeBuilderEntity owner){
  var expected=new ItemStack(com.vandorlabs.neoforge.ramp.NativeRampBindings.ITEM);
  need(ItemStack.matches(owner.getItem(1),expected)&&owner.getItem(0).isEmpty()&&owner.batteryEnergy()==2000,
        "fixed Ramp completes from escrow through exactly one Matter Block and 8000 RF without its chip");
  var viewer=new NativeBuilderEntity(P,owner.getBlockState());
  viewer.handleUpdateTag(owner.getUpdateTag(world.registryAccess()),world.registryAccess());
  need(!viewer.inert()&&ItemStack.matches(viewer.getItem(1),expected),"client gets the fixed Ramp output");
  System.out.println("[vandorlabs][digitize] Tower Ramp PASS catalog/15ByteWire/8000RF/fixedJobSnapshot/preview");
 }
 private static ItemStack pressIngot(){
  return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
          net.minecraft.resources.ResourceLocation.parse("vandorlabs:programmable_matter_ingot")));
 }
 private static void startPressRecipes(NativeBuilderEntity owner){
  owner.configureRedstone(1,ChannelList.EMPTY);
  need(owner.powerPort().equals(owner.cell(3,0,2))&&world.getCapability(
          net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,owner.cell(2,0,2),Direction.DOWN)!=null,
        "Press has a right corner port and keeps the previous native feed position");
  need(owner.selectedDesign()==1&&owner.pressChoices()==6,"Press defaults to Data Chip and grants the two credential recipes without a chip");
  owner.selectDesign(0);
  need(owner.selectedDesign()==1,"legacy Navigation Data Module selection is rejected without the blueprint");
  var partial=NativeChipTypes.variant("catalog");
  var data=partial.get(DataComponents.CUSTOM_DATA).copyTag();
  var designs=new ListTag();designs.add(StringTag.valueOf("battery_module"));
  data.getCompound("Catalog").getCompound("Designs").put("assembly_press",designs);
  partial.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
  owner.setItem(3,partial);
  need(owner.pressChoices()==14,"catalog grants only the stored Press module blueprint");
  owner.selectDesign(4);
  need(owner.selectedDesign()==1,"catalog hardware does not unlock an absent recipe");
  owner.setItem(3,ItemStack.EMPTY);
  pressTrial=1;pressEnergy=0;owner.setItem(0,pressIngot());owner.configureRedstone(0,ChannelList.EMPTY);stage=60;
 }
 private static void runPressRecipes(NativeBuilderEntity owner){
  if(owner.getItem(1).isEmpty()){
   var port=world.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
           owner.powerPort(),owner.facing().getOpposite());
   need(port!=null,"Press true rear corner has an external FE capability");
   int received=port.receiveEnergy(1024,false);
   need(received==40,"Press production limited to 40 RF per tick");
   pressEnergy+=received;
   if(pressEnergy==4000){
    var saved=owner.saveWithoutMetadata(world.registryAccess());
    var restored=new NativeBuilderEntity(P,owner.getBlockState());
    restored.loadWithComponents(saved,world.registryAccess());
    need(!restored.inert()&&restored.processing()&&restored.buildDesign()==pressTrial
            &&restored.buildProgress()==.5F&&NativeBuilderData.sameSnapshots(saved,restored.saveWithoutMetadata(world.registryAccess())),
            "Press partial job roundtrip retains product, cost and input ownership");
    if(pressTrial==0)owner.setItem(3,ItemStack.EMPTY);
   }
   return;
  }
  var expected=NativeBuilderProducts.partResult("assembly_press",pressTrial);
  need(!expected.isEmpty()&&ItemStack.matches(owner.getItem(1),expected)&&owner.getItem(0).isEmpty()
          &&pressEnergy==8000&&!owner.processing(),"Press exact product and full job accounting "+pressTrial);
  var saved=owner.saveWithoutMetadata(world.registryAccess());
  var restored=new NativeBuilderEntity(P,owner.getBlockState());
  restored.loadWithComponents(saved,world.registryAccess());
  need(!restored.inert()&&ItemStack.matches(restored.getItem(1),expected),"Press persisted output "+pressTrial);
  var viewer=new NativeBuilderEntity(P,owner.getBlockState());
  viewer.handleUpdateTag(owner.getUpdateTag(world.registryAccess()),world.registryAccess());
  need(!viewer.inert()&&ItemStack.matches(viewer.getItem(1),expected),"Press public output "+pressTrial);
  owner.removeItem(1,1);
  if(pressTrial==0){
   owner.setItem(3,NativeChipTypes.variant("catalog"));
   owner.setItem(0,pressIngot());
   for(int bay=0;bay<4;bay++)owner.setItem(NativeBuilderEntity.batterySlot(bay),new ItemStack(NativeRackBindings.BATTERY));
   System.out.println("[vandorlabs][digitize] Press catalog PASS fiveProducts/8000RF/40RFPerTick/partialReload/legacyIndex0/preview");
   stage=7;
   return;
  }
  if(pressTrial==2)owner.setItem(3,NativeChipTypes.variant("catalog"));
  pressTrial=(pressTrial+1)%NativeBuilderProducts.PRESS.size();
  need(owner.pressChoices()==(pressTrial==2?6:31),"Press menu recipe availability tracks chip contents");
  owner.selectDesign(pressTrial);
  need(owner.selectedDesign()==pressTrial,"Press accepts an available recipe");
  owner.setItem(0,pressIngot());
  pressEnergy=0;
 }
 private static void setupPress(){world.setBlock(P,NativeBuilderBindings.CORES.get("assembly_press").defaultBlockState(),3);var d=root().design();var layout=new com.vandorlabs.machines.CoreLayout(d.width(),d.height(),d.depth(),Direction.NORTH.get3DDataValue(),0,0);for(int x=0;x<d.width();x++)for(int y=0;y<d.height();y++)for(int z=0;z<d.depth();z++){var at=P.offset(layout.x(x,z),y,layout.z(x,z));if(!at.equals(P))world.setBlock(at,layout.frame(x,y,z)?NativeBuilderFormation.matter().defaultBlockState():Blocks.AIR.defaultBlockState(),3);}need(NativeBuilderTransactions.request(root(),actor,true),"Press adjacent actualasyncformation");stage=6;}
 private static void finish(String phase){System.out.println("[vandorlabs][digitize] "+phase+" PASS checks="+checks+" asyncFormation/CompletionInput/OriginalChip/FourBanks/8000RF/ColdWork/ExactTemplate/DynamicSnapshot/Cancel/Mining/15ByteWire");var server=world.getServer();world=null;server.halt(false);}
 private static void fail(Throwable bad){bad.printStackTrace();System.out.println("[vandorlabs][digitize] FAIL "+bad);var server=world==null?net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer():world.getServer();world=null;if(server!=null)server.halt(false);}
}
