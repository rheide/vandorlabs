package com.vandorlabs.client;

import com.vandorlabs.redstone.*;
import com.vandorlabs.tiles.RedstoneScreenContents;
import com.vandorlabs.ui.RedstoneRowsLayout;
import com.vandorlabs.ui.DialogControl;
import net.minecraft.client.gui.*;
import net.minecraft.nbt.*;
import java.util.*;

/** Shared row editor hosted inside its block's existing configuration window. */
public final class RedstoneRowsPane {
    public static final int BASE=RedstoneRowsLayout.BASE;
    private final FontRenderer font;
    private final int maxRows;
    private final java.util.function.Consumer<NBTTagList> apply;
    private final List<NBTTagCompound> rows=new ArrayList<>();
    private final List<GuiButton> buttons=new ArrayList<>();
    private final Map<GuiButton,Integer> actions=new IdentityHashMap<>();
    private GuiTextField label,channels;
    private RedstoneRowsLayout layout;
    private int selected=-1,scroll,listOffset;
    public RedstoneRowsPane(FontRenderer font,int maxRows,NBTTagList values,java.util.function.Consumer<NBTTagList> apply){this.font=font;this.maxRows=maxRows;this.apply=apply;for(int i=0;i<values.tagCount();i++)rows.add(values.getCompoundTagAt(i).copy());if(!rows.isEmpty())selected=0;}
    public void layout(int x,int y,int width,int height,List<GuiButton> host){
        if(label!=null)store();layout=new RedstoneRowsLayout(x,y,width,height);buttons.clear();actions.clear();
        for(DialogControl widget:layout.controls(rows.size(),selected,maxRows,0,0,0).controls()){
            if(widget.kind==DialogControl.Kind.BUTTON){
                buttons.add(ForgeDialogWidgets.button(widget));
            }else if(widget.id==RedstoneRowsLayout.LABEL){
                label=new GuiTextField(BASE,font,widget.x,widget.y,widget.width,widget.height);label.setMaxStringLength(RedstoneScreenContents.MAX_LABEL);
            }else{
                channels=new GuiTextField(BASE+1,font,widget.x,widget.y,widget.width,widget.height);ChannelFields.configure(channels);
            }
        }
        for(GuiButton button:buttons)actions.put(button,button.id-BASE);host.addAll(buttons);load();refresh();
    }
    public int selected(){return selected;}
    public GuiTextField labelField(){return label;}
    public GuiTextField channelField(){return channels;}
    public List<GuiButton> buttons(){return Collections.unmodifiableList(buttons);}
    public void setListOffset(int pixels){listOffset=Math.max(0,pixels);}
    private int visibleRows(){return layout.visibleRows(listOffset);}
    private void load(){label.setText(selected<0?"":rows.get(selected).getString("Label"));channels.setText(selected<0?"":ChannelFields.text(ChannelData.read(rows.get(selected),0)));}
    private boolean store(){if(selected<0)return true;String value=label.getText();int kind=rows.get(selected).getInteger("Kind");boolean valid=RedstoneScreenContents.validLabel(value)&&RedstoneScreenText.fits(font,value,kind==1?RedstoneScreenContents.SLIDER_LABEL_WIDTH:RedstoneScreenText.LABEL_WIDTH)&&(kind!=1||value.length()<=RedstoneScreenContents.SLIDER_LABEL);ChannelList targets=ChannelFields.parse(channels);label.setTextColor(valid?0xe0e0e0:0xff7777);if(!valid||targets==null)return false;rows.get(selected).setString("Label",value);ChannelData.write(rows.get(selected),targets);return true;}
    public boolean save(){if(!store())return false;NBTTagList list=new NBTTagList();for(NBTTagCompound row:rows)list.appendTag(row.copy());apply.accept(list);return true;}
    private void refresh(){
        NBTTagCompound values=selected>=0?rows.get(selected):new NBTTagCompound();
        com.vandorlabs.ui.DialogPage controls=layout.controls(rows.size(),selected,maxRows,
                values.getInteger("Kind"),values.getInteger("Min"),values.getInteger("Max"));
        for(GuiButton button:buttons){
            DialogControl widget=controls.control(button.id);
            button.enabled=widget.enabled;button.displayString=widget.label;
            if(button.id>=RedstoneRowsLayout.TYPE)button.visible=selected>=0;
        }
        label.setVisible(selected>=0);channels.setVisible(selected>=0);
    }
    public boolean action(GuiButton button){int id=actions.containsKey(button)?actions.get(button):button.id-BASE;if(id<0||id>7)return false;if(!store())return true;if(id==7)return true;
        if(id==0&&rows.size()<maxRows){NBTTagCompound row=new NBTTagCompound();row.setString("Label",RedstoneRowsLayout.newLabel(rows.size()));ChannelData.write(row,ChannelList.EMPTY);row.setInteger("Min",5);row.setInteger("Max",15);rows.add(row);selected=rows.size()-1;scroll=Math.max(0,selected-visibleRows()+1);}
        else if(selected>=0){if(id==1){rows.remove(selected);selected=Math.min(selected,rows.size()-1);}
            else if(id==2||id==3){int next=selected+(id==2?-1:1);if(next>=0&&next<rows.size()){Collections.swap(rows,selected,next);selected=next;}}
            else {NBTTagCompound row=rows.get(selected);if(id==4){int kind=GuiOptionCycle.next(row.getInteger("Kind"),4);row.setInteger("Kind",kind);if(kind==1){String text=row.getString("Label");while(text.length()>RedstoneScreenContents.SLIDER_LABEL||font.getStringWidth(text)>RedstoneScreenContents.SLIDER_LABEL_WIDTH)text=text.substring(0,text.length()-1);row.setString("Label",text);}}if(id==5)row.setInteger("Min",GuiOptionCycle.next(row.getInteger("Min"),1,row.getInteger("Max")-2));if(id==6)row.setInteger("Max",GuiOptionCycle.next(row.getInteger("Max"),row.getInteger("Min")+2,15));}}
        if(selected>=0)scroll=Math.max(Math.max(0,selected-visibleRows()+1),Math.min(selected,scroll));
        scroll=Math.max(0,Math.min(scroll,Math.max(0,rows.size()-visibleRows())));load();refresh();save();return true;
    }
    public void mouseClicked(int mx,int my,int button){label.mouseClicked(mx,my,button);channels.mouseClicked(mx,my,button);if(button==0&&mx>=layout.x&&mx<layout.listRight()&&my>=layout.listTop(listOffset)&&my<layout.rowTop(visibleRows(),listOffset)){int next=scroll+(my-layout.listTop(listOffset))/RedstoneRowsLayout.ROW_HEIGHT;if(next<rows.size()&&store()){selected=next;load();refresh();}}}
    public boolean keyTyped(char character,int key){if(key==28||key==156)return save();boolean changed=label.getVisible()&&label.textboxKeyTyped(character,key)||channels.getVisible()&&channels.textboxKeyTyped(character,key);if(changed)save();return changed;}
    public void wheel(int amount){if(amount!=0)scroll=Math.max(0,Math.min(Math.max(0,rows.size()-visibleRows()),scroll+(amount>0?-1:1)));}
    public void update(){label.updateCursorCounter();channels.updateCursorCounter();}
    public void draw(){
        for(int i=0;i<visibleRows()&&scroll+i<rows.size();i++){
            int index=scroll+i,yy=layout.rowTop(i,listOffset);
            Gui.drawRect(layout.x,yy,layout.listRight(),yy+18,index==selected?RedstoneRowsLayout.LIST_SELECTED:RedstoneRowsLayout.LIST_IDLE);
            font.drawString(font.trimStringToWidth(rows.get(index).getString("Label"),layout.listTextWidth()),layout.x+4,yy+5,0xe0ecf5);
        }
        if(selected>=0){
            font.drawString("Label",layout.right,label.y+5,0xdae8f0);label.drawTextBox();
            font.drawString(rows.get(selected).getInteger("Kind")==3?"Listen":"Targets",layout.right,channels.y+5,0xdae8f0);channels.drawTextBox();
        }
    }
}
