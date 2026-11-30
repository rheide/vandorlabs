package com.vandorlabs.copier.core;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Copy translations keep the APU's activation and both telemetry banks on the copied network. */
public final class CopyChannelFieldsTest {
    private static int checks;
    private static void need(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}

    public static void main(String[] ignored){
        Tag apu=new Tag();
        int[] activation={0,1,47},power={2,91},fuel={Integer.MAX_VALUE-100};
        apu.putIntArray("ApuReceive",activation);
        apu.putIntArray("ApuRfChannels",power);
        apu.putIntArray("ApuFuelChannels",fuel);
        apu.putInt("ApuEnergy",12500);
        apu.putInt("ApuMode",2);
        int[] privateChannels={17,23};
        Map<String,Object> opaque=new HashMap<>();
        opaque.put("ApuReceive",privateChannels);
        apu.values.put("ForgeCaps",opaque);
        apu.putIntArray("LatchedLevels",new int[]{0,3,15});

        CopyChannelFields.shift(apu,100);
        need(Arrays.equals(apu.getIntArray("ApuReceive"),new int[]{0,101,147}),"APU activation follows copied controls, preserving disconnected zero");
        need(Arrays.equals(apu.getIntArray("ApuRfChannels"),new int[]{102,191}),"APU power telemetry follows copied displays");
        need(Arrays.equals(apu.getIntArray("ApuFuelChannels"),new int[]{Integer.MAX_VALUE}),"APU fuel telemetry includes the maximum enabled channel");
        need(Arrays.equals(activation,new int[]{0,1,47})&&Arrays.equals(power,new int[]{2,91})&&Arrays.equals(fuel,new int[]{Integer.MAX_VALUE-100}),"translation owns a new bank even if the adapter returns its original array");
        need(apu.getInt("ApuEnergy")==12500&&apu.getInt("ApuMode")==2,"copy increment does not alter stored power or activation mode");
        need(apu.values.get("ForgeCaps")==opaque&&opaque.get("ApuReceive")==privateChannels&&Arrays.equals(privateChannels,new int[]{17,23}),"opaque capability payloads are never traversed");
        need(Arrays.equals(apu.getIntArray("LatchedLevels"),new int[]{0,3,15}),"signal levels are not channel addresses");
        CopyChannelFields.shift(apu,-100);
        need(Arrays.equals(apu.getIntArray("ApuReceive"),activation)&&Arrays.equals(apu.getIntArray("ApuRfChannels"),power)&&Arrays.equals(apu.getIntArray("ApuFuelChannels"),fuel),"negative translation restores all three independent banks");

        Tag absent=new Tag();
        absent.putString("ApuReceive","opaque legacy value");
        CopyChannelFields.shift(absent,1);
        need(absent.values.size()==1&&"opaque legacy value".equals(absent.getString("ApuReceive")),"absent and differently typed fields are not rewritten");
        for(String key:new String[]{"ApuReceive","ApuRfChannels","ApuFuelChannels"}){
            for(int[] bounds:new int[][]{{Integer.MAX_VALUE,1},{1,-1},{-1,1}}){
                Tag invalid=new Tag();int[] original={bounds[0]};invalid.putIntArray(key,original);
                boolean refused=false;
                try{CopyChannelFields.shift(invalid,bounds[1]);}catch(IllegalArgumentException expected){refused=true;}
                need(refused,"out-of-range APU translation must refuse: "+key);
                need(invalid.values.get(key)==original&&original[0]==bounds[0],"refused bank is not partially rewritten");
            }
            Tag zero=new Tag();int[] original={1,9};zero.putIntArray(key,original);CopyChannelFields.shift(zero,0);
            need(zero.values.get(key)==original,"zero increment preserves the original bank");
        }
        System.out.println("Copy channel fields PASS "+checks+" checks (APU activation/telemetry/zero/bounds/opaque ownership)");
    }

    private static final class Tag implements CopyChannelFields.Tag {
        final Map<String,Object> values=new HashMap<>();
        @Override public boolean contains(String key){return values.containsKey(key);}
        @Override public boolean containsInt(String key){return values.get(key) instanceof Integer;}
        @Override public boolean containsBoolean(String key){return values.get(key) instanceof Boolean;}
        @Override public boolean containsString(String key){return values.get(key) instanceof String;}
        @Override public boolean containsIntArray(String key){return values.get(key) instanceof int[];}
        @Override public String getString(String key){Object value=values.get(key);return value instanceof String?(String)value:"";}
        @Override public int getInt(String key){Object value=values.get(key);return value instanceof Integer?(Integer)value:0;}
        @Override public long getLong(String key){Object value=values.get(key);return value instanceof Long?(Long)value:0;}
        @Override public double getDouble(String key){Object value=values.get(key);return value instanceof Double?(Double)value:0;}
        @Override public boolean getBoolean(String key){return Boolean.TRUE.equals(values.get(key));}
        @Override public int[] getIntArray(String key){Object value=values.get(key);return value instanceof int[]?(int[])value:new int[0];}
        @Override public void putString(String key,String value){values.put(key,value);}
        @Override public void putInt(String key,int value){values.put(key,value);}
        @Override public void putLong(String key,long value){values.put(key,value);}
        @Override public void putDouble(String key,double value){values.put(key,value);}
        @Override public void putBoolean(String key,boolean value){values.put(key,value);}
        @Override public void putIntArray(String key,int[] value){values.put(key,value);}
    }
    private CopyChannelFieldsTest(){}
}
