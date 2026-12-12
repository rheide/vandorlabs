package com.vandorlabs.circuit;


import com.vandorlabs.items.ConfigurationAccess;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public final class MultiplexerContainer extends Container {
    public final MultiplexerTile tile;

    private MultiplexerContainer(MultiplexerTile tile){this.tile=tile;}

    public static MultiplexerContainer at(EntityPlayer player,World world,BlockPos pos){
        if(!world.isBlockLoaded(pos)||!ConfigurationAccess.canEditDialog(player,world,pos))return null;
        TileEntity raw=world.getTileEntity(pos);
        return raw instanceof MultiplexerTile?new MultiplexerContainer((MultiplexerTile)raw):null;
    }

    @Override public boolean canInteractWith(EntityPlayer player){
        return !tile.isInvalid()&&ConfigurationAccess.canEditDialog(player,tile.getWorld(),tile.getPos())
                &&tile.getWorld().getTileEntity(tile.getPos())==tile;
    }
    @Override public boolean enchantItem(EntityPlayer player,int pin){
        if(player.openContainer!=this||!canInteractWith(player)||pin<0||pin>=8)return false;
        tile.test(pin);
        return true;
    }
}
