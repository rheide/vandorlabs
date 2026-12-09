package com.vandorlabs.client;

import com.vandorlabs.robot.RobotArmTile;
import com.vandorlabs.display.RobotArmPose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;

@net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
public final class RobotArmRenderer extends TileEntitySpecialRenderer<RobotArmTile>{
    @Override public void render(RobotArmTile arm,double x,double y,double z,float partial,int destroy,float alpha){
        RobotArmPose pose=arm.pose();
        Minecraft mc=Minecraft.getMinecraft();
        GlStateManager.pushMatrix();
        try{
            GlStateManager.translate(x,y,z);GlStateManager.scale(1/16f,1/16f,1/16f);
            mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            BufferBuilder buffer=Tessellator.getInstance().getBuffer();
            buffer.begin(7,com.vandorlabs.client.BlockSurfaceFormat.get());
            DisplayArmMesh.robot(buffer,pose,mc.getTextureMapBlocks().getAtlasSprite("vandorlabs:blocks/screen_white"),
                    arm.getWorld().getCombinedLight(arm.getPos(),0));
            Tessellator.getInstance().draw();
            if(!arm.payload().isEmpty()){
                GlStateManager.translate(pose.tip.x,pose.tip.y,pose.tip.z);
                GlStateManager.scale(8,8,8);
                mc.getRenderItem().renderItem(arm.payload(),ItemCameraTransforms.TransformType.NONE);
            }
        }finally{GlStateManager.popMatrix();}
    }
}
