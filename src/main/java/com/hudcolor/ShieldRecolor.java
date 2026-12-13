package com.hudcolor;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Recolorie la texture du bouclier (sans banniere) quand le jeu la charge :
 *  - parties en fer (gris : bord, petits points) = couleur "fer" choisie
 *  - bois (marron) = couleur "bois" choisie ; la couleur la plus frequente du bois devient exactement
 *    la couleur choisie, les rayures plus sombres / plus claires gardent un peu d'ecart (SPREAD)
 *  - contour tres sombre : inchange
 * Les changements s'appliquent au rechargement des textures (F3+T).
 * Les boucliers avec banniere ne sont pas modifies.
 *
 * Cette version ecrit dans le log ("[HudColor] bouclier ...") chaque etape, pour savoir
 * exactement ou ca bloque si le bouclier ne change pas.
 */
public final class ShieldRecolor {

    private static final double DARK_LIMIT = 0.25;      // sous 25 % de la luminosite max : contour, inchange
    private static final double IRON_SATURATION = 0.20; // saturation sous ce seuil : gris = fer ; au dessus : bois
    /** Part de l'ecart d'origine (par rapport a la couleur principale) qu'on garde. */
    private static final double SPREAD = 0.70;

    private static final int DARK = 1, IRON = 2, WOOD = 3;
    private static final String[] NAMES = {"transparent", "contour", "fer", "bois"};

    private static Field nameField;
    private static Field imageField;
    private static boolean fieldsReady;

    // Le chargement des textures est multi-thread : ensemble synchronise
    private static final Set<Object> DONE =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final AtomicBoolean HOOK_LOGGED = new AtomicBoolean();

    private ShieldRecolor() {}

    private static synchronized boolean findFields() {
        if (!fieldsReady) {
            for (Field f : SpriteContents.class.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                if (nameField == null && f.getType() == Identifier.class) nameField = f;
                if (imageField == null && f.getType() == NativeImage.class) imageField = f;
            }
            if (nameField != null) nameField.setAccessible(true);
            if (imageField != null) imageField.setAccessible(true);
            fieldsReady = true;
            System.out.println("[HudColor] bouclier : champs trouves -> id=" + (nameField != null)
                    + ", image=" + (imageField != null));
        }
        return nameField != null && imageField != null;
    }

    public static void apply(Object spriteContents) {
        try {
            if (HOOK_LOGGED.compareAndSet(false, true)) {
                System.out.println("[HudColor] bouclier : le hook SpriteContents est actif");
            }
            if (!findFields()) return;

            if (!(nameField.get(spriteContents) instanceof Identifier id)) return;
            if (!"minecraft".equals(id.getNamespace()) || !id.getPath().endsWith("shield_base_nopattern")) return;
            if (!DONE.add(spriteContents)) return;

            int wood = HudColorConfig.explicitRgb(Element.SHIELD_WOOD);
            int iron = HudColorConfig.explicitRgb(Element.SHIELD_IRON);
            System.out.println("[HudColor] bouclier : texture trouvee " + id
                    + " (bois " + (wood < 0 ? "desactive" : String.format("#%06X", wood))
                    + ", fer " + (iron < 0 ? "desactive" : String.format("#%06X", iron)) + ")");
            if (wood < 0 && iron < 0) return;

            NativeImage img = (NativeImage) imageField.get(spriteContents);
            if (img == null) {
                System.err.println("[HudColor] bouclier : image introuvable dans le sprite");
                return;
            }
            recolor(id, img, wood, iron);
        } catch (Throwable t) {
            System.err.println("[HudColor] Bouclier : recoloriage impossible : " + t);
            t.printStackTrace();
        }
    }

    private static void recolor(Identifier id, NativeImage img, int wood, int iron) {
        int w = img.getWidth();
        int h = img.getHeight();
        int[] px = new int[w * h];
        int[] zone = new int[w * h];
        int vMax = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = img.getPixel(x, y); // ARGB
                px[y * w + x] = p;
                if ((p >>> 24) != 0) vMax = Math.max(vMax, brightness(p));
            }
        }
        if (vMax == 0) {
            System.err.println("[HudColor] bouclier : texture vide ou entierement transparente");
            return;
        }

        Map<Integer, Integer> woodCount = new HashMap<>();
        Map<Integer, Integer> ironCount = new HashMap<>();
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            if ((p >>> 24) == 0) continue;
            int v = brightness(p);
            if (v < DARK_LIMIT * vMax) {
                zone[i] = DARK;
            } else if (saturation(p) < IRON_SATURATION) {
                zone[i] = IRON;
                ironCount.merge(p & 0xFFFFFF, 1, Integer::sum);
            } else {
                zone[i] = WOOD;
                woodCount.merge(p & 0xFFFFFF, 1, Integer::sum);
            }
        }
        int refWood = brightnessOfMostFrequent(woodCount);
        int refIron = brightnessOfMostFrequent(ironCount);

        TreeMap<Integer, int[]> palette = new TreeMap<>();
        int changed = 0;
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            int a = p >>> 24;
            if (a == 0) continue;
            final int currentZone = zone[i];
            palette.computeIfAbsent(p & 0xFFFFFF, k -> new int[]{0, currentZone})[0]++;

            int target;
            int ref;
            if (zone[i] == WOOD && wood >= 0) { target = wood; ref = refWood; }
            else if (zone[i] == IRON && iron >= 0) { target = iron; ref = refIron; }
            else continue;
            if (ref <= 0) continue;

            double ratio = brightness(p) / (double) ref;
            double factor = 1.0 + (ratio - 1.0) * SPREAD;
            int out = (a << 24) | scaleClamp(target, factor);
            img.setPixel(i % w, i / w, out);
            changed++;
        }

        StringBuilder sb = new StringBuilder("[HudColor] bouclier ").append(id).append(" (").append(w).append('x').append(h)
                .append(") : ").append(changed).append(" pixels recolores, palette :");
        for (Map.Entry<Integer, int[]> e : palette.entrySet()) {
            sb.append(String.format(" #%06X=%s(%d)", e.getKey(), NAMES[e.getValue()[1]], e.getValue()[0]));
        }
        System.out.println(sb);
    }

    private static int brightnessOfMostFrequent(Map<Integer, Integer> counts) {
        int best = -1;
        int v = 0;
        for (Map.Entry<Integer, Integer> e : counts.entrySet()) {
            if (e.getValue() > best) {
                best = e.getValue();
                v = brightness(e.getKey());
            }
        }
        return v;
    }

    private static int brightness(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return Math.max(r, Math.max(g, b));
    }

    private static double saturation(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        return max == 0 ? 0 : (max - min) / (double) max;
    }

    private static int scaleClamp(int rgb, double factor) {
        int r = (int) Math.min(255, Math.round(((rgb >> 16) & 0xFF) * factor));
        int g = (int) Math.min(255, Math.round(((rgb >> 8) & 0xFF) * factor));
        int b = (int) Math.min(255, Math.round((rgb & 0xFF) * factor));
        return (r << 16) | (g << 8) | b;
    }
}
