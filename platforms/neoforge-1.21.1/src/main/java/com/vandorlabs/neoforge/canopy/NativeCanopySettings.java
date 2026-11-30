package com.vandorlabs.neoforge.canopy;

import com.vandorlabs.neoforge.ModernHousingTags;
import com.vandorlabs.persistence.CanopySettingsData;
import net.minecraft.nbt.CompoundTag;

/** World-free canopy settings. Failed or unknown owner NBT stays outside this render-safe value. */
public record NativeCanopySettings(CanopySettingsData data) {
    public NativeCanopySettings { java.util.Objects.requireNonNull(data); }
    public static boolean validMaterial(int material) {
        return material==-1||com.vandorlabs.screen.VehicleInstrument.flightFace(material)
                ||com.vandorlabs.neoforge.ModernFinishCatalog.validChoice(material);
    }
    public boolean supportsGlazing(String kind) {
        boolean displays=com.vandorlabs.canopy.CanopyGlazing.supportsDisplays(kind);
        return validMaterial(data.material)
                && (displays||!com.vandorlabs.screen.VehicleInstrument.flightFace(data.material))
                && (data.side==null||displays&&validMaterial(data.side.material));
    }
    public static NativeCanopySettings fresh() { return new NativeCanopySettings(CanopySettingsData.fresh()); }
    public static NativeCanopySettings read(CompoundTag tag) {
        return new NativeCanopySettings(CanopySettingsData.read(new ModernHousingTags(tag)));
    }
    public void write(CompoundTag tag) {
        if(data.side==null){
            tag.remove("CanopySideMaterial");
            tag.remove("CanopySideShade");
            tag.remove("CanopySideTint");
            tag.remove("CanopySideTextureLayout");
        }
        data.write(new ModernHousingTags(tag));
    }
}
