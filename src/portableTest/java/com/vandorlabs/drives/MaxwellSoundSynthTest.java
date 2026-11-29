package com.vandorlabs.drives;

/** The procedural Maxwell Drive sound is bounded, spools with throttle, and differs by variant, tone and size. */
public final class MaxwellSoundSynthTest {
    public static void main(String[] args){
        for(int variant=MaxwellSoundSynth.ROCKET;variant<=MaxwellSoundSynth.SCIFI;variant++){
            MaxwellSoundSynth synth=new MaxwellSoundSynth(variant,3,1);
            need(rms(synth,2000)==0,"silent before throttle");
            synth.throttle(1);
            double spooling=rms(synth,(int)(MaxwellSoundSynth.RATE*.1)),full=rms(synth,(int)MaxwellSoundSynth.RATE);
            need(full>.05&&full>spooling,"spools up: "+spooling+" -> "+full);
            double[] idle=idleBands(variant,8,8);
            need(idle[0]>.25,"audible default fueled idle before distance and volume attenuation");
            need(idleBands(variant,15,8)[2]>2*idleBands(variant,0,8)[2],"Tone changes upper-band energy by at least 6 dB");
            need(idleBands(variant,8,15)[1]>1.65*idleBands(variant,8,0)[1],"Rumble changes low-band energy by at least 4 dB");
            synth.throttle(0);rms(synth,(int)(MaxwellSoundSynth.RATE*2));
            need(synth.silent(),"spools down to silence");
            MaxwellSoundSynth half=new MaxwellSoundSynth(variant,3,1);half.throttle(.4);rms(half,(int)MaxwellSoundSynth.RATE);
            need(rms(half,(int)MaxwellSoundSynth.RATE/2)<full,"lower throttle is quieter");
        }
        double rocket=brightness(MaxwellSoundSynth.ROCKET,3,8),scifi=brightness(MaxwellSoundSynth.SCIFI,3,8);
        need(Math.abs(rocket-scifi)>.02,"variants sound different: "+rocket+" vs "+scifi);
        need(brightness(MaxwellSoundSynth.ROCKET,3,15)>brightness(MaxwellSoundSynth.ROCKET,3,0),"tone brightens the roar");
        need(brightness(MaxwellSoundSynth.SCIFI,3,15)>brightness(MaxwellSoundSynth.SCIFI,3,0),"tone raises the hum");
        need(brightness(MaxwellSoundSynth.ROCKET,9,8)<brightness(MaxwellSoundSynth.ROCKET,3,8),"bigger drives sound deeper");
        need(MaxwellSoundSynth.sizeGain(9)>MaxwellSoundSynth.sizeGain(3)&&MaxwellSoundSynth.fadeDistance(9)>MaxwellSoundSynth.fadeDistance(3),"bigger drives are louder and carry farther");
        byte[] block=new byte[2048];MaxwellSoundSynth synth=new MaxwellSoundSynth(MaxwellSoundSynth.ROCKET,9,7);synth.throttle(1);
        for(int i=0;i<40;i++)synth.render(block);
        System.out.println("MaxwellSoundSynthTest PASS");
    }
    private static double[] idleBands(int variant,int tone,int rumble){
        MaxwellSoundSynth synth=new MaxwellSoundSynth(variant,3,9900);
        synth.shape(tone,rumble);synth.throttle(.32);
        double bass=0,mid=0,total=0,low=0,high=0;
        int rate=(int)MaxwellSoundSynth.RATE;
        for(int i=0;i<3*rate;i++){
            double sample=synth.next();
            bass+=.034*(sample-bass);mid+=.185*(sample-mid);
            if(i<rate)continue;
            total+=sample*sample;low+=bass*bass;high+=(sample-mid)*(sample-mid);
        }
        return new double[]{Math.sqrt(total/(2*rate)),Math.sqrt(low/(2*rate)),Math.sqrt(high/(2*rate))};
    }
    private static double rms(MaxwellSoundSynth synth,int samples){
        double sum=0;for(int i=0;i<samples;i++){double v=synth.next();need(!Double.isNaN(v)&&Math.abs(v)<=1,"bounded sample");sum+=v*v;}
        return Math.sqrt(sum/Math.max(1,samples));
    }
    /** Mean absolute first difference over RMS: higher means more high-frequency energy. */
    private static double brightness(int variant,int width,int tone){
        MaxwellSoundSynth synth=new MaxwellSoundSynth(variant,width,3);synth.shape(tone,8);synth.throttle(1);
        for(int i=0;i<MaxwellSoundSynth.RATE;i++)synth.next();
        double previous=synth.next(),diff=0,sum=0;int n=(int)MaxwellSoundSynth.RATE;
        for(int i=0;i<n;i++){double v=synth.next();diff+=Math.abs(v-previous);sum+=v*v;previous=v;}
        return diff/n/Math.sqrt(sum/n);
    }
    private static void need(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
