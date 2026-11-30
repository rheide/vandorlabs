package com.vandorlabs.neoforge.apu;

import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import com.vandorlabs.redstone.ChannelList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = "vandorlabs", bus = EventBusSubscriber.Bus.MOD)
public final class NativeApuBindings {
    private static final ResourceLocation ID = ResourceLocation.parse("vandorlabs:apu");
    public static NativeApuBlock BLOCK;
    public static BlockEntityType<NativeApuEntity> ENTITY;
    public static MenuType<NativeApuMenu> MENU;

    @SubscribeEvent public static void register(RegisterEvent event) {
        event.register(Registries.BLOCK, helper -> {
            BLOCK = new NativeApuBlock(BlockBehaviour.Properties.of().strength(3, 10).sound(SoundType.METAL).requiresCorrectToolForDrops());
            helper.register(ID, BLOCK);
        });
        event.register(Registries.ITEM, helper -> helper.register(ID, new BlockItem(BLOCK, new Item.Properties())));
        event.register(Registries.BLOCK_ENTITY_TYPE, helper -> {
            ENTITY = BlockEntityType.Builder.of(NativeApuEntity::new, BLOCK).build(null);
            helper.register(ID, ENTITY);
        });
        event.register(Registries.MENU, helper -> {
            MENU = IMenuTypeExtension.create((window, inventory, data) -> new NativeApuMenu(window, data.readBlockPos(), readSettings(data)));
            helper.register(ID, MENU);
        });
    }

    @SubscribeEvent public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ENTITY, NativeApuEntity::fluid);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ENTITY, NativeApuEntity::energy);
    }

    @SubscribeEvent public static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().location().equals(ResourceLocation.parse("vandorlabs:vandorlabs"))) event.accept(BLOCK);
    }

    static boolean canUse(Player player, NativeApuEntity owner) {
        return owner.installed() && NativeConfigurationAccess.canEditDialog(player, owner);
    }

    static boolean open(Player player, Level level, BlockPos at, Direction face) {
        if (!(level.getBlockEntity(at) instanceof NativeApuEntity owner) || owner.inert()
                || !NativeConfigurationAccess.canEditDialog(player, level, at, face)) return false;
        if (player instanceof ServerPlayer server) {
            if (!owner.installed()) return false;
            server.openMenu(new SimpleMenuProvider((window, inventory, actor) ->
                    new NativeApuMenu(window, owner), owner.getBlockState().getBlock().getName()), data -> {
                data.writeBlockPos(at);
                writeSettings(data, owner.settings());
            });
        }
        return true;
    }

    public static void openCarried(ServerPlayer actor, NativeGroundVehicle craft, BlockPos local, NativeApuState.Settings settings) {
        if (!craft.canUseApu(actor, local)) return;
        actor.openMenu(new SimpleMenuProvider((window, inventory, player) ->
                new NativeApuMenu(window, local, settings, craft), BLOCK.getName()), data -> {
            data.writeBlockPos(local);
            writeSettings(data, settings);
        });
    }

    private static NativeApuState.Settings readSettings(FriendlyByteBuf data) {
        return new NativeApuState.Settings(data.readUnsignedByte(),
                ChannelList.of(data.readVarIntArray(ChannelList.MAX_CHANNELS)),
                ChannelList.of(data.readVarIntArray(ChannelList.MAX_CHANNELS)),
                ChannelList.of(data.readVarIntArray(ChannelList.MAX_CHANNELS)));
    }

    private static void writeSettings(FriendlyByteBuf data, NativeApuState.Settings settings) {
        data.writeByte(settings.mode());
        data.writeVarIntArray(settings.activation().toArray());
        data.writeVarIntArray(settings.power().toArray());
        data.writeVarIntArray(settings.fuel().toArray());
    }

    public record Edit(int window, BlockPos pos, NativeApuState.Settings settings) implements CustomPacketPayload {
        private static final Type<Edit> TYPE = new Type<>(ResourceLocation.parse("vandorlabs:apu_edit"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = new StreamCodec<>() {
            @Override public Edit decode(RegistryFriendlyByteBuf data) {
                var result = new Edit(data.readVarInt(), data.readBlockPos(), readSettings(data));
                if (data.isReadable()) throw new IllegalArgumentException("APU edit length");
                return result;
            }

            @Override public void encode(RegistryFriendlyByteBuf data, Edit edit) {
                data.writeVarInt(edit.window);
                data.writeBlockPos(edit.pos);
                writeSettings(data, edit.settings);
            }
        };

        @Override public Type<Edit> type() { return TYPE; }
    }

    @SubscribeEvent public static void payload(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Edit.TYPE, Edit.CODEC, (edit, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer actor && actor.containerMenu instanceof NativeApuMenu menu
                    && menu.containerId == edit.window && menu.pos.equals(edit.pos)) menu.configure(actor, edit.settings);
        }));
    }

    private NativeApuBindings() {}
}
