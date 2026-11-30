package com.vandorlabs.neoforge.transfer;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.neoforge.ModernHousingTags;
import com.vandorlabs.neoforge.glass.NativeGlassDisplay;
import com.vandorlabs.neoforge.glass.NativeGlassNavigation;
import com.vandorlabs.neoforge.glass.NativeGlassSettings;
import com.vandorlabs.neoforge.storage.NativeStorageSettings;
import com.vandorlabs.neoforge.builders.NativeBuilderCoreBlock;
import com.vandorlabs.neoforge.builders.NativeBuilderEntity;
import com.vandorlabs.neoforge.builders.NativeDriveDesign;
import com.vandorlabs.neoforge.ports.NativePortBlock;
import com.vandorlabs.neoforge.ports.NativePortData;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.persistence.HousingSettings;
import com.vandorlabs.persistence.StairState;
import com.vandorlabs.surface.TextureJoinSettings;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.*;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;

/** Strict allowlisted public appearance, shared by moving block renderers; never includes physical contents. */
public final class NativeSnapshotAppearance {
    private static final Set<String> HOUSING_KEYS=Set.of(HousingSettings.MAIN,HousingSettings.VERSION,HousingSettings.SIDE,HousingSettings.LAYOUT,HousingSettings.TILE_SIDES,HousingSettings.FACES_ENABLED,HousingSettings.FACES,TextureJoinSettings.DIRECTION_TAG,TextureJoinSettings.PARITY_TAG,StairState.TREAD,StairState.ROLL);
    private static final Set<String> SIGN_KEYS=Set.of("messages","filtered_messages","color","has_glowing_text");
    public static CompoundTag project(BlockState state,CompoundTag raw,HolderLookup.Provider registries) {
        String name=BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();var result=new CompoundTag();
        boolean housing=name.equals("vandorlabs:programmable_block")||name.equals("vandorlabs:programmable_slab")||name.equals("vandorlabs:programmable_stairs");
        if(housing||name.equals("vandorlabs:programmable_storage")){
            var selected=new CompoundTag();for(String key:HOUSING_KEYS){Tag value=raw.get(key);if(value!=null)selected.put(key,value.copy());}
            var tags=new ModernHousingTags(selected);
            if(housing){HousingSettings.read(tags,0,true,ModernFinishCatalog::storedChoice,ModernFinishCatalog::validChoice).write(new ModernHousingTags(result));TextureJoinSettings.read(tags).write(new ModernHousingTags(result));}
            else NativeStorageSettings.read(selected).write(result);
            if(name.equals("vandorlabs:programmable_stairs"))StairState.read(tags).write(new ModernHousingTags(result));
        }else if(state.getBlock() instanceof NativePortBlock && raw.contains("PortFaces")){
            var settings=NativePortData.read(raw).settings();
            var visible=settings.withTransfer(0,false,settings.onTexture);
            NativePortData.write(result,new NativePortData.Configuration(visible,0,ChannelList.EMPTY));
        }else if(state.getBlock() instanceof NativeBuilderCoreBlock core){
            if(core.design.drive()==NativeDriveDesign.LONGBURN&&state.getValue(NativeBuilderCoreBlock.FORMED))
                return NativeBuilderEntity.maxwellAppearance(core.design,state.getValue(NativeBuilderCoreBlock.FACING),raw,registries);
            if(core.design.drive()==null)
                for(String key:List.of("ConstructorCoreX","ConstructorCoreZ")){Tag value=raw.get(key);if(value instanceof IntTag)result.put(key,value.copy());}
        }else if(state.getBlock() instanceof com.vandorlabs.neoforge.navigation.observer.NativeObserverCoreBlock){
            for(String key:List.of("ObserverKey","ConstructorCoreX","ConstructorCoreZ","ObserverInverted","ObserverWidth")){Tag value=raw.get(key);if(value!=null)result.put(key,value.copy());}
        }else if(state.getBlock() instanceof com.vandorlabs.neoforge.navigation.NativeNavigationTableBlock){
            for(String key:List.of("NavigationOwner","NavigationOrigin","NavigationChipStorage","NavigationModuleStorage","NavigationFormed","NavigationExplicit","NavigationBay","NavigationWidth","NavigationDepth","NavigationFacing","NavigationModuleFacing","NavigationSequence","NavigationTexture","NavigationChannels",
                    com.vandorlabs.neoforge.navigation.NativeNavigationTableDisplay.ANIMATED,
                    com.vandorlabs.neoforge.navigation.NativeNavigationTableDisplay.SPEED,
                    com.vandorlabs.neoforge.navigation.NativeNavigationTableDisplay.REDSTONE)){Tag value=raw.get(key);if(value!=null)result.put(key,value.copy());}
            result.putBoolean("NativeNavigationVisual",true);result.putLong("NativeNavigationVisualPos",raw.contains("NativeNavigationVisualPos",Tag.TAG_LONG)?raw.getLong("NativeNavigationVisualPos"):new net.minecraft.core.BlockPos(raw.getInt("x"),raw.getInt("y"),raw.getInt("z")).asLong());
            for(String key:List.of("NavigationChip","NavigationModule"))if(raw.contains(key,Tag.TAG_COMPOUND)){var stack=net.minecraft.world.item.ItemStack.parseOptional(registries,raw.getCompound(key));if(!stack.isEmpty()){var publicStack=key.equals("NavigationModule")?com.vandorlabs.neoforge.navigation.NativeNavigationTableHooks.TABLE.moduleSummary(stack):navigationChip(stack);result.put(key,publicStack.save(registries));}}
        }else if(state.getBlock() instanceof com.vandorlabs.neoforge.appliances.NativeApplianceBlock){
            return com.vandorlabs.neoforge.appliances.NativeApplianceEntity.appearance(raw,registries);
        }else if(name.equals("vandorlabs:module_rack")){
            return com.vandorlabs.neoforge.rack.NativeRackData.appearance(raw);
        }else if(name.equals("vandorlabs:turntable_surface")){
            return com.vandorlabs.neoforge.surface.NativeSurfaceAppearance.project(raw);
        }else if(com.vandorlabs.neoforge.seating.NativeCarriedSeat.supports(state)){
            return com.vandorlabs.neoforge.seating.NativeCarriedSeat.appearance(state,raw);
        }else if(NativeGlassDisplay.isFlat(state)){
            NativeGlassSettings.read(raw).write(result);
        }else if(NativeGlassDisplay.isDiagonal(state)){
            var tags=new ModernHousingTags(raw);
            var output=new ModernHousingTags(result);
            HousingSettings.read(tags,0,true,ModernFinishCatalog::storedChoice,ModernFinishCatalog::validChoice).write(output);
            TextureJoinSettings.read(tags).write(output);
            var walls=com.vandorlabs.persistence.WallSettings.read(tags);
            com.vandorlabs.persistence.WallSettings.write(output,walls.fullWidth,walls.halfHeight,walls.fill,
                    walls.join,walls.joinPortholes,walls.portholeShape);
            com.vandorlabs.persistence.PanelGlassSettings.read(tags,
                    value->value==-1||ModernFinishCatalog.validChoice(value)?value:-1).write(output);
            com.vandorlabs.persistence.FrameSettings.read(tags,
                    com.vandorlabs.neoforge.shape.NativeWallEntity::validFrame,com.vandorlabs.neoforge.shape.NativeWallEntity::validSurface,
                    ModernFinishCatalog::validChoice).write(output);
            com.vandorlabs.neoforge.shape.PanelPlayback.read(raw).write(result);
            NativeGlassDisplay.writeChoice(result,raw.getInt(com.vandorlabs.screen.GlassVehicleDisplay.TAG));
            NativeGlassNavigation.writeChannels(result,NativeGlassNavigation.readChannels(raw,true));
        }else if(com.vandorlabs.neoforge.vehicle.NativeVehicleStatus.supports(state)){
            return com.vandorlabs.neoforge.vehicle.NativeVehicleStatus.appearance(state,raw);
        }else if(state.getBlock() instanceof SignBlock){
            for(String side:List.of("front_text","back_text")){
                CompoundTag face=raw.contains(side,Tag.TAG_COMPOUND)?raw.getCompound(side):new CompoundTag();
                SignText decoded=face.isEmpty()?new SignText():readSign(face,registries);var clean=new SignText().setColor(decoded.getColor()).setHasGlowingText(decoded.hasGlowingText());
                for(int line=0;line<4;line++)clean=clean.setMessage(line,publicText(decoded.getMessage(line,false)),publicText(decoded.getMessage(line,true)));
                Tag encoded=SignText.DIRECT_CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE),clean).getOrThrow();if(!(encoded instanceof CompoundTag compound))throw new IllegalArgumentException("Sign projection envelope");result.put(side,compound);
            }
            if(raw.contains("is_waxed")&&(!raw.contains("is_waxed",Tag.TAG_BYTE)||raw.getByte("is_waxed")<0||raw.getByte("is_waxed")>1))throw new IllegalArgumentException("Sign wax projection flag");result.putBoolean("is_waxed",raw.getBoolean("is_waxed"));
        }
        return result;
    }
    private static net.minecraft.world.item.ItemStack navigationChip(net.minecraft.world.item.ItemStack stack){var result=new net.minecraft.world.item.ItemStack(stack.getItem(),1);String type=com.vandorlabs.neoforge.credentials.NativeChipTypes.type(stack);if(Set.of("journal","vehicle","navigation","catalog").contains(type)){var data=new CompoundTag();data.putString("ChipType",type);result.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(data));}return result;}
    private static SignText readSign(CompoundTag raw,HolderLookup.Provider registries){
        var face=new CompoundTag();for(String key:SIGN_KEYS){Tag value=raw.get(key);if(value!=null)face.put(key,value.copy());}
        for(String key:List.of("messages","filtered_messages")){
            if(!face.contains(key)&&key.equals("filtered_messages"))continue;
            if(!(face.get(key) instanceof ListTag lines)||lines.size()!=4||lines.getElementType()!=Tag.TAG_STRING)throw new IllegalArgumentException("Sign projection line schema");for(int i=0;i<4;i++)jsonDepth(lines.getString(i));
        }
        return SignText.DIRECT_CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE),face).getOrThrow();
    }
    private static void jsonDepth(String text){
        if(text.length()>8192)throw new IllegalArgumentException("Sign projection text limit");boolean quoted=false,escaped=false;int depth=0;
        for(int i=0;i<text.length();i++){char c=text.charAt(i);if(quoted){if(escaped)escaped=false;else if(c=='\\')escaped=true;else if(c=='\"')quoted=false;}else if(c=='\"')quoted=true;else if(c=='{'||c=='['){if(++depth>32)throw new IllegalArgumentException("Sign projection text depth");}else if(c=='}'||c==']'){if(--depth<0)throw new IllegalArgumentException("Sign projection text structure");}}if(quoted||depth!=0)throw new IllegalArgumentException("Sign projection text structure");
    }
    private static Component publicText(Component input){
        MutableComponent[] result={null};int[] budget={0,0};input.<Void>visit((style,text)->{if(text.isEmpty())return Optional.empty();budget[0]=Math.addExact(budget[0],text.length());if(++budget[1]>256||budget[0]>8192)throw new IllegalArgumentException("Sign public text limit");var piece=Component.literal(text).setStyle(style.withClickEvent(null).withHoverEvent(null).withInsertion(null));if(result[0]==null)result[0]=piece;else result[0].append(piece);return Optional.empty();},Style.EMPTY);return result[0]==null?Component.empty():result[0];
    }
    public static boolean canonical(BlockState state,CompoundTag projection,HolderLookup.Provider registries){return project(state,projection,registries).equals(projection);}
    private NativeSnapshotAppearance(){}
}
