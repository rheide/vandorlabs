package com.vandorlabs.vehicle;

import net.minecraft.nbt.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

/** Loaded version-one joint data must survive alignment preparation unchanged for rollback. */
public final class VehicleSafeParkAlignmentChecks {
    private static int checks;
    private static void need(boolean ok,String why){checks++;if(!ok)throw new IllegalStateException("Safe Park alignment: "+why);}
    public static void run(WorldServer world) throws java.io.IOException {
        checkSavedWheel(world);
        String savedEntity = System.getenv("VANDOR_LABS_SAFE_PARK_ENTITY");
        if (savedEntity != null) {
            try (java.io.InputStream in = new java.io.FileInputStream(savedEntity)) {
                NBTTagCompound saved = CompressedStreamTools.readCompressed(in);
                EntityGroundVehicle vehicle = new EntityGroundVehicle(world);
                try {
                    vehicle.readFromNBT(saved);
                    int turns = Math.floorMod(Math.round(vehicle.rotationYaw / 90F), 4);
                    VehicleRotation.Plan plan = VehicleRotation.safePlan(vehicle, turns);
                    VehicleRotation.validate(plan.structure, new VehicleWorld(world, plan.structure));
                    System.out.println("[vandorlabs] saved Safe Park preflight PASS cells=" + plan.structure.cells.size() + " turns=" + turns);
                } finally { vehicle.setDead(); }
            }
        }
        VehicleStructure initial=VehicleCouplerSectionChecks.train(world,new int[]{3,3},false,false,false,true,true);
        com.vandorlabs.tiles.TileEntityVehicleController controller=new com.vandorlabs.tiles.TileEntityVehicleController();controller.setPos(initial.controller().pos);NBTTagCompound control=controller.writeToNBT(new NBTTagCompound());
        NBTTagCompound caps=new NBTTagCompound(),opaque=new NBTTagCompound();opaque.setString("private","retained opaque previous-release capability");opaque.setByteArray("bytes",new byte[]{0,1,-1,34});caps.setTag("foreign:controller",opaque);control.setTag("ForgeCaps",caps);
        initial=VehicleSeatSettings.replaceAt(initial,initial.controller().pos,control,BlockPos.ORIGIN);
        EntityGroundVehicle craft=new EntityGroundVehicle(world);
        try{
            craft.install(initial);craft.setPosition(1000,130,1000);craft.rotationYaw=37;
            NBTTagCompound saved=new NBTTagCompound(),pose=new NBTTagCompound(),joint=new NBTTagCompound();NBTTagList joints=new NBTTagList();
            pose.setInteger("Version",1);joint.setLong("A",new BlockPos(1,0,4).toLong());joint.setLong("B",new BlockPos(1,0,5).toLong());joint.setDouble("Yaw",20);joint.setDouble("Pitch",-10);joints.appendTag(joint);pose.setTag("Joints",joints);saved.setTag("CouplerJointPose",pose);craft.articulation.read(saved);
            need(craft.articulation.jointCount()==1&&craft.articulation.jointYaw(0)==20&&craft.articulation.jointPitch(0)==-10,"actual loaded version-one bent joint");
            NBTTagCompound before=craft.structure.write(),beforePose=new NBTTagCompound();craft.articulation.write(beforePose);
            for(int turns=0;turns<4;turns++){
                VehicleRotation.Plan plan=VehicleRotation.safePlan(craft,turns);EntityGroundVehicle aligned=new EntityGroundVehicle(world);
                try{aligned.install(plan.structure);need(aligned.articulation.jointCount()==1,"copied coupler membership retained");need(aligned.articulation.jointYaw(0)==0&&aligned.articulation.jointPitch(0)==0,"prepared body layout has neutral joint angles");need(plan.structure.controller().tileData().getCompoundTag("ForgeCaps").equals(caps),"opaque controller capability unchanged");}
                finally{aligned.setDead();}
                NBTTagCompound afterPose=new NBTTagCompound();craft.articulation.write(afterPose);need(craft.structure.write().equals(before)&&afterPose.equals(beforePose),"preparing cardinal copy preserves full source and original joint pose");need(craft.posX==1000&&craft.posY==130&&craft.posZ==1000&&craft.rotationYaw==37,"preparing copy never teleports or turns live craft");
            }
            com.vandorlabs.tiles.TileEntityRampController ramp=new com.vandorlabs.tiles.TileEntityRampController();BlockPos rampCell=new BlockPos(1,1,2),airSource=new BlockPos(4,0,0);ramp.setPos(rampCell);NBTTagCompound rampData=ramp.writeToNBT(new NBTTagCompound());NBTTagList sources=new NBTTagList();for(BlockPos at:new BlockPos[]{BlockPos.ORIGIN,airSource}){NBTTagCompound row=new NBTTagCompound();row.setLong(com.vandorlabs.persistence.SaveSchema.Ramp.POSITION,at.toLong());sources.appendTag(row);}rampData.setTag(com.vandorlabs.persistence.SaveSchema.Ramp.SOURCES,sources);java.util.List<VehicleStructure.Cell> cells=new java.util.ArrayList<>(craft.structure.cells);cells.add(new VehicleStructure.Cell(rampCell,com.vandorlabs.blocks.ModBlocks.PROGRAMMABLE_RAMP.getDefaultState(),rampData));VehicleStructure carriedRamp=new VehicleStructure(cells,craft.structure.seat,craft.structure.facing,craft.structure.gearCount);java.util.Set<BlockPos> required=VehicleService.parkingTargets(new VehicleWorld(world,carriedRamp));need(required.size()==carriedRamp.cells.size()+1&&required.contains(airSource),"actual saved Ramp sources add missing native recovery air and deduplicate existing cells");
            NBTTagCompound unavailable=control.copy();unavailable.setString("id","missing:factory");VehicleStructure invalid=VehicleSeatSettings.replaceAt(craft.structure,craft.structure.controller().pos,unavailable,BlockPos.ORIGIN);NBTTagCompound retained=invalid.write();boolean missing=false;try{VehicleRotation.Validation preflight=new VehicleRotation.Validation(invalid,new VehicleWorld(world,invalid));while(!preflight.step(256,Long.MAX_VALUE)){};}catch(IllegalArgumentException expected){missing=true;}need(missing&&invalid.write().equals(retained),"missing native factory is refused before publication and original snapshot retained");
            boolean refused=false;try{VehicleRotation.turns(craft.rotationYaw);}catch(IllegalArgumentException expected){refused=true;}need(refused,"ordinary parking still requires cardinal alignment");
        }finally{craft.setDead();}
        System.out.println("[vandorlabs][reprolab] safe-park-alignment PASS checks="+checks+" version1 bent-joint four-headings opaque-ForgeCaps immutable-source ordinary-heading-guard");
    }
    private static void checkSavedWheel(WorldServer world) throws java.io.IOException {
        NBTTagCompound data;
        try (java.io.InputStream in = VehicleSafeParkAlignmentChecks.class.getResourceAsStream(
                "/assets/vandorlabs/fixtures/large-extender-wheel-3.1.nbt")) {
            data = CompressedStreamTools.readCompressed(in);
        }
        net.minecraft.block.Block block = net.minecraft.block.Block.getBlockFromName("vandorlabs:large_gear_extender");
        VehicleStructure source = VehicleStructure.display(java.util.Collections.singletonList(
                new VehicleStructure.Cell(BlockPos.ORIGIN, block.getDefaultState(), data)));
        VehicleWorld view = new VehicleWorld(world, source);
        for (int turns = 0; turns < 4; turns++) {
            VehicleStructure rotated = VehicleRotation.rotate(source, view, turns);
            VehicleRotation.validate(rotated, new VehicleWorld(world, rotated));
            NBTTagList feet = rotated.cells.get(0).tileData().getTagList("GearFeet", 11);
            java.util.Set<BlockPos> actual = new java.util.HashSet<>();
            for (int i = 0; i < feet.tagCount(); i++) {
                int[] xyz = feet.getIntArrayAt(i);
                actual.add(new BlockPos(xyz[0], xyz[1], xyz[2]));
            }
            int x = turns == 1 || turns == 2 ? -1 : 1;
            int z = turns >= 2 ? -1 : 1;
            need(feet.tagCount() == 4 && actual.containsAll(java.util.Arrays.asList(
                    new BlockPos(0,-3,0), new BlockPos(x,-3,0), new BlockPos(0,-3,z), new BlockPos(x,-3,z))),
                    "saved Large Gear Extender retains its rotated wheel footprint at heading " + turns);
        }
    }

    private VehicleSafeParkAlignmentChecks(){}
}
