package com.vandorlabs.ui;

import com.vandorlabs.render.DiagonalCornerRules;
import com.vandorlabs.surface.TextureJoinSettings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static com.vandorlabs.ui.DialogControl.Kind.*;

/** Right-column controls shared by the wall, diagonal wall and porthole editors. */
public final class WallVariantDialog {
    public static final int TEXTURE_JOIN=240, CORNER_SIZE=272, CORNER_SLOPE=273;
    public static final DialogStyle.Shell SHELL=new DialogStyle.Shell(DialogStyle.DARK.body,DialogStyle.DARK.header,24,8,5,24);

    public static DialogControl done(ProgrammableDialogLayout panel,String label) {
        return new DialogControl(ProgrammableBlockDialog.DONE,BUTTON,panel.controlsX,panel.doneY,
                ProgrammableDialogLayout.CONTROLS_WIDTH,20,label,true);
    }

    public static List<DialogControl> corner(ProgrammableDialogLayout panel,int size,int metadata) {
        List<DialogControl> controls=new ArrayList<DialogControl>();
        controls.add(new DialogControl(CORNER_SIZE,BUTTON,panel.controlsX,panel.top+78,
                ProgrammableDialogLayout.CONTROLS_WIDTH,20,DiagonalCornerRules.sizeLabel(size),true));
        controls.add(new DialogControl(CORNER_SLOPE,BUTTON,panel.controlsX,panel.top+102,
                ProgrammableDialogLayout.CONTROLS_WIDTH,20,
                DiagonalCornerRules.slopeLabel(size,(metadata&4)!=0,(metadata&8)!=0),true));
        return Collections.unmodifiableList(controls);
    }

    public static List<DialogControl> textureJoin(ProgrammableDialogLayout panel,List<? extends DialogControl> controls,
                                                   TextureJoinSettings settings) {
        return textureJoin(panel,controls,settings,WallAppearanceDialog.JOIN_PORTHOLES,DiagonalGlassDialog.JOIN,
                ProgrammableBlockDialog.TEXTURE_LAYOUT,PortholeDialog.TEXTURE);
    }

    static List<DialogControl> textureJoin(ProgrammableDialogLayout panel,List<? extends DialogControl> controls,
                                            TextureJoinSettings settings,int joinId,int otherJoin,int textureId,int otherTexture) {
        TreeMap<Integer,List<DialogControl>> rows=new TreeMap<Integer,List<DialogControl>>();
        List<DialogControl> fixed=new ArrayList<DialogControl>();
        DialogControl texture=null;
        int previousJoin=-1;
        for(DialogControl control:controls) {
            if(control.tab||control.id==ProgrammableBlockDialog.DONE){
                fixed.add(control);
                continue;
            }
            if(control.id==joinId||control.id==otherJoin){
                previousJoin=control.y;
                continue;
            }
            if(control.id==textureId||control.id==otherTexture)texture=control;
            rows.computeIfAbsent(control.y,ignored->new ArrayList<DialogControl>()).add(control);
        }
        DialogControl join=new DialogControl(TEXTURE_JOIN,BUTTON,panel.controlsX,0,
                ProgrammableDialogLayout.CONTROLS_WIDTH,20,settings.directionLabel(),true);
        List<List<DialogControl>> grouped=new ArrayList<List<DialogControl>>();
        boolean inserted=false;
        for(Map.Entry<Integer,List<DialogControl>> row:rows.entrySet()){
            if(texture==null&&!inserted&&previousJoin>=0&&row.getKey()>previousJoin){
                grouped.add(Collections.singletonList(join));
                inserted=true;
            }
            grouped.add(row.getValue());
            if(texture!=null&&row.getValue().contains(texture)){
                grouped.add(Collections.singletonList(join));
                inserted=true;
            }
        }
        if(!inserted)grouped.add(Collections.singletonList(join));
        int first=rows.isEmpty()?panel.top+54:rows.firstKey();
        if(previousJoin>=0)first=Math.min(first,previousJoin);
        int step=Math.max(4,Math.min(24,(panel.doneY-4-first)/grouped.size()));
        for(int i=0;i<grouped.size();i++)for(DialogControl control:grouped.get(i)){
            int width=control==texture?ProgrammableDialogLayout.CONTROLS_WIDTH:control.width;
            fixed.add(new DialogControl(control.id,control.kind,control.x,first+i*step,width,
                    Math.min(control.height,step-2),control.label,control.enabled));
        }
        return Collections.unmodifiableList(fixed);
    }

    private WallVariantDialog() {}
}
