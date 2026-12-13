package com.hudcolor.mixin;

import com.hudcolor.TextHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Teinte TOUT le texte du GUI (chat, menus, tooltips, boutons...).
 *
 * Dans la 1.21.11, tout le texte du GUI (y compris le chat) finit dans Font.prepare(...),
 * qui recoit la couleur par defaut. On la remplace ici si elle est blanche.
 *
 * Les noms ci-dessous sont les noms "intermediary" (ceux du jeu en production),
 * donc remap = false : ca ne marche que dans le jar final, pas avec runClient.
 *   method_71795 = Font.prepare(FormattedCharSequence, x, y, color, shadow, bool, backgroundColor)
 *   method_71796 = Font.prepare(String, x, y, color, shadow, backgroundColor)
 */
@Mixin(targets = "net.minecraft.class_327", remap = false)
public abstract class FontMixin {

    @ModifyVariable(
            method = "method_71795(Lnet/minecraft/class_5481;FFIZZI)Lnet/minecraft/class_327$class_11465;",
            at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false, require = 0)
    private int hudcolor$textSequence(int color) {
        return TextHook.tint(color);
    }

    @ModifyVariable(
            method = "method_71796(Ljava/lang/String;FFIZI)Lnet/minecraft/class_327$class_11465;",
            at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false, require = 0)
    private int hudcolor$textString(int color) {
        return TextHook.tint(color);
    }
}
