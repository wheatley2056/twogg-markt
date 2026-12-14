package de.twogg.markt.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;

import java.util.List;

/** ItemStack ↔ JSON (mit allen Daten-Komponenten) über den Codec des Spiels. */
public final class Stacks {
    private Stacks() {}

    public static JsonElement toJson(HolderLookup.Provider reg, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return ItemStack.CODEC.encodeStart(reg.createSerializationContext(JsonOps.INSTANCE), stack).result().orElse(null);
    }

    /** Leerer Stapel, wenn nicht lesbar (Item entfernt, Mod fehlt). */
    public static ItemStack fromJson(HolderLookup.Provider reg, JsonElement json) {
        if (json == null || json.isJsonNull()) return ItemStack.EMPTY;
        return ItemStack.CODEC.parse(reg.createSerializationContext(JsonOps.INSTANCE), json).result().orElse(ItemStack.EMPTY);
    }

    public static String toString(HolderLookup.Provider reg, ItemStack stack) {
        JsonElement j = toJson(reg, stack);
        return j == null ? "" : j.toString();
    }

    /** Höchstlänge einer Vorschau in Zeichen; länger → nur Item und Anzahl (seit 0.7.1.s1). */
    public static final int PREVIEW_MAX = 4096;

    /**
     * Gekürzte Vorschau für Fenster (seit 0.7.1.s1): ohne Inhalt von Behältern (Shulkerkiste), Bündeln, Block-Daten und
     * ohne Buchseiten (Titel und Autor bleiben). Eine Shulkerkiste voller beschriebener Bücher passt sonst nicht ins
     * Ansichtspaket. Nur zum Anzeigen – Kauf und Lager arbeiten immer mit dem vollständigen Stapel.
     */
    public static String preview(HolderLookup.Provider reg, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        ItemStack s = stack.copy();
        reset(s, DataComponents.CONTAINER);
        reset(s, DataComponents.BUNDLE_CONTENTS);
        reset(s, DataComponents.BLOCK_ENTITY_DATA);
        WrittenBookContent written = s.get(DataComponents.WRITTEN_BOOK_CONTENT);
        if (written != null && !written.pages().isEmpty()) s.set(DataComponents.WRITTEN_BOOK_CONTENT, written.withReplacedPages(List.of()));
        WritableBookContent writable = s.get(DataComponents.WRITABLE_BOOK_CONTENT);
        if (writable != null && !writable.pages().isEmpty()) s.set(DataComponents.WRITABLE_BOOK_CONTENT, writable.withReplacedPages(List.of()));
        String json = toString(reg, s);
        return json.length() <= PREVIEW_MAX ? json : toString(reg, new ItemStack(s.getItem(), s.getCount()));
    }

    /** Komponente auf den Standard des Items zurücksetzen (oder entfernen, wenn das Item keinen hat). */
    private static <T> void reset(ItemStack s, DataComponentType<T> type) {
        if (!s.has(type)) return;
        T def = s.getPrototype().get(type);
        if (def == null) s.remove(type);
        else s.set(type, def);
    }

    public static ItemStack fromString(HolderLookup.Provider reg, String s) {
        if (s == null || s.isEmpty()) return ItemStack.EMPTY;
        try {
            return fromJson(reg, JsonParser.parseString(s));
        } catch (RuntimeException e) {
            return ItemStack.EMPTY;
        }
    }

    /** Item zu einer ID, oder null. */
    public static Item item(String id) {
        Identifier rl = Identifier.tryParse(id == null ? "" : id);
        if (rl == null) return null;
        Item i = BuiltInRegistries.ITEM.getValue(rl);
        return i == null || i == Items.AIR ? null : i;
    }

    public static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    public static String id(ItemStack stack) {
        return id(stack.getItem());
    }
}
