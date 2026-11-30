package com.vandorlabs.neoforge.copier;

import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import com.vandorlabs.neoforge.credentials.NativeCredentialReaderEntity;
import com.vandorlabs.neoforge.credentials.NativeReaderRegistrations;
import com.vandorlabs.neoforge.screen.NativeChipJournal;
import com.vandorlabs.neoforge.screen.NativeScreenEntity;
import com.vandorlabs.neoforge.screen.NativeScreenRegistrations;
import com.vandorlabs.neoforge.seating.NativeSeatBindings;
import com.vandorlabs.neoforge.seating.NativeSeatBlock;
import com.vandorlabs.neoforge.seating.NativeSeatKind;
import com.vandorlabs.neoforge.surface.NativeSurfaceBindings;
import com.vandorlabs.neoforge.transfer.NativeTransferHolds;
import com.vandorlabs.neoforge.vehicle.NativeVehicleBindings;
import com.vandorlabs.neoforge.vehicle.NativeVehicleControllerEntity;
import com.vandorlabs.screen.ScreenFamily;
import com.vandorlabs.redstone.ChannelList;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "vandorlabs")
public final class NativeVehicleBlueprintFixture {
    static final BlockPos COPY = new BlockPos(8, 96, 8);
    static final BlockPos SOURCE = COPY.north(3).above();
    static final BlockPos SOURCE_MOUNT = SOURCE.west(), COPY_MOUNT = COPY.above();
    static final BlockPos OUTPUT = COPY.west(3).above(2), SUPPLY = COPY.south();
    static final String NAME = "Survey Taxi";
    static final BlockPos CONSOLE = new BlockPos(1, 0, 1), SCREEN = new BlockPos(2, 1, 0);
    static final int CELLS = 12;
    private static ServerPlayer actor;
    private static ItemStack journal, wrongJournal, written;
    private static boolean provisioned, complete, reloadChecked;

