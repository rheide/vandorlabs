package com.vandorlabs.client;

import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.blocks.BlockProgrammableConsole;
import com.vandorlabs.blocks.BlockProgrammableDiagonalScreen;
import com.vandorlabs.blocks.BlockProgrammableFullInput;
import com.vandorlabs.container.ContainerAnimatedScreenSelector;
import com.vandorlabs.network.MessageSyncScreenSelector;
import com.vandorlabs.network.PacketHandler;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.ScreenHousingTextures;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Mouse;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Selector GUI: a scrollable list of every screen family (bare/framed
 * variants collapsed to one entry) with texture thumbnails, a redstone
 * enable checkbox, an Off/Static/Animated mode control, a Bare/Framed
 * variant checkbox, and the slow/normal/fast speed control. Every change is
 * pushed to the server immediately so the block previews live behind the GUI.
 */
@SideOnly(Side.CLIENT)
public class GuiAnimatedScreenSelector extends GuiContainer {

    private static class Entry {
        final ModBlocks.ScreenOption option;
        final String name;

        Entry(ModBlocks.ScreenOption option, String name) {
            this.option = option;
            this.name = name;
        }
    }

    private static final int ROW_H = 12;
    private static final int LIST_ROWS = 8;
    private static final int LIST_H = ROW_H * LIST_ROWS;

    private ProgrammableDialogLayout layout;
    private int textureTab;
    private final TileEntityAnimatedScreenSelector te;
    private final BlockPos pos;
    private final List<Entry> entries = new ArrayList<>();
    private final boolean console;
    private final boolean diagonalScreen;
    private final boolean fullInput;
    private final boolean displayArm;
    private DisplayArmPane armPane;

    private ModBlocks.ScreenOption selectedOption;
    private boolean framed;
    private boolean smallInput;
    private boolean redstoneEnabled;
    private boolean redstoneInverted;
    private int displayMode;
    private int speedIndex;
    private String inputPanel;
    private int housingTexture;
    private HousingTextureList housingList;
    private ScreenTextureList screenList,inputList;

    private int scrollIndex;
    private boolean draggingScrollbar;
    private int inputScrollIndex;
    private boolean draggingInputScrollbar;

    private GuiButton redstoneButton;
    private com.vandorlabs.ui.DialogPage playbackPage;
    private GuiButton modeOffButton;
    private GuiButton modeStaticButton;
    private GuiButton modeAnimatedButton;
    private GuiButton frameButton;
    private GuiButton slowButton;
    private GuiButton normalButton;
    private GuiButton fastButton;
    private GuiTextField channelField;

    private int listLeft;
    private int listTop;
    private int listRight;
    private int listBottom;
    private int inputListLeft;
    private int inputListTop;
    private int inputListRight;
    private int inputListBottom;

