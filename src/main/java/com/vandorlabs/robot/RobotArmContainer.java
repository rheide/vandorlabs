package com.vandorlabs.robot;

import com.vandorlabs.display.RobotArmPose;
import com.vandorlabs.items.ConfigurationAccess;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Vanilla window-button actions apply one field at a time, including for simultaneous editors. */
public final class RobotArmContainer extends Container {
    public static final int SET_JOINTS=0, SET_LENGTH=16, SET_STYLE=48;
    public static final int TYPE=52,SAVE_START=64,SAVE_END=65,RECALL_START=66,RECALL_END=67,ACTIVATION=68,DEPLOYMENT=71;
    public final RobotArmTile tile;

    private RobotArmContainer(RobotArmTile tile){this.tile=tile;}

    public static RobotArmContainer at(EntityPlayer player,World world,BlockPos pos){
        if(!world.isBlockLoaded(pos)||!ConfigurationAccess.canEditDialog(player,world,pos))return null;
        TileEntity raw=world.getTileEntity(pos);
        return raw instanceof RobotArmTile?new RobotArmContainer((RobotArmTile)raw):null;
    }

    @Override public boolean canInteractWith(EntityPlayer player){
        return !tile.isInvalid()&&ConfigurationAccess.canEditDialog(player,tile.getWorld(),tile.getPos())
                &&tile.getWorld().getTileEntity(tile.getPos())==tile;
    }
    @Override public boolean enchantItem(EntityPlayer player,int action){
        if(player.openContainer!=this||!canInteractWith(player))return false;
        if(action>=SAVE_START)return tile.control(action);
        if(tile.activation()!=0&&action<SET_STYLE)return false;
        if(action>=TYPE&&action<TYPE+tile.joints()*3)tile.select((action-TYPE)/3,(action-TYPE)%3);
        else if(action>=SET_JOINTS+RobotArmPose.MIN_JOINTS&&action<=SET_JOINTS+RobotArmPose.MAX_JOINTS)
            tile.configure(action-SET_JOINTS,tile.length(),tile.style());
        else if(action>=SET_LENGTH+RobotArmPose.MIN_LENGTH&&action<=SET_LENGTH+RobotArmPose.MAX_LENGTH)
            tile.configure(tile.joints(),action-SET_LENGTH,tile.style());
        else if(action>=SET_STYLE+RobotArmPose.FOUNDRY&&action<=SET_STYLE+RobotArmPose.CYBER)
            tile.configure(tile.joints(),tile.length(),action-SET_STYLE);
        else return false;
        return true;
    }
}
