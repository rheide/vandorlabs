package com.vandorlabs.container;

import com.vandorlabs.tiles.TileEntityAPU;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;

/** No slots; mirrors the APU's live fuel, energy, inlet and running state to the dialog. */
public final class ContainerAPU extends Container {
    public final TileEntityAPU tile;
    private int fuel=-1,energy=-1,flags=-1;
    /** Client copies. */
    public int clientFuel,clientEnergy,clientFlags;
    public ContainerAPU(TileEntityAPU tile){this.tile=tile;clientFuel=tile.fuel();clientEnergy=tile.energy();clientFlags=flags(tile);}
    private static int flags(TileEntityAPU tile){return (tile.inletConnected()?1:0)|(tile.running()?2:0);}
    @Override public boolean canInteractWith(EntityPlayer player){
        return tile.getWorld()!=null&&tile.getWorld().getTileEntity(tile.getPos())==tile&&player.getDistanceSq(tile.getPos())<=64
                &&(tile.getWorld().isRemote||com.vandorlabs.items.ConfigurationAccess.canEditDialog(player,tile.getWorld(),tile.getPos()));
    }
    @Override public void detectAndSendChanges(){
        super.detectAndSendChanges();
        int nextFuel=tile.fuel(),nextEnergy=tile.energy(),nextFlags=flags(tile);
        for(IContainerListener listener:listeners){
            if(nextFuel!=fuel)listener.sendWindowProperty(this,0,nextFuel);
            if(nextEnergy!=energy)listener.sendWindowProperty(this,1,nextEnergy);
            if(nextFlags!=flags)listener.sendWindowProperty(this,2,nextFlags);
        }
        fuel=nextFuel;energy=nextEnergy;flags=nextFlags;
    }
    @Override public void updateProgressBar(int id,int value){if(id==0)clientFuel=value;else if(id==1)clientEnergy=value;else if(id==2)clientFlags=value;}
}