    static boolean enabled() { return Boolean.getBoolean("vandorlabs.vehicleBlueprintChecks"); }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        actor = player;
        var world = player.serverLevel();
        for (var pos : BlockPos.betweenClosed(COPY.offset(-5, -1, -5), COPY.offset(4, 4, 4)))
            world.setBlockAndUpdate(pos, pos.getY() == COPY.getY() - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.teleportTo(COPY.getX() + .5, COPY.getY(), COPY.getZ() - 1.4);
        player.setYRot(0);
        world.setBlockAndUpdate(COPY, NativeCopyBindings.BLOCK.defaultBlockState());
        for (int x = 1; x <= 3; x++) for (int z = 0; z < 2; z++)
            world.setBlockAndUpdate(COPY.west(x).south(z), NativeSurfaceBindings.BLOCK.defaultBlockState());
        world.setBlockAndUpdate(SUPPLY, Blocks.CHEST.defaultBlockState());

        var top = Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++)
            world.setBlockAndUpdate(SOURCE.offset(x, -1, z), top);
        place(player, SOURCE.below(), Direction.UP, new ItemStack(NativeVehicleBindings.CONTROLLER));
        place(player, SOURCE.east().below(), Direction.UP, new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT)));
        place(player, SOURCE, Direction.WEST, new ItemStack(NativeReaderRegistrations.DATA_CHIP_SLOT_ITEM.get()));
        place(player, COPY, Direction.UP, new ItemStack(NativeReaderRegistrations.DATA_CHIP_SLOT_ITEM.get()));
        world.setBlockAndUpdate(SOURCE.offset(SCREEN).below(), Blocks.STONE.defaultBlockState());
        var screen = NativeScreenRegistrations.BLOCKS.get(ScreenFamily.SCREEN).get();
        world.setBlockAndUpdate(SOURCE.offset(SCREEN), screen.state(new ScreenFamily.State(Direction.NORTH.get3DDataValue(), false, false, false)));
        var console = NativeScreenRegistrations.BLOCKS.get(ScreenFamily.CONSOLE).get();
        world.setBlockAndUpdate(SOURCE.offset(CONSOLE), console.defaultBlockState());
        prepareJournals();
        var sourceConsole = (NativeScreenEntity)world.getBlockEntity(SOURCE.offset(CONSOLE));
        var saved = sourceConsole.saveWithFullMetadata(world.registryAccess());
        var reader = new CompoundTag();
        reader.put("InsertedToken", NativeCredentialItems.writeStack(journal, world.registryAccess()));
        saved.put("ScreenChipReader", reader);
        saved.putInt("PrimarySurfaceTexture", -4);
        NativeCopyScreenChecks.configureRows(saved);
        sourceConsole.loadWithComponents(saved, world.registryAccess());
        sourceConsole.setChanged();
        var supply = (ChestBlockEntity)world.getBlockEntity(SUPPLY);
        supply.setItem(0, new ItemStack(Blocks.STONE_SLAB, 7));
        supply.setItem(1, new ItemStack(NativeVehicleBindings.CONTROLLER, 2));
        supply.setItem(2, new ItemStack(NativeSeatBindings.ITEMS.get(NativeSeatKind.PILOT), 1));
        supply.setItem(3, new ItemStack(console, 2));
        supply.setItem(4, new ItemStack(screen, 1));
        supply.setItem(5, new ItemStack(Blocks.STONE, 2));
        supply.setItem(6, wrongJournal.copy());
        var blank = NativeCredentialItems.dataChip(0);
        NativeChipJournal.writeBlankVehicle(blank);
        player.getInventory().selected = 0;
        player.setItemInHand(InteractionHand.MAIN_HAND, blank);
        player.inventoryMenu.broadcastChanges();
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (!enabled() || actor == null || complete) return;
        var world = actor.serverLevel();
        var copy = (NativeCopyControllerEntity)world.getBlockEntity(COPY);
        var supply = (ChestBlockEntity)world.getBlockEntity(SUPPLY);
        var installed = mount(world, COPY_MOUNT).getItem(0);
        if (written == null && NAME.equals(NativeChipJournal.vehicleName(installed))) {
            written = installed.copy();
            var design = NativeBlueprintDesign.read(written, world.registryAccess());
            require(design.cells.size() == CELLS && design.cells.stream().anyMatch(cell -> cell.state.getBlock()
                    == NativeScreenRegistrations.BLOCKS.get(ScreenFamily.CONSOLE).get()), "the written chip contains the complete source and Console");
        }
        if (!provisioned && copy.error().startsWith("Missing material:")) {
            require(written != null && copy.settings().chip && world.isEmptyBlock(OUTPUT)
                    && supply.getItem(0).getCount() == 7 && supply.getItem(2).getCount() == 1
                    && ItemStack.matches(supply.getItem(6), wrongJournal), "a wrong journal refuses the complete copy without spending materials");
            supply.setItem(7, journal.copy());
            supply.setChanged();
            provisioned = true;
            actor.sendSystemMessage(Component.literal("Exact journal supplied"));
        }
        if (!provisioned || !copy.status().equals("Copy complete") || copy.busy()) return;
        verifyConstruction(world, actor.getUUID(), written);
        complete = true;
        System.out.println("[vandorlabs][vehicle-blueprint-player] server PASS written hull, authenticated Controller, one Pilot Seat, exact Console journal and supplies");
    }

    private static void verifyConstruction(ServerLevel world, UUID actor, ItemStack authored) {
        require(!NativeTransferHolds.reserved(world, OUTPUT), "completed Copy released the durable output reservation");
        require(world.getBlockEntity(OUTPUT) instanceof NativeVehicleControllerEntity owner && owner.ownerId().equals(actor)
                && owner.saveWithFullMetadata(world.registryAccess()).getString("VehicleName").equals(NAME),
                "new Controller is owned by the constructing actor and retains the written name");
        require(world.getBlockState(OUTPUT.east()).is(NativeSeatBindings.BLOCKS.get(NativeSeatKind.PILOT))
                && world.getBlockState(OUTPUT.east().above()).getValue(NativeSeatBlock.UPPER),
                "both authored Pilot Seat cells were published from one seat item");
        var original = (NativeScreenEntity)world.getBlockEntity(SOURCE.offset(CONSOLE));
        var reproduced = (NativeScreenEntity)world.getBlockEntity(OUTPUT.offset(CONSOLE));
        require(ItemStack.matches(original.storedChip(), journal) && ItemStack.matches(reproduced.storedChip(), journal)
                && world.getBlockEntity(OUTPUT.offset(SCREEN)) instanceof NativeScreenEntity,
                "written hull rebuilds its Console journal and its Screen");
        var row = reproduced.controls(1).rows().getFirst();
        require(reproduced.controls(1).enabled() && row.channels().equals(ChannelList.of(8758))
                && row.latchedLevel(8758) == 10 && reproduced.transmission().channels().equals(ChannelList.of(8757)),
                "authored Console rows use the same exact channel increment as stationary copies");
        var supply = (ChestBlockEntity)world.getBlockEntity(SUPPLY);
        require(supply.getItem(0).getCount() == 1 && supply.getItem(1).getCount() == 1
                && supply.getItem(2).isEmpty() && supply.getItem(3).getCount() == 1 && supply.getItem(4).isEmpty()
                && supply.getItem(5).getCount() == 1 && ItemStack.matches(supply.getItem(6), wrongJournal) && supply.getItem(7).isEmpty()
                && ItemStack.matches(mount(world, COPY_MOUNT).getItem(0), authored),
                "journal removed exactly the needed materials and left the written source chip");
    }

    @SubscribeEvent public static void reload(ServerTickEvent.Post event) {
        if (!Boolean.getBoolean("vandorlabs.vehicleBlueprintReload") || reloadChecked) return;
        reloadChecked = true;
        var world = event.getServer().overworld();
        world.getChunkAt(COPY);
        prepareJournals();
        var design = mount(world, COPY_MOUNT).getItem(0);
        require(NAME.equals(NativeChipJournal.vehicleName(design)) && NativeBlueprintDesign.read(design, world.registryAccess()).cells.size() == CELLS,
                "cold restart retained the authored physical Vehicle Chip");
        var source = (NativeVehicleControllerEntity)world.getBlockEntity(SOURCE);
        verifyConstruction(world, source.ownerId(), design);
        require(!NativeTransferHolds.active(world), "retired construction journal stays absent after restart");
        System.out.println("[vandorlabs][vehicle-blueprint-player] cold PASS Controller authority, physical Console journal, rows and exact costs");
        event.getServer().halt(false);
    }

    private static void prepareJournals() {
        journal = NativeCredentialItems.dataChip(2);
        NativeChipJournal.write(journal, true, "Survey log", new String[]{"The first run was a success"});
        wrongJournal = NativeCredentialItems.dataChip(2);
        NativeChipJournal.write(wrongJournal, true, "Decoy", new String[]{"Wrong body"});
    }

    static NativeCredentialReaderEntity mount(net.minecraft.world.level.Level world, BlockPos pos) {
        return world.getBlockEntity(pos) instanceof NativeCredentialReaderEntity reader ? reader : null;
    }

    private static void place(ServerPlayer actor, BlockPos on, Direction face, ItemStack item) {
        actor.setItemInHand(InteractionHand.MAIN_HAND, item);
        Vec3 position = on.getCenter().add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5));
        var hit = new BlockHitResult(position, face, on, false);
        require(item.useOn(new UseOnContext(actor, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "normal item placement " + BuiltInRegistries.ITEM.getKey(item.getItem()) + " at " + on.relative(face));
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private NativeVehicleBlueprintFixture() {}
}
