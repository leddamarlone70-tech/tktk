package com.hudcolor.mixin;

import com.hudcolor.ShieldRecolor;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Chaque texture chargee dans un atlas passe par SpriteContents.
 * On repere la texture du bouclier sans banniere et on la recolorie avant son envoi au GPU.
 * Deux points d'accroche (constructeur + generation des mipmaps) : si l'un ne s'applique pas,
 * l'autre prend le relais. ShieldRecolor ne traite chaque sprite qu'une seule fois.
 * Cette mixin est dans une config OPTIONNELLE (hudcolor.shield.mixins.json).
 */
@Mixin(SpriteContents.class)
public abstract class SpriteContentsMixin {

    @Inject(method = "<init>", at = @At("TAIL"), require = 0)
    private void hudcolor$shield(CallbackInfo ci) {
        ShieldRecolor.apply(this);
    }

    // method_45808 = SpriteContents.generateMipmaps(int) (nom intermediary, d'ou remap = false)
    @Inject(method = "method_45808(I)V", at = @At("HEAD"), remap = false, require = 0)
    private void hudcolor$shieldMipmaps(int levels, CallbackInfo ci) {
        ShieldRecolor.apply(this);
    }
}
