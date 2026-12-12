package com.vandorlabs.machines;

/** Shared recipe cost shown by browsers and consumed by both platform runtimes. */
public final class SynthesisRecipePolicy {
    public static final int REQUIRED_RF = 8000;
    public static final int MINIMUM_TICKS = 400;
    public static final int RF_PER_TICK = REQUIRED_RF / MINIMUM_TICKS;
    public static final int CORE_RF = 2 * REQUIRED_RF;
    public static final int CORE_TICKS = CORE_RF / RF_PER_TICK;
    public static int requiredRf(String machine,String recipe){
        if (!"synthesis_tower".equals(machine)) return REQUIRED_RF;
        // Each key is the registry path of the output block, including scanned Vandor designs.
        switch (BuilderRecipeCatalog.canonical(recipe)) {
            case "synthesis_tower_core": return CORE_RF;
            case "assembly_press_core": return CORE_RF;
            case "enclosed_gantry_core": return CORE_RF;
            case "circuit_builder_core": return CORE_RF;
            case "standalone_antenna_core": return CORE_RF;
            case "standalone_dish_core": return CORE_RF;
            case "vector_fold_array_core": return CORE_RF;
            case "meridian_drive_core": return CORE_RF;
            case "longburn_drive_core": return CORE_RF;
            case "oculus_drive_core": return CORE_RF;
            default: return REQUIRED_RF;
        }
    }
    public static int minimumTicks(String machine,String recipe){return 1+(requiredRf(machine,recipe)-1)/rfPerTick(machine);}
    public static int minimumTicks(String machine){return "circuit_builder".equals(machine)||"assembly_press".equals(machine)||"enclosed_gantry".equals(machine)?200:MINIMUM_TICKS;}
    public static int rfPerTick(String machine){return REQUIRED_RF/minimumTicks(machine);}
    private SynthesisRecipePolicy() {}
}
