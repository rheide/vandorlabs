package com.vandorlabs.neoforge.programmer;

import com.vandorlabs.credentials.CatalogChipPolicy;
import com.vandorlabs.machines.BuilderRecipeCatalog;
import com.vandorlabs.neoforge.builders.NativeBlockRecipeData;
import com.vandorlabs.neoforge.credentials.NativeChipTypes;
import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import com.vandorlabs.programmer.JournalText;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** Catalog pages hold only ordered blueprint IDs and the Screen reader's safe block recipe. */
public final class NativeProgrammerCatalog {
    private static final int MAX_TITLE = JournalText.TITLE_LIMIT + "Catalog Chip ()".length();
    private static final int MAX_PAGES = CatalogChipPolicy.MAX_DESIGNS * CatalogChipPolicy.MACHINES.length;
    private static final Set<String> FIELDS = Set.of("Title", "Slot", "Designs", "Recipe");
    private final int slot;
    private final String title;
    public final List<String> designs;
    private final CompoundTag recipe;

    private NativeProgrammerCatalog(int slot, String title, List<String> designs, CompoundTag recipe) {
        this.slot = slot;
        this.title = title;
        this.designs = List.copyOf(designs);
        this.recipe = recipe;
    }

    static NativeProgrammerCatalog prepare(ItemStack chip, int slot) {
        if (!NativeCredentialItems.accepts(chip, true) || !"catalog".equals(NativeChipTypes.type(chip))) return null;
        CompoundTag chipData = NativeChipTypes.data(chip);
        var payload = chipData.getCompound("Catalog");
        var designs = new LinkedHashSet<String>();
        if (payload.contains("Version", Tag.TAG_INT) && payload.getInt("Version") == CatalogChipPolicy.VERSION) {
            var byMachine = payload.getCompound("Designs");
            for (String machine : CatalogChipPolicy.MACHINES) addDesigns(byMachine.getList(machine, Tag.TAG_STRING), designs);
        }
        String label = JournalText.bounded(chipData.getString("CatalogName"), JournalText.TITLE_LIMIT);
        String title = label.isEmpty() ? "Catalog Chip" : "Catalog Chip (" + label + ")";
        var recipe = designs.contains(NativeBlockRecipeData.ID) ? NativeBlockRecipeData.publicData(chip) : null;
        return new NativeProgrammerCatalog(slot, title, new ArrayList<>(designs), recipe);
    }

    private static void addDesigns(ListTag source, Set<String> designs) {
        if (source.size() > CatalogChipPolicy.MAX_DESIGNS) return;
        var machine = new ArrayList<String>(source.size());
        for (int i = 0; i < source.size(); i++) {
            String id = source.getString(i);
            if (id.startsWith("vandorlabs:")) id = id.substring("vandorlabs:".length());
            if (!CatalogChipPolicy.valid(id)) return;
            machine.add(BuilderRecipeCatalog.canonical(id));
        }
        designs.addAll(machine);
    }

    public int pages() { return Math.max(1, designs.size()); }
    String title() { return title; }
    int slot() { return slot; }
    public ItemStack recipe() { return recipe == null ? ItemStack.EMPTY : NativeBlockRecipeData.readPublic(recipe); }

    boolean sameDisplay(NativeProgrammerCatalog other) {
        return other != null && title.equals(other.title) && designs.equals(other.designs)
                && java.util.Objects.equals(recipe, other.recipe);
    }

    CompoundTag write() {
        var tag = new CompoundTag();
        tag.putString("Title", title);
        tag.putInt("Slot", slot);
        var entries = new ListTag();
        for (String design : designs) entries.add(StringTag.valueOf(design));
        tag.put("Designs", entries);
        if (recipe != null) tag.put("Recipe", recipe.copy());
        return tag;
    }

    static NativeProgrammerCatalog read(CompoundTag tag) {
        if (!FIELDS.containsAll(tag.getAllKeys()) || !tag.contains("Title", Tag.TAG_STRING)
                || tag.getString("Title").length() > MAX_TITLE || !tag.contains("Slot", Tag.TAG_INT)
                || tag.getInt("Slot") < 1 || tag.getInt("Slot") > 2 || !(tag.get("Designs") instanceof ListTag entries)
                || entries.size() > MAX_PAGES || !entries.isEmpty() && entries.getElementType() != Tag.TAG_STRING)
            throw new IllegalArgumentException("Programmer Catalog projection bounds");
        var designs = new LinkedHashSet<String>();
        for (int i = 0; i < entries.size(); i++) {
            String id = entries.getString(i);
            if (!CatalogChipPolicy.valid(id) || !designs.add(id)) throw new IllegalArgumentException("Programmer Catalog design ID");
        }
        CompoundTag recipe = null;
        if (tag.contains("Recipe")) {
            if (!tag.contains("Recipe", Tag.TAG_COMPOUND) || !designs.contains(NativeBlockRecipeData.ID))
                throw new IllegalArgumentException("Unexpected Programmer Catalog recipe");
            var raw = tag.getCompound("Recipe");
            NativeBlockRecipeData.readPublic(raw);
            recipe = raw.copy();
        }
        return new NativeProgrammerCatalog(tag.getInt("Slot"), tag.getString("Title"), new ArrayList<>(designs), recipe);
    }
}
