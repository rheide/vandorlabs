package com.vandorlabs.client.constructors;

import com.vandorlabs.blocks.FrameMachineDesign;
import com.vandorlabs.client.TurntableRenderState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;

/** Shared catalog/machine preview. Core blueprints show the finished structure; other recipes show their item. */
public final class BuilderRecipePreview {
    private static final java.util.LinkedHashMap<String,Preview> CACHE=new java.util.LinkedHashMap<>(16,.75F,true);
    private static final class Preview {final FrameMachineDesign structure;final ItemStack stack;final String label;Preview(String id){FrameMachineDesign found=null;for(FrameMachineDesign spec:FrameMachineDesign.all())if(spec.block.equals(id)){found=spec;break;}structure=found;stack=new ItemStack(Item.REGISTRY.getObject(new ResourceLocation("vandorlabs:"+id)));label=stack.getDisplayName();}}
    private static Preview preview(String id){Preview found=CACHE.get(id);if(found==null){found=new Preview(id);CACHE.put(id,found);if(CACHE.size()>128)CACHE.remove(CACHE.keySet().iterator().next());}return found;}
    private static final java.util.WeakHashMap<ItemStack,Template> TEMPLATES=new java.util.WeakHashMap<>();
    private static final class Template {final net.minecraft.nbt.NBTTagCompound tag;final ItemStack stack;Template(ItemStack chip){tag=chip.getTagCompound();stack=com.vandorlabs.machines.BlockRecipeData.read(chip);}}
    private static ItemStack template(ItemStack chip){Template found=TEMPLATES.get(chip);if(found==null||found.tag!=chip.getTagCompound()){if(TEMPLATES.size()>=128)TEMPLATES.clear();found=new Template(chip);TEMPLATES.put(chip,found);}return found.stack;}
    public static double extent(String blueprint,ItemStack chip){return com.vandorlabs.machines.BlockRecipeData.ID.equals(blueprint)?(template(chip).isEmpty()?1:Math.max(.001,BuilderItemGeometry.get(template(chip)).fixed.diagonal())):extent(blueprint);}
    public static String label(String blueprint,ItemStack chip){return com.vandorlabs.machines.BlockRecipeData.ID.equals(blueprint)?template(chip).isEmpty()?"Unavailable block recipe":template(chip).getDisplayName():label(blueprint);}
    public static void render(String blueprint,ItemStack chip,float angle){draw(blueprint,chip,angle,false);}
    public static void clear(){CACHE.clear();TEMPLATES.clear();BuilderItemGeometry.clear();BuilderFabricationVoxels.clear();BuilderFabricationMotion.clear();}
    public static FrameMachineDesign structure(String blueprint){return preview(blueprint).structure;}
    public static double extent(String blueprint){FrameMachineDesign spec=structure(blueprint);return spec==null?Math.max(.001,BuilderItemGeometry.get(preview(blueprint).stack).fixed.diagonal()):Math.sqrt(spec.width*spec.width+spec.height*spec.height+spec.depth*spec.depth);}
    public static String label(String blueprint){return preview(blueprint).label;}
    public static void render(String blueprint,float angle){draw(blueprint,ItemStack.EMPTY,angle,false);}
    /** Retain the emitter's blend while applying exactly the catalog item's usual fixed transform. */
    public static void project(String blueprint,ItemStack chip,float angle){draw(blueprint,chip,angle,true);}
    private static void draw(String blueprint,ItemStack chip,float angle,boolean projection){
        if(com.vandorlabs.machines.BlockRecipeData.ID.equals(blueprint)) {
            renderItem(template(chip),angle,projection);
            return;
        }
        Preview model=preview(blueprint);
        if(model.structure!=null) SynthesisDesignPreview.render(model.structure.design,angle);
        else renderItem(model.stack,angle,projection);
    }
    public static void renderItem(ItemStack stack,float angle){renderItem(stack,angle,false);}
    private static void renderItem(ItemStack stack,float angle,boolean projection) {
        if(stack.isEmpty())return;
        GlStateManager.pushMatrix();
        try(TurntableRenderState saved=new TurntableRenderState()){
            GlStateManager.rotate(angle,0,1,0);
            BuilderItemGeometry.Bounds bounds=BuilderItemGeometry.get(stack).fixed;
            if(bounds.valid())GlStateManager.translate(-bounds.center(0),-bounds.center(1),-bounds.center(2));
            GlStateManager.color(1,1,1,1);
            Minecraft mc=Minecraft.getMinecraft();
            if(projection) {
                mc.getTextureManager().bindTexture(net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
                GlStateManager.enableRescaleNormal();
                net.minecraft.client.renderer.block.model.IBakedModel model=mc.getRenderItem().getItemModelWithOverrides(stack,null,null);
                model=net.minecraftforge.client.ForgeHooksClient.handleCameraTransforms(model,ItemCameraTransforms.TransformType.FIXED,false);
                mc.getRenderItem().renderItem(stack,model);
            } else mc.getRenderItem().renderItem(stack,ItemCameraTransforms.TransformType.FIXED);
        } finally {GlStateManager.popMatrix();}
    }
    private BuilderRecipePreview(){}
}
