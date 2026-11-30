package com.vandorlabs.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vandorlabs.display.DisplayArmGeometry;
import com.vandorlabs.display.DisplayArmGeometry.Vec;
import com.vandorlabs.neoforge.screen.NativeDisplayArmData;
import com.vandorlabs.neoforge.screen.NativeScreenCatalog;
import com.vandorlabs.neoforge.screen.NativeScreenItemSettings;
import com.vandorlabs.neoforge.screen.NativeScreenSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

/** Configured item previews reuse the same arm solids and screen planes at inventory-safe scale. */
final class NativeDisplayArmItemModel extends BakedModelWrapper<BakedModel> {
    private record Key(NativeDisplayArmData data, Direction facing, int housing, int screen, int input) {}
    private static final NativeScreenCatalog CATALOG = NativeScreenCatalog.INSTANCE;
    private final Map<Integer, ProgrammableModel.MaterialSnapshot> materials;
    private final ProgrammableModel.MaterialSnapshot white;
    private final com.google.common.cache.Cache<Key, Selected> cache = com.google.common.cache.CacheBuilder.newBuilder().maximumSize(48).build();
    private final Selected defaults;

    NativeDisplayArmItemModel(BakedModel model, Map<Integer, ProgrammableModel.MaterialSnapshot> materials, TextureAtlasSprite white) {
        super(model);
        this.materials = materials;
        this.white = new ProgrammableModel.MaterialSnapshot(white, 1, 1);
        defaults = new Selected(choices(new CompoundTag()));
    }

    private static Key choices(CompoundTag tag) {
        var settings = NativeScreenSettings.read(tag, CATALOG);
        return new Key(NativeDisplayArmData.read(tag), NativeDisplayArmData.placedFacing(tag, Direction.NORTH), settings.housing().mainTexture,
                settings.primarySurface() >= 0 ? settings.primarySurface() : CATALOG.screenArtwork(settings.scalar().selectedScreen),
                settings.secondarySurface() >= 0 ? settings.secondarySurface() : CATALOG.inputArtwork(settings.scalar().inputPanel));
    }

    private ProgrammableModel.MaterialSnapshot material(int choice) {
        return materials.getOrDefault(choice, materials.getOrDefault(ModernFinishCatalog.storedChoice(choice), white));
    }

    private final ItemOverrides overrides = new ItemOverrides() {
        @Override public BakedModel resolve(BakedModel original, ItemStack stack, net.minecraft.client.multiplayer.ClientLevel level,
                                            net.minecraft.world.entity.LivingEntity user, int seed) {
            try {
                var data = NativeScreenItemSettings.configuration(stack);
                if (data == null) return defaults;
                var key = choices(data);
                var found = cache.getIfPresent(key);
                if (found == null) { found = new Selected(key); cache.put(key, found); }
                return found;
            } catch (IllegalArgumentException invalid) { return defaults; }
        }
    };

    @Override public ItemOverrides getOverrides() { return overrides; }
    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) { return defaults.getQuads(state,side,random); }

    private final class Selected extends BakedModelWrapper<BakedModel> {
        private final List<BakedQuad> quads;
        private final ItemTransforms transforms;

        Selected(Key key) {
            super(NativeDisplayArmItemModel.this.originalModel);
            var arm = DisplayArmGeometry.create(Direction.UP.get3DDataValue(), key.facing.get3DDataValue(), key.data.pose(), key.data.small());
            var result = new ArrayList<BakedQuad>();
            for (var box : arm.boxes) {
                var axes = new Vec[]{box.xAxis, box.yAxis, box.zAxis};
                var corners = box.corners();
                var sprite = box.kind == DisplayArmGeometry.HOUSING ? material(key.housing) : white;
                for (int face = 0; face < 6; face++) {
                    var normal = axes[face / 2].scale(face % 2 == 0 ? -1 : 1);
                    var indices = DisplayArmGeometry.FACES[face];
                    result.add(quad(new Vec[]{corners[indices[0]],corners[indices[1]],corners[indices[2]],corners[indices[3]]},
                            normal,sprite,NativeDisplayArmMesh.TINT[box.kind],false));
                }
            }
            for (int slot = 0; slot < 2; slot++) if (arm.hasSurface(slot)) {
                var surface = arm.surface(slot);
                var points = new Vec[4];
                for (int v = 0; v < points.length; v++) {
                    var pixel = surface.vertices[v];
                    points[v] = arm.display.point(pixel.x,pixel.y,pixel.z);
                }
                var normal = arm.display.yAxis.scale(surface.ny).add(arm.display.zAxis.scale(surface.nz));
                result.add(quad(points,normal,material(slot==0?key.screen:key.input),0xffffff,slot==0));
            }
            quads = List.copyOf(result);
            transforms = NativeItemPadding.fit(this,originalModel.getTransforms());
        }

        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random) { return side==null?quads:List.of(); }
        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,
                net.neoforged.neoforge.client.model.data.ModelData data,net.minecraft.client.renderer.RenderType layer) { return getQuads(state,side,random); }
        @Override public List<BakedModel> getRenderPasses(ItemStack stack,boolean fabulous) { return List.of(this); }
        @Override public ItemTransforms getTransforms() { return transforms; }
        @Override public BakedModel applyTransform(ItemDisplayContext context,PoseStack pose,boolean left) { transforms.getTransform(context).apply(left,pose);return this; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
        @Override public boolean useAmbientOcclusion() { return false; }
    }

    private static BakedQuad quad(Vec[] points,Vec normal,ProgrammableModel.MaterialSnapshot material,int tint,boolean reverse) {
        int[] data = new int[32];
        int color = 0xff000000 | (tint & 255) << 16 | (tint & 0xff00) | tint >> 16;
        int normals = (byte)(normal.x*127)&255 | ((byte)(normal.y*127)&255)<<8 | ((byte)(normal.z*127)&255)<<16;
        var sprite = material.sprite();
        for (int i=0;i<4;i++) {
            var point=points[i];int at=i*8;
            data[at]=Float.floatToRawIntBits((float)point.x/16);
            data[at+1]=Float.floatToRawIntBits((float)point.y/16);
            data[at+2]=Float.floatToRawIntBits((float)point.z/16);
            data[at+3]=color;
            data[at+4]=Float.floatToRawIntBits(sprite.getU((i==0||i==3)==reverse?material.usedU():0));
            data[at+5]=Float.floatToRawIntBits(sprite.getV(i<2?0:material.usedV()));
            data[at+7]=normals;
        }
        return new BakedQuad(data,-1,Direction.getNearest(normal.x,normal.y,normal.z),sprite,true,false);
    }
}
