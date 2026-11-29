package com.vandorlabs.client;

import com.vandorlabs.blocks.DoorChunkState;
import java.util.Collections;
import java.util.List;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.property.IExtendedBlockState;

/** Emits a resting Configurable Space Door's prepared geometry into its chunk section. */
public final class DoorChunkModel implements IBakedModel {
    private final IBakedModel delegate;
    public DoorChunkModel(IBakedModel delegate){this.delegate=delegate;}
    @SuppressWarnings("unchecked")
    @Override public List<BakedQuad> getQuads(IBlockState state,EnumFacing side,long seed){
        if(side==null&&state instanceof IExtendedBlockState){
            DoorChunkState prepared=((IExtendedBlockState)state).getValue(DoorChunkState.PROPERTY);
            if(prepared!=null){
                Object layer=net.minecraftforge.client.MinecraftForgeClient.getRenderLayer()==net.minecraft.util.BlockRenderLayer.TRANSLUCENT?prepared.translucent:prepared.mesh;
                return layer==null?Collections.<BakedQuad>emptyList():(List<BakedQuad>)layer;
            }
        }
        return delegate.getQuads(state,side,seed);
    }
    @Override public boolean isAmbientOcclusion(){return false;}
    @Override public boolean isGui3d(){return delegate.isGui3d();}
    @Override public boolean isBuiltInRenderer(){return false;}
    @Override public TextureAtlasSprite getParticleTexture(){return delegate.getParticleTexture();}
    @Override public ItemCameraTransforms getItemCameraTransforms(){return delegate.getItemCameraTransforms();}
    @Override public ItemOverrideList getOverrides(){return delegate.getOverrides();}
}
