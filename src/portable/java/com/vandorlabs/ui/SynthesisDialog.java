package com.vandorlabs.ui;

import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Authoritative Source layout, with a compact form for minimum GUI sizes. */
public final class SynthesisDialog {
 public static final int PRODUCTION=100, REDSTONE=101, MODE=102, ACTIVATION=10, RECEIVE=40;
 public static final int RECEIVE_LABEL=103, REDSTONE_HELP=104, PAUSE_HELP=105;
 public static final String CATALOG_CHIP_TOOLTIP="Insert Catalog Chip to load designs";
 public static String inputLabel(String machine){return ("assembly_press".equals(machine)||"circuit_builder".equals(machine))?"Ingot":"Block";}
 public static String inputTooltip(String machine){return ("assembly_press".equals(machine)||"circuit_builder".equals(machine))?"Programmable Matter Ingots":"Programmable Matter Blocks";}
 public static final String[] DESIGNS={"synthesis_tower","assembly_press","enclosed_gantry"};
 public static final String[] NAMES={"Synthesis Tower","Assembly Press","Enclosed Gantry"};
 public static final DialogStyle.Shell STYLE=DialogStyle.SYNTHESIS;
 public static final int MACHINE_SLOTS=7,PLAYER_START=7,SLOT_COUNT=43;
 public static Layout layout(int screenWidth,int screenHeight){return new Layout(screenHeight<314,screenWidth<420);}
 public static String rfTooltip(int energy,int capacity){return String.format(java.util.Locale.ROOT,"%,d / %,d RF",Math.max(0,energy),Math.max(0,capacity));}
 public static DialogPage controls(Layout layout,int left,int top,boolean redstone,boolean tower,boolean digitize,
                                   int activation,String channels){
  DialogPage.Builder page=new DialogPage.Builder();
  page.add(PRODUCTION,TAB,left+12,top+32,layout.tabWidth(),20,"Production",redstone);
  page.add(REDSTONE,TAB,left+layout.secondTabX(),top+32,layout.tabWidth(),20,"Redstone",!redstone);
  if(redstone){
   int x=left+layout.listLeft,y=top+layout.receiverY(),width=layout.receiverWidth();
   page.add(RECEIVE_LABEL,LABEL,x,y,width,9,"Receive channels (blank = local)",true);
   page.add(RECEIVE,FIELD,x,y+12,width,18,channels,true);
   page.add(ACTIVATION,BUTTON,x,y+42,width,20,activationLabel(activation),true);
   if(!layout.compact){
    page.add(REDSTONE_HELP,LABEL,x,top+180,width,9,"Physical Redstone or any receiving channel.",true);
    page.add(PAUSE_HELP,LABEL,x,top+193,width,9,"A disabled machine keeps its current build.",true);
   }
  }else if(tower)page.add(MODE,BUTTON,left+120,top+3,112,20,modeLabel(digitize),true);
  return page.build();
 }
 public static final int READ_CIRCUIT=90,WRITE_CIRCUIT=91;
 public static DialogPage circuitChip(Layout layout,int left,int top){
  DialogPage.Builder page=new DialogPage.Builder();
  page.add(READ_CIRCUIT,BUTTON,left+layout.listLeft,top+layout.listBottom-40,76,18,"Read chip",true);
  page.add(WRITE_CIRCUIT,BUTTON,left+layout.listLeft,top+layout.listBottom-20,76,18,"Write chip",true);
  return page.build();
 }
 public static final int FIRST_PORT=92;
 public static DialogPage circuitPorts(Layout layout,int left,int top){
  DialogPage.Builder page=new DialogPage.Builder();
  int w=(layout.receiverWidth()-4)/2,y=top+layout.receiverY()+(layout.compact?69:111);
  for(int side=0;side<4;side++)page.add(FIRST_PORT+side,BUTTON,left+layout.listLeft+(side%2)*(w+4),y+side/2*21,w,20,"",true);
  return page.build();
 }
 public static String activationLabel(int activation){return "Activation: "+RedstoneActivation.label(activation);}
 public static String modeLabel(boolean digitize){return "Mode: "+(digitize?"Digitize":"Synthesize");}
 public static final class Layout {
  public final boolean compact,narrow;
  public final int width,height,machineY,topSlotY,moduleTop,inventoryY,hotbarY,inventoryX,previewLeft,previewRight,previewTop,previewBottom;
  public final int listLeft,listRight,listTop,listBottom,rowHeight,rfX,rfY,rfWidth,rfHeight;
  public Layout(boolean compact){this(compact,compact);}
  public Layout(boolean compact,boolean narrow){
   this.compact=compact;this.narrow=narrow;width=narrow?312:420;height=compact?240:306;
   machineY=topSlotY=compact?64:66;moduleTop=compact?84:100;
   inventoryY=compact?162:224;hotbarY=compact?220:282;
   previewLeft=narrow?126:190;previewRight=width-42;previewTop=compact?96:100;previewBottom=compact?148:204;
   inventoryX=(previewLeft+width-12-162)/2;
   listLeft=12;listRight=previewLeft-12;listTop=compact?92:100;listBottom=height-12;rowHeight=compact?17:24;
   rfX=138;rfY=machineY;rfWidth=width-100-rfX;rfHeight=16;
  }
  public int listHeadingY(){return listTop-(compact?10:12);}
  public int visibleRows(){return Math.max(1,(listBottom-listTop)/rowHeight);}
  public int machineX(int slot){switch(slot){case 0:return 58;case 1:return 108;case 3:return 18;case 2:return width-84;case 4:return width-66;case 5:return width-48;case 6:return width-30;default:throw new IllegalArgumentException("Slot");}}
  public int slotX(int slot){return slot<7?machineX(slot):inventoryX+(slot-7)%9*18;}
  public int slotX(int slot,boolean digitize){return digitize&&slot==0?18:digitize&&slot==3?108:slotX(slot);}
  public int slotY(int slot){return slot<7?machineY:slot<34?inventoryY+(slot-7)/9*18:hotbarY;}
  public int progressX(){return 84;}
  public int progressWidth(){return 16;}
  public int receiverY(){return compact?88:100;}
  public int receiverWidth(){return previewRight-listLeft;}
  public int tabWidth(){return (width-28)/2;}
  public int secondTabX(){return 14+tabWidth();}
 }
 private SynthesisDialog(){}
}
