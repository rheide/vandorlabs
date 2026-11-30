package com.vandorlabs.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vandorlabs.neoforge.NativeFlatGlassRenderer;
import com.vandorlabs.neoforge.NativeGlassInstrumentRenderer;
import com.vandorlabs.neoforge.glass.NativeGlassEntity;
import com.vandorlabs.neoforge.vehicle.NativeGroundVehicle;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.*;

/** One prepared publication per draw; terrain owns the default authored rails. */
public final class NativeGlassBlockEntityRenderer implements BlockEntityRenderer<NativeGlassEntity> {
 public NativeGlassBlockEntityRenderer(BlockEntityRendererProvider.Context context){}
 @Override public void render(NativeGlassEntity owner,float partialTick,PoseStack poses,MultiBufferSource buffers,int light,int overlay){
  renderGlass(owner,null,null,poses,buffers,light,overlay);
 }
 public static void renderGlass(NativeGlassEntity owner,NativeGroundVehicle craft,net.minecraft.core.BlockPos local,PoseStack poses,MultiBufferSource buffers,int light,int overlay){
  var bake=NativeFlatGlassRenderer.currentBake();if(bake==null||owner.getLevel()==null)return;
  if(owner.getBlockState().getBlock() instanceof com.vandorlabs.neoforge.glass.NativeCornerGlassBlock corner){
   NativeFlatGlassRenderer.renderCornerAt(bake,owner,corner,poses,buffers,light,overlay);
   return;
  }
  var publication=owner.publication();var pane=NativeFlatGlassRenderer.renderAt(bake,publication.visual(),poses,buffers,light,overlay);
  NativeGlassInstrumentRenderer.render(owner,craft,local,poses,buffers,pane);
 }
}
