package com.vandorlabs.client;

import com.vandorlabs.GuiHandler;
import com.vandorlabs.items.ModItems;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import java.io.File;
import java.io.PrintWriter;
import java.lang.reflect.Method;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.inventory.Container;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** Captures registered editor screens and their notebook pages in a disposable client world. */
final class SourceDialogGallery {
    private static List<GuiButton> buttons(GuiScreen gui) {
        return ReflectionHelper.getPrivateValue(GuiScreen.class,gui,"buttonList","field_146292_n");
    }
    private static String slug(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","-");
    }
    static void run(Minecraft mc, File output) throws Exception {
        File dir = new File(output,"dialog-gallery");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new java.io.IOException("Cannot create dialog gallery");
        com.vandorlabs.ui.DialogWidgetPlacement.verify(c -> {
            if (c.kind == com.vandorlabs.ui.DialogControl.Kind.FIELD) {
                net.minecraft.client.gui.GuiTextField f = ForgeDialogWidgets.field(c, mc.fontRenderer, 100);
                com.vandorlabs.ui.DialogWidgetPlacement.check(c, f.x, f.y, f.width, f.height, f.getText(), true,
                        (x,y) -> { f.mouseClicked(x,y,0); return f.isFocused(); });
            } else {
                GuiButton b = c.kind == com.vandorlabs.ui.DialogControl.Kind.SLIDER
                        ? ForgeDialogWidgets.slider(c,0,10,5,"Level: ",i -> {}) : ForgeDialogWidgets.button(c);
                com.vandorlabs.ui.DialogWidgetPlacement.check(c,b.x,b.y,b.width,b.height,b.displayString,b.enabled,
                        (x,y) -> b.mousePressed(mc,x,y));
            }
        });
        GuiScreen probe = new GuiScreen() {
            @Override public void drawScreen(int x,int y,float partial) {
                drawRect(0,0,width,height,0xff193049);
                for (com.vandorlabs.ui.DialogControl c : com.vandorlabs.ui.DialogWidgetPlacement.page(width,height).controls()) {
                    switch(c.kind) {
                        case FIELD: ForgeDialogWidgets.field(c,fontRenderer,100).drawTextBox(); break;
                        case SLIDER: ForgeDialogWidgets.slider(c,0,10,5,"Level: ",i->{}).drawButton(mc,-1,-1,0); break;
                        default: ForgeDialogWidgets.button(c).drawButton(mc,-1,-1,0); break;
                    }
                }
                DialogHeader.logo(0,0,width,24);
            }
        };
        probe.setWorldAndResolution(mc,427,240);
        ImageIO.write(DialogRenderCapture.image(mc,probe,427,240),"png",new File(dir,"adapter.png"));
        if("true".equals(System.getenv("VANDOR_DIALOG_WIDGETS_ONLY")))return;
        BlockPos at = mc.player.getPosition().up();
        GuiScreen prior = mc.currentScreen;
        Container container = mc.player.openContainer;
        GuiHandler handler = new GuiHandler();
        Set<String> visited = new HashSet<>();
        List<String> failures = new ArrayList<>();
        List<Block> blocks = new ArrayList<>(com.vandorlabs.blocks.ModBlocks.BLOCKS);
        // Choose the same representative as the native gallery before visiting specialized roles.
        java.util.List<String> preferred=Arrays.asList("programmable_block","programmable_viewscreen","hexagonal_fuel_tank");
        blocks.sort(Comparator.comparingInt(block->{int index=preferred.indexOf(block.getRegistryName().getResourcePath());return index<0?preferred.size():index;}));
        Set<String> roles = new HashSet<>();
        Method mouse;
        try { mouse = GuiScreen.class.getDeclaredMethod("mouseClicked",int.class,int.class,int.class); }
        catch (NoSuchMethodException e) { mouse = GuiScreen.class.getDeclaredMethod("func_73864_a",int.class,int.class,int.class); }
        mouse.setAccessible(true);
        try (PrintWriter manifest = new PrintWriter(new File(dir,"pages.tsv"),"UTF-8")) {
            ItemStack held=mc.player.getHeldItemMainhand();
            try {
                Item[] items={ModItems.PROGRAMMABLE_HELMET,ModItems.DUPLIFIER,ModItems.REDSTONE_TRANSMITTER};
                int[] dialogs={GuiHandler.GUI_PROGRAMMABLE_ARMOR,GuiHandler.GUI_DUPLIFIER,GuiHandler.GUI_TRANSMITTER_ITEM};
                for(int i=0;i<items.length;i++){
                    mc.player.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(items[i]));
                    GuiScreen gui=(GuiScreen)handler.getClientGuiElement(dialogs[i],mc.player,mc.world,0,0,0);
                    if(gui==null)throw new IllegalStateException("Missing held item editor "+items[i].getRegistryName());
                    capturePages(mc,gui,dir,gui.getClass().getSimpleName(),manifest,mouse);
                }
            } finally {
                mc.player.setHeldItem(EnumHand.MAIN_HAND,held);
                mc.player.openContainer=container;
            }
            capturePages(mc,VehicleControllerDialogChecks.create(true),dir,"GuiVehicleController",manifest,mouse);
            for (Block block : blocks) {
                String name = block.getRegistryName().getResourcePath();
                String role = block.getClass().getName();
                if (name.matches(".*(cockpit|pilot|longburn|maxwell|screen|programmable|console|input|builder|observer|tank|waypoint|rack|slot|coupler).*")
                        && !name.startsWith("screen_") && !name.startsWith("animated_")) role += "/" + name;
                if (name.equals("gear_extender")||name.equals("push_button")||name.equals("rocket_thruster"))role=name;
                if (!roles.add(role)) continue;
                mc.world.setBlockState(at,block.getDefaultState(),2);
                if(name.equals("gear_extender")&&mc.world.getTileEntity(at) instanceof com.vandorlabs.gear.GearTileEntity){
                    GuiScreen gear=new GuiModularGear(new com.vandorlabs.container.ContainerModularGear(
                            (com.vandorlabs.gear.GearTileEntity)mc.world.getTileEntity(at)));
                    capturePages(mc,gear,dir,"GuiModularGear",manifest,mouse);
                    visited.add("GuiModularGear");
                }
                for (int id = 0; id <= GuiHandler.GUI_APU; id++) {
                    if (id==7 || id==13 || id==29 || id==11 || id==12) continue;
                    GuiScreen gui;
                    try { gui=(GuiScreen)handler.getClientGuiElement(id,mc.player,mc.world,at.getX(),at.getY(),at.getZ()); }
                    catch (RuntimeException unavailable) { continue; }
                    if (gui==null) continue;
                    String family=gui.getClass().getSimpleName();
                    String key=family+(name.matches(".*(cockpit|longburn|maxwell|display_arm|vehicle_controller|battery_block|half_console).*")?"-"+name:"");
                    if(family.equals("GuiRedstoneChannel")&&name.equals("rocket_thruster"))key="GuiPropulsion";
                    if(family.equals("GuiRedstoneChannel")&&name.equals("push_button"))key="GuiMountedButton";
                    if(family.equals("GuiProgrammableInput"))key=family+"-"+name;
                    if(family.equals("GuiAutopilot"))key=family+"-"+name;
                    if(family.equals("GuiProgrammableWall")&&!name.equals("programmable_block"))key=family+"-"+name;
                    if(visited.contains(key))continue;
                    try {
                        capturePages(mc,gui,dir,key,manifest,mouse);
                        visited.add(key);
                    } catch(Exception failure) {
                        failures.add(key + ": " + failure);
                        manifest.println("ERROR\t"+key+"\t"+failure);
                    }
                    finally { mc.player.openContainer=container; }
                }
            }
        } finally { mc.displayGuiScreen(prior);mc.player.openContainer=container; }
        if(!failures.isEmpty())throw new IllegalStateException("Dialog capture failures: "+failures);
        if(visited.size()<10)throw new IllegalStateException("Incomplete dialog reference capture: "+visited);
    }
    private static void capturePages(Minecraft mc, GuiScreen gui, File dir, String key, PrintWriter manifest, Method mouse)throws Exception {
        gui.setWorldAndResolution(mc,427,240);
        Set<String> captured=new HashSet<>();
        com.vandorlabs.ui.DialogTabTraversal walk=new com.vandorlabs.ui.DialogTabTraversal();
        String fallback="default";
        for(int clicks=0;clicks<1500;clicks++){
            Map<String,GuiButton> options=new LinkedHashMap<>();
            List<String> selected=new ArrayList<>();
            for(GuiButton tab:buttons(gui))if(tab.visible&&tab instanceof DialogTabButton){
                if(tab.enabled)options.put(Integer.toString(tab.id),tab);
                else selected.add(slug(tab.displayString));
            }
            String page=selected.isEmpty()?fallback:String.join("-",selected);
            if(captured.add(page))capture(mc,gui,dir,key,page,manifest);
            String next=walk.next(page,new ArrayList<>(options.keySet()));
            if(next==null)return;
            GuiButton tab=options.get(next);
            fallback=slug(tab.displayString);
            mouse.invoke(gui,tab.x+2,tab.y+2,0);
        }
        throw new IllegalStateException("Unbounded notebook transitions for "+key);
    }
    private static void capture(Minecraft mc,GuiScreen gui,File dir,String family,String page,PrintWriter out)throws Exception {
        String file=family+"-"+page+".png";
        ImageIO.write(DialogRenderCapture.image(mc,gui,gui.width,gui.height),"png",new File(dir,file));
        out.println(family+"\t"+page+"\t"+file);
    }
    private SourceDialogGallery() {}
}
