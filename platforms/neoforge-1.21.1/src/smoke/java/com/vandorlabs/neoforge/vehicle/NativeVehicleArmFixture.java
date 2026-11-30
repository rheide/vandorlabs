package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.gear.core.ArmResource;
import com.vandorlabs.neoforge.VandorLabsBootstrap;
import com.vandorlabs.neoforge.gear.NativeGearBindings;
import com.vandorlabs.neoforge.gear.NativeGearDefinition;
import com.vandorlabs.neoforge.gear.NativeGearEntity;
import com.vandorlabs.neoforge.gear.NativeGearItem;
import com.vandorlabs.neoforge.gear.NativeGearSettings;
import com.vandorlabs.neoforge.ports.NativePortBindings;
import com.vandorlabs.neoforge.ports.NativePortBlock;
import com.vandorlabs.neoforge.ports.NativePortData;
import com.vandorlabs.neoforge.ports.NativePortKind;
import com.vandorlabs.neoforge.redstone.NativeRedstoneChannels;
import com.vandorlabs.neoforge.redstone.NativeTransmitterItem;
import com.vandorlabs.ports.ResourcePortSettings;
import com.vandorlabs.redstone.ChannelList;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;

/** A real moving Rotating Arm and two native fixed Mounts with independently owned endpoints. */
final class NativeVehicleArmFixture {
    private static final int ENERGY = 77, WATER = 131;
    private static final ChannelList ACTIVATE = ChannelList.of(721), MOTION = ChannelList.of(722), CARGO = ChannelList.of(723);
    private final ItemStack activate = transmitter(ACTIVATE), motion = transmitter(MOTION), cargoSignal = transmitter(CARGO);
    private final ServerLevel world;
    private final BlockPos root, rf, fluid, item, cargo, cargoRest, cargoFolded;
    private int step, moving, galleryWait;
    private boolean placed, cargoCommanded, cargoRestartChecked;
    private boolean moveForParking, refusedFractionalPark;
    private int heldTicks;
    private java.util.UUID hiddenIdentity;

