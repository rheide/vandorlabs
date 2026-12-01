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
    public static void walkDoorway(WorldServer world,net.minecraft.entity.player.EntityPlayerMP player) {
        net.minecraft.block.BlockDoor door=(net.minecraft.block.BlockDoor)net.minecraft.init.Blocks.OAK_DOOR;
        for(boolean open:new boolean[]{true,false}) {
            java.util.List<VehicleStructure.Cell> cells=new java.util.ArrayList<>();
            for(int y=0;y<2;y++) {
                for(int x=0;x<9;x++)if(x!=4)cells.add(new VehicleStructure.Cell(new BlockPos(x,y,0),net.minecraft.init.Blocks.STONE.getDefaultState(),null));
                cells.add(new VehicleStructure.Cell(new BlockPos(4,y,0),door.getDefaultState()
                        .withProperty(net.minecraft.block.BlockDoor.FACING,net.minecraft.util.EnumFacing.NORTH)
                        .withProperty(net.minecraft.block.BlockDoor.HALF,y==0?net.minecraft.block.BlockDoor.EnumDoorHalf.LOWER:net.minecraft.block.BlockDoor.EnumDoorHalf.UPPER)
                        .withProperty(net.minecraft.block.BlockDoor.OPEN,open),null));
            }
            EntityGroundVehicle craft=new EntityGroundVehicle(world);
            BlockPos seat=new BlockPos(0,0,2);
            cells.add(new VehicleStructure.Cell(seat,com.vandorlabs.blocks.ModBlocks.PILOT_SEAT.getDefaultState(),null));
            craft.install(new VehicleStructure(cells,seat,net.minecraft.util.EnumFacing.NORTH,1));craft.rotationYaw=134.265F;
            craft.setPosition(205,145,205);world.getChunkFromBlockCoords(craft.getPosition());need(world.spawnEntity(craft),"spawn diagonal doorway");
            try {
                // Vanilla north-facing doors rest against the east jamb when open with the default hinge.
                net.minecraft.util.math.AxisAlignedBB leaf=craft.view.getBlockState(new BlockPos(4,0,0)).getCollisionBoundingBox(craft.view,new BlockPos(4,0,0));
                double middle=4+(open && leaf.minX>.5 ? leaf.minX/2 : open && leaf.maxX<.5 ? (1+leaf.maxX)/2 : .5);
                net.minecraft.util.math.Vec3d start=craft.toWorld(new net.minecraft.util.math.Vec3d(middle,0,-1)),end=craft.toWorld(new net.minecraft.util.math.Vec3d(middle,0,2));
                player.setPosition(start.x,start.y,start.z);
                for(int i=0;i<60;i++)player.move(net.minecraft.entity.MoverType.SELF,(end.x-start.x)/60,0,(end.z-start.z)/60);
                need(open ? player.getDistanceSq(end.x,end.y,end.z)<.001 : craft.toLocal(player.getPositionVector()).z<1,
                        "walking through diagonal single door open="+open+" local="+craft.toLocal(player.getPositionVector()));
            }finally {craft.setDead();}
        }
    }

    public static void parkSavedCraft(WorldServer world, net.minecraft.entity.player.EntityPlayerMP actor) throws Exception {
        String file = System.getenv("VANDOR_LABS_SAFE_PARK_ENTITY");
        if (file == null) return;
        EntityGroundVehicle craft = new EntityGroundVehicle(world);
        try (java.io.InputStream in = new java.io.FileInputStream(file)) {
            craft.readFromNBT(CompressedStreamTools.readCompressed(in));
        }
        // Rebase only the world position into clear air in the disposable fixture.
        craft.setPosition(400, 175, 400);
        craft.hoverTarget = craft.posY;
        VehicleRotation.Plan plan = VehicleRotation.safePlan(craft, Math.floorMod(Math.round(craft.rotationYaw/90F),4));
        for (int x=22;x<=33;x++) for (int z=22;z<=33;z++) world.getChunkFromChunkCoords(x,z);
        need(world.spawnEntity(craft), "spawn saved craft");
        actor.setGameType(net.minecraft.world.GameType.CREATIVE);
        actor.inventory.currentItem=0;
        actor.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND,new net.minecraft.item.ItemStack(com.vandorlabs.items.ModItems.CONFIGURIZER));
        BlockPos selected=craft.structure.controller().pos;
        net.minecraft.util.math.Vec3d point=craft.toWorld(new net.minecraft.util.math.Vec3d(selected).addVector(.5,.5,.5));
        actor.setPositionAndUpdate(point.x,point.y,point.z);
        java.util.List<Exception> failures=new java.util.ArrayList<>();
        VehicleSafePark.submit(actor,craft,selected,failures::add);
        VehicleTransferRuntimeChecks.drain(world);
        if (!failures.isEmpty()) throw failures.get(0);
        need(craft.isDead && !VehicleTransfer.pending(world),"saved craft parked and journal retired");
        for (VehicleStructure.Cell cell:plan.structure.cells)
            need(world.getBlockState(plan.origin.add(cell.pos)).getBlock()==cell.state.getBlock(),"native block at "+cell.pos);
        System.out.println("[vandorlabs] saved Safe Park publication PASS cells="+plan.structure.cells.size()+" origin="+plan.origin);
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
