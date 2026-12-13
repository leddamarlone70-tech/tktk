package com.hudcolor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Colorie certains sprites du HUD zone par zone, a partir du vrai sprite de Minecraft
 * (donc les resource packs sont respectes) :
 *
 *  COEURS     : bordure inchangee / interieur = couleur / ombre = couleur x 0.70
 *  NOURRITURE : contour inchange / partie marron = couleur / petite zone sombre = couleur x 0.80
 *               partie rouge = couleur eclaircie / os (pixels neutres clairs) inchange
 *
 * Le sprite est lu une fois, le resultat est garde en memoire.
 * La premiere fois, la palette trouvee est ecrite dans les logs ("[HudColor] palette ...").
 */
public final class SpriteRecolor {

    // --- reglages (a ajuster si besoin) ---
    /** En dessous de ce rapport (luminosite du pixel / luminosite max du sprite) : contour. */
    private static final double BORDER_LIMIT = 0.30;

    private static final double HEART_BODY_LIMIT = 0.88;     // entre BORDER_LIMIT et ca : ombre
    private static final double HEART_SHADOW_FACTOR = 0.70;  // ombre = couleur x 0.70

    private static final double FOOD_NEUTRAL_SATURATION = 0.25; // en dessous : os / blanc, inchange
    private static final double FOOD_RED_MAX_GREEN_RATIO = 0.42; // vert/rouge en dessous : "partie rouge"
    private static final double FOOD_SHADOW_RATIO = 0.93;       // marron plus sombre que 93 % du marron principal : ombre
    private static final double FOOD_SHADOW_FACTOR = 0.80;      // ombre = couleur x 0.80
    private static final double FOOD_RED_LIGHTEN = 0.30;        // rouge = couleur melangee a 30 % de blanc

    // zones
    private static final int BORDER = 1, NEUTRAL = 2, RED = 3, SHADOW = 4, BODY = 5;
    private static final String[] ZONE_NAMES = {"transparent", "contour", "neutre", "rouge", "ombre", "corps"};

    private static final class Shape {
        int width;
        int height;
        final List<int[]> rects = new ArrayList<>(); // {x0, y0, x1, y1, argb}
    }

    private static final Map<String, Shape> CACHE = new HashMap<>();
    private static final Set<String> LOGGED = new HashSet<>();

    private SpriteRecolor() {}

    /** Seuls les sprites "pleins" sont recolores. Fonds vides et effets (poison, faim, gel...) restent d'origine. */
    public static boolean isRecolorable(Element element, String path) {
        if (element == Element.HEARTS) {
            String prefix = "hud/heart/";
            if (!path.startsWith(prefix)) return false;
            String name = path.substring(prefix.length());
            return !(name.contains("container") || name.contains("poisoned") || name.contains("withered")
                    || name.contains("frozen") || name.contains("absorbing"));
        }
        if (element == Element.HUNGER) {
            return path.equals("hud/food_full") || path.equals("hud/food_half");
        }
        return false;
    }

    /** @return true si le sprite a ete dessine ici (le dessin d'origine doit alors etre saute). */
    public static boolean draw(GuiGraphics graphics, Element element, Identifier sprite,
                               int x, int y, int w, int h, int color) {
        if (!isRecolorable(element, sprite.getPath())) return false;
        if ((color & 0xFFFFFF) != 0xFFFFFF) return false; // deja teinte par autre chose

        int rgb = HudColorConfig.rgbFor(element);
        if (rgb < 0) return false;

        Shape shape = get(element, sprite, rgb);
        if (shape == null) return false;

        int baseAlpha = (color >>> 24) & 0xFF;
        for (int[] r : shape.rects) {
            int a = (r[4] >>> 24) * baseAlpha / 255;
            if (a == 0) continue;
            int argb = (a << 24) | (r[4] & 0xFFFFFF);
            int x0 = x + r[0] * w / shape.width;
            int y0 = y + r[1] * h / shape.height;
            int x1 = x + r[2] * w / shape.width;
            int y1 = y + r[3] * h / shape.height;
            graphics.fill(x0, y0, x1, y1, argb);
        }
        return true;
    }

    private static Shape get(Element element, Identifier sprite, int rgb) {
        String key = element.key + "|" + sprite + "#" + rgb;
        if (CACHE.containsKey(key)) return CACHE.get(key);
        Shape shape = build(element, sprite, rgb);
        if (CACHE.size() > 300) CACHE.clear();
        CACHE.put(key, shape);
        return shape;
    }