    NativeVehicleArmFixture(ServerLevel world, BlockPos root) {
        this.world = world;
        this.root = root;
        rf = root.north(2);
        fluid = rf.east(2);
        item = rf.west(2);
        cargo = root.offset(0, 1, 2);
        cargoRest = cargo.above(NativeVehicleTransferChecks.midstrokeArm() ? 3 : 2);
        cargoFolded = cargo.above();
        world.setBlock(cargo.below(), Blocks.IRON_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        for (int x = -2; x <= 2; x++) world.setBlock(root.north().east(x), Blocks.IRON_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        port(rf.east(), NativePortKind.POWER, Direction.UP, true, 9, ACTIVATE, nbt -> nbt.putInt("PortEnergy", ENERGY));
        port(rf, NativePortKind.POWER, Direction.UP, true, 9, ACTIVATE, nbt -> nbt.putInt("PortEnergy", ENERGY));
        port(fluid, NativePortKind.FLUID, Direction.UP, false, 17, ChannelList.EMPTY, nbt -> {});
        port(item, NativePortKind.MATTER, Direction.UP, true, 2, ACTIVATE, nbt -> {
            var slot = new CompoundTag();
            slot.putInt("Slot", 0);
            slot.put("Item", parcel().save(world.registryAccess()));
            var contents = new ListTag();
            contents.add(slot);
            nbt.put("PortItems", contents);
        });
    }

    boolean formed(ServerPlayer actor) {
        if (!placed) {
            place(actor, rf, NativeGearDefinition.ROTATING, ArmResource.POWER, false, MOTION);
            place(actor, rf.east(), NativeGearDefinition.ROTATING, ArmResource.POWER, false, MOTION);
            port(rf.east().above(2), NativePortKind.POWER, Direction.DOWN, false, 9, ChannelList.EMPTY, nbt -> {});
            place(actor, fluid, NativeGearDefinition.MOUNT, ArmResource.FLUID, true, ChannelList.EMPTY);
            place(actor, item, NativeGearDefinition.MOUNT, ArmResource.ITEM, false, ChannelList.EMPTY);
            port(rf.above(2), NativePortKind.POWER, Direction.DOWN, false, 9, ChannelList.EMPTY, nbt -> {});
            port(fluid.above(2), NativePortKind.FLUID, Direction.DOWN, true, 17, ACTIVATE, nbt ->
                nbt.put("PortFluid", new FluidStack(Fluids.WATER, WATER).save(world.registryAccess())));
            port(item.above(2), NativePortKind.MATTER, Direction.DOWN, false, 2, ChannelList.EMPTY, nbt -> {});
            place(actor, cargo.below(), NativeGearDefinition.EXTENDER, ArmResource.DISABLED, false, CARGO);
            place(actor, cargo, NativeGearDefinition.EXTENDER, ArmResource.DISABLED, false, CARGO);
            if (NativeVehicleTransferChecks.midstrokeArm())
                place(actor, cargo.above(), NativeGearDefinition.EXTENDER, ArmResource.DISABLED, false, CARGO);
            world.setBlock(cargoRest, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH), Block.UPDATE_ALL);
            var parcel = (BarrelBlockEntity) world.getBlockEntity(cargoRest);
            parcel.setItem(0, parcel());
            parcel.setChanged();
            placed = true;
            return false;
        }
        for (var holder : new BlockPos[]{rf, rf.east(), fluid, item}) {
            if (!(world.getBlockEntity(holder.above()) instanceof NativeGearEntity gear) || !gear.canCarryWithVehicle()) return false;
        }
        if (!(world.getBlockEntity(cargo) instanceof NativeGearEntity owner) || !owner.canCarryWithVehicle()) return false;
        if (!cargoCommanded) {
            var hidden = (NativeGearEntity) world.getBlockEntity(cargoFolded);
            hiddenIdentity = hidden.identity();
            hidden.getPersistentData().putString("ArmSectionFixture", "exact hidden owner");
            hidden.setChanged();
            toggle(actor, cargoSignal);
            cargoCommanded = true;
            return false;
        }
        if (owner.progress() != 0 || owner.payload() == null || !owner.payload().materialized() || !owner.hasStoredSections()) return false;
        need(world.getBlockEntity(cargoFolded) instanceof BarrelBlockEntity barrel
            && ItemStack.matches(barrel.getItem(0), parcel()), "native folded endpoint owns one exact item");
        return ((NativeGearEntity) world.getBlockEntity(rf.above())).columns().size() == 2;
    }

    boolean transferred(NativeGroundVehicle craft, ServerPlayer actor) {
        var arm = carried(craft, rf.above());
        var cargoData = carried(craft, cargo);
        double cargoPhase = cargoData.getDouble("GearProgress");
        var cargoPayload = cargoData.getCompound("NativeGearPayload");
        var cargoCells = cargoPayload.getList("Cells", Tag.TAG_COMPOUND);
        need(cargoCells.size() == 1 && !cargoPayload.getBoolean("Materialized")
            && ItemStack.matches(ItemStack.parseOptional(world.registryAccess(), cargoCells.getCompound(0).getCompound("Tile")
                .getList("Items", Tag.TAG_COMPOUND).getCompound(0)), parcel()),
            "one detached cargo with exact inventory through the stroke");
        var hiddenSections = cargoData.getCompound("NativeGearStoredSections").getList("Cells", Tag.TAG_COMPOUND);
        need(hiddenSections.size() == 1 && hiddenIdentity.equals(hiddenSections.getCompound(0).getCompound("Tile").getUUID("NativeGearIdentity"))
            && !cargoData.getBoolean("GearBlocked"), "one exact concealed strut and unobstructed stroke " + cargoData.getString("GearError"));
        need(world.getBlockState(cargo).isAir() && world.getBlockState(cargoFolded).isAir() && world.getBlockState(cargoRest).isAir()
            && craft.snapshot().cells().stream().noneMatch(row -> row.pos.equals(cargoFolded.subtract(root))),
            "captured payload and strut have no native or rigid hull duplicate");
        if (!cargoRestartChecked && cargoPhase > .25 && cargoPhase < .75) {
            var saved = NativeGroundVehicle.readSavedVehicle(craft.saveWithoutId(new CompoundTag()), world.registryAccess());
            need(saved.snapshot().write().equals(craft.snapshot().write()), "strict midstroke actor save keeps both owners");
            cargoRestartChecked = true;
        }
        int source = carried(craft, rf).getInt("PortEnergy"), sink = carried(craft, rf.above(2)).getInt("PortEnergy");
        int waterSource = water(carried(craft, fluid.above(2))), waterSink = water(carried(craft, fluid));
        int itemsSource = items(carried(craft, item)), itemsSink = items(carried(craft, item.above(2)));
        need(source + sink == ENERGY && waterSource + waterSink == WATER && itemsSource + itemsSink == parcel().getCount(),
            "conserved all owners at motion stage " + step);
        need(!arm.contains("NativeGearPayload") && !arm.contains("NativeGearStoredSections") && !arm.getBoolean("GearBlocked"),
            "moving empty arm obstructed: " + arm.getString("GearError") + " at " + arm.getDouble("GearProgress"));
        double progress = arm.getDouble("GearProgress");
        if (step == 0) {
            need(progress == 1 && sink == 0 && waterSink == 0 && itemsSink == 0, "gated source ports");
            if (NativeVehicleTransferChecks.armGallery() && ++galleryWait < 65) return false;
            galleryWait = 0;
            toggle(actor, motion);
            toggle(actor, activate);
            toggle(actor, cargoSignal);
            step++;
        } else if (step == 1) {
            need(sink == 0, "RF bypassed a swinging or folded arm: phase=" + progress + " received=" + sink);
            if (progress > 0 && progress < 1) moving++;
            if (progress == 0) {
                need(moving >= 20 && waterSink == WATER && itemsSink == parcel().getCount(),
                    "continued transfer at independent Mounts during real Arm motion");
                need(!craft.resources().armsReadyToPark(), "folded arm cannot write a partial parked native column");
                if (NativeVehicleTransferChecks.armGallery() && ++galleryWait < 40) return false;
                galleryWait = 0;
                toggle(actor, motion);
                step++;
            }
        } else {
            if (progress < 1) need(sink == 0, "RF bypassed redeploying Arm");
            if (progress == 1 && sink == ENERGY && cargoPhase == 1) {
                need(source == 0 && waterSource == 0 && itemsSource == 0 && craft.resources().armsReadyToPark(),
                    "settled cardinal contact delivered exact amounts");
                need(cargoRestartChecked, "carried cargo physically advanced through the mid-stroke save");
                return true;
            }
        }
        return false;
    }

    void parked(BlockPos target) {
        checkCargoParking(world, target, hiddenIdentity);
        var rfBase = rotate(rf, target);
        var arm = (NativeGearEntity)world.getBlockEntity(rfBase.above());
        need(arm != null && arm.controller() && arm.mount() == Direction.UP && arm.progress() == 1 && arm.target(),
            "rotated native Arm restored with exact settled owner");
        need(raw(rfBase).getInt("PortEnergy") == 0 && raw(rfBase.above(2)).getInt("PortEnergy") == ENERGY,
            "parked RF preserved");
        var second = rotate(rf.east(), target);
        need(arm.columns().contains(second.subtract(rfBase)) && arm.columns().size() == 2,
            "parked joined column follows the quarter turn");
        need(raw(second).getInt("PortEnergy") == 0 && raw(second.above(2)).getInt("PortEnergy") == ENERGY,
            "joined column delivered RF to its own parked endpoint");
        var fluidBase = rotate(fluid, target);
        need(water(raw(fluidBase)) == WATER && water(raw(fluidBase.above(2))) == 0, "parked reverse fluid preserved");
        var itemBase = rotate(item, target);
        need(items(raw(itemBase)) == 0 && items(raw(itemBase.above(2))) == parcel().getCount(), "parked item ownership and components preserved");
        for (var source : new BlockPos[]{rf, rf.east(), fluid, item}) {
            need(world.getBlockState(source).isAir() && world.getBlockState(source.above()).isAir()
                && world.getBlockState(source.above(2)).isAir(), "no abandoned physical owner");
        }
    }

    static void checkCargoParking(ServerLevel world, BlockPos target, java.util.UUID hiddenIdentity) {
        var at = target.west(2).above();
        need(world.getBlockEntity(at) instanceof NativeGearEntity root
            && root.controller() && root.mount() == Direction.UP && root.progress() == 1 && !root.hasStoredSections()
            && root.payload() != null && root.payload().materialized(), "single rotated Arm materialized the parked endpoint");
        need(world.getBlockEntity(at.above()) instanceof NativeGearEntity section
            && (hiddenIdentity == null || hiddenIdentity.equals(section.identity())) && at.equals(section.owner())
            && section.getPersistentData().getString("ArmSectionFixture").equals("exact hidden owner"),
            "restored the original displaced section after quarter-turn parking");
        need(world.getBlockEntity(at.above(2)) instanceof BarrelBlockEntity barrel
            && barrel.getBlockState().getValue(BlockStateProperties.FACING) == Direction.EAST
            && ItemStack.matches(barrel.getItem(0), parcel()), "rotated native cargo barrel retains exact item components");
    }

    boolean atMidstrokeGrid(NativeGroundVehicle craft, ServerPlayer actor) {
        if (!moveForParking) {
            toggle(actor, cargoSignal);
            moveForParking = true;
            return false;
        }
        var phase = carried(craft, cargo).getDouble("GearProgress");
        if (!refusedFractionalPark && phase > .2 && phase < .4) {
            NativeVehicleTransfer.park(actor, craft);
            need(!NativeVehicleTransfer.escrowed(craft) && !craft.isRemoved(),
                "non-grid midstroke pose refused without removing the actor");
            refusedFractionalPark = true;
        }
        need(phase < .55, "live Extender missed the grid-aligned middle pose: " + phase);
        return refusedFractionalPark && Math.abs(phase - .5) < 1e-8;
    }

    boolean midstrokeParked(BlockPos target, ServerPlayer actor) {
        var at = rotate(cargo, target);
        var arm = (NativeGearEntity)world.getBlockEntity(at);
        need(arm != null && arm.controller() && !arm.inert(), "native parked Arm owner installed");
        arm.authorize(actor);
        if (heldTicks <= 12) {
            double phase = arm.progress();
            need(arm.parkingHeld() && Math.abs(phase - .5) < 1e-8 && arm.target()
                    && arm.payload() != null && arm.payload().materialized(), "parked pose and motion intent retained");
            need(world.getBlockEntity(at.above(2)) instanceof BarrelBlockEntity barrel
                    && ItemStack.matches(barrel.getItem(0), parcel()) && barrel.getBlockState().getValue(BlockStateProperties.FACING) == Direction.EAST,
                "rotated middle-grid barrel has the exact item stack");
            need(world.getBlockEntity(at.above()) instanceof NativeGearEntity section && section.identity().equals(hiddenIdentity),
                "middle-grid parking restored the original lower strut");
            if (heldTicks++ == 0) arm.loadWithComponents(arm.saveWithFullMetadata(world.registryAccess()), world.registryAccess());
            if (heldTicks == 13) toggle(actor, cargoSignal);
            return false;
        }
        if (arm.parkingHeld() || arm.progress() != 0 || arm.payload() == null || !arm.payload().materialized()) return false;
        need(world.getBlockEntity(at.above()) instanceof BarrelBlockEntity barrel && ItemStack.matches(barrel.getItem(0), parcel())
                && world.getBlockEntity(at.above(2)) instanceof NativeGearEntity,
            "real redstone edge moves the one native cargo owner and restores the old strut");
        return true;
    }

    static void checkCargoRollback(ServerLevel world, NativeGroundVehicle vehicle) {
        var root = new BlockPos(0, 1, 2);
        var snapshot = vehicle.snapshot();
        var arm = snapshot.cells().stream().filter(row -> row.pos.equals(root)).findFirst().orElseThrow().tile();
        var captured = arm.getCompound("NativeGearPayload");
        need(!captured.getBoolean("Materialized") && captured.getList("Cells", Tag.TAG_COMPOUND).size() == 1,
            "restored actor exclusively owns one payload");
        var items = captured.getList("Cells", Tag.TAG_COMPOUND).getCompound(0).getCompound("Tile").getList("Items", Tag.TAG_COMPOUND);
        need(ItemStack.matches(ItemStack.parseOptional(world.registryAccess(), items.getCompound(0)), parcel()),
            "restored actor retains exact barrel item");
        var hidden = arm.getCompound("NativeGearStoredSections").getList("Cells", Tag.TAG_COMPOUND);
        need(hidden.size() == 1 && hidden.getCompound(0).getCompound("Tile")
            .getCompound("NeoForgeData").getString("ArmSectionFixture").equals("exact hidden owner"),
            "restored actor retains the original concealed section");
        need(snapshot.cells().stream().noneMatch(row -> row.pos.equals(root.above()) || row.pos.equals(root.above(2))),
            "restored actor contains no hull duplicate");
    }

    private BlockPos rotate(BlockPos at, BlockPos target) {
        return target.offset(at.subtract(root).rotate(Rotation.CLOCKWISE_90));
    }

    private static ItemStack transmitter(ChannelList bank) {
        var stack = NativeTransmitterItem.variant(VandorLabsBootstrap.REDSTONE_TRANSMITTER.get(), 3);
        NativeTransmitterItem.configure(stack, bank);
        return stack;
    }

    private static void toggle(ServerPlayer actor, ItemStack stack) {
        need(NativeRedstoneChannels.manualToggle(actor, stack), "real handheld native transmitter registration");
    }

    private void place(ServerPlayer actor, BlockPos support, NativeGearDefinition definition, ArmResource mode,
                       boolean reverse, ChannelList channels) {
        var settings = NativeGearSettings.defaults().editableChoices();
        settings.putBoolean("JoinArms", definition == NativeGearDefinition.ROTATING);
        settings.putInt(ArmResource.CHOICE, mode.ordinal());
        settings.putBoolean(ArmResource.OUT, reverse);
        if (!channels.isEmpty()) {
            settings.putInt("Trigger", 1);
            settings.putString("Channels", channels.toString());
        }
        var tag = new CompoundTag();
        tag.put(NativeGearItem.SETTINGS, settings);
        var stack = new ItemStack(NativeGearBindings.ITEMS.get(definition.id));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        actor.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = Vec3.atCenterOf(support).add(0, .5, 0);
        need(stack.useOn(new net.minecraft.world.item.context.UseOnContext(actor, InteractionHand.MAIN_HAND,
            new BlockHitResult(hit, Direction.UP, support, false))).consumesAction(), "actual Arm item placement at " + support);
        actor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private void port(BlockPos at, NativePortKind kind, Direction face, boolean output, int rate,
                      ChannelList gate, Consumer<CompoundTag> populate) {
        var state = NativePortBindings.BLOCKS.get(kind).defaultBlockState().setValue(NativePortBlock.FACING, face);
        world.setBlock(at, state, Block.UPDATE_ALL);
        var owner = world.getBlockEntity(at);
        var tag = owner.saveWithFullMetadata(world.registryAccess());
        var setup = ResourcePortSettings.placed(face.getOpposite().get3DDataValue())
            .withFace(face.getOpposite().get3DDataValue(), ResourcePortSettings.Face.DISABLED)
            .withFace(face.get3DDataValue(), output ? ResourcePortSettings.Face.OUTPUT : ResourcePortSettings.Face.INPUT)
            .withTransfer(rate, !output, ResourcePortSettings.OnTexture.TRANSFERRING);
        NativePortData.write(tag, new NativePortData.Configuration(setup, gate.isEmpty() ? 0 : 1, gate));
        populate.accept(tag);
        owner.loadWithComponents(tag, world.registryAccess());
        owner.setChanged();
    }

    private CompoundTag carried(NativeGroundVehicle craft, BlockPos at) {
        var local = at.subtract(root);
        return craft.snapshot().cells().stream().filter(cell -> cell.pos.equals(local)).findFirst().orElseThrow().tile();
    }

    private CompoundTag raw(BlockPos at) {
        return world.getBlockEntity(at).saveWithFullMetadata(world.registryAccess());
    }

    private int water(CompoundTag raw) {
        if (!raw.contains("PortFluid")) return 0;
        var water = FluidStack.parse(world.registryAccess(), raw.get("PortFluid")).orElseThrow();
        need(water.getFluid() == Fluids.WATER, "fluid identity preserved");
        return water.getAmount();
    }

    private int items(CompoundTag raw) {
        int count = 0;
        for (var row : raw.getList("PortItems", Tag.TAG_COMPOUND)) {
            var slot = ItemStack.parseOptional(world.registryAccess(), ((CompoundTag)row).getCompound("Item"));
            need(ItemStack.isSameItemSameComponents(slot, parcel()), "no inventory component change");
            count += slot.getCount();
        }
        return count;
    }

    private static ItemStack parcel() {
        var parcel = new ItemStack(Items.DIAMOND, 7);
        parcel.set(DataComponents.CUSTOM_NAME, Component.literal("Arm parcel"));
        return parcel;
    }

    private static void need(boolean value, String evidence) {
        if (!value) throw new AssertionError(evidence);
    }
}
