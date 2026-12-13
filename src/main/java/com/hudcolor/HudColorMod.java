package com.hudcolor;

import net.fabricmc.api.ClientModInitializer;

public class HudColorMod implements ClientModInitializer {
    public static final String MOD_ID = "hudcolor";

    @Override
    public void onInitializeClient() {
        HudColorConfig.load();
    }
}
