package com.hudcolor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Config sauvegardee dans config/hudcolor.json */
public final class HudColorConfig {

    public static final class Entry {
        public boolean enabled = false;
        public int color = 0xFFFFFF; // RGB
    }

    public static final class Data {
        public boolean globalEnabled = false;
        public int globalColor = 0xFFFFFF;
        public Map<String, Entry> elements = new LinkedHashMap<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static Data data = new Data();

    private HudColorConfig() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("hudcolor.json");
    }

    public static void load() {
        Path path = file();
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path)) {
                Data loaded = GSON.fromJson(reader, Data.class);
                if (loaded != null) {
                    data = loaded;
                }
            } catch (Exception e) {
                System.err.println("[HudColor] Impossible de lire la config, valeurs par defaut utilisees : " + e);
            }
        }
        if (data.elements == null) {
            data.elements = new LinkedHashMap<>();
        }
        for (Element element : Element.values()) {
            data.elements.computeIfAbsent(element.key, k -> new Entry());
        }
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(file().getParent());
            try (Writer writer = Files.newBufferedWriter(file())) {
                GSON.toJson(data, writer);
            }
        } catch (IOException e) {
            System.err.println("[HudColor] Impossible d'ecrire la config : " + e);
        }
    }

    public static Entry get(Element element) {
        return data.elements.computeIfAbsent(element.key, k -> new Entry());
    }


    /** RGB choisi pour cet element (ou la couleur globale), ou -1 si aucune couleur n'est activee. */
    public static int rgbFor(Element element) {
        Entry entry = get(element);
        if (entry.enabled) return entry.color & 0xFFFFFF;
        if (data.globalEnabled) return data.globalColor & 0xFFFFFF;
        return -1;
    }


    /** RGB de cet element seulement s'il est active lui-meme (sans la couleur globale), sinon -1. */
    public static int explicitRgb(Element element) {
        Entry entry = get(element);
        return entry.enabled ? (entry.color & 0xFFFFFF) : -1;
    }

    /**
     * Calcule la couleur a utiliser. On ne change que les couleurs "blanches"
     * (non teintees), pour ne pas ecraser les couleurs voulues par Minecraft
     * (texte rouge, degats, etc.) ni teinter deux fois.
     */
    public static int tint(Element element, int original) {
        if (element == null) return original;
        if ((original & 0xFFFFFF) != 0xFFFFFF) return original;

        Entry entry = get(element);
        int rgb;
        if (entry.enabled) {
            rgb = entry.color;
        } else if (data.globalEnabled) {
            rgb = data.globalColor;
        } else {
            return original;
        }
        return (original & 0xFF000000) | (rgb & 0xFFFFFF);
    }
}
