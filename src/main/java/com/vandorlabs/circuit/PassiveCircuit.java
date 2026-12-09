package com.vandorlabs.circuit;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import java.util.Arrays;

/** Compile passive dust paths once. Each intervening dust pixel attenuates by one. */
final class PassiveCircuit {
    private final int[][] loss=new int[4][4];
    private final int[] constant=new int[4];
    private final boolean[] directPower=new boolean[4];

    static PassiveCircuit compile(CircuitDesign design){
        for(int i=0;i<256;i++){
            Block block=design.state(i).getBlock();
            if(block!=Blocks.AIR && block!=Blocks.REDSTONE_WIRE && block!=Blocks.REDSTONE_BLOCK)return null;
        }
        return new PassiveCircuit(design);
    }
    private PassiveCircuit(CircuitDesign design){
        for(int source=0;source<5;source++){
            int[] distance=new int[256],queue=new int[256];
            Arrays.fill(distance,16);
            int head=0,tail=0;
            for(int i=0;i<256;i++){
                Block block=design.state(i).getBlock();
                if(block!=Blocks.REDSTONE_WIRE)continue;
                boolean active=false;
                if(source<4)active=onEdge(i,source)&&CircuitWorld.contact(source%2==0?i%16:i/16);
                else for(int side=0;side<4;side++){
                    int n=neighbor(i,side);
                    if(n>=0 && design.state(n).getBlock()==Blocks.REDSTONE_BLOCK)active=true;
                }
                if(active){distance[i]=0;queue[tail++]=i;}
            }
            while(head<tail){
                int i=queue[head++];
                for(int side=0;side<4;side++){
                    int n=neighbor(i,side);
                    if(n>=0 && distance[n]==16 && distance[i]<14 && design.state(n).getBlock()==Blocks.REDSTONE_WIRE){
                        distance[n]=distance[i]+1;queue[tail++]=n;
                    }
                }
            }
            for(int side=0;side<4;side++){
                int best=16;
                for(int i=CircuitWorld.FIRST_CONTACT;i<=CircuitWorld.LAST_CONTACT;i++){
                    int cell=CircuitWorld.index(CircuitWorld.edge(side,i));
                    best=Math.min(best,distance[cell]);
                    if(source==4 && design.state(cell).getBlock()==Blocks.REDSTONE_BLOCK){directPower[side]=true;best=0;}
                }
                if(source<4)loss[side][source]=best;
                else constant[side]=Math.max(0,15-best);
            }
        }
    }
    private static boolean onEdge(int i,int side){return side==0?i<16:side==1?(i&15)==15:side==2?i>=240:(i&15)==0;}
    private static int neighbor(int i,int side){return onEdge(i,side)?-1:side==0?i-16:side==1?i+1:side==2?i+16:i-1;}
    int output(int side,int[] input){
        return output(side,input,false);
    }
    int output(int side,int[] input,boolean receivingDust){
        int value=constant[side];
        for(int i=0;i<4;i++)value=Math.max(value,input[i]-loss[side][i]);
        return receivingDust&&!directPower[side]?Math.max(0,value-1):value;
    }
}
