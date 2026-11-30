package com.vandorlabs.drives;

/**
 * Procedural Maxwell Drive engine sound, generated sample by sample (mono, 16-bit). Two variants:
 * <ul>
 * <li>Rocket: band-limited roar, low rumble with flutter, and sparse crackle, like a modern rocket engine.</li>
 * <li>Sci-fi: low sustained engine-room hum with soft overtones and filtered air.</li>
 * </ul>
 * Tone raises the roar's brightness or the hum's pitch; Rumble adds low end (Rocket) or wobble (Sci-fi);
 * larger drives sound deeper. Throttle changes are smoothed so the engine spools up and down.
 */
public final class MaxwellSoundSynth {
    public static final int OFF=0,ROCKET=1,SCIFI=2,VARIANTS=3;
    public static final int DEFAULT_TONE=8,DEFAULT_RUMBLE=8,DEFAULT_VOLUME=10;
    public static final float RATE=22050;
    private static final String[] LABELS={"Off","Rocket","Sci-Fi"};

    private final int variant;
    private final double size; // 0 for a 3 x 3 x 4, 1 for a 9 x 9 x 12
    private double tone=.5,rumble=.5,target,level;
    private long seed;
    private double lpRoar,lpRoar2,lpRoarSlow,lpRumble,lpRumble2,lpWhoosh,lpWhoosh2,crackle,hp,dc;
    private double phaseA,phaseB,phaseC,phaseSub,phaseFlutter,phaseWobble;
    private static final double CYCLE=2*Math.PI, DC=coefficient(12), BASS=coefficient(115);
    private double roarFilter,airFilter,pitch;
    private double requestedTone=.5,requestedRumble=.5;

    public MaxwellSoundSynth(int variant,int width,long seed){
        this.variant=variant;this.seed=seed^0x5DEECE66DL;
        size=Math.max(0,Math.min(1,(width-3)/6D));
        tune();
    }
    public static String label(int variant){return LABELS[variant<0||variant>=VARIANTS?ROCKET:variant];}
    /** Tone and Rumble are 0 to 15. */
    public void shape(int tone,int rumble){requestedTone=Math.max(0,Math.min(15,tone))/15D;requestedRumble=Math.max(0,Math.min(15,rumble))/15D;}
    private void tune(){
        // Exponential ranges give the pitch and cutoff controls roughly equal octave steps.
        pitch=66*Math.pow(2,1.65*tone)*(1-.22*size);
        roarFilter=coefficient(330*Math.pow(2,3.45*tone)*(1-.27*size));
        airFilter=coefficient(260+1000*tone);
    }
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
        if(Math.abs(requestedTone-tone)>1e-5){tone+=.001*(requestedTone-tone);tune();}
        rumble+=.001*(requestedRumble-rumble);
        double sample=variant==SCIFI?scifi():variant==ROCKET?rocket():0;
        dc+=DC*(sample-dc); // remove any slow offset
        return Math.tanh((sample-dc)*Math.sqrt(level)*1.75)*.94;
    }

    private double rocket(){
        double white=noise();
        lpRoar+=roarFilter*(white-lpRoar);
        lpRoar2+=roarFilter*(lpRoar-lpRoar2);
        lpRoarSlow+=BASS*(lpRoar2-lpRoarSlow);
        double rush=(lpRoar2-lpRoarSlow)*3.7;
        // Turbulent low band plus the harmonics of a vibrating chamber. The
        // second harmonic carries the rumble on speakers with limited bass.
        lpRumble+=BASS*(noise()-lpRumble);
        lpRumble2+=BASS*(lpRumble-lpRumble2);
        phaseSub=wrap(phaseSub+(49+21*level-11*size)/RATE);
        phaseFlutter=wrap(phaseFlutter+(8+3*level)/RATE);
        double pressure=(9*lpRumble2+.34*Math.sin(CYCLE*phaseSub)
                +.24*Math.sin(2*CYCLE*phaseSub))*(1+.32*Math.sin(CYCLE*phaseFlutter));
        if(uniform()<.0015*level)crackle+=noise();
        crackle*=.94;
        return rush*(.84+.34*level)+rumble*pressure+.17*crackle;
    }

    private double scifi(){
        // Closely spaced harmonics form a slowly beating, sustained engine-room chord.
        double base=pitch*(.94+.06*level);
        phaseA=wrap(phaseA+base/RATE);
        phaseB=wrap(phaseB+(base*2+.42)/RATE);
        phaseC=wrap(phaseC+(base*3-.31)/RATE);
        phaseSub=wrap(phaseSub+.5*base/RATE);
        phaseWobble=wrap(phaseWobble+.23/RATE);
        double breath=Math.sin(CYCLE*phaseWobble);
        double body=.41*Math.sin(CYCLE*phaseA)+(.17+.15*tone)*Math.sin(CYCLE*phaseB)
                +(.07+.12*tone)*Math.sin(CYCLE*phaseC)+.10*Math.sin(2*CYCLE*phaseA);
        lpWhoosh+=airFilter*(noise()-lpWhoosh);
        lpWhoosh2+=airFilter*(lpWhoosh-lpWhoosh2);
        double bass=.77*Math.sin(CYCLE*phaseSub)+.19*Math.sin(3*CYCLE*phaseSub);
        return body*(1+.07*breath)+rumble*bass*(.91+.09*breath)+.28*lpWhoosh2;
    }

    private static double coefficient(double cutoff){return 1-Math.exp(-2*Math.PI*Math.max(1,cutoff)/RATE);}
    private static double wrap(double phase){return phase-Math.floor(phase);}
    private double uniform(){seed=seed*6364136223846793005L+1442695040888963407L;return ((seed>>>11)&((1L<<53)-1))/(double)(1L<<53);}
    private double noise(){return uniform()*2-1;}

    /** Volume factor for a drive width: bigger drives are louder. */
    public static double sizeGain(int width){return .87+.035*width;}
    /** Distance in blocks over which a drive's sound fades out: bigger drives carry farther. */
    public static double fadeDistance(int width){return 24+10*width;}

    /** Fueled flight-demand drives keep the same idle sound on both platforms. */
    public static double engineLevel(int throttle, boolean fueled, boolean redstone) {
        return throttle > 0 ? throttle / 15D : fueled && !redstone ? .32 : 0;
    }
}
