package com.vandorlabs.neoforge;

import com.vandorlabs.neoforge.client.NativeDialogTabButton;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Traverse visible notebook states with real widget clicks and record the framebuffer. */
final class NativeDialogGallery {
    private static final Set<String> visited = new LinkedHashSet<>();
    private static com.vandorlabs.ui.DialogTabTraversal walk=new com.vandorlabs.ui.DialogTabTraversal();
    private static String path = "default";

    static void reset() { visited.clear(); walk=new com.vandorlabs.ui.DialogTabTraversal(); path="default"; }
    static void missing(Minecraft mc,String family,Throwable exception)throws java.io.IOException {
        var file=mc.gameDirectory.toPath().resolve("screenshots/gallery-errors.tsv");
        Files.createDirectories(file.getParent());
        Files.writeString(file,family+"\t"+exception+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
    }
    record Tab(String label,int x,int y,boolean enabled) {}
    static boolean page(Minecraft mc,AbstractContainerScreen<?> screen,List<Tab> tabs)throws Exception {
        var dir=mc.gameDirectory.toPath().resolve("screenshots/gallery");
        Files.createDirectories(dir);
        var active=tabs.stream().filter(b->!b.enabled()).map(Tab::label).toList();
        String selected=String.join("-",active);
        if(selected.isEmpty())selected=path;
        String name=selected.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","-");
        if(visited.add(name)){
            var png=screen.getClass().getSimpleName()+"-"+name+".png";
            try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(dir.resolve(png));}
            Files.writeString(dir.resolve("pages.tsv"),screen.getClass().getSimpleName()+"\t"+selected+"\t"+png+"\n",
                    StandardOpenOption.CREATE,StandardOpenOption.APPEND);
        }
        var options=new LinkedHashMap<String,Tab>();
        for(var button:tabs)if(button.enabled())options.put(button.y()+"/"+button.x()+"/"+button.label(),button);
        for(String next;(next=walk.next(selected,new ArrayList<>(options.keySet())))!=null;){
            var button=options.get(next);
            path=button.label();
            if(screen.mouseClicked(button.x()+2,button.y()+2,0))return true;
            options.remove(next);
        }
        return false;
    }
    private NativeDialogGallery(){}
}
