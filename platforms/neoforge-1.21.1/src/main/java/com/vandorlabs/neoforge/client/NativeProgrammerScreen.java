package com.vandorlabs.neoforge.client;

import com.vandorlabs.neoforge.NativeVehiclePreviewRenderer;
import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import com.vandorlabs.neoforge.programmer.*;
import com.vandorlabs.neoforge.screen.NativeChipJournal;
import com.vandorlabs.programmer.JournalText;
import com.vandorlabs.ui.ProgrammerDialog;
import com.vandorlabs.vehicle.VehiclePreviewShape;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.vandorlabs.ui.ProgrammerDialog.*;

/** Dedicated Programmer inventory, Journal editor and Vehicle Chip preview. */
public class NativeProgrammerScreen extends AbstractContainerScreen<NativeProgrammerMenu> {
    private static volatile long resourceGeneration;
    private long observedResource=-1;
    private final Consumer<ProgrammerSettingsPayload> dispatch;
    private final Map<Integer,Button> buttons=new HashMap<>();
    private EditBox titleField;
    private NativeProgrammerDraft draft,observed,lastSent;
    private ItemStack input=ItemStack.EMPTY,output=ItemStack.EMPTY,master=ItemStack.EMPTY;
    private final NativeVehiclePreviewRenderer preview=new NativeVehiclePreviewRenderer();
    private VehiclePreviewShape vehicleShape;
    private String vehicleName;
    private boolean journalPage,editing,selectedAll,dragging;
    private int page,cursor,scroll,delay,dragOffset;
    private List<FormattedCharSequence> lines=List.of(),cursorLines=List.of();
    private String cachedText,cachedPrefix,footer="";
    private boolean ready,footerHealthy;
    public NativeProgrammerScreen(NativeProgrammerMenu menu,Inventory inventory,Component title){this(menu,inventory,title,PacketDistributor::sendToServer);}
    public NativeProgrammerScreen(NativeProgrammerMenu menu,Inventory inventory,Component title,Consumer<ProgrammerSettingsPayload> dispatch){
        super(menu,inventory,title);this.dispatch=Objects.requireNonNull(dispatch);imageWidth=WIDTH;imageHeight=SHORT_HEIGHT;draft=menu.tile.draft();observed=lastSent=draft;loadInput();
    }
    public static void register(RegisterMenuScreensEvent event,MenuType<NativeProgrammerMenu> type){event.<NativeProgrammerMenu,NativeProgrammerScreen>register(type,NativeProgrammerScreen::new);}
    public static void registerReload(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event){event.registerReloadListener(new net.minecraft.server.packs.resources.SimplePreparableReloadListener<Void>(){
        @Override protected Void prepare(net.minecraft.server.packs.resources.ResourceManager resources,net.minecraft.util.profiling.ProfilerFiller profiler){return null;}
        @Override protected void apply(Void ignored,net.minecraft.server.packs.resources.ResourceManager resources,net.minecraft.util.profiling.ProfilerFiller profiler){resourceGeneration++;}
    });}
    private void ensureResources(){if(observedResource!=resourceGeneration){observedResource=resourceGeneration;invalidateText();refresh();}}
    public Button button(int id){return buttons.get(id);}public EditBox titleField(){return titleField;}
    public NativeProgrammerDraft editingDraft(){return draft;}public boolean journalPage(){return journalPage;}public boolean editing(){return editing;}
    public int page(){return page;}public int scroll(){return scroll;}public int visibleLines(){return ProgrammerDialog.visibleLines(imageHeight);}
    public int paperBottom(){return ProgrammerDialog.paperBottom(imageHeight);}private int extra(){return ProgrammerDialog.extra(imageHeight);}
    public boolean vehiclePage(){return journalPage&&draft.vehicle();}
    private boolean journalEditor(){return journalPage&&!draft.vehicle();}
    private boolean chipInput(){return menu.contents().getItem(1).is(NativeCredentialItems.DATA_CHIP.get());}
    private void loadInput(){
        ItemStack next=menu.contents().getItem(1);
        vehicleName=NativeChipJournal.vehicleName(next);
        vehicleShape=NativeChipJournal.vehiclePreview(next);
        if(!ItemStack.matches(input,next)&&(vehicleName!=null||NativeChipJournal.journal(next)))journalPage=true;
        input=next.copy();output=menu.contents().getItem(2).copy();master=menu.contents().getItem(0).copy();draft=menu.tile.draft();
        if(vehicleName!=null&&!draft.vehicle())draft=new NativeProgrammerDraft(true,false,draft.title(),draft.pages());
        if(!chipInput())draft=new NativeProgrammerDraft(false,false,draft.title(),draft.pages());
        cursor=draft.pages().get(page).length();if(titleField!=null)titleField.setValue(draft.title());invalidateText();
    }
    @Override protected void init(){
        imageHeight=ProgrammerDialog.height(height);super.init();buttons.clear();ready=false;
        titleField=new EditBox(font,leftPos+TITLE_X,topPos+TITLE_Y,TITLE_WIDTH,TITLE_HEIGHT,Component.literal("Journal title"));
        titleField.setMaxLength(JournalText.TITLE_LIMIT);titleField.setValue(draft.title());
        titleField.setResponder(value->{if(ready&&journalEditor()){draft=new NativeProgrammerDraft(false,true,value,draft.pages());invalidateText();refresh();}});
        addRenderableWidget(titleField);
        for (var control:ProgrammerDialog.controls(leftPos,topPos,imageHeight,page,journalPage,chipInput(),
                draft.vehicle(),draft.journal(),false,false)) {
            buttons.put(control.id,addRenderableWidget(NativeDialogWidgets.button(control,ignored->activate(control.id))));
        }
        ready=true;invalidateText();refresh();
    }

