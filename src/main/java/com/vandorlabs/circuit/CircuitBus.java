package com.vandorlabs.circuit;

/** Eight levels fit exactly in an int. Count clockwise so each corner belongs to one edge. */
public final class CircuitBus {
    private CircuitBus(){}
    public static int cell(int side,int pin){return side<2?2*pin:15-2*pin;}
    static int pin(int side,int coordinate){
        int i=side<2?coordinate:15-coordinate;
        return i>=0 && i<16 && (i&1)==0?i/2:-1;
    }
    public static int level(int bus,int pin){return (bus>>>(4*pin))&15;}
    static int signal(int pin,int level){return (level&15)<<(4*pin);}
}
