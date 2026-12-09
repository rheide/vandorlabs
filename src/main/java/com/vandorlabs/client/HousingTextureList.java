package com.vandorlabs.client;

import com.vandorlabs.ui.TextureListLayout;
import com.vandorlabs.screen.VehicleInstrument;

import com.vandorlabs.tiles.ScreenHousingTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.I18n;
import java.util.*;

/** One categorized, scrollable artwork picker with atlas thumbnails. */
final class HousingTextureList {
    static final int ROW_HEIGHT=TextureListLayout.ROW_HEIGHT;
    static final int CANOPY_GLASS_BASE=0x10000000;
    private static final int CUSTOM_ROW=-100000,REDSTONE_ROW=-100001,VEHICLE_ROW=-100002,CHIP_ROW=-100003,NAVIGATION_ROW=-100004;
    private Runnable navigationAction;
    HousingTextureList navigation(Runnable action){navigationAction=action;setSelected(selected());return this;}
    private Runnable chipAction;
    HousingTextureList chip(Runnable action){chipAction=action;setSelected(selected());return this;}
    private java.util.function.IntConsumer vehicleAction;
    private boolean vehicleOpen,vehicleHalf;
    HousingTextureList vehicle(java.util.function.IntConsumer action){
        vehicleAction=action;vehicleOpen=VehicleInstrument.includes(selected);setSelected(selected());return this;
    }
    HousingTextureList vehicleHalf(java.util.function.IntConsumer action){vehicleHalf=true;return vehicle(action);}
    private String vehicleLabel(int choice){
        VehicleInstrument face=VehicleInstrument.forChoice(choice);
        return face.pickerLabel(vehicleHalf)+(VehicleInstrument.gold(choice)?" · Gold":" · Cool");
    }
    private Runnable redstoneAction;
    private boolean redstoneHalf;
    HousingTextureList redstone(Runnable action){redstoneAction=action;setSelected(selected());return this;}
    HousingTextureList redstoneHalf(Runnable action){redstoneHalf=true;return redstone(action);}
    private final Map<Integer,Option> options=new LinkedHashMap<>();
    private final Map<String,List<Option>> groups=new HashMap<>();
    private final boolean nativeOptions;
    static final class Option {
        final int choice; final String label,category; String texture;
        Option(int choice,String label,String category,String texture){this.choice=choice;this.label=label;this.category=category;this.texture=texture;}
    }
    private final int x,y,width;
    private net.minecraft.client.gui.GuiTextField search;
    private String query="";
    private int cursorTick=-1;
    private int count;
    private final List<String> categories=new ArrayList<>();
    private final Set<String> expanded=new HashSet<>();
    private final List<Integer> rows=new ArrayList<>();
    private int selected,scroll,dragOffset,custom=-1,missing=-1;
    private java.util.function.IntConsumer customConsumer;
    HousingTextureList custom(java.util.function.IntConsumer consumer){customConsumer=consumer;setSelected(selected());return this;}
    private boolean dragging,picked;
    boolean picked(){return picked;}
    HousingTextureList(int x,int y,int width,int selected){this(x,y,width,selected,8);}
    HousingTextureList(int x,int y,int width,int selected,int count) {this(x,y,width,selected,count,null);}
    HousingTextureList(int x,int y,int width,int selected,int count,List<Option> nativeEntries) {
        this(x,y,width,selected,count,nativeEntries,HousingTextureList::generalTexture);
    }
    HousingTextureList(int x,int y,int width,int selected,int count,List<Option> nativeEntries,java.util.function.IntPredicate include) {
        this(x,y,width,selected,count,nativeEntries,include,ScreenHousingTextures::menuCategory);
    }
    HousingTextureList(int x,int y,int width,int selected,int count,List<Option> nativeEntries,java.util.function.IntPredicate include,java.util.function.IntFunction<String> category) {
        this(x,y,width,selected,count,nativeEntries,include,category,HousingTextureList::name);
    }
    HousingTextureList(int x,int y,int width,int selected,int count,List<Option> nativeEntries,java.util.function.IntPredicate include,java.util.function.IntFunction<String> category,java.util.function.IntFunction<String> label) {
        this.x=x;this.y=y+ROW_HEIGHT;this.width=width;this.count=TextureListLayout.visibleRows(count*12/ROW_HEIGHT);
        nativeOptions=nativeEntries!=null;
        if(nativeOptions)for(Option option:nativeEntries)options.put(option.choice,option);
        else for(int i=0;i<ScreenHousingTextures.IDS.length;i++)if(ScreenHousingTextures.visible(i) && include.test(i))options.put(i,new Option(i,label.apply(i),category.apply(i),ScreenHousingTextures.fullTexture(i)));
        for(Option option:options.values())groups.computeIfAbsent(option.category,key->new ArrayList<>()).add(option);
        categories.addAll(TextureListLayout.categories(groups.keySet()));
        for(List<Option> group:groups.values())group.sort((a,b)->TextureListLayout.compareOptions(a.label,a.choice,b.label,b.choice));
        setSelected(selected);
    }
    void thumbnail(int choice,String texture){Option option=options.get(choice);if(option!=null)option.texture=texture;}
    static boolean generalTexture(int choice) {
        return ScreenHousingTextures.generalTexture(choice);
    }
    static boolean displayTexture(int choice){
        String category=ScreenHousingTextures.menuCategory(choice);
        return (category.startsWith("Displays") || category.startsWith("Half Displays"))
                && com.vandorlabs.tiles.FrameAppearance.bareChoice(choice)==choice;
    }
    /** Native armor artwork is added locally, leaving every block/screen picker unchanged. */
    static final int NAVIGATION_BLACK=0x0ffffffe,MODEL_ARTWORK=0x0ffffffd;
    static HousingTextureList forNavigation(int x,int y,int width,int selected,int rows){
        return forDisplay(x,y,width,selected,rows,false);
    }
    static HousingTextureList forDisplay(int x,int y,int width,int selected,int rows,boolean nativeArtwork){
        List<Option> entries=new ArrayList<>();entries.add(new Option(NAVIGATION_BLACK,com.vandorlabs.ui.CoreDialog.BLACK,com.vandorlabs.ui.CoreDialog.DISPLAYS,"minecraft:blocks/concrete_black"));
        if(nativeArtwork)entries.add(new Option(MODEL_ARTWORK,com.vandorlabs.ui.CoreDialog.MODEL_ARTWORK,com.vandorlabs.ui.CoreDialog.DISPLAYS,"minecraft:blocks/concrete_gray"));
        for(int i=0;i<ScreenHousingTextures.IDS.length;i++){
            int choice=ScreenHousingTextures.choiceAt(i);
            if(ScreenHousingTextures.visible(i)&&com.vandorlabs.navigation.NavigationScreenSettings.validTexture(choice))entries.add(new Option(choice,name(choice),ScreenHousingTextures.menuCategory(i),ScreenHousingTextures.fullTexture(i)));
        }
        return new HousingTextureList(x,y,width,selected==-2&&nativeArtwork?MODEL_ARTWORK:selected<0?NAVIGATION_BLACK:selected,rows,entries);
    }
    /** Original family artwork plus the ordinary general-material picker. */
    static HousingTextureList forHousing(int x,int y,int width,int selected,int rows,String originalArtwork){
        List<Option> entries=new ArrayList<>();entries.add(new Option(-1,"Original artwork","Housing",originalArtwork));
        for(int i=0;i<ScreenHousingTextures.IDS.length;i++)if(ScreenHousingTextures.visible(i)&&generalTexture(i))entries.add(new Option(ScreenHousingTextures.choiceAt(i),name(i),ScreenHousingTextures.menuCategory(i),ScreenHousingTextures.fullTexture(i)));
        return new HousingTextureList(x,y,width,selected,rows,entries).visibleRows(rows);
    }
    static HousingTextureList forFrames(int x,int y,int width,int selected,int rows){return forFrames(x,y,width,selected,rows,false);}
    static HousingTextureList forFrames(int x,int y,int width,int selected,int rows,boolean display){return forFrames(x,y,width,selected,rows,display,false);}
    static HousingTextureList forFrames(int x,int y,int width,int selected,int rows,boolean display,boolean half){
        List<Option> entries=new ArrayList<>();if(!display)entries.add(new Option(-1,"Original artwork","Frame","vandorlabs:blocks/programmable_glass/metal_side"));
        for(int i=0;i<ScreenHousingTextures.IDS.length;i++)if(frameAllowed(i,half))entries.add(new Option(ScreenHousingTextures.choiceAt(i),name(i),ScreenHousingTextures.menuCategory(i),ScreenHousingTextures.fullTexture(i)));
        return new HousingTextureList(x,y,width,selected,rows,entries);
    }
    static HousingTextureList forFrameSurfaces(int x,int y,int width,int selected,int rows){
        List<Option> entries=new ArrayList<>();
        entries.add(new Option(-1,"Original artwork","Frame","vandorlabs:blocks/programmable_glass/metal_side"));
        for(int i=0;i<ScreenHousingTextures.IDS.length;i++)if(ScreenHousingTextures.visible(i)&&(frameAllowed(i,false)||generalTexture(i)))
            entries.add(new Option(ScreenHousingTextures.choiceAt(i),name(i),ScreenHousingTextures.menuCategory(i),ScreenHousingTextures.fullTexture(i)));
        return new HousingTextureList(x,y,width,selected,rows,entries);
    }
    static boolean frameAllowed(int choice,boolean half){
        com.google.gson.JsonObject entry=ScreenHousingTextures.entry(choice);
        return "Frame".equals(ScreenHousingTextures.category(choice)) && (half || entry==null || !entry.has("frameAspect") || entry.get("frameAspect").getAsDouble()<=1.01);
    }
    static HousingTextureList forGlass(int detail,int x,int y,int width,int selected) {
        List<Option> entries=new ArrayList<>();
        for(int i=0;i<com.vandorlabs.tiles.GlassTextures.IDS.length;i++)entries.add(new Option(i,
                com.vandorlabs.tiles.GlassTextures.LABELS[i],"Glass",
                com.vandorlabs.tiles.GlassTextures.texture(i,detail)));
        return new HousingTextureList(x,y,width,selected,8,entries);
    }
    /** UI-only glass choices coexist with stable saved material IDs in one picker. */
    static HousingTextureList forCanopy(int x,int y,int width,int shade,int material) {
        return forGlassMaterials(1,x,y,width,shade,material);
    }
    static HousingTextureList forGlassMaterials(int detail,int x,int y,int width,int shade,int material) {
        List<Option> entries=new ArrayList<>();
        for(int i=0;i<com.vandorlabs.tiles.GlassTextures.IDS.length;i++)entries.add(new Option(CANOPY_GLASS_BASE+i,
                com.vandorlabs.tiles.GlassTextures.LABELS[i],"Glass",com.vandorlabs.tiles.GlassTextures.texture(i,detail)));
        for(int i=0;i<ScreenHousingTextures.IDS.length;i++)if(ScreenHousingTextures.visible(i) && (generalTexture(i)||displayTexture(i))){
            int choice=ScreenHousingTextures.choiceAt(i);
            entries.add(new Option(choice,name(choice),ScreenHousingTextures.menuCategory(i),ScreenHousingTextures.fullTexture(i)));
        }
        return new HousingTextureList(x,y,width,material<0&&!VehicleInstrument.includes(material)?CANOPY_GLASS_BASE+shade:material,8,entries);
    }
    HousingTextureList keepView(HousingTextureList previous){
        if(previous!=null){expanded.addAll(previous.expanded);query=previous.query;if(previous.search!=null){searchField().setText(previous.search.getText());search.setFocused(previous.search.isFocused());}rebuild();scroll=Math.min(maxScroll(),previous.scroll);ensureSelectedVisible();}
        return this;
    }
    static HousingTextureList forArmor(net.minecraft.item.ItemStack stack,int x,int y,int width,int selected) {
        List<Option> entries=new ArrayList<>();
        for(int i=0;i<ScreenHousingTextures.IDS.length;i++) {
            if(com.vandorlabs.items.ItemProgrammableArmor.listedMaterial(ScreenHousingTextures.choiceAt(i))) {
                int choice=ScreenHousingTextures.choiceAt(i);
                entries.add(new Option(choice,"Lights".equals(ScreenHousingTextures.category(i)) ? ScreenHousingTextures.label(i) : name(choice),ScreenHousingTextures.menuCategory(i),ScreenHousingTextures.fullTexture(i)));
            }
        }
        for(com.vandorlabs.items.ArmorTextures.Entry entry:com.vandorlabs.items.ArmorTextures.ALL)
            if(com.vandorlabs.items.ItemProgrammableArmor.validTexture(stack,entry.choice))
                entries.add(new Option(entry.choice,entry.label,"Armor",entry.icon));
        String sample=com.vandorlabs.items.ItemProgrammableArmor.sample(stack);
        if(sample!=null) {
            net.minecraft.util.ResourceLocation sprite=new net.minecraft.util.ResourceLocation(sample);
            entries.add(new Option(com.vandorlabs.items.ItemProgrammableArmor.SAMPLE_CHOICE,
                    sample,"Sampled",sprite.getResourceDomain()+":textures/"+sprite.getResourcePath()+".png"));
        }
        return new HousingTextureList(x,y,width,selected,8,entries);
    }
    static HousingTextureList forCategory(String category,int x,int y,int width,int selected) {
        return forCategory(category,x,y,width,selected,8);
    }
    static HousingTextureList forCategory(String category,int x,int y,int width,int selected,int count) {
        return new HousingTextureList(x,y,width,selected,count,null,
                choice->(generalTexture(choice) || category.equals(ScreenHousingTextures.category(choice))) && (!"Screens".equals(category)||com.vandorlabs.tiles.FrameAppearance.bareChoice(choice)==choice),
                choice->{com.google.gson.JsonObject e=ScreenHousingTextures.entry(choice);return e!=null&&e.has("menuGroup")?ScreenHousingTextures.menuCategory(choice):"Screens".equals(category)&&e!=null&&e.get("source").getAsString().startsWith("console_inputs/")?"Controls":ScreenHousingTextures.menuCategory(choice);},
                choice->"Screens".equals(category)?name(choice).replaceAll("\\b(Bare|Framed)\\s+",""):name(choice));
    }
    /** One row per door design, using the size selected beside the list. */
    static HousingTextureList forDoors(int detail,int x,int y,int width,int selected) {
        return forDoors(detail,x,y,width,selected,false);
    }
    static HousingTextureList forDoors(int detail,int x,int y,int width,int selected,boolean large) {
        return forDoors(detail,x,y,width,selected,large,true);
    }
    static HousingTextureList forTrapdoors(int detail,int x,int y,int width,int selected) {
        return forDoorOptions(detail,x,y,width,selected,false,false,true);
    }
    static HousingTextureList forDoors(int detail,int x,int y,int width,int selected,boolean large,boolean glassLeaves) {
        return forDoorOptions(detail,x,y,width,selected,large,glassLeaves,false);
    }
    private static HousingTextureList forDoorOptions(int detail,int x,int y,int width,int selected,boolean large,boolean glassLeaves,boolean frames) {
        return new HousingTextureList(x,y,width,selected,8,null,choice->{
            com.google.gson.JsonObject entry=ScreenHousingTextures.entry(choice);
            if(choice>=0&&choice<ScreenHousingTextures.IDS.length&&com.vandorlabs.segmented.SegmentedArtworkPolicy.segmentedOnly(ScreenHousingTextures.IDS[choice]))return false;
            if(!glassLeaves && entry!=null && entry.has("design") && (entry.get("design").getAsInt()==15 || entry.get("design").getAsInt()==16))return false;
            return frames && frameAllowed(choice,false) || (generalTexture(choice) && (entry==null || !entry.has("textureFamily") || entry.get("detail").getAsInt()==detail)) || (com.vandorlabs.tiles.HousingCategoryPolicy.door(ScreenHousingTextures.category(choice)) || large && com.vandorlabs.tiles.HousingCategoryPolicy.doubleDoor(ScreenHousingTextures.category(choice)))
                    && (entry==null || !entry.has("detail") || entry.get("detail").getAsInt()==detail);
        },ScreenHousingTextures::menuCategory,choice->{
            com.google.gson.JsonObject entry=ScreenHousingTextures.entry(choice);
            return entry!=null && entry.has("textureFamily")?name(choice).replaceFirst(" (Small|Large)$",""):name(choice);
        });
    }
    static int doorDetail(int choice) {
        com.google.gson.JsonObject entry=ScreenHousingTextures.entry(choice);
        return entry!=null && entry.has("detail")?Math.min(entry.get("detail").getAsInt(),1):0;
    }
    static int doorSizeChoice(int choice,int detail) {
        com.google.gson.JsonObject entry=ScreenHousingTextures.entry(choice);
        return entry!=null && entry.has("design")?ScreenHousingTextures.doorIndex(entry.get("design").getAsInt(),detail)
                :entry!=null && entry.has("textureFamily")?ScreenHousingTextures.sizedTextureIndex(entry.get("textureFamily").getAsString(),detail):choice;
    }
    HousingTextureList visibleRows(int rows) {
        count=TextureListLayout.visibleRows(rows);
        setSelected(selected());
        return this;
    }
    void setSelected(int choice) {
        custom=((!nativeOptions || customConsumer!=null) && com.vandorlabs.tiles.CustomBlockMaterials.isCustom(choice)
                || nativeOptions && customConsumer!=null && choice>=0 && !options.containsKey(choice)
                    && com.vandorlabs.items.ItemProgrammableArmor.validTexture(choice))?choice:-1;
        missing=!nativeOptions && choice>=com.vandorlabs.tiles.FilesystemTextures.ID_BASE && ScreenHousingTextures.localIndex(choice)==0?choice:-1;
        selected=choice==com.vandorlabs.navigation.NavigationMap.SURFACE?NAVIGATION_ROW:choice==com.vandorlabs.tiles.TileEntityAnimatedScreenSelector.CHIP_SURFACE?CHIP_ROW:VehicleInstrument.includes(choice)?choice:choice==com.vandorlabs.tiles.TileEntityAnimatedScreenSelector.REDSTONE_SURFACE?REDSTONE_ROW:custom>=0?CUSTOM_ROW:nativeOptions?choice:ScreenHousingTextures.localIndex(ScreenHousingTextures.clamp(choice));
        Option option=options.get(selected);if(option!=null)TextureListLayout.expandAncestors(expanded,option.category);rebuild();
        int index=rows.indexOf(selected);scroll=TextureListLayout.centeredScroll(index,count,maxScroll());
    }
    HousingTextureList revealSelected(){
        query="";if(search!=null)search.setText("");setSelected(selected());return this;
    }
    HousingTextureList focusCategory(String category){
        int index=categories.indexOf(category);
        if(index>=0){
            TextureListLayout.expandAncestors(expanded,category);
            rebuild();
            int row=rows.indexOf(TextureListLayout.categoryRow(index));
            if(row>=0)scroll=Math.min(row,maxScroll());
        }
        return this;
    }
    private void ensureSelectedVisible(){
        int index=rows.indexOf(selected);
        // The first row is replaced by its pinned category heading.
        if(TextureListLayout.needsReveal(index,scroll,count))scroll=TextureListLayout.centeredScroll(index,count,maxScroll());
    }
    private void rebuild() {
        rows.clear();
        if(query.isEmpty())TextureListLayout.appendCategories(rows,categories,groups,expanded,option->option.choice);
        else for(Option option:options.values())if(matches(option))rows.add(option.choice);
        if(customConsumer!=null)rows.add(CUSTOM_ROW);
        if(redstoneAction!=null)rows.add(REDSTONE_ROW);
        if(vehicleAction!=null){
            rows.add(VEHICLE_ROW);
            com.vandorlabs.ui.ScreenEditorDialog.vehicleChoices(vehicleHalf,(instrument,label)->{
                for(int choice:new int[]{instrument.choice,instrument.goldChoice()})
                    if(query.isEmpty()?vehicleOpen:TextureListLayout.matches(query,vehicleLabel(choice),com.vandorlabs.ui.ScreenEditorDialog.INSTRUMENT_FOLDER,""))rows.add(choice);
            });
        }
        if(chipAction!=null)rows.add(CHIP_ROW);
        if(navigationAction!=null)rows.add(NAVIGATION_ROW);
        scroll=Math.min(scroll,maxScroll());
    }
    private boolean matches(Option option){return TextureListLayout.matches(query,option.label,option.category,option.texture);}
    private net.minecraft.client.gui.GuiTextField searchField(){
        if(search==null){search=ForgeDialogWidgets.field(TextureListLayout.searchField(x,y-ROW_HEIGHT,width,query),Minecraft.getMinecraft().fontRenderer,128);}
        return search;
    }
    boolean searchClick(int mx,int my,int button){
        if(inventoryPicker!=null)return false;
        net.minecraft.client.gui.GuiTextField search=searchField();
        boolean hit=mx>=search.x && mx<search.x+search.width && my>=search.y && my<search.y+search.height;
        search.mouseClicked(mx,my,button);return hit;
    }
    boolean searchKey(char character,int key){
        if(inventoryPicker!=null)return false;
        net.minecraft.client.gui.GuiTextField search=searchField();
        if(net.minecraft.client.gui.GuiScreen.isCtrlKeyDown() && key==org.lwjgl.input.Keyboard.KEY_F){search.setFocused(true);return true;}
        if(!search.isFocused() || key==org.lwjgl.input.Keyboard.KEY_ESCAPE)return false;
        if(search.textboxKeyTyped(character,key)){String next=TextureListLayout.normalizeQuery(search.getText());if(!next.equals(query)){query=next;scroll=0;rebuild();}}
        return true;
    }
    private boolean parentsExpanded(String path){return TextureListLayout.parentsExpanded(expanded,path);}
    private static int indent(String path){return TextureListLayout.indent(path);}
    /** Pin the category of the first visible texture into the top row. */
    private int visibleChoice(int row) {
        int choice=rows.get(scroll+row);
        if(TextureListLayout.pinCategory(row,count,query.isEmpty())&&options.containsKey(choice))return TextureListLayout.categoryRow(categories.indexOf(options.get(choice).category));
        return choice;
    }
    int selected(){return selected==NAVIGATION_ROW?com.vandorlabs.navigation.NavigationMap.SURFACE:selected==CHIP_ROW?com.vandorlabs.tiles.TileEntityAnimatedScreenSelector.CHIP_SURFACE:VehicleInstrument.includes(selected)?selected:selected==REDSTONE_ROW?com.vandorlabs.tiles.TileEntityAnimatedScreenSelector.REDSTONE_SURFACE:custom>=0?custom:missing>=0?missing:nativeOptions?selected:ScreenHousingTextures.choiceAt(selected);}
    private InventorySamplePicker inventoryPicker;
    void customInventory(){inventoryPicker=new InventorySamplePicker(x,y,width,height(),stack->com.vandorlabs.tiles.CustomBlockMaterials.choice(stack)>=0,stack->{int value=com.vandorlabs.tiles.CustomBlockMaterials.choice(stack);setSelected(value);inventoryPicker=null;customConsumer.accept(value);},()->inventoryPicker=null);}
    private int height(){return ROW_HEIGHT*count;}
    private int maxScroll(){return com.vandorlabs.ui.DialogInput.maxScroll(rows.size(),count);}
    private int thumbHeight(){return com.vandorlabs.ui.DialogInput.thumbHeight(height(),count,rows.size());}
    private int thumbY(){return com.vandorlabs.ui.DialogInput.thumbY(y,height(),thumbHeight(),scroll,maxScroll());}
    boolean click(int mouseX,int mouseY,int button) {
        picked=false;if(searchClick(mouseX,mouseY,button))return true;if(inventoryPicker!=null)return inventoryPicker.click(mouseX,mouseY,button);
        if(button!=0 || mouseY<y || mouseY>=y+height())return false;
        if(mouseX>=x+width && mouseX<x+width+TextureListLayout.SCROLLBAR_WIDTH && maxScroll()>0) {
            dragOffset=mouseY>=thumbY() && mouseY<thumbY()+thumbHeight()?mouseY-thumbY():thumbHeight()/2;
            dragging=true;drag(mouseY);return true;
        }
        if(mouseX<x || mouseX>=x+width)return false;
        int index=scroll+(mouseY-y)/ROW_HEIGHT;if(index>=rows.size())return true;
        int choice=visibleChoice((mouseY-y)/ROW_HEIGHT);
        if(choice==NAVIGATION_ROW){selected=NAVIGATION_ROW;custom=-1;missing=-1;navigationAction.run();return true;}
        if(choice==CHIP_ROW){selected=CHIP_ROW;custom=-1;missing=-1;chipAction.run();return true;}
        if(choice==VEHICLE_ROW){
            vehicleOpen=!vehicleOpen;rebuild();
            if(vehicleOpen&&query.isEmpty()){
                int folder=rows.indexOf(VEHICLE_ROW);
                scroll=Math.max(scroll,Math.min(folder,maxScroll()));
            }
            return true;
        }
        if(VehicleInstrument.includes(choice)){
            selected=choice;custom=-1;missing=-1;vehicleAction.accept(choice);return true;
        }
        if(choice==REDSTONE_ROW){selected=REDSTONE_ROW;custom=-1;missing=-1;redstoneAction.run();return true;}
        if(choice==CUSTOM_ROW){customInventory();return true;}
        if(options.containsKey(choice)){selected=choice;custom=-1;missing=-1;picked=true;}
        else {String category=categories.get(TextureListLayout.categoryIndex(choice));if(!expanded.remove(category))expanded.add(category);rebuild();}
        return true;
    }
    boolean drag(int mouseY) {
        if(inventoryPicker!=null)return false;if(!dragging)return false;
        scroll=com.vandorlabs.ui.DialogInput.scrollForDrag(mouseY,y,height(),thumbHeight(),maxScroll(),dragOffset);return true;
    }
    void release(){dragging=false;}
    boolean wheel(int mouseX,int mouseY,int delta) {
        if(inventoryPicker!=null)return inventoryPicker.wheel(mouseX,mouseY,delta);
        if(delta==0 || mouseX<x || mouseX>=x+width+TextureListLayout.SCROLLBAR_WIDTH || mouseY<y || mouseY>=y+height())return false;
        scroll=com.vandorlabs.ui.DialogInput.wheel(scroll,maxScroll(),delta);return true;
    }
    static String name(int choice) {
        if(com.vandorlabs.tiles.CustomBlockMaterials.isCustom(choice))return CustomBlockTextures.label(choice);
        choice=ScreenHousingTextures.localIndex(choice);
        String label=ScreenHousingTextures.label(choice);
        if(label!=null && "Lights".equals(ScreenHousingTextures.category(choice)))label=label.replaceFirst(" On$","");
        if(label!=null && ScreenHousingTextures.isDoor(choice))label=label.replaceFirst(" (Small|Medium|Large)$","");
        return label!=null?label:I18n.format("tile.vandorlabs."+ScreenHousingTextures.IDS[choice]+".name");
    }
    private void drawThumbnail(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,int yy) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);GlStateManager.color(1,1,1,1);GlStateManager.enableBlend();
        float aspect=UnifiedTextureSprites.aspect(sprite);int tw=16,th=16;
        if(aspect<1)tw=Math.max(1,Math.round(16*aspect));else th=Math.max(1,Math.round(16/aspect));
        new Gui().drawTexturedModalRect(x+3+(16-tw)/2,yy+3+(16-th)/2,sprite,tw,th);
        GlStateManager.disableBlend();
    }
    void draw(FontRenderer font,int mouseX,int mouseY) {
        if(inventoryPicker!=null){inventoryPicker.draw(mouseX,mouseY);return;}
        net.minecraft.client.gui.GuiTextField search=searchField();
        TextureSearchInput.shown(this);
        int tick=Minecraft.getMinecraft().ingameGUI.getUpdateCounter();if(tick!=cursorTick){cursorTick=tick;search.updateCursorCounter();}
        search.drawTextBox();
        if(search.getText().isEmpty()&&!search.isFocused())font.drawString("Search textures",search.x+4,search.y+5,0x8296A2);
        Gui.drawRect(x-1,y-1,x+width+8,y+height()+1,0xFF000000);
        Gui.drawRect(x,y,x+width,y+height(),0xFF0A0A0C);
        Minecraft mc=Minecraft.getMinecraft();
        for(int row=0;row<count && scroll+row<rows.size();row++) {
            int choice=visibleChoice(row),yy=y+row*ROW_HEIGHT;
            boolean hover=mouseX>=x && mouseX<x+width && mouseY>=yy && mouseY<yy+ROW_HEIGHT;
            if(choice==selected || hover)Gui.drawRect(x,yy,x+width,yy+ROW_HEIGHT,choice==selected?0xFF2A4A6A:0xFF1A1A20);
            if(choice==NAVIGATION_ROW){font.drawStringWithShadow("Navigation",x+3,yy+7,choice==selected?0xFFFFE08A:0xFFABCFE8);}
            else if(choice==CHIP_ROW){font.drawStringWithShadow("Chip",x+3,yy+7,choice==selected?0xFFFFE08A:0xFFABCFE8);}
            else if(choice==VEHICLE_ROW){font.drawStringWithShadow((vehicleOpen||!query.isEmpty()?"- ":"+ ")+com.vandorlabs.ui.ScreenEditorDialog.INSTRUMENT_FOLDER,x+3,yy+7,0xFFABCFE8);}
            else if(VehicleInstrument.includes(choice)){
                font.drawStringWithShadow(vehicleLabel(choice),x+11,yy+7,choice==selected?0xFFFFE08A:0xFFD8D8D8);
            }
            else if(choice==REDSTONE_ROW){font.drawStringWithShadow(redstoneHalf?com.vandorlabs.ui.ScreenEditorDialog.SPLIT_REDSTONE_LABEL:"Redstone...",x+3,yy+7,choice==selected?0xFFFFE08A:0xFFABCFE8);}
            else if(choice==CUSTOM_ROW){
                if(custom>=0) {
                    if(!com.vandorlabs.tiles.CustomBlockMaterials.isCustom(custom))drawThumbnail(mc.getTextureMapBlocks().getAtlasSprite(ScreenHousingTextures.fullTexture(custom)),yy);
                    else if(CustomBlockTextures.isDoor(custom)) {
                        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);GlStateManager.color(1,1,1,1);GlStateManager.enableBlend();
                        new Gui().drawTexturedModalRect(x+7,yy+3,CustomBlockTextures.sprite(custom,true),8,8);
                        new Gui().drawTexturedModalRect(x+7,yy+11,CustomBlockTextures.sprite(custom,false),8,8);
                        GlStateManager.disableBlend();
                    } else drawThumbnail(CustomBlockTextures.sprite(custom,false),yy);
                }
                font.drawStringWithShadow(font.trimStringToWidth(custom>=0?"Custom: "+name(custom):"Custom...",width-(custom>=0?26:6)),x+(custom>=0?23:3),yy+7,choice==selected?0xFFFFE08A:0xFFABCFE8);
            }
            else if(!options.containsKey(choice)) {
                String category=categories.get(TextureListLayout.categoryIndex(choice));
                font.drawStringWithShadow(font.trimStringToWidth((expanded.contains(category)?"- ":"+ ")+category.substring(category.lastIndexOf('/')+1),width-6-indent(category)),x+3+indent(category),yy+7,0xFFABCFE8);
            } else {
                com.google.gson.JsonObject metadata=nativeOptions?null:ScreenHousingTextures.entry(ScreenHousingTextures.choiceAt(choice));
                if(metadata!=null && metadata.has("design") && (metadata.get("design").getAsInt()==15 || metadata.get("design").getAsInt()==16)){
                    boolean dark=metadata.get("design").getAsInt()==16;
                    Gui.drawRect(x+6,yy+3,x+17,yy+19,dark?0xFF353C42:0xFFE3E7E9);
                    Gui.drawRect(x+8,yy+6,x+15,yy+16,0xFF7996A1);
                    Gui.drawRect(x+9,yy+6,x+10,yy+15,0xFFC3D8E0);
                    Gui.drawRect(x+15,yy+10,x+17,yy+15,dark?0xFFB9C1C6:0xFF59616A);
                }else drawThumbnail(mc.getTextureMapBlocks().getAtlasSprite(options.get(choice).texture),yy);
                font.drawStringWithShadow(font.trimStringToWidth(options.get(choice).label,width-26),x+23,yy+7,choice==selected?0xFFFFE08A:0xFFD8D8D8);
            }
        }
        if(rows.isEmpty())font.drawString("No matching textures",x+4,y+7,0xABCFE8);
        if(maxScroll()>0){Gui.drawRect(x+width,y,x+width+TextureListLayout.SCROLLBAR_WIDTH,y+height(),0xFF303038);Gui.drawRect(x+width,thumbY(),x+width+TextureListLayout.SCROLLBAR_WIDTH,thumbY()+thumbHeight(),0xFF808090);}
    }
}
