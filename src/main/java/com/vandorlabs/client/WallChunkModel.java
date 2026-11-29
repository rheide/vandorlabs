package com.vandorlabs.client;

import com.vandorlabs.blocks.WallChunkState;
import java.util.List;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.property.IExtendedBlockState;

/** Emits a prepared plain flat Programmable Wall into its chunk section. */
public final class WallChunkModel implements IBakedModel {
    private final IBakedModel delegate;
    public WallChunkModel(IBakedModel delegate){this.delegate=delegate;}
    @SuppressWarnings("unchecked")
    @Override public List<BakedQuad> getQuads(IBlockState state,EnumFacing side,long seed){
        if(side==null&&state instanceof IExtendedBlockState){
            WallChunkState prepared=((IExtendedBlockState)state).getValue(WallChunkState.PROPERTY);
            if(prepared!=null)return (List<BakedQuad>)prepared.mesh;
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
