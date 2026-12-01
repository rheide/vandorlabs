package com.vandorlabs.vehicle;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.*;
import net.minecraft.world.WorldServer;

/** Creative recovery uses the ordinary transfer journal and never changes the live joint pose. */
final class VehicleSafePark {
    private VehicleSafePark(){}
    static void submit(EntityPlayerMP player,EntityGroundVehicle craft,BlockPos selected){
        submit(player, craft, selected, failure -> VehicleNetwork.error(player,failure.getMessage()));
    }
    static void submit(EntityPlayerMP player, EntityGroundVehicle craft, BlockPos selected,
                       java.util.function.Consumer<Exception> failed) {
        WorldServer world=player.getServerWorld();
        VehicleTransfer.submit(world,new VehicleTransfer.Action(){
            private VehicleStructure source;private VehicleRotation.Plan plan;private VehicleWorld placedView;private VehicleRotation.Validation validation;private boolean validated;private VehicleSafeParkSearch search,verification;private int turns,slices,groundSlices;
            private VehicleSafeParkSearch above, destination;
            private VehicleArmParkingSearch arms;private VehicleArmParkingComposition composition;
            public void run()throws Exception {
                if(++slices>1200)throw new IllegalArgumentException("Safe Park timed out; craft preserved. Move the craft closer to a clear, flat area and try again.");
                if(player.world!=world||craft.world!=world)throw new IllegalArgumentException("Craft changed dimension during Safe Park.");
                requireAuthorized(player,craft,selected);
                if(source==null){
                    if(craft.transferInProgress)throw new IllegalArgumentException("Wait for the current vehicle transfer.");
                    if(!Float.isFinite(craft.rotationYaw))throw new IllegalArgumentException("Invalid craft heading");
                    craft.signals.persist();
                    turns=Math.floorMod(Math.round(MathHelper.wrapDegrees(craft.rotationYaw)/90F),4);
                    VehicleTransfer.holdForPreflight(craft);
                    craft.signals.persist();source=craft.structure;
                    boolean payload=false;for(net.minecraft.tileentity.TileEntity tile:craft.view.tiles.values())if(tile instanceof com.vandorlabs.gear.GearTileEntity&&((com.vandorlabs.gear.GearTileEntity)tile).payload()!=null){payload=true;break;}
                    if(payload)arms=new VehicleArmParkingSearch(craft,com.vandorlabs.gear.ArmParkingMaterialization::mayDisplace);
                    else plan=VehicleRotation.safePlan(craft,turns);
                }
                if(craft.structure!=source)throw new IllegalArgumentException("Craft changed during Safe Park; inspect it again.");
                if(plan==null){
                    arms.requireStable();
                    if(composition==null){if(!arms.step(256,System.nanoTime()+2_000_000L)){VehicleTransfer.deferPreflight();return;}composition=new VehicleArmParkingComposition(source,arms.geometry(),arms.result());}
                    if(!composition.step(256,System.nanoTime()+2_000_000L)){VehicleTransfer.deferPreflight();return;}
                    arms.requireStable();plan=VehicleRotation.safePlan(craft,turns,composition.result(),composition.seatMap());
                }
                if(arms!=null)arms.requireStable();
                if(validation==null){placedView=new VehicleWorld(world,plan.structure,craft.currentCouplerScope());validation=new VehicleRotation.Validation(plan.structure,placedView);}
                if(!validated){validated=validation.step(256,System.nanoTime()+2_000_000L);if(!validated){VehicleTransfer.deferPreflight();return;}}
                VehicleCollision geometry=VehicleTransfer.geometry(world,plan.structure);
                if(search==null)search=new VehicleSafeParkSearch(VehicleService.parkingTargets(placedView),geometry.boxes,plan.origin,16,world.getHeight(),VehicleSafeParkSearch.access(world,craft,player));
                if (destination == null) {
                    boolean groundDone = search.step(256, System.nanoTime() + 2_000_000L);
                    if (search.result() != null) destination = search;
                    else if (++groundSlices >= 120 || groundDone) {
                        if (above == null) above = search.clearAbove(plan.origin);
                        boolean aboveDone = above.step(256, System.nanoTime() + 2_000_000L);
                        if (above.result() != null) destination = above;
                        else if (groundDone && aboveDone)
                            throw new IllegalArgumentException("No clear parking area nearby or above the craft. Craft preserved.");
                    }
                    if (destination == null) { VehicleTransfer.deferPreflight(); return; }
                }
                BlockPos origin = destination.result();
                if (verification == null) verification = destination.recheck();
                if(!verification.step(256,System.nanoTime()+2_000_000L)){VehicleTransfer.deferPreflight();return;}
                if(verification.result()==null)throw new IllegalArgumentException("The Safe Park area changed; craft preserved. Try again.");
                VehicleService.validatePreparedParking(player,craft,plan.structure,origin);
                try{VehicleTransfer.parkPrepared(world,craft,origin,player,true,plan.structure,turns,plan.seatPositions);}
                finally{verification=null;} // Disk preparation can yield: recheck the complete destination before committing.
                player.sendStatusMessage(new net.minecraft.util.text.TextComponentString(destination == above ? "Safe Park: craft restored as blocks in clear space above the terrain." : "Safe Park: craft aligned and restored as blocks."),true);
            }
        },failed);
    }
    static void requireAuthorized(EntityPlayerMP player,EntityGroundVehicle craft,BlockPos selected){
        if(player.isDead||player.isSpectator()||!player.capabilities.isCreativeMode||!(player.getHeldItemMainhand().getItem() instanceof com.vandorlabs.items.ItemConfigurizer)
                ||craft==null||craft.isDead||craft.ownershipBlocked||craft.world!=player.world||craft.structure==null)
            throw new IllegalArgumentException("Safe Park requires Creative Mode and the Configurizer.");
        Vec3d point=craft.toWorld(new Vec3d(selected).addVector(.5,.5,.5));
        if(player.getDistanceSq(point.x,point.y,point.z)>64)throw new IllegalArgumentException("Move closer to the Vehicle Controller.");
        VehicleService.permission(player,new BlockPos(point));
    }
}