    private void activate(int id) {
        switch(id) {
            case INVENTORY -> selectPage(false);
            case JOURNAL -> selectPage(true);
            case TYPE -> cycleType(1);
            case PREVIOUS -> turn(-1);
            case NEXT -> turn(1);
            case DONE -> onClose();
            case PROGRAM -> send(1);
            case COPY -> dispatch.accept(ProgrammerSettingsPayload.copy(menu.containerId));
            default -> throw new IllegalArgumentException("Unknown Programmer control");
        }
    }
    private void invalidateText(){cachedText=cachedPrefix=null;}
    private void refresh(){
        if(titleField==null)return;boolean chip=chipInput();
        boolean vehicle=chip&&draft.vehicle(),journal=chip&&draft.journal();
        if(!vehicle&&!journal)journalPage=false;
        menu.journalPage(journalPage);
        var programProblem=NativeProgrammerRules.problem(menu.contents().getItem(0),menu.contents().getItem(1),menu.contents().getItem(2),draft);
        var copyProblem=NativeProgrammerRules.copyProblem(menu.contents().getItem(1),menu.contents().getItem(2));
        for (var control:ProgrammerDialog.controls(leftPos,topPos,imageHeight,page,journalPage,chip,
                vehicle,journal,programProblem.isEmpty(),copyProblem.isEmpty())) {
            var button=button(control.id);
            button.visible=control.visible;button.active=control.enabled;
            button.setMessage(Component.literal(control.label));
        }
        titleField.setEditable(journal);titleField.setVisible(journalEditor());
        var problem=menu.contents().getItem(2).isEmpty()?programProblem:copyProblem;
        footer=font.plainSubstrByWidth(ProgrammerDialog.footer(problem,copyProblem.isEmpty(),vehicle),FOOTER_WIDTH);
        footerHealthy=problem.isEmpty();
        if(!journalEditor()){editing=false;dragging=false;titleField.setFocused(false);}scroll=Math.max(0,Math.min(scroll,maxScroll()));
    }
    public void cycleType(int direction){if(!chipInput())return;int type=Math.floorMod((draft.vehicle()?2:draft.journal()?1:0)+direction,3);draft=new NativeProgrammerDraft(type==2,type==1,draft.title(),draft.pages());invalidateText();refresh();}
    public void selectPage(boolean secondary){journalPage=secondary&&chipInput()&&(draft.journal()||draft.vehicle());editing=selectedAll=false;titleField.setFocused(false);refresh();}
    private void turn(int direction){page=Math.max(0,Math.min(JournalText.MAX_ENTRIES-1,page+direction));cursor=draft.pages().get(page).length();scroll=0;selectedAll=false;invalidateText();refresh();}
    private List<FormattedCharSequence> paperLines(){String text=paperText(chipInput(),draft.journal(),draft.pages().get(page));if(!Objects.equals(text,cachedText)){cachedText=text;lines=font.split(Component.literal(text),PAPER_WIDTH);}return lines;}
    private List<FormattedCharSequence> cursorLines(){String prefix=draft.pages().get(page).substring(0,cursor)+"_";if(!Objects.equals(prefix,cachedPrefix)){cachedPrefix=prefix;cursorLines=font.split(Component.literal(prefix),PAPER_WIDTH);}return cursorLines;}
    public int maxScroll(){return Math.max(0,paperLines().size()-visibleLines());}
    private int thumbHeight(){return Math.max(10,(paperBottom()-PAPER_TOP)*visibleLines()/Math.max(visibleLines(),paperLines().size()));}
    public int thumbTop(){int travel=paperBottom()-PAPER_TOP-thumbHeight();return PAPER_TOP+(maxScroll()==0?0:travel*scroll/maxScroll());}
    private void drag(double y){int travel=paperBottom()-PAPER_TOP-thumbHeight();scroll=travel<=0?0:(int)Math.round(Math.max(0,Math.min(travel,y-topPos-PAPER_TOP-dragOffset))*maxScroll()/travel);}
    private int cursorAt(double x,double y){String text=draft.pages().get(page);int wantedRow=scroll+Math.max(0,(int)(y-topPos-PAPER_TOP-2)/LINE_HEIGHT),wantedX=Math.max(0,(int)x-leftPos-PAPER_TEXT_X),best=text.length(),distance=Integer.MAX_VALUE;for(int index=0;index<=text.length();index++){var prefix=font.split(Component.literal(text.substring(0,index)+"_"),PAPER_WIDTH);if(prefix.size()-1!=wantedRow)continue;int column=font.width(prefix.getLast())-font.width("_"),gap=Math.abs(column-wantedX);if(gap<distance){distance=gap;best=index;}}return best;}
    private void replace(String text){var pages=new ArrayList<>(draft.pages());pages.set(page,text);draft=new NativeProgrammerDraft(false,draft.journal(),draft.title(),pages);invalidateText();}
    public void insert(String value){if(!chipInput()||!draft.journal())return;if(selectedAll){replace("");cursor=0;selectedAll=false;}String text=draft.pages().get(page),add=JournalText.bounded(value,Math.max(0,JournalText.PAGE_LIMIT-text.length()));replace(text.substring(0,cursor)+add+text.substring(cursor));cursor+=add.length();}
    private void send(int operation){dispatch.accept(new ProgrammerSettingsPayload(menu.containerId,draft.vehicle() && operation<2 ? operation+3 : operation,draft));lastSent=observed=draft;delay=0;}
    private void flushDraft(){if(!draft.equals(lastSent))send(0);}
    /** Same first-observation plus eight-tick debounce used by the released editor. */
    public void advanceEditor(){
        if(!ItemStack.matches(menu.contents().getItem(1),input)){loadInput();refresh();}
        else if(!ItemStack.matches(menu.contents().getItem(2),output)||!ItemStack.matches(menu.contents().getItem(0),master)){output=menu.contents().getItem(2).copy();master=menu.contents().getItem(0).copy();refresh();}
        if(!draft.equals(observed)){observed=draft;delay=DEBOUNCE;}else if(!draft.equals(lastSent)&&delay>0&&--delay==0)send(0);
    }
    @Override protected void containerTick(){super.containerTick();advanceEditor();}
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==1&&button(0).active&&button(0).isMouseOver(x,y)){cycleType(-1);return true;}
        if(journalPage)for(int slot=0;slot<3;slot++){var s=menu.slots.get(slot);if(isHovering(s.x,s.y,16,16,x,y)){selectPage(false);break;}}
        if(journalEditor()&&button==0&&x>=leftPos+PAPER_SCROLL_LEFT&&x<leftPos+PAPER_SCROLL_RIGHT&&y>=topPos+PAPER_TOP&&y<topPos+paperBottom()){int thumb=thumbTop();dragOffset=y>=topPos+thumb&&y<topPos+thumb+thumbHeight()?(int)y-topPos-thumb:thumbHeight()/2;dragging=true;editing=false;drag(y);return true;}
        if(journalEditor()&&button==0&&x>=leftPos+PAPER_LEFT&&x<leftPos+PAPER_SCROLL_LEFT&&y>=topPos+PAPER_TOP&&y<topPos+paperBottom()){editing=true;selectedAll=false;titleField.setFocused(false);cursor=cursorAt(x,y);cachedPrefix=null;return true;}
        editing=false;return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){if(dragging&&button==0){drag(y);return true;}return super.mouseDragged(x,y,button,dx,dy);}
    @Override public boolean mouseReleased(double x,double y,int button){dragging=false;return super.mouseReleased(x,y,button);}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){if(journalEditor()&&vertical!=0){scroll=Math.max(0,Math.min(maxScroll(),scroll+(vertical>0?-1:1)));editing=false;return true;}return super.mouseScrolled(x,y,horizontal,vertical);}
    @Override public boolean charTyped(char character,int modifiers){if(journalEditor()&&titleField.isFocused()&&titleField.charTyped(character,modifiers))return true;if(editing){if(net.minecraft.util.StringUtil.isAllowedChatCharacter(character))insert(String.valueOf(character));return true;}return super.charTyped(character,modifiers);}
    @Override public boolean keyPressed(int key,int scan,int modifiers){
        if(journalEditor()&&titleField.isFocused()&&titleField.keyPressed(key,scan,modifiers))return true;
        if(editing){String text=draft.pages().get(page);boolean control=(modifiers&2)!=0||hasControlDown();if(key==256){editing=false;return true;}if(control&&key==65){selectedAll=true;return true;}if(control&&key==67){minecraft.keyboardHandler.setClipboard(text);return true;}if(control&&key==86){insert(minecraft.keyboardHandler.getClipboard());return true;}if(selectedAll&&(key==259||key==261)){replace("");cursor=0;selectedAll=false;return true;}switch(key){case 259->{if(cursor>0){replace(text.substring(0,cursor-1)+text.substring(cursor));cursor--;}}case 261->{if(cursor<text.length())replace(text.substring(0,cursor)+text.substring(cursor+1));}case 263->cursor=Math.max(0,cursor-1);case 262->cursor=Math.min(text.length(),cursor+1);case 265->cursor=Math.max(0,cursor-36);case 264->cursor=Math.min(text.length(),cursor+36);case 268->cursor=0;case 269->cursor=text.length();case 257,335->insert("\n");default->{}}cachedPrefix=null;return true;}
        if(key==256||minecraft.options.keyInventory.matches(key,scan))flushDraft();return super.keyPressed(key,scan,modifiers);
    }
    @Override public void onClose(){flushDraft();super.onClose();}
    @Override public void removed(){flushDraft();super.removed();}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void renderBackground(GuiGraphics g,int x,int y,float partial){g.fillGradient(0,0,width,height,0xC0101010,0xD0101010);renderBg(g,partial,x,y);}
    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y){
        ensureResources();NativeDialogVisuals.frame(g,leftPos,topPos,imageWidth,imageHeight,com.vandorlabs.ui.DialogStyle.PROGRAMMER);
        ProgrammerDialog.Fill fill=(sx,sy,right,bottom,color)->g.fill(leftPos+sx,topPos+sy,leftPos+right,topPos+bottom,color);
        ProgrammerDialog.frame(fill,imageHeight);
        if(journalEditor()) ProgrammerDialog.paper(fill,imageHeight,editing,selectedAll,thumbTop(),thumbHeight(),maxScroll()>0);
        for(var slot:menu.slots)if(slot.isActive()) ProgrammerDialog.slot(fill,slot.x,slot.y);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        g.drawString(font,TITLE,15,8,-1,false);for(int slot=0;slot<MACHINE_SLOTS;slot++)g.drawString(font,slotLabel(slot),slotLabelX(slot),26,0xffcdd7e4,false);g.drawString(font,"Chip:",15,63,0xFFCDD7E4,false);
        if(vehiclePage()){
            if(vehicleShape!=null){
                g.flush();
                preview.draw(vehicleShape,NativeCredentialItems.company(input),g.pose().last().pose(),g.bufferSource(),
                        126,143+extra()/2F,210,70,170,.5F);
                g.flush();
            }
            if(vehicleName!=null&&!vehicleName.isEmpty())
                g.drawString(font,font.plainSubstrByWidth(vehicleName,216),18,108,0xFFCDD7E4,false);
        }else if(journalEditor()){g.drawString(font,TITLE_LABEL,15,109,0xFFCDD7E4,false);var text=paperLines();var caret=cursorLines();if(editing){if(caret.size()-1<scroll)scroll=Math.max(0,caret.size()-1);if(caret.size()>scroll+visibleLines())scroll=caret.size()-visibleLines();}scroll=Math.max(0,Math.min(scroll,maxScroll()));for(int line=scroll;line<text.size()&&line<scroll+visibleLines();line++)g.drawString(font,text.get(line),PAPER_TEXT_X,PAPER_TOP+2+(line-scroll)*LINE_HEIGHT,-1,false);if(editing&&caret.size()>scroll&&caret.size()<=scroll+visibleLines()){int width=font.width(caret.getLast())-font.width("_");g.drawString(font,"_",PAPER_TEXT_X+width,PAPER_TOP+2+(caret.size()-1-scroll)*LINE_HEIGHT,0xFFA0D8FF,false);}g.drawString(font,pageLabel(page),49,170+extra(),0xFFCDD7E4,false);}
        g.drawString(font,footer,FOOTER_X,FOOTER_Y+extra(),footerHealthy?0xffa8dbb0:0xffff9999,false);
    }
}
