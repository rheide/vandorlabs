package com.vandorlabs.neoforge.door;

import com.vandorlabs.neoforge.ModernFinishCatalog;
import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.render.TextureLayoutMode;

/** Validated immediate editor values; frame/glazing drafts use their independent routes. */
public record NativeDoorEdit(int design,int detail,boolean framed,int direction,int depth,boolean sliding,
                             boolean hinges,int trigger,boolean panel,int panelMode,int securityMode,int allowed,int faceTexture,int layout,
                             int irisBlades,boolean diagonalFrameCorners) {
    /** The original edit leaves added settings untouched. */
    public NativeDoorEdit(int design,int detail,boolean framed,int direction,int depth,boolean sliding,
                          boolean hinges,int trigger,boolean panel,int panelMode,int securityMode,int allowed,int faceTexture,int layout){
        this(design,detail,framed,direction,depth,sliding,hinges,trigger,panel,panelMode,securityMode,allowed,faceTexture,layout,0,false);
    }
    public NativeDoorEdit(int design,int detail,boolean framed,int direction,int depth,boolean sliding,
                          boolean hinges,int trigger,boolean panel,int panelMode,int securityMode,int allowed,int faceTexture,int layout,int irisBlades){
        this(design,detail,framed,direction,depth,sliding,hinges,trigger,panel,panelMode,securityMode,allowed,faceTexture,layout,irisBlades,false);
    }
    boolean includesIrisSettings(){return irisBlades!=0;}
    public boolean valid(){
        return design>=0&&design<30&&detail>=0&&detail<3&&SpaceDoorData.validDirection(direction,true)
                &&depth>=0&&depth<3&&SpaceDoorData.validTrigger(trigger)&&panelMode>=0&&panelMode<3&&(panelMode!=2||depth==0)
                &&securityMode>=0&&securityMode<5&&allowed>=0&&allowed<=127
                &&(faceTexture==-1||ModernFinishCatalog.validChoice(faceTexture))&&TextureLayoutMode.valid(layout)
                &&(includesIrisSettings()?NativeDoorSettings.validIrisBlades(irisBlades):!diagonalFrameCorners);
    }
    public boolean accepts(boolean large){return valid()&&(large||SpaceDoorData.validDirection(direction,false)&&(design<21||design==29));}
    public NativeDoorSettings apply(NativeDoorSettings previous){
        int mode=securityMode>0&&panelMode==0?1:panelMode;
        int blades=includesIrisSettings()?irisBlades:previous.irisBlades();
        boolean diagonal=includesIrisSettings()?diagonalFrameCorners:previous.diagonalFrameCorners();
        var door=new SpaceDoorData(design,detail,framed,direction,depth==0,sliding,hinges,trigger,mode>0);
        int face=faceTexture<0?-1:ModernFinishCatalog.storedChoice(faceTexture);
        return new NativeDoorSettings(door,face,layout,layout==1,depth,mode,securityMode,NativeDoorSettings.singleCompany(allowed),
                previous.frames(),previous.glass(),blades,diagonal);
    }
}
