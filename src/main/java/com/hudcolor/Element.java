package com.hudcolor;

/**
 * Les elements du HUD / de l'interface qu'on peut colorier.
 * "key" sert de nom dans le fichier de config et dans les traductions.
 */
public enum Element {
    HOTBAR("hotbar"),
    HEARTS("hearts"),
    HUNGER("hunger"),
    ARMOR("armor"),
    AIR("air"),
    XP("xp"),
    CROSSHAIR("crosshair"),
    INVENTORY("inventory"),
    MENUS("menus"),
    TEXT("text"),
    // Bouclier (modele 3D, pas un sprite du HUD : gere par ShieldRecolor, pas par forPath)
    SHIELD_WOOD("shield_wood"),
    SHIELD_IRON("shield_iron");

    public final String key;

    Element(String key) {
        this.key = key;
    }

    /** Trouve l'element a partir du chemin d'une texture ou d'un sprite GUI. */
    public static Element forPath(String path) {
        if (path.startsWith("hud/hotbar")) return HOTBAR;
        if (path.startsWith("hud/heart/")) return HEARTS;
        if (path.startsWith("hud/food_")) return HUNGER;
        if (path.startsWith("hud/armor_")) return ARMOR;
        if (path.startsWith("hud/air")) return AIR;
        if (path.startsWith("hud/experience_bar")) return XP;
        if (path.startsWith("hud/crosshair")) return CROSSHAIR;
        if (path.startsWith("container/") || path.startsWith("textures/gui/container/")) return INVENTORY;
        if (path.startsWith("widget/") || path.startsWith("tooltip/") || path.startsWith("tab_")) return MENUS;
        return null;
    }
}
