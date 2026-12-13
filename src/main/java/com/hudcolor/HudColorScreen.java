package com.hudcolor;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import me.shedaniel.clothconfig2.gui.entries.SubCategoryListEntry;
import me.shedaniel.clothconfig2.impl.builders.SubCategoryBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.Screen;

/** Ecran de reglages (Cloth Config) avec un color picker par element. */
public final class HudColorScreen {

    private HudColorScreen() {}

    public static Screen create(Screen parent) {
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("hudcolor.title"))
                .setSavingRunnable(HudColorConfig::save);

        ConfigEntryBuilder entries = builder.entryBuilder();

        // --- Onglet "General" : couleur globale (tout d'un coup)
        ConfigCategory general = builder.getOrCreateCategory(Component.translatable("hudcolor.category.general"));

        general.addEntry(entries
                .startBooleanToggle(Component.translatable("hudcolor.global.enabled"), HudColorConfig.data.globalEnabled)
                .setDefaultValue(false)
                .setTooltip(Component.translatable("hudcolor.global.enabled.tooltip"))
                .setSaveConsumer(value -> HudColorConfig.data.globalEnabled = value)
                .build());

        general.addEntry(entries
                .startColorField(Component.translatable("hudcolor.global.color"), HudColorConfig.data.globalColor)
                .setDefaultValue(0xFFFFFF)
                .setSaveConsumer(value -> HudColorConfig.data.globalColor = value)
                .build());

        // --- Onglet "Elements" : un choix par element
        ConfigCategory elements = builder.getOrCreateCategory(Component.translatable("hudcolor.category.elements"));

        for (Element element : Element.values()) {
            HudColorConfig.Entry entry = HudColorConfig.get(element);

            SubCategoryBuilder sub = entries
                    .startSubCategory(Component.translatable("hudcolor.element." + element.key))
                    .setExpanded(false);

            sub.add(entries
                    .startBooleanToggle(Component.translatable("hudcolor.element.enabled"), entry.enabled)
                    .setDefaultValue(false)
                    .setSaveConsumer(value -> entry.enabled = value)
                    .build());

            sub.add(entries
                    .startColorField(Component.translatable("hudcolor.element.color"), entry.color)
                    .setDefaultValue(0xFFFFFF)
                    .setSaveConsumer(value -> entry.color = value)
                    .build());

            SubCategoryListEntry built = sub.build();
            elements.addEntry(built);
        }

        return builder.build();
    }
}
