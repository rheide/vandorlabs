package com.vandorlabs.appliance;

/**
 * Auxiliary Power Unit rules: a small fuel tank feeds a generator that keeps an RF buffer topped up. One APU
 * comfortably runs a Survey Dish (20 RF/t) and still recharges Battery Modules.
 */
public final class ApuRules {
    public static final int TANK_MB=4000,ENERGY_CAPACITY=20000;
    /** RF made from one millibucket of fuel. */
    public static final int RF_PER_MB=400;
    /** Highest generation into the buffer, and highest delivery out of it, per tick. */
    public static final int GENERATION_RF_PER_TICK=120,OUTPUT_RF_PER_TICK=80;
    public static final int ALWAYS=0,REDSTONE_ON=1,REDSTONE_OFF=2,OFF=3,MODES=4;
    private static final String[] LABELS={"Always","Redstone ON","Redstone OFF","Off"};

    private ApuRules(){}

    public static String modeLabel(int mode){return LABELS[clampMode(mode)];}
    public static int clampMode(int mode){return mode<0||mode>=MODES?ALWAYS:mode;}
    /** Whether the generator may run for this mode and effective redstone signal. */
    public static boolean enabled(int mode,boolean signal){
        switch(clampMode(mode)){case REDSTONE_ON:return signal;case REDSTONE_OFF:return !signal;case OFF:return false;default:return true;}
    }
    /** RF to generate this tick: up to the generation rate and the space left in the buffer, if fuel remains. */
    public static int generation(boolean enabled,int energy,int fuelMb){
        if(!enabled||fuelMb<=0)return 0;
        return Math.max(0,Math.min(GENERATION_RF_PER_TICK,ENERGY_CAPACITY-energy));
    }
    /** Fuel burned for {@code rf} generated, in millionths of a millibucket. */
    public static long burnMicro(int rf,int microPerMb){return (long)rf*microPerMb/RF_PER_MB;}
    /** Comparator-style level, 0 when empty and 1 to 15 otherwise. */
    public static int level(int amount,int capacity){return amount<=0?0:Math.min(15,1+(int)(14L*amount/capacity));}
    /** Minutes of fuel at full output. */
    public static double minutesAtFullOutput(int fuelMb){return fuelMb*(double)RF_PER_MB/OUTPUT_RF_PER_TICK/20/60;}
}
