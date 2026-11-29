package com.vandorlabs.drives;

/**
 * Procedural Maxwell Drive engine sound, generated sample by sample (mono, 16-bit). Two variants:
 * <ul>
 * <li>Rocket: band-limited roar, low rumble with flutter, and sparse crackle, like a modern rocket engine.</li>
 * <li>Sci-fi: detuned sawtooth hum with a slow wobble, a high shimmer and a soft whoosh.</li>
 * </ul>
 * Tone raises the roar's brightness or the hum's pitch; Rumble adds low end (Rocket) or wobble (Sci-fi);
 * larger drives sound deeper. Throttle changes are smoothed so the engine spools up and down.
 */
public final class MaxwellSoundSynth {
    public static final int OFF=0,ROCKET=1,SCIFI=2,VARIANTS=3;
    public static final float RATE=22050;
    private static final String[] LABELS={"Off","Rocket","Sci-Fi"};

    private final int variant;
    private final double size; // 0 for a 3 x 3 x 4, 1 for a 9 x 9 x 12
    private double tone=.5,rumble=.5,target,level;
    private long seed;
    private double lpRoar,lpRoar2,lpRoarSlow,lpRumble,lpRumble2,lpWhoosh,lpWhoosh2,crackle,hp,lpHum,lpHum2,dc;
    private double phaseA,phaseB,phaseC,phaseShimmer,phaseFlutter,phaseWobble;

    public MaxwellSoundSynth(int variant,int width,long seed){
        this.variant=variant;this.seed=seed^0x5DEECE66DL;
        size=Math.max(0,Math.min(1,(width-3)/6D));
    }
    public static String label(int variant){return LABELS[variant<0||variant>=VARIANTS?ROCKET:variant];}
    /** Tone and Rumble are 0 to 15. */
    public void shape(int tone,int rumble){this.tone=Math.max(0,Math.min(15,tone))/15D;this.rumble=Math.max(0,Math.min(15,rumble))/15D;}
    /** Throttle from 0 to 1; the sound follows it smoothly. */
    public void throttle(double value){target=Math.max(0,Math.min(1,value));}
    public double level(){return level;}
    /** True once the engine has fully spooled down after its throttle reached zero. */
    public boolean silent(){return target==0&&level<1e-3;}

    /** Fill {@code out} with little-endian signed 16-bit samples. */
    public void render(byte[] out){
        for(int i=0;i+1<out.length;i+=2){
            int value=(int)Math.round(next()*32767);
            out[i]=(byte)value;out[i+1]=(byte)(value>>8);
        }
    }

    /** One sample in [-1, 1]. */
    public double next(){
        // Spool up over about half a second, down over about a second.
        double rate=target>level?1/(.5*RATE):1/(1.1*RATE);
        level+=Math.max(-rate,Math.min(rate,target-level));
        if(level<=0)return 0;
        double sample=variant==SCIFI?scifi():variant==ROCKET?rocket():0;
        dc+=coefficient(12)*(sample-dc); // remove any slow offset
        return Math.tanh((sample-dc)*level*1.1)*.9;
    }

    private double rocket(){
        double white=noise();
        double bright=(.55+.45*level)*(1-.4*size);
        // Two one-pole stages (12 dB per octave) keep the roar in the low mids instead of hissing.
        double cutoff=180+1300*tone*bright;
        lpRoar+=coefficient(cutoff)*(white-lpRoar);lpRoar2+=coefficient(cutoff)*(lpRoar-lpRoar2);
        lpRoarSlow+=coefficient(60+60*tone)*(lpRoar2-lpRoarSlow);
        double roar=(lpRoar2-lpRoarSlow)*4.5;
        phaseFlutter=wrap(phaseFlutter+(6+5*tone-2*size)/RATE);
        double low=38+50*tone-18*size;
        lpRumble+=coefficient(low)*(white-lpRumble);lpRumble2+=coefficient(low)*(lpRumble-lpRumble2);
        double rumble=lpRumble2*22*(1+.3*Math.sin(2*Math.PI*phaseFlutter));
        // Sparse crackle: decaying impulses, high-passed so they snap.
        if(uniform()<.0025*level*(1-.5*size))crackle+=uniform()<.5?1:-1;
        crackle*=.93;
        double snapped=crackle-hp;hp+=coefficient(900)*(crackle-hp);
        return .75*roar+(.35+1.2*this.rumble)*rumble*(.6+.6*size)+.12*snapped*(1-.5*tone);
    }

    private double scifi(){
        phaseWobble=wrap(phaseWobble+(.25+3*rumble)/RATE);
        double wobble=Math.sin(2*Math.PI*phaseWobble);
        double base=(45+120*tone)*(1-.35*size)*(1+.02*rumble*wobble)*(.9+.1*level);
        phaseA=wrap(phaseA+base/RATE);phaseB=wrap(phaseB+base*1.005/RATE);phaseC=wrap(phaseC+base*1.998/RATE);
        double saw=(2*phaseA-1)+(2*phaseB-1)+.5*(2*phaseC-1);
        double hum=(250+900*level)*(1+.25*rumble*wobble);
        lpHum+=coefficient(hum)*(saw-lpHum);lpHum2+=coefficient(hum)*(lpHum-lpHum2);
        phaseShimmer=wrap(phaseShimmer+base*4.01/RATE);
        double shimmer=Math.sin(2*Math.PI*phaseShimmer)*(.5+.5*Math.sin(2*Math.PI*phaseWobble*3));
        double air=350+600*tone;
        lpWhoosh+=coefficient(air)*(noise()-lpWhoosh);lpWhoosh2+=coefficient(air)*(lpWhoosh-lpWhoosh2);
        return .6*lpHum2+.07*shimmer*(1-.4*size)+.9*lpWhoosh2;
    }

    private static double coefficient(double cutoff){return 1-Math.exp(-2*Math.PI*Math.max(1,cutoff)/RATE);}
    private static double wrap(double phase){return phase-Math.floor(phase);}
    private double uniform(){seed=seed*6364136223846793005L+1442695040888963407L;return ((seed>>>11)&((1L<<53)-1))/(double)(1L<<53);}
    private double noise(){return uniform()*2-1;}

    /** Volume factor for a drive width: bigger drives are louder. */
    public static double sizeGain(int width){return .7+.05*width;}
    /** Distance in blocks over which a drive's sound fades out: bigger drives carry farther. */
    public static double fadeDistance(int width){return 24+10*width;}
}
