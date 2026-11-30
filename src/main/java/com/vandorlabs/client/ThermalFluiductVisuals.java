package com.vandorlabs.client;

import com.vandorlabs.tiles.TileEntityConstructor;
import com.vandorlabs.tiles.TileEntityConstructorPart;
import com.vandorlabs.vehicle.VehicleWorld;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;

/** Build the same six model connections normally delivered by Thermal's native tile packet. */
final class ThermalFluiductVisuals {
    private static Access access;

    static void prepare(VehicleWorld view,TileEntity duct){
        if(!duct.getClass().getName().startsWith("cofh.thermaldynamics.duct.tiles.TileDuctFluid"))return;
        try{
            if(access==null)access=new Access(duct.getClass().getClassLoader());
            access.prepare(view,duct);
        }catch(RuntimeException|Error failed){
            throw failed;
        }catch(Throwable failed){
            throw new IllegalStateException("Cannot initialize carried Thermal Fluiduct connections",failed);
        }
    }

    private static final class Access {
        private final Class<?> holder,visualType;
        private final MethodHandle units,attachment,attachmentShape,connection,allowTransfer,blocked;
        private final MethodHandle cacheSide,unitShape,priority,saveVisuals;
        private final Object none,tileConnection;

        Access(ClassLoader loader)throws ReflectiveOperationException {
            Class<?> tile=Class.forName("cofh.thermaldynamics.duct.tiles.TileGrid",false,loader);
            Class<?> unit=Class.forName("cofh.thermaldynamics.duct.tiles.DuctUnit",false,loader);
            Class<?> part=Class.forName("cofh.thermaldynamics.duct.Attachment",false,loader);
            Class<?> sideType=Class.forName("cofh.thermaldynamics.duct.ConnectionType",false,loader);
            holder=Class.forName("cofh.thermaldynamics.duct.tiles.IDuctHolder",false,loader);
            visualType=Class.forName("cofh.thermaldynamics.block.BlockDuct$ConnectionType",false,loader);
            MethodHandles.Lookup lookup=MethodHandles.publicLookup();
            units=lookup.findVirtual(tile,"getDuctUnits",MethodType.methodType(Iterable.class));
            attachment=lookup.findVirtual(tile,"getAttachment",MethodType.methodType(part,int.class));
            attachmentShape=lookup.findVirtual(part,"getNeighborType",MethodType.methodType(visualType));
            connection=lookup.findVirtual(tile,"getConnectionType",MethodType.methodType(sideType,int.class));
            allowTransfer=lookup.findGetter(sideType,"allowTransfer",boolean.class);
            blocked=lookup.findVirtual(holder,"isSideBlocked",MethodType.methodType(boolean.class,int.class));
            cacheSide=lookup.findVirtual(unit,"handleTileSideUpdate",MethodType.methodType(void.class,TileEntity.class,holder,byte.class,sideType));
            unitShape=lookup.findVirtual(unit,"getRenderConnectionType",MethodType.methodType(visualType,int.class));
            priority=lookup.findStatic(visualType,"getPriority",MethodType.methodType(visualType,visualType,visualType));
            saveVisuals=lookup.findSetter(tile,"clientConnections",Array.newInstance(visualType,0).getClass());
            none=constant(visualType,"NONE");
            tileConnection=constant(visualType,"TILE_CONNECTION");
        }

        void prepare(VehicleWorld view,TileEntity duct)throws Throwable{
            Object[] faces=(Object[])Array.newInstance(visualType,6);
            Iterable<?> installedUnits=(Iterable<?>)units.invoke(duct);
            for(EnumFacing side:EnumFacing.VALUES){
                int index=side.getIndex();
                Object part=attachment.invoke(duct,index);
                if(part!=null){
                    faces[index]=attachmentShape.invoke(part);
                    continue;
                }
                TileEntity next=view.getTileEntity(duct.getPos().offset(side));
                Object otherDuct=holder.isInstance(next)?next:null;
                if(otherDuct!=null&&(boolean)blocked.invoke(otherDuct,side.getOpposite().getIndex())){
                    otherDuct=null;
                    next=null;
                }
                Object allowed=connection.invoke(duct,index);
                Object shape=none;
                // Thermal's unit-level method updates only local side caches. No grid or packet is created.
                for(Object unit:installedUnits){
                    cacheSide.invoke(unit,next,otherDuct,(byte)index,allowed);
                    shape=priority.invoke(shape,unitShape.invoke(unit,index));
                }
                if(shape==none&&(boolean)allowTransfer.invoke(allowed)&&maxwellInlet(view,next,side.getOpposite()))
                    shape=tileConnection;
                faces[index]=shape;
            }
            saveVisuals.invoke(duct,faces);
        }
    }

    private static Object constant(Class<?> type,String name){
        for(Object value:type.getEnumConstants())if(((Enum<?>)value).name().equals(name))return value;
        throw new IllegalArgumentException("Unknown Thermal Fluiduct face "+name);
    }

    // The real fuel capability is deliberately server-only. Read the formed inlet's position for rendering.
    private static boolean maxwellInlet(VehicleWorld view,TileEntity tile,EnumFacing face){
        if(!(tile instanceof TileEntityConstructorPart))return false;
        TileEntity raw=view.getTileEntity(((TileEntityConstructorPart)tile).owner());
        if(!(raw instanceof TileEntityConstructor))return false;
        TileEntityConstructor drive=(TileEntityConstructor)raw;
        return drive.maxwell()&&drive.formed()&&tile.getPos().equals(drive.maxwellPort(face));
    }

    private ThermalFluiductVisuals(){}
}