    public GuiAnimatedScreenSelector(InventoryPlayer playerInventory,
            TileEntityAnimatedScreenSelector te) {
        super(new ContainerAnimatedScreenSelector(playerInventory, te));
        this.te = te;
        this.pos = te.getPos();
        this.console = te.getWorld() != null
                && te.getWorld().getBlockState(pos).getBlock() instanceof BlockProgrammableConsole;
        this.diagonalScreen = te.getWorld() != null && te.getWorld().getBlockState(pos)
                .getBlock() instanceof BlockProgrammableDiagonalScreen;
        this.fullInput = te.getWorld() != null && te.getWorld().getBlockState(pos)
                .getBlock() instanceof BlockProgrammableFullInput;
        this.displayArm = te instanceof com.vandorlabs.tiles.TileEntityDisplayArm;
        this.xSize = 420;
        this.ySize = 240;
        this.redstoneEnabled = te.isRedstoneEnabled();
        redstoneInverted=te.isRedstoneInverted();
        this.smallInput = te.isSmallInput();
        this.displayMode = te.getDisplayMode();
        this.speedIndex = te.baseAnimationSpeed();
        this.inputPanel = te.getInputPanel();
        this.housingTexture = te.getHousingTexture();
        for (ModBlocks.ScreenOption option : ModBlocks.SCREEN_OPTIONS) {
            String raw = I18n.format("tile.vandorlabs." + option.bareId + ".name");
            String name = raw.replaceFirst("\\b(Bare|Framed) ", "")
                    .replace("Control Panel", "Panel")
                    .replace("Communications", "Comms")
                    .replace("Engineering", "Eng.")
                    .replaceAll(" Left$", " L")
                    .replaceAll(" Right$", " R");
            entries.add(new Entry(option, name));
        }
        Collections.sort(entries, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                return String.CASE_INSENSITIVE_ORDER.compare(a.name, b.name);
            }
        });
        // Restore the tile's selection; fall back to the engineering screen.
        String teId = te.getSelectedScreen();
        Entry current = null;
        for (Entry e : entries) {
            if (teId.equals(e.option.bareId) || teId.equals(e.option.framedId)) {
                current = e;
                break;
            }
        }
        if (current == null) {
            for (Entry e : entries) {
                if (ScreenHousingTextures.canonicalScreen("engineering_screen").equals(e.option.bareId)) {
                    current = e;
                    break;
                }
            }
        }
        if (current == null && !entries.isEmpty()) {
            current = entries.get(0);
        }
        selectedOption = current != null ? current.option : null;
        if (selectedOption != null) {
            if (teId.equals(selectedOption.bareId) || teId.equals(selectedOption.framedId)) {
                if (selectedOption.hasPair()) {
                    framed = teId.equals(selectedOption.framedId);
                } else {
                    framed = ModBlocks.DISPLAY_FRAMED_IDS.contains(teId);
                }
            } else {
                framed = te.isFramed();
            }
        }
    }

    /** Block id currently addressed: the selected family's active variant. */
    private String activeId() {
        if (selectedOption == null) {
            return ScreenHousingTextures.canonicalScreen("engineering_screen");
        }
        return framed ? selectedOption.framedId : selectedOption.bareId;
    }

    private NativeRedstoneRowsPane[] rowEditors=new NativeRedstoneRowsPane[TileEntityAnimatedScreenSelector.REDSTONE_SLOTS];private int rowSlot=-1;
    private boolean rowsPage(){return rowSlot>=0&&textureTab==(rowSlot>=TileEntityAnimatedScreenSelector.SPLIT_TOP?0:rowSlot);}
    int inlineTransmitterSelector(){return rowsPage()?rowEditors[rowSlot].selector():0;}
    private void openRows(int slot){if(slot<TileEntityAnimatedScreenSelector.SPLIT_TOP){te.setSurfaceTexture(slot,TileEntityAnimatedScreenSelector.REDSTONE_SURFACE);PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageSurfaceTexture(te.getPos(),slot,TileEntityAnimatedScreenSelector.REDSTONE_SURFACE));}rowSlot=slot;if(rowEditors[slot]==null)rowEditors[slot]=new NativeRedstoneRowsPane(this,te,slot);initGui();}
    private FrameAppearancePane framePane;
    private boolean splitPage(){return textureTab==0&&!rowsPage()&&framePane!=null&&framePane.splitDisplay();}
    private boolean framePage(){return textureTab==10;}
    private boolean armPage(){return displayArm&&textureTab==11;}
    private DisplayActivationPane activationPane;
    private ReceiverPane receiver;
    @Override public void initGui() {
        String receiverDraft=channelField==null?ChannelFields.text(te.getRedstoneChannels()):channelField.getText();
        layout=new ProgrammableDialogLayout(width,height);xSize=layout.width;ySize=layout.height;
        int redstoneWidth=Math.min(400,xSize-24),redstoneX=layout.left+(xSize-redstoneWidth)/2;
        receiver=new ReceiverPane(40,0,mc.fontRenderer,redstoneX,layout.top+58,redstoneWidth,te.getRedstoneChannels(),RedstoneActivationButton.mode(redstoneEnabled,redstoneInverted));
        super.initGui();buttonList.clear();buttonList.add(new GuiButton(198,redstoneX,layout.top+130,redstoneWidth,20,"Transmitter..."));Keyboard.enableRepeatEvents(true);
        int tabs=console?5:4,rows=layout.rows(true);
        buttonList.add(layout.fullTab(90,0,tabs,"Displays"));
        if(console)buttonList.add(layout.fullTab(91,1,tabs,"Controls"));
        buttonList.add(layout.fullTab(console?92:91,console?2:1,tabs,"Sides"));
        buttonList.add(layout.fullTab(console?93:92,tabs-1,tabs,"Redstone"));buttonList.add(layout.fullTab(197,tabs-2,tabs,"Frame"));
        listLeft=layout.listX;listTop=guiTop+54;listRight=listLeft+layout.listWidth;listBottom=listTop+rows*HousingTextureList.ROW_HEIGHT;
        String[] ids=new String[entries.size()],labels=new String[entries.size()];
        for(int i=0;i<ids.length;i++){ids[i]=entries.get(i).option.bareId;labels[i]=entries.get(i).name;}
        screenList=new ScreenTextureList(listLeft,listTop,layout.listWidth,8,activeId(),ids,labels,false).visibleRows(rows).restore(te.getSurfaceTexture(0)).custom(value->chooseArtwork(screenList,0)).redstone(pos,0,()->openRows(0)).chip(te,0);
        if(console)inputList=new ScreenTextureList(listLeft,listTop,layout.listWidth,8,inputPanel,TileEntityAnimatedScreenSelector.INPUT_PANELS,null,true).visibleRows(rows).restore(te.getSurfaceTexture(1)).custom(value->chooseArtwork(inputList,1)).redstone(pos,1,()->openRows(1));
        housingList=new HousingTextureList(listLeft,listTop,layout.listWidth,housingTexture)
                .visibleRows(rows).custom(value->{housingTexture=value;te.setHousingTexture(value);sendUpdate();});
        playbackPage=com.vandorlabs.ui.ScreenEditorDialog.playback(layout.shared(),displayMode,speedIndex,
                key->I18n.format("gui.vandorlabs.selector."+key));
        modeOffButton=ForgeDialogWidgets.button(playbackPage.control(1));
        modeStaticButton=ForgeDialogWidgets.button(playbackPage.control(2));
        modeAnimatedButton=ForgeDialogWidgets.button(playbackPage.control(3));
        slowButton=ForgeDialogWidgets.button(playbackPage.control(10));
        normalButton=ForgeDialogWidgets.button(playbackPage.control(11));
        fastButton=ForgeDialogWidgets.button(playbackPage.control(12));
        frameButton=layout.control(4,98,"");redstoneButton=receiver.button();
        java.util.Collections.addAll(buttonList,modeOffButton,modeStaticButton,modeAnimatedButton,slowButton,normalButton,fastButton,frameButton,redstoneButton);
        buttonList.add(layout.control(32,142,sidesLabel()));
        if(fullInput||displayArm)buttonList.add(layout.control(30,172,""));
        if(diagonalScreen)buttonList.add(layout.control(33,172,diagonalShapeLabel()));
        channelField=receiver.field();
        ChannelFields.configure(channelField);
        channelField.setText(receiverDraft);
        buttonList.add(ForgeDialogWidgets.button(com.vandorlabs.ui.ScreenEditorDialog.done(layout.shared())));refreshButtons();refreshTabs();if(framePage()){for(GuiButton b:buttonList)if(b.id!=20&&b.id!=197&&(b.id<90||b.id>93))b.visible=false;channelField.setVisible(false);if(framePane==null)framePane=new FrameAppearancePane(this,te).splitRedstone(this::openRows);framePane.init(54,buttonList);}else if(rowsPage()){for(GuiButton b:buttonList)if(b.id!=20&&b.id!=197&&(b.id<90||b.id>93))b.visible=false;channelField.setVisible(false);rowEditors[rowSlot].init(buttonList);}
        if(textureTab==0&&!rowsPage()){if(framePane==null)framePane=new FrameAppearancePane(this,te).splitRedstone(this::openRows);framePane.initDisplay(buttonList);}
        if(activationPane==null)activationPane=new DisplayActivationPane(this,te,false);activationPane.init(layout,buttonList,textureTab,console?3:2);
        if(displayArm){
            addArmTab();
            if(armPage()){
                for(GuiButton button:buttonList)if(button.id!=20&&!isTopTab(button.id))button.visible=false;
                channelField.setVisible(false);
                if(armPane==null)armPane=new DisplayArmPane((com.vandorlabs.tiles.TileEntityDisplayArm)te);
                armPane.init(layout,buttonList);
            }
        }
    }

    private static boolean isTopTab(int id){return id>=90&&id<=93||id==197||id==199||id>=650&&id<=653;}

    /** Activation may expand Displays into several state tabs; reserve space for Arm afterwards. */
    private void addArmTab(){
        GuiButton arm=layout.fullTab(199,0,1,"Arm");arm.enabled=!armPage();
        List<GuiButton> tabs=new ArrayList<>();
        for(GuiButton button:buttonList)if(isTopTab(button.id))tabs.add(button);
        tabs.sort(Comparator.comparingInt(button->button.x));
        tabs.add(arm);
        int available=layout.width-24-2*(tabs.size()-1),minimum=0;
        int[] widths=new int[tabs.size()];
        for(int index=0;index<tabs.size();index++){
            widths[index]=fontRenderer.getStringWidth(tabs.get(index).displayString)+8;
            minimum+=widths[index];
        }
        int extra=Math.max(0,available-minimum),x=layout.left+12;
        for(int index=0;index<tabs.size();index++){
            GuiButton button=tabs.get(index);
            int tabWidth=minimum>available?available/tabs.size():widths[index]+extra/tabs.size();
            if(index==tabs.size()-1)tabWidth=layout.left+layout.width-12-x;
            button.x=x;button.y=layout.top+30;button.width=tabWidth;
            button.displayString=fontRenderer.trimStringToWidth(button.displayString,Math.max(0,tabWidth-4));
            x+=tabWidth+2;
        }
        buttonList.add(arm);
    }
    private void refreshTabs(){for(GuiButton b:buttonList)if(b.id==197)b.enabled=!framePage();for(GuiButton b:buttonList)if(b.id>=90 && b.id<=(console?93:92))b.enabled=b.id-90!=textureTab;}

    private String diagonalShapeLabel(){return "Profile: "+(te.isShallowDiagonalScreen()?"Shallow":"Full");}
    private String sidesLabel(){return "Texture: "+com.vandorlabs.render.TextureLayoutMode.label(te.getSurfaceTextureLayout());}
    private void refreshButtons() {
        for(GuiButton b:buttonList)if(b.id==198)b.visible=textureTab==(console?3:2)&&(te.hasRedstoneScreen(0)||te.hasRedstoneScreen(1));
        int sides=console?2:1,redstone=sides+1;channelField.setVisible(textureTab==redstone);if(!channelField.getVisible())channelField.setFocused(false);for(GuiButton option:buttonList){if(option.id==0||option.id==198)option.visible=textureTab==redstone&&(option.id!=198||te.hasRedstoneScreen(0)||te.hasRedstoneScreen(1));else if(option.id==32)option.visible=textureTab==sides;else if(option.id>=1&&option.id<=3||option.id>=10&&option.id<=12)option.visible=textureTab<sides;}

        for(GuiButton button:buttonList)if(button.id==33)button.visible=textureTab==0;
        for(GuiButton button:buttonList)if(button.id==30){button.visible=textureTab==0;button.displayString="Size: "+(smallInput?"Small":"Full");}
        receiver.setMode(RedstoneActivationButton.mode(redstoneEnabled,redstoneInverted));
        modeOffButton.enabled = displayMode != TileEntityAnimatedScreenSelector.MODE_OFF;
        modeStaticButton.enabled = displayMode != TileEntityAnimatedScreenSelector.MODE_STATIC;
        modeAnimatedButton.enabled = displayMode != TileEntityAnimatedScreenSelector.MODE_ANIMATED;
        frameButton.visible=false;frameButton.displayString = ((console && textureTab==1?inputList.framed():framed) ? "[x] " : "[ ] ")
                + I18n.format("gui.vandorlabs.selector.framed");
        frameButton.enabled = console && textureTab==1?inputList.hasPair():textureTab==0 && selectedOption != null && selectedOption.hasPair();
        slowButton.enabled = speedIndex != 0;
        normalButton.enabled = speedIndex != 1;
        fastButton.enabled = speedIndex != 2;
    }

    private void sendUpdate() {
        if(channel()<0)return;
        PacketHandler.INSTANCE.sendToServer(new MessageSyncScreenSelector(pos,
                activeId(), redstoneEnabled, displayMode, framed, speedIndex,
                inputPanel, inputPanel, diagonalScreen?te.isShallowDiagonalScreen():smallInput, channel(), housingTexture).withRedstoneInverted(redstoneInverted).withChannels(ChannelFields.parse(channelField)));
    }

    private void chooseArtwork(ScreenTextureList picker,int slot) {
        String nativeId=picker.selected();
        if(nativeId==null){te.setSurfaceTexture(slot,picker.choice());PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageSurfaceTexture(pos,slot,picker.choice()));return;}
        if(slot==1)inputPanel=nativeId;
        else for(Entry entry:entries)if(entry.option.bareId.equals(nativeId)){selectedOption=entry.option;framed=picker.framed();break;}
        te.setSurfaceTexture(slot,-1);PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageSurfaceTexture(pos,slot,-1));refreshButtons();sendUpdate();
    }

    private int channel() {return ChannelFields.first(channelField);}

    @Override
    protected void actionPerformed(GuiButton button) {
        if(armPage()){
            if((button.id==20||isTopTab(button.id))&&!armPane.commit())return;
            if(armPane.action(button))return;
        }
        if(button.id==199){textureTab=11;initGui();return;}
        if(activationPane.action(button)){if(button.id>=650&&button.id<=653){textureTab=0;rowSlot=-1;}redstoneEnabled=te.isRedstoneEnabled();redstoneInverted=te.isRedstoneInverted();initGui();return;}
        if(button.id==198)return;

        if(button.id==580&&rowsPage()){rowEditors[rowSlot].save();rowSlot=-1;initGui();return;}
        if(rowsPage()&&rowEditors[rowSlot].action(button))return;
        if((framePage()||textureTab==0&&!rowsPage())&&framePane.action(button)){initGui();return;}
        if(button.id==197){textureTab=10;initGui();return;}

        if(button.id>=90 && button.id<=(console?93:92)){textureTab=button.id-90;initGui();return;}
        if(button.id==33){te.setShallowDiagonalScreen(!te.isShallowDiagonalScreen());button.displayString=diagonalShapeLabel();sendUpdate();return;}
        if(button.id==32){te.setSurfaceTextureLayout(GuiOptionCycle.next(te.getSurfaceTextureLayout(),3));button.displayString=sidesLabel();PacketHandler.INSTANCE.sendToServer(new com.vandorlabs.network.MessageProgrammableSlabSides(pos,te.getSurfaceTextureLayout()));return;}
        switch (button.id) {
            case 30:
                smallInput=!smallInput;
                break;
            case 0:
                {int trigger=GuiOptionCycle.next(!redstoneEnabled?0:redstoneInverted?2:1,3);redstoneEnabled=trigger!=0;redstoneInverted=trigger==2;}
                break;
            case 1:
                displayMode = TileEntityAnimatedScreenSelector.MODE_OFF;
                break;
            case 2:
                displayMode = TileEntityAnimatedScreenSelector.MODE_STATIC;
                break;
            case 3:
                displayMode = TileEntityAnimatedScreenSelector.MODE_ANIMATED;
                break;
            case 4:
                if(console && textureTab==1){
                    if(!inputList.hasPair())return;
                    inputList.setFramed(!inputList.framed());inputPanel=inputList.selected();
                    break;
                }
                if (selectedOption == null || !selectedOption.hasPair()) {
                    return;
                }
                framed = !framed;
                screenList.setFramed(framed);
                break;
            case 10:
                speedIndex = 0;
                break;
            case 11:
                speedIndex = 1;
                break;
            case 12:
                speedIndex = 2;
                break;
            case 20:
                if(channel()<0)return;
                sendUpdate();
                mc.player.closeScreen();
                return;
            default:
                return;
        }
        refreshButtons();
        sendUpdate();
    }

    private int maxScroll() {
        return Math.max(0, entries.size() - LIST_ROWS);
    }

    private void clampScroll() {
        scrollIndex = Math.max(0, Math.min(maxScroll(), scrollIndex));
    }

    private int maxInputScroll() {
        return Math.max(0, TileEntityAnimatedScreenSelector.INPUT_PANELS.length - LIST_ROWS);
    }

    private void clampInputScroll() {
        inputScrollIndex = Math.max(0, Math.min(maxInputScroll(), inputScrollIndex));
    }

    private int rowAt(int mouseY) {
        int row = (mouseY - listTop) / ROW_H + scrollIndex;
        if (row < 0 || row >= entries.size()) {
            return -1;
        }
        return row;
    }

    private int inputRowAt(int mouseY) {
        int row = (mouseY - inputListTop) / ROW_H + inputScrollIndex;
        return row >= 0 && row < TileEntityAnimatedScreenSelector.INPUT_PANELS.length
                ? row : -1;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if(armPage()){
            if(GuiOptionCycle.rightClick(mc,buttonList,mouseX,mouseY,mouseButton,this::actionPerformed,
                    DisplayArmPane.SIZE,DisplayArmPane.INPUT,DisplayArmPane.FACING))return;
            armPane.click(mouseX,mouseY,mouseButton);
            super.mouseClicked(mouseX,mouseY,mouseButton);
            return;
        }
        if(GuiOptionCycle.rightClick(mc,buttonList,mouseX,mouseY,mouseButton,this::actionPerformed,33,640,641))return;
        if(mouseButton==0)for(GuiButton option:new java.util.ArrayList<>(buttonList))if((option.id==640||option.id==641)&&option.visible&&option.mousePressed(mc,mouseX,mouseY)){option.playPressSound(mc.getSoundHandler());actionPerformed(option);return;}
        if(activationPane.active()){activationPane.click(mouseX,mouseY,mouseButton);super.mouseClicked(mouseX,mouseY,mouseButton);return;}

        if(rowsPage()){if(!rowEditors[rowSlot].click(mouseX,mouseY,mouseButton))super.mouseClicked(mouseX,mouseY,mouseButton);return;}
        if(textureTab==0&&!rowsPage()&&!splitPage()&&framePane.click(mouseX,mouseY,mouseButton))return;
        if(framePage()||splitPage()){if(!framePane.click(mouseX,mouseY,mouseButton))super.mouseClicked(mouseX,mouseY,mouseButton);return;}
        if(GuiOptionCycle.rightClick(mc,buttonList,mouseX,mouseY,mouseButton,this::actionPerformed,0,4,30,32))return;
        if (textureTab==(console?2:1) && housingList.click(mouseX, mouseY, mouseButton)) {
            if (housingTexture != housingList.selected()) {
                housingTexture = housingList.selected();
                sendUpdate();
            }
            return;
        }
        if(console && textureTab==1 && inputList.click(mouseX,mouseY,mouseButton)){if(inputList.picked())chooseArtwork(inputList,1);return;}
        if(textureTab==0 && screenList.click(mouseX,mouseY,mouseButton)){if(screenList.picked())chooseArtwork(screenList,0);return;}
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if(channelField.getVisible())channelField.mouseClicked(mouseX,mouseY,mouseButton);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        activationPane.release();if(framePane!=null)framePane.release();
        screenList.release();if(inputList!=null)inputList.release();
        draggingScrollbar = false;
        if (housingList != null) housingList.release();
        draggingInputScrollbar = false;
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton,
            long timeSinceLastClick) {
        if(armPage()){super.mouseClickMove(mouseX,mouseY,clickedMouseButton,timeSinceLastClick);return;}
        if(activationPane.active()){activationPane.drag(mouseY);return;}
        if(framePage()||splitPage()){framePane.drag(mouseY);return;}
        if (housingList != null && housingList.drag(mouseY)) return;
        if(screenList.drag(mouseY) || inputList!=null && inputList.drag(mouseY))return;
        super.mouseClickMove(mouseX,mouseY,clickedMouseButton,timeSinceLastClick);
    }

    private void dragScrollbarTo(int mouseY) {
        float frac = (float) (mouseY - listTop) / (float) LIST_H;
        frac = Math.max(0.0F, Math.min(1.0F, frac));
        scrollIndex = Math.round(frac * maxScroll());
        clampScroll();
    }

    private void dragInputScrollbarTo(int mouseY) {
        float frac = (float) (mouseY - inputListTop) / (float) LIST_H;
        frac = Math.max(0.0F, Math.min(1.0F, frac));
        inputScrollIndex = Math.round(frac * maxInputScroll());
        clampInputScroll();
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        if(armPage())return;
        int wheel = Mouse.getEventDWheel();if(activationPane.active()){activationPane.wheel(Mouse.getEventX()*width/mc.displayWidth,height-Mouse.getEventY()*height/mc.displayHeight-1,wheel);return;}if(rowsPage()){rowEditors[rowSlot].wheel(wheel);return;}if(framePage()||splitPage()){framePane.wheel(Mouse.getEventX()*width/mc.displayWidth,height-Mouse.getEventY()*height/mc.displayHeight-1,wheel);return;}
        if (textureTab==(console?2:1) && housingList.wheel(Mouse.getEventX() * width / mc.displayWidth,
                height - Mouse.getEventY() * height / mc.displayHeight - 1, wheel)) return;
        int mx=Mouse.getEventX()*width/mc.displayWidth,my=height-Mouse.getEventY()*height/mc.displayHeight-1;
        if(textureTab==0)screenList.wheel(mx,my,wheel);else if(console && textureTab==1)inputList.wheel(mx,my,wheel);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if(armPage()&&armPane.key(typedChar,keyCode))return;
        if(activationPane.key(typedChar,keyCode))return;
        if(rowsPage()&&rowEditors[rowSlot].key(typedChar,keyCode))return;
        if (channelField.getVisible() && channelField.textboxKeyTyped(typedChar,keyCode)) {
            if (channel() >= 0) sendUpdate();
            return;
        }
        if (keyCode == 1 || keyCode == mc.gameSettings.keyBindInventory.getKeyCode()) {
            mc.player.closeScreen();
        }
    }

    @Override public void drawScreen(int mouseX,int mouseY,float partialTicks) {
        drawDefaultBackground();
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+ySize,0xFF19232C);
        drawRect(guiLeft,guiTop,guiLeft+xSize,guiTop+24,0xFF304858);
        fontRenderer.drawString(displayArm?"Programmable Display Arm":I18n.format(console?"gui.vandorlabs.console.title":fullInput?"gui.vandorlabs.full_input.title":diagonalScreen?"gui.vandorlabs.diagonal_screen.title":"gui.vandorlabs.selector.title"),guiLeft+12,guiTop+8,0xFFFFFF);
        if(!activationPane.active()){
        if(rowsPage())rowEditors[rowSlot].draw();else if(textureTab==0&&!splitPage())screenList.draw(fontRenderer,mouseX,mouseY);
        else if(console && textureTab==1)inputList.draw(fontRenderer,mouseX,mouseY);
        else if(textureTab==(console?2:1))housingList.draw(fontRenderer,mouseX,mouseY);
        if(!rowsPage()&&textureTab<(console?2:1))for(com.vandorlabs.ui.DialogControl c:playbackPage.controls())
            if(c.kind==com.vandorlabs.ui.DialogControl.Kind.LABEL)fontRenderer.drawString(c.label,c.x,c.y,0xDAE8F0);
        }
        if(textureTab==(console?3:2))receiver.drawLabel();
        if(framePage()||splitPage())framePane.draw(mouseX,mouseY);
        if(armPage())armPane.draw();
        DialogHeader.logo(guiLeft,guiTop,xSize);activationPane.draw(mouseX,mouseY);super.drawScreen(mouseX,mouseY,partialTicks);DialogOverlay.prepare();channelField.drawTextBox();
        if(armPage())armPane.drawFields();
    }

    @Override public void updateScreen() { super.updateScreen(); channelField.updateCursorCounter();if(armPage())armPane.tick(); }
    @Override public void onGuiClosed() { super.onGuiClosed(); Keyboard.enableRepeatEvents(false); }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        // Background is drawn custom in drawScreen; the container has no slots.
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
