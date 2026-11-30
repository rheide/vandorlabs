package com.vandorlabs.neoforge;
import com.mojang.blaze3d.vertex.PoseStack;
import com.vandorlabs.neoforge.programmer.NativeProgrammerJournalView;
import com.vandorlabs.neoforge.programmer.client.NativeProgrammerJournalFrame;
import com.vandorlabs.programmer.JournalOverlay;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
/** Programmer's prepared Input/Output journal, relative to the oriented model minimum origin. */
public final class NativeProgrammerJournalRenderer {
 private final NativeScreenJournalRenderer canvas;
 private final NativeProgrammerCatalogRenderer catalog;
 private final org.joml.Matrix4f frame=new org.joml.Matrix4f();
 public NativeProgrammerJournalRenderer(Font font,NativeFlatWallModel.Bake materials){
  canvas=new NativeScreenJournalRenderer(font,materials);
  catalog=new NativeProgrammerCatalogRenderer(font);
 }
 public void render(NativeProgrammerJournalView view,Direction facing,PoseStack poses,MultiBufferSource buffers){
  if(view==null)return;
  var local=NativeProgrammerJournalFrame.matrix(facing);
  canvas.render(view.overlay(),JournalOverlay.MIN_HEIGHT,local,poses,buffers,0x00F000F0,view.enchanting);
  if(view.catalog!=null&&!view.catalog.designs.isEmpty())
   catalog.render(view.catalog,view.page,frame.set(poses.last().pose()).mul(local),buffers);
 }
 public long retainedBytes(){return canvas.retainedBytes();}
 public long builds(){return canvas.builds();}
 public void clear(){canvas.clear();}
}
