package com.vandorlabs.ui;

/** Immutable logical control data shared by family contracts and target widgets. */
public class DialogControl {
    public enum Kind { BUTTON, ACTIVATION, TAB, SLIDER, FIELD, LABEL, PICKER, SLOT }
    public final Kind kind;
    public final int id,x,y,width,height;
    public final String label;
    public final boolean tab,enabled;
    public boolean isButton(){return kind==Kind.BUTTON||kind==Kind.ACTIVATION||kind==Kind.TAB;}
    protected DialogControl(int id,int x,int y,int width,int height,String label,boolean tab,boolean enabled){
        this(id,tab ? Kind.TAB : Kind.BUTTON,x,y,width,height,label,enabled);
    }
    public DialogControl(int id,Kind kind,int x,int y,int width,int height,String label,boolean enabled){
        if(width<0 || height<0)throw new IllegalArgumentException("Negative dialog extent");
        this.kind=java.util.Objects.requireNonNull(kind);
        this.id=id;this.x=x;this.y=y;this.width=width;this.height=height;this.label=label;this.tab=kind==Kind.TAB;this.enabled=enabled;
    }
}