    private static Shape build(Element element, Identifier sprite, int rgb) {
        try {
            Identifier file = Identifier.fromNamespaceAndPath(sprite.getNamespace(),
                    "textures/gui/sprites/" + sprite.getPath() + ".png");
            Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(file);
            if (resource.isEmpty()) return null;

            BufferedImage img;
            try (InputStream in = resource.get().open()) {
                img = ImageIO.read(in);
            }
            if (img == null) return null;

            int width = img.getWidth();
            int height = img.getHeight();
            int n = width * height;
            int[] pixels = new int[n];
            int vMax = 0;
            for (int py = 0; py < height; py++) {
                for (int px = 0; px < width; px++) {
                    int p = img.getRGB(px, py);
                    pixels[py * width + px] = p;
                    if ((p >>> 24) == 0) continue;
                    vMax = Math.max(vMax, brightness(p));
                }
            }
            if (vMax == 0) return null;

            // 1) on classe chaque pixel dans une zone
            int[] zone = new int[n];
            if (element == Element.HEARTS) {
                classifyHeart(pixels, zone, vMax);
            } else {
                classifyFood(pixels, zone, vMax);
            }
            logPalette(sprite, pixels, zone);

            // 2) on repeint selon la zone
            int heartShadow = scale(rgb, HEART_SHADOW_FACTOR);
            int foodShadow = scale(rgb, FOOD_SHADOW_FACTOR);
            int foodRed = lighten(rgb, FOOD_RED_LIGHTEN);
            int[] out = new int[n];
            for (int i = 0; i < n; i++) {
                int p = pixels[i];
                int a = p >>> 24;
                if (a == 0) continue;
                switch (zone[i]) {
                    case SHADOW -> out[i] = (a << 24) | (element == Element.HEARTS ? heartShadow : foodShadow);
                    case BODY -> out[i] = (a << 24) | rgb;
                    case RED -> out[i] = (a << 24) | foodRed;
                    default -> out[i] = p; // contour, neutre : inchanges
                }
            }

            // 3) on regroupe les pixels identiques d'une meme ligne en rectangles
            Shape shape = new Shape();
            shape.width = width;
            shape.height = height;
            for (int py = 0; py < height; py++) {
                int px = 0;
                while (px < width) {
                    int c = out[py * width + px];
                    if (c == 0) { px++; continue; }
                    int end = px + 1;
                    while (end < width && out[py * width + end] == c) end++;
                    shape.rects.add(new int[]{px, py, end, py + 1, c});
                    px = end;
                }
            }
            return shape;
        } catch (Exception e) {
            System.err.println("[HudColor] Impossible de colorier " + sprite + " : " + e);
            return null;
        }
    }

    private static void classifyHeart(int[] pixels, int[] zone, int vMax) {
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            if ((p >>> 24) == 0) continue;
            double ratio = brightness(p) / (double) vMax;
            if (ratio < BORDER_LIMIT) zone[i] = BORDER;
            else if (ratio < HEART_BODY_LIMIT) zone[i] = SHADOW;
            else zone[i] = BODY;
        }
    }

    private static void classifyFood(int[] pixels, int[] zone, int vMax) {
        Map<Integer, Integer> brownCount = new HashMap<>();
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            if ((p >>> 24) == 0) continue;
            int r = (p >> 16) & 0xFF;
            int g = (p >> 8) & 0xFF;
            int b = p & 0xFF;
            int v = Math.max(r, Math.max(g, b));
            int min = Math.min(r, Math.min(g, b));
            double saturation = v == 0 ? 0 : (v - min) / (double) v;

            if (v < BORDER_LIMIT * vMax) {
                zone[i] = BORDER;
            } else if (saturation < FOOD_NEUTRAL_SATURATION) {
                zone[i] = NEUTRAL;                                   // os, reflets blancs
            } else if (r >= g && r >= b && g < FOOD_RED_MAX_GREEN_RATIO * r) {
                zone[i] = RED;                                       // partie rouge
            } else {
                zone[i] = BODY;                                      // marron (ombre decidee ci-dessous)
                brownCount.merge(p & 0xFFFFFF, 1, Integer::sum);
            }
        }

        // le marron le plus frequent = le marron "principal" ; plus sombre que lui = ombre
        int refV = 0;
        int best = -1;
        for (Map.Entry<Integer, Integer> e : brownCount.entrySet()) {
            if (e.getValue() > best) {
                best = e.getValue();
                refV = brightness(e.getKey());
            }
        }
        for (int i = 0; i < pixels.length; i++) {
            if (zone[i] == BODY && brightness(pixels[i]) < FOOD_SHADOW_RATIO * refV) {
                zone[i] = SHADOW;
            }
        }
    }

    /** Ecrit une fois dans les logs les couleurs du sprite et la zone choisie pour chacune. */
    private static void logPalette(Identifier sprite, int[] pixels, int[] zone) {
        if (!LOGGED.add(sprite.toString())) return;
        TreeMap<Integer, int[]> palette = new TreeMap<>();
        for (int i = 0; i < pixels.length; i++) {
            if ((pixels[i] >>> 24) == 0) continue;
            int[] info = palette.computeIfAbsent(pixels[i] & 0xFFFFFF, k -> new int[]{0, zone[i]});
            info[0]++;
        }
        StringBuilder sb = new StringBuilder("[HudColor] palette ").append(sprite).append(" :");
        for (Map.Entry<Integer, int[]> e : palette.entrySet()) {
            sb.append(String.format(" #%06X=%s(%d)", e.getKey(), ZONE_NAMES[e.getValue()[1]], e.getValue()[0]));
        }
        System.out.println(sb);
    }

    private static int brightness(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return Math.max(r, Math.max(g, b));
    }

    private static int scale(int rgb, double factor) {
        int r = (int) Math.round(((rgb >> 16) & 0xFF) * factor);
        int g = (int) Math.round(((rgb >> 8) & 0xFF) * factor);
        int b = (int) Math.round((rgb & 0xFF) * factor);
        return (r << 16) | (g << 8) | b;
    }

    private static int lighten(int rgb, double amount) {
        int r = (int) Math.round(((rgb >> 16) & 0xFF) + (255 - ((rgb >> 16) & 0xFF)) * amount);
        int g = (int) Math.round(((rgb >> 8) & 0xFF) + (255 - ((rgb >> 8) & 0xFF)) * amount);
        int b = (int) Math.round((rgb & 0xFF) + (255 - (rgb & 0xFF)) * amount);
        return (r << 16) | (g << 8) | b;
    }
}
