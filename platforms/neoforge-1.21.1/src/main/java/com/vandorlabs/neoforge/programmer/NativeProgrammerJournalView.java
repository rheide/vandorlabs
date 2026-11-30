package com.vandorlabs.neoforge.programmer;

import com.vandorlabs.neoforge.credentials.NativeCredentialItems;
import com.vandorlabs.neoforge.screen.NativeChipJournal;
import com.vandorlabs.programmer.JournalText;
import com.vandorlabs.programmer.JournalOverlay;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;

/** Prepared bounded Input/Output display. No physical stack, platform or arbitrary journal tags. */
public final class NativeProgrammerJournalView {
    public final JournalText journal;
    public final int page;
    public final boolean enchanting;
    public final NativeProgrammerCatalog catalog;
    private final NativeProgrammerDraft contents;
    private final JournalOverlay.Contents overlay;

    private NativeProgrammerJournalView(JournalText journal, NativeProgrammerDraft contents, int page, boolean enchanting,
                                        NativeProgrammerCatalog catalog) {
        this.enchanting = enchanting;
        this.journal = Objects.requireNonNull(journal);
        this.contents = contents;
        this.catalog = catalog;
        this.page = Math.clamp(page, 0, pageCount() - 1);
        List<String> lines = catalog == null ? journal.pages.get(this.page).lines
                : catalog.designs.isEmpty() ? List.of("No buildable models on this chip") : List.of();
        overlay = new JournalOverlay.Contents(true, false, 0, "", journal.title, journal.source, lines, this.page, pageCount());
    }

    private static NativeProgrammerJournalView of(String source, NativeProgrammerDraft contents) {
        return new NativeProgrammerJournalView(JournalText.layout(contents.title(), source, contents.entries()), contents, 0, false, null);
    }

    private static NativeProgrammerJournalView catalog(NativeProgrammerCatalog catalog, int page) {
        return new NativeProgrammerJournalView(JournalText.layout(catalog.title(), "Catalog", new String[]{""}), null, page, false, catalog);
    }

    public static NativeProgrammerJournalView prepare(ItemStack input, ItemStack output, NativeProgrammerDraft draft) {
        if (input.is(NativeCredentialItems.DATA_CHIP.get()) && draft.journal()) return of("Input", draft);
        var catalog = NativeProgrammerCatalog.prepare(input, 1);
        if (catalog == null) catalog = NativeProgrammerCatalog.prepare(output, 2);
        if (catalog != null) return catalog(catalog, 0);
        var text=NativeChipJournal.textData(output);if(text==null)return null;
        var prepared=NativeChipJournal.viewText(text,"Output");var raw=text.getList("JournalPages",Tag.TAG_STRING);var pages=new ArrayList<String>(8);for(int entry=0;entry<8;entry++)pages.add(raw.getString(entry));
        return new NativeProgrammerJournalView(prepared, new NativeProgrammerDraft(false,true,prepared.title,pages),
                0, NativeChipJournal.enchanting(text), null);
    }

    public int pageCount() { return catalog == null ? journal.pages.size() : catalog.pages(); }

    boolean backedBy(int[] kinds, NativeProgrammerDraft draft) {
        if (catalog != null) return kinds[catalog.slot()] == 2;
        return journal.source.equals("Input") ? kinds[1] == 2 && draft.journal() : kinds[2] == 2;
    }

    NativeProgrammerJournalView preservePage(NativeProgrammerJournalView previous) {
        if (previous == null) return this;
        if (catalog != null) {
            if (!catalog.sameDisplay(previous.catalog)) return this;
            return catalog.slot() == previous.catalog.slot() ? previous : withPage(previous.page);
        }
        if (previous.catalog != null || !previous.journal.key.equals(journal.key)) return this;
        return previous.enchanting == enchanting ? previous : withPage(previous.page);
    }

    public NativeProgrammerJournalView withPage(int page) {
        int bounded = Math.clamp(page, 0, pageCount() - 1);
        return bounded == this.page ? this : new NativeProgrammerJournalView(journal, contents, bounded, enchanting, catalog);
    }

    public JournalOverlay.Contents overlay() { return overlay; }

    public CompoundTag write() {
        var result = new CompoundTag();
        if (catalog != null) result.put("Catalog", catalog.write());
        else {
            contents.write(result);
            result.putString("Source", journal.source);
            if (enchanting) result.putString("JournalFont", "enchanting");
        }
        result.putInt("Page", page);
        return result;
    }

    public static NativeProgrammerJournalView read(CompoundTag tag) {
        if (tag.contains("Catalog")) {
            if (!tag.getAllKeys().equals(Set.of("Catalog", "Page")) || !tag.contains("Catalog", Tag.TAG_COMPOUND)
                    || !tag.contains("Page", Tag.TAG_INT)) throw new IllegalArgumentException("Programmer Catalog envelope");
            var catalog = NativeProgrammerCatalog.read(tag.getCompound("Catalog"));
            int page = tag.getInt("Page");
            if (page < 0 || page >= catalog.pages()) throw new IllegalArgumentException("Programmer Catalog page bounds");
            return catalog(catalog, page);
        }
        for(String key:tag.getAllKeys())if(!Set.of("Source","Page","Journal","Title","Pages","JournalFont").contains(key))throw new IllegalArgumentException("Unknown Programmer journal field");
        if(!tag.contains("Source",Tag.TAG_STRING)||!Set.of("Input","Output").contains(tag.getString("Source"))||!tag.contains("Page",Tag.TAG_INT)||!tag.contains("Journal",Tag.TAG_BYTE)||tag.getByte("Journal")!=1||!tag.contains("Title",Tag.TAG_STRING)||tag.getString("Title").length()>40||!(tag.get("Pages") instanceof ListTag pages)||pages.size()!=8||pages.getElementType()!=Tag.TAG_STRING)throw new IllegalArgumentException("Programmer journal projection bounds");
        for(int entry=0;entry<8;entry++)if(pages.getString(entry).length()>512)throw new IllegalArgumentException("Programmer journal entry length");
        if(tag.contains("JournalFont")&&!NativeChipJournal.enchanting(tag))throw new IllegalArgumentException("Programmer journal font");var contents=NativeProgrammerDraft.read(tag,true);return new NativeProgrammerJournalView(JournalText.layout(contents.title(),tag.getString("Source"),contents.entries()),contents,tag.getInt("Page"),NativeChipJournal.enchanting(tag),null);
    }
}
