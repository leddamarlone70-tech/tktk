package com.hudcolor;

import java.util.concurrent.atomic.AtomicBoolean;

/** Point d'entree unique pour teinter le texte (appele par FontMixin). */
public final class TextHook {

    private static final AtomicBoolean LOGGED = new AtomicBoolean();

    private TextHook() {}

    public static int tint(int color) {
        if (LOGGED.compareAndSet(false, true)) {
            System.out.println("[HudColor] texte : le hook Font.prepare est actif");
        }
        return HudColorConfig.tint(Element.TEXT, color);
    }
}
