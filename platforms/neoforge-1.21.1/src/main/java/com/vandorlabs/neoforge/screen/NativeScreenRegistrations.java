package com.vandorlabs.neoforge.screen;

import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.screen.ScreenFamily;
import java.util.*;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredHolder;

/** The original seven roles share the existing programmable_viewscreen entity identity. */
public final class NativeScreenRegistrations {
 public static final Map<ScreenFamily,DeferredHolder<Block,NativeScreenBlock>> BLOCKS;
 public static final Map<ScreenFamily,DeferredHolder<Item,NativeScreenItem>> ITEMS;
 public static final DeferredHolder<MenuType<?>,MenuType<NativeScreenMenu>> MENU=VandorLabsBootstrap.MENUS.register("programmable_viewscreen",()->net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create((id,inventory,buffer)->{
  var position=buffer.readBlockPos();
  int slot=buffer.isReadable()?buffer.readUnsignedByte():0;
  int throttle=buffer.isReadable()?buffer.readByte():-1;
  if(buffer.isReadable())throw new IllegalArgumentException("Trailing Screen menu data");
  return new NativeScreenMenu(NativeScreenRegistrations.MENU.get(),id,inventory,position,slot,throttle);
 }));
 public static final DeferredHolder<Block, NativeYokeScreenBlock> YOKE=VandorLabsBootstrap.BLOCKS.register("yoke_screen",
     ()->new NativeYokeScreenBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(5,6)
         .sound(SoundType.METAL).requiresCorrectToolForDrops()));
 public static final DeferredHolder<Item, NativeScreenItem> YOKE_ITEM=VandorLabsBootstrap.ITEMS.register("yoke_screen",
     ()->new NativeScreenItem(YOKE.get(),new Item.Properties()));
 public static final DeferredHolder<Block, NativeDisplayArmBlock> DISPLAY_ARM=VandorLabsBootstrap.BLOCKS.register("programmable_display_arm",
     ()->new NativeDisplayArmBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(5,6)
         .sound(SoundType.METAL).requiresCorrectToolForDrops().isRedstoneConductor((state,level,pos)->false)));
 public static final DeferredHolder<Item, NativeScreenItem> DISPLAY_ARM_ITEM=VandorLabsBootstrap.ITEMS.register("programmable_display_arm",
     ()->new NativeScreenItem(DISPLAY_ARM.get(),new Item.Properties()));
 public static final DeferredHolder<Item, NativeAlignifierItem> ALIGNIFIER=VandorLabsBootstrap.ITEMS.register("alignifier",
     ()->new NativeAlignifierItem(new Item.Properties()));
 static {
  var blocks=new EnumMap<ScreenFamily,DeferredHolder<Block,NativeScreenBlock>>(ScreenFamily.class);
  var items=new EnumMap<ScreenFamily,DeferredHolder<Item,NativeScreenItem>>(ScreenFamily.class);
  for(var family:ScreenFamily.values()){
   var block=VandorLabsBootstrap.BLOCKS.register(family.id,()->NativeScreenBlock.create(family,BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(5,6).sound(SoundType.METAL).requiresCorrectToolForDrops().isRedstoneConductor((state,level,pos)->family==ScreenFamily.SCREEN),()->VandorLabsBootstrap.PROGRAMMABLE_ENTITY.get(),()->MENU.get()));
   blocks.put(family,block);items.put(family,VandorLabsBootstrap.ITEMS.register(family.id,()->new NativeScreenItem(block.get(),new Item.Properties())));
  }
  BLOCKS=Collections.unmodifiableMap(blocks);ITEMS=Collections.unmodifiableMap(items);
 }
 public static Block[] blocks(){return java.util.stream.Stream.concat(BLOCKS.values().stream().map(DeferredHolder::get),java.util.stream.Stream.of(YOKE.get(),DISPLAY_ARM.get())).toArray(Block[]::new);}
 public static void register(net.neoforged.bus.api.IEventBus bus){bus.addListener(ScreenSettingsPayload::register);bus.addListener(ScreenPickPayload::register);bus.addListener(NativeDisplayArmUse::register);bus.addListener(NativeDisplayArmEdit::register);}
 private NativeScreenRegistrations(){}
}
