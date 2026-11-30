package com.vandorlabs.neoforge.waypoint;

import com.vandorlabs.neoforge.NativeConfigurationAccess;
import com.vandorlabs.neoforge.rack.NativeRackBindings;
import com.vandorlabs.redstone.ChannelList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = "vandorlabs", bus = EventBusSubscriber.Bus.MOD)
public final class NativeWaypointBindings {
    public static BlockEntityType<NativeWaypointEntity> ENTITY;
    public static MenuType<NativeWaypointMenu> MENU;
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("vandorlabs", "waypoint");

    private NativeWaypointBindings() {}

    @SubscribeEvent public static void register(RegisterEvent event) {
        if (!NativeRackBindings.enabled()) return;
        event.register(Registries.BLOCK_ENTITY_TYPE, helper -> {
            ENTITY = BlockEntityType.Builder.of(NativeWaypointEntity::new, NativeRackBindings.WAYPOINT).build(null);
            helper.register(ID, ENTITY);
        });
        event.register(Registries.MENU, helper -> {
            MENU = IMenuTypeExtension.create(NativeWaypointMenu::new);
            helper.register(ID, MENU);
        });
    }

    public static boolean open(Player player, Level level, BlockPos pos) {
        if (!NativeConfigurationAccess.canEditDialog(player, level, pos)
                || !(level.getBlockEntity(pos) instanceof NativeWaypointEntity tile)) return false;
        if (player instanceof ServerPlayer actor) {
            actor.openMenu(new SimpleMenuProvider((window, inventory, ignored) -> new NativeWaypointMenu(window, tile),
                    tile.getBlockState().getBlock().getName()), buffer -> {
                buffer.writeBlockPos(pos);
                write(buffer, tile.settings());
            });
        }
        return true;
    }

    static NativeWaypointSettings read(RegistryFriendlyByteBuf buffer) {
        int flags = buffer.readUnsignedByte();
        int delay = buffer.readVarInt();
        var channels = ChannelList.parse(buffer.readUtf(ChannelList.MAX_TEXT_LENGTH));
        if (flags > 3 || channels == null) throw new IllegalArgumentException("Invalid waypoint settings payload");
        return new NativeWaypointSettings((flags & 1) != 0, (flags & 2) != 0, delay, channels,
                buffer.readUnsignedByte(), buffer.readUnsignedByte(), buffer.readUnsignedByte());
    }

    private static void write(RegistryFriendlyByteBuf buffer, NativeWaypointSettings value) {
        buffer.writeByte((value.automatic() ? 1 : 0) | (value.direct() ? 2 : 0));
        buffer.writeVarInt(value.delay());
        buffer.writeUtf(value.channels().toString(), ChannelList.MAX_TEXT_LENGTH);
        buffer.writeByte(value.stop());
        buffer.writeByte(value.depart());
        buffer.writeByte(value.height());
    }

    public record Edit(int window, NativeWaypointSettings settings) implements CustomPacketPayload {
        static final Type<Edit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("vandorlabs", "waypoint_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = new StreamCodec<>() {
            @Override public Edit decode(RegistryFriendlyByteBuf buffer) {
                int window = buffer.readVarInt();
                if (window < 0) throw new IllegalArgumentException("Invalid Waypoint menu");
                var value = NativeWaypointBindings.read(buffer);
                if (buffer.isReadable()) throw new IllegalArgumentException("Extra Waypoint payload data");
                return new Edit(window, value);
            }
            @Override public void encode(RegistryFriendlyByteBuf buffer, Edit value) {
                buffer.writeVarInt(value.window);
                write(buffer, value.settings);
            }
        };
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    @SubscribeEvent public static void packets(RegisterPayloadHandlersEvent event) {
        if (!NativeRackBindings.enabled()) return;
        event.registrar("1").playToServer(Edit.TYPE, Edit.CODEC, (edit, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof NativeWaypointMenu menu
                    && menu.containerId == edit.window) menu.edit(player, edit.settings);
        }));
    }
}
