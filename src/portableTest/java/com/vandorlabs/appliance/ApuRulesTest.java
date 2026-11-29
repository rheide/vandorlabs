package com.vandorlabs.appliance;

/** APU generation, activation and levels. */
public final class ApuRulesTest {
    public static void main(String[] args){
        need(ApuRules.OUTPUT_RF_PER_TICK>=4*20,"one APU runs a Survey Dish (20 RF/t) with room to recharge batteries");
        need(ApuRules.GENERATION_RF_PER_TICK>ApuRules.OUTPUT_RF_PER_TICK,"generation can keep up with full output");
        need(ApuRules.enabled(ApuRules.ALWAYS,false)&&ApuRules.enabled(ApuRules.REDSTONE_ON,true)&&!ApuRules.enabled(ApuRules.REDSTONE_ON,false)
                &&ApuRules.enabled(ApuRules.REDSTONE_OFF,false)&&!ApuRules.enabled(ApuRules.REDSTONE_OFF,true)&&!ApuRules.enabled(ApuRules.OFF,false),"activation modes");
        need(ApuRules.generation(true,0,1)==ApuRules.GENERATION_RF_PER_TICK&&ApuRules.generation(true,ApuRules.ENERGY_CAPACITY-10,5)==10
                &&ApuRules.generation(true,0,0)==0&&ApuRules.generation(false,0,100)==0,"generation is bounded by rate, space and fuel");
        need(ApuRules.burnMicro(ApuRules.RF_PER_MB,1000000)==1000000,"400 RF burns one millibucket");
        need(ApuRules.level(0,100)==0&&ApuRules.level(1,100)==1&&ApuRules.level(100,100)==15,"levels");
        need(ApuRules.minutesAtFullOutput(ApuRules.TANK_MB)>15,"a full tank lasts over a quarter of an hour at full output: "+ApuRules.minutesAtFullOutput(ApuRules.TANK_MB));
        need(ApuRules.clampMode(9)==ApuRules.ALWAYS&&"Off".equals(ApuRules.modeLabel(ApuRules.OFF)),"mode labels");
        System.out.println("ApuRulesTest PASS");
    }
    private static void need(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
