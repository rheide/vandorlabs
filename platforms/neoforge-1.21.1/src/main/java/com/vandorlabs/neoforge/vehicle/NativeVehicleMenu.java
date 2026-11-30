package com.vandorlabs.neoforge.vehicle;

import com.vandorlabs.neoforge.NativeConfigurationAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

public final class NativeVehicleMenu extends AbstractContainerMenu {
    public static final int CONVERT=0, SCAN=1, SECURITY_ON=2, SECURITY_OFF=3, EMERGENCY_PARK=4;
    private final SimpleContainerData metrics=new SimpleContainerData(26);
    public final NativeVehicleControllerEntity controller;
    public final NativeGroundVehicle craft;
    public final String designName;

    NativeVehicleMenu(int window,NativeVehicleControllerEntity controller,Player viewer) {
        super(NativeVehicleBindings.MENU,window);
        addDataSlots(metrics);
        this.controller=controller; this.craft=null;
        designName=controller.vehicleName();
        metrics.set(20,controller.securityEnabled()?1:0);metrics.set(21,controller.mayChangeSecurity(viewer)?1:0);
    }

    private ServerPlayer carriedViewer;
    NativeVehicleMenu(int window,NativeGroundVehicle craft,Player viewer) {
        super(NativeVehicleBindings.MENU,window);
        addDataSlots(metrics);
        this.controller=null; this.craft=craft;
        designName="";
        if (viewer instanceof ServerPlayer server) carriedViewer=server;
    }

    NativeVehicleMenu(int window,Inventory inventory,RegistryFriendlyByteBuf buffer) {
        super(NativeVehicleBindings.MENU,window);
        addDataSlots(metrics);
        var level=inventory.player.level();
        if (buffer.readBoolean()) {
            craft=level.getEntity(buffer.readVarInt()) instanceof NativeGroundVehicle found?found:null;
            controller=null;
            designName="";
        } else {
            var pos=buffer.readBlockPos();
            controller=level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof NativeVehicleControllerEntity tile?tile:null;
            craft=null;
            designName=buffer.readUtf(40);
        }
    }

    static boolean near(Player actor,NativeGroundVehicle craft) {
        return craft!=null && craft.isAlive() && actor.isAlive() && !actor.isSpectator() && actor.level()==craft.level()
                && (actor.getVehicle()==craft || craft.getBoundingBox().distanceToSqr(actor.getEyePosition())<=36);
    }

    @Override public boolean stillValid(Player actor) {
        return controller!=null?NativeConfigurationAccess.canEditDialog(actor,controller):near(actor,craft);
    }

    // Vanilla sends each menu property as a signed short. Preserve full counts and float values.
    private void put(int field,int value) {
        metrics.set(field*2,value&0xffff);
        metrics.set(field*2+1,value>>>16);
    }
    private int get(int field) {
        return (metrics.get(field*2)&0xffff) | (metrics.get(field*2+1)<<16);
    }
    private float number(int field) {return Float.intBitsToFloat(get(field));}
    private void number(int field,double value) {put(field,Float.floatToIntBits((float)value));}

    public int blocks() {
        return craft!=null && craft.visual()!=null?craft.visual().cells().size():get(0);
    }
    public NativeVehiclePropulsion.Readout flightReadout() {
        if (craft!=null) return craft.flightReadout();
        if (get(0)<=0) return null;
        return new NativeVehiclePropulsion.Readout(number(1),number(2),get(3),get(4),get(5),number(6),number(7),number(12),number(8),get(9)!=0);
    }

    public boolean securityEnabled(){return metrics.get(20)!=0;}
    public boolean mayChangeSecurity(){return metrics.get(21)!=0;}
    public boolean offersEmergencyPark(){return metrics.get(22)!=0;}
    @Override public void broadcastChanges(){
        if(carriedViewer!=null) metrics.set(22,craft.mayEmergencyPark(carriedViewer)?1:0);
        if(controller!=null && controller.getLevel() instanceof net.minecraft.server.level.ServerLevel)
            metrics.set(20,controller.securityEnabled()?1:0);
        super.broadcastChanges();
    }

    private void scan(ServerPlayer player) {
        try {
            var world = player.serverLevel();
            var writer = NativeVehicleDesignWriter.mount(world, controller.getBlockPos());
            var source=NativeVehicleScan.scan(world,controller.getBlockPos(),player.getUUID(),
                    writer == null ? null : writer.getBlockPos());
            var info=NativeVehiclePropulsion.preview(source.local(),player.serverLevel(),controller.getBlockPos());
            put(0,source.local().cells().size());
            number(1,info.mass()); number(2,info.effectiveMass()); put(3,info.drives()); put(4,info.fuel());
            put(5,info.capacity()); number(6,info.thrust()); number(7,info.takeoffMass()); number(12,info.ratedTakeoffMass()); number(8,info.ceiling()); put(9,info.canHover()?1:0);
        } catch (IllegalArgumentException | IllegalStateException failure) {
            put(0,-1);
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(failure.getMessage()));
        }
        broadcastChanges();
    }

    void writeDesign(ServerPlayer player, String name) {
        if (controller == null || player.containerMenu != this || !stillValid(player) || blocks() <= 0) return;
        try {
            NativeVehicleDesignWriter.write(player, controller, name);
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Wrote Vehicle Chip"));
        } catch (IllegalArgumentException | IllegalStateException failure) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(failure.getMessage()));
        }
    }

    @Override public boolean clickMenuButton(Player actor,int action) {
        if (!(actor instanceof ServerPlayer player) || player.containerMenu!=this || !stillValid(player)) return false;
        if (action==SCAN && controller!=null) { scan(player); return true; }
        if(action==SECURITY_ON||action==SECURITY_OFF){
            if(controller==null || !controller.setSecurity(player,action==SECURITY_ON))return false;
            broadcastChanges();return true;
        }
        if (action==EMERGENCY_PARK) {
            if(craft==null || !craft.requestEmergencyPark(player)) return false;
            player.closeContainer();
            return true;
        }
        if (action!=CONVERT) return false;
        if (controller!=null && !controller.mayOperate(player)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Insert the accepted Access Card in the Controller's reader."));
            return false;
        }
        player.closeContainer();
        if (controller!=null) NativeVehicleTransfer.assemble(player,controller.getBlockPos());
        else NativeVehicleTransfer.park(player,craft);
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player,int slot) { return ItemStack.EMPTY; }
}
