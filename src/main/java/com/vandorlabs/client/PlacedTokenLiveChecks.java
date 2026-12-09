package com.vandorlabs.client;

import com.vandorlabs.exhibits.PlacedTokenTile;
import com.vandorlabs.items.ModItems;
import com.vandorlabs.programmer.CatalogChipData;
import com.vandorlabs.vehicle.*;
import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.WorldServer;

final class PlacedTokenLiveChecks {
    private static final BlockPos ROOT = new BlockPos(10, 100, 12);
    private static final LiveGallery GALLERY = new LiveGallery("placed-token", ROOT)
            .shot("card-and-holograms", .5, .58, -2.6, 0, 27)
            .shot("vehicle", .54, .04, -1.2, 0, 33);
    private static Future<?> setup;
    private static int waiting,click;
    private static final Vec3d entry = new Vec3d(11.4,101.55,9.9);
    private static void check(boolean value,String message) {
        if (!value) throw new IllegalStateException("Placed tokens: " + message);
    }
    private static void toggle(WorldServer w, BlockPos p, EntityPlayerMP player) {
        check(w.getBlockState(p).getBlock().onBlockActivated(w,p,w.getBlockState(p),player,EnumHand.MAIN_HAND,EnumFacing.UP,.5f,.02f,.5f),"normal activation");
    }
    private static void populate(EntityPlayerMP player) throws Exception {
        WorldServer w = player.getServerWorld();
        w.setWorldTime(6000);
        w.getGameRules().setOrCreateGameRule("doDaylightCycle","false");
        player.setGameType(net.minecraft.world.GameType.SURVIVAL);
        player.capabilities.allowFlying=true;
        player.capabilities.isFlying=true;
        player.connection.setPlayerLocation(11.4,101.55,9.9,0,25);
        for (int x=-2;x<=4;x++) for(int z=-1;z<=2;z++) w.setBlockState(ROOT.add(x,-1,z),Blocks.QUARTZ_BLOCK.getDefaultState());
        VehicleStructure design = new VehicleStructure(Arrays.asList(
            new VehicleStructure.Cell(BlockPos.ORIGIN,Blocks.GOLD_BLOCK.getDefaultState(),null),
            new VehicleStructure.Cell(BlockPos.ORIGIN.east(),Blocks.IRON_BLOCK.getDefaultState(),null),
            new VehicleStructure.Cell(BlockPos.ORIGIN.east(2),Blocks.REDSTONE_BLOCK.getDefaultState(),null),
            new VehicleStructure.Cell(BlockPos.ORIGIN.east().up(),com.vandorlabs.blocks.ModBlocks.PILOT_SEAT.getDefaultState(),null)),
                BlockPos.ORIGIN.east().up(),EnumFacing.NORTH,1);
        ItemStack vehicle = new ItemStack(ModItems.DATA_CHIP, 1, 2);
        VehicleChip.write(vehicle,design,"Test tug");
        ItemStack original = vehicle.copy(), catalog = CatalogChipData.masterStack(), card = new ItemStack(ModItems.ACCESS_CARD,2,3);
        NBTTagCompound list = new NBTTagCompound();
        net.minecraft.nbt.NBTTagList tower = new net.minecraft.nbt.NBTTagList();
        tower.appendTag(new net.minecraft.nbt.NBTTagString("synthesis_tower_core"));
        list.setTag("synthesis_tower", tower);
        catalog.getTagCompound().getCompoundTag("Catalog").setTag("Designs", list);
        com.vandorlabs.circuit.CircuitDesign board = new com.vandorlabs.circuit.CircuitDesign();
        for (int i=0; i<16; i++) {
            board.put(i*16+i,Blocks.GOLD_BLOCK.getDefaultState(),ItemStack.EMPTY);
            board.put(i*16+15-i,Blocks.REDSTONE_BLOCK.getDefaultState(),ItemStack.EMPTY);
        }
        ItemStack circuit=com.vandorlabs.circuit.CircuitDesign.blankChip();
        board.store(circuit);
        check(LiveGallery.place(w,player,circuit,ROOT.east(2).down(),EnumFacing.UP,.5f,1,.5f),"circuit placement");
        toggle(w,ROOT.east(2),player);
        check(((PlacedTokenTile)w.getTileEntity(ROOT.east(2))).circuit()!=null,"component projection");
        check(LiveGallery.place(w,player,vehicle,ROOT.down(),EnumFacing.UP,.5f,1,.5f) && vehicle.isEmpty(),"survival consumes one vehicle chip");
        check(LiveGallery.place(w,player,catalog,ROOT.east().down(),EnumFacing.UP,.5f,1,.5f),"catalog placement");
        check(LiveGallery.place(w,player,card,ROOT.west().down(),EnumFacing.UP,.5f,1,.5f) && card.getCount()==1,"one card from stack");
        PlacedTokenTile placed=(PlacedTokenTile)w.getTileEntity(ROOT);
        check(placed.canProject() && !placed.projecting(),"written vehicle starts off");
        toggle(w,ROOT,player);
        toggle(w,ROOT,player);
        check(!placed.projecting(),"second click stops projection");
        toggle(w,ROOT,player);
        toggle(w,ROOT.east(),player);
        check(!((PlacedTokenTile)w.getTileEntity(ROOT.west())).canProject(),"card remains flat");
        NBTTagCompound saved=placed.writeToNBT(new NBTTagCompound());
        PlacedTokenTile restored=new PlacedTokenTile();
        restored.readFromNBT(saved);
        check(restored.projecting() && ItemStack.areItemStacksEqual(original,
                new ItemStack(restored.writeToNBT(new NBTTagCompound()).getCompoundTag("Token"))),"exact design survives save and projection");
        ItemStack display=new ItemStack(placed.getUpdateTag().getCompoundTag("Token"));
        check(!display.getTagCompound().hasKey("VehicleDesign") && display.getTagCompound().hasKey("VehiclePreview",7),"bounded appearance packet");
        BlockPos proof=ROOT.east(3);
        check(LiveGallery.place(w,player,original.copy(),proof.down(),EnumFacing.UP,.5f,1,.5f),"removal fixture");
        w.setBlockToAir(proof.down());
        List<EntityItem> drops=w.getEntitiesWithinAABB(EntityItem.class,new AxisAlignedBB(proof).grow(.5));
        check(drops.size()==1 && ItemStack.areItemStacksEqual(original,drops.get(0).getItem()),"support removal returns exact single programmed chip");
        drops.get(0).setDead();
        w.setBlockState(proof.down(),Blocks.QUARTZ_BLOCK.getDefaultState());
        check(LiveGallery.place(w,player,original.copy(),proof.down(),EnumFacing.UP,.5f,1,.5f),"transport fixture");
        try (AutoCloseable move = VehicleTransfer.atomic(w)) {
            w.setBlockToAir(proof.down());
            check(w.getTileEntity(proof) instanceof PlacedTokenTile,"staged support change keeps the transfer owner");
            w.setBlockToAir(proof);
        }
        check(w.getEntitiesWithinAABB(EntityItem.class,new AxisAlignedBB(proof).grow(.5)).stream().noneMatch(entity -> !entity.isDead),
                "atomic transfer does not also drop a chip");
        player.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);
        player.setGameType(net.minecraft.world.GameType.CREATIVE);
        player.inventory.currentItem=0;
        player.inventory.clear();
        player.sendContainerToPlayer(player.inventoryContainer);
        player.capabilities.allowFlying=true;
        player.capabilities.isFlying=true;
        player.sendPlayerAbilities();
        moveToControls(player);
    }
    private static void moveToControls(EntityPlayerMP player) {
        player.motionX=player.motionY=player.motionZ=0;
        player.connection.setPlayerLocation(entry.x,entry.y,entry.z,0,25);
    }
    static boolean tick(Minecraft mc, File out) throws Exception {
        if (mc.getIntegratedServer()==null || mc.getIntegratedServer().getPlayerList().getPlayers().isEmpty()) return false;
        if (setup==null) {
            setup=mc.getIntegratedServer().addScheduledTask(()->{try { populate(mc.getIntegratedServer().getPlayerList().getPlayers().get(0)); } catch(Exception failure) { throw new IllegalStateException(failure); }});
            return false;
        }
        if (!setup.isDone()) return false;
        setup.get();
        if (++waiting>700) throw new IllegalStateException("Placed tokens stage="+click+" at="+ROOT+" position="+mc.player.getPositionVector()+
                " mode="+mc.playerController.getCurrentGameType()+" slot="+mc.player.inventory.currentItem+" held="+mc.player.getHeldItemMainhand()+
                " tile="+mc.world.getTileEntity(ROOT));
        if(click<2 && mc.player.getPositionVector().squareDistanceTo(entry)>.09) {
            // The initial player synchronization can arrive after the gallery's first teleport.
            if(waiting%20==0)mc.getIntegratedServer().addScheduledTask(()->moveToControls(mc.getIntegratedServer().getPlayerList().getPlayers().get(0)));
            return false;
        }
        if (!(mc.world.getTileEntity(ROOT) instanceof PlacedTokenTile)) return false;
        PlacedTokenTile client=(PlacedTokenTile)mc.world.getTileEntity(ROOT);
        if (client.appearance().isEmpty()) return false;
        if (click<2) {
            if (client.projecting()!=(click==0) || mc.playerController.getCurrentGameType()!=net.minecraft.world.GameType.CREATIVE
                    || mc.player.inventory.currentItem!=0 || !mc.player.getHeldItemMainhand().isEmpty()) return false;
            check(mc.playerController.processRightClickBlock(mc.player,mc.world,ROOT,EnumFacing.UP,
                    new Vec3d(ROOT).addVector(.5,.026,.5),EnumHand.MAIN_HAND)==EnumActionResult.SUCCESS,"real projection packet "+click);
            click++;
            return false;
        }
        if (!client.projecting()) return false;
        if (!GALLERY.tick(mc,out)) return false;
        // The final camera centers the tug over the chip. Exclude the orange chip and the adjacent catalog model.
        java.awt.image.BufferedImage shot=javax.imageio.ImageIO.read(new File(out,"placed-token-vehicle.png"));
        checkWarmMaterials(shot,42,60,"vehicle");
        checkWarmMaterials(shot,0,18,"circuit");
        PlacedTokenOpticsChecks.run(mc,ROOT);
        System.out.println("[vandorlabs][reprolab] placed-tokens PASS placement/stacks, three projectors, real toggle packets, save/load, bounded preview and exact drop");
        return true;
    }
    private static void checkWarmMaterials(java.awt.image.BufferedImage shot,int left,int right,String design) {
        int w=shot.getWidth(),h=shot.getHeight(),materialPixels=0;
        for(int y=30*h/100;y<54*h/100;y++)for(int x=left*w/100;x<right*w/100;x++){
            int color=shot.getRGB(x,y), r=(color>>16)&255, g=(color>>8)&255, b=color&255;
            if(r>45 && 10*r>11*g && 10*r>14*b)materialPixels++;
        }
        check(materialPixels>w*h/20000,"redstone or gold remains colored in projected "+design+": "+materialPixels+" pixels");
    }
}
