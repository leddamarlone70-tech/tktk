package com.hudcolor.mixin;

import com.hudcolor.Element;
import com.hudcolor.HudColorConfig;
import com.hudcolor.SpriteRecolor;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Teinte les sprites / textures GUI et le texte blanc selon la config.
 * La teinte multiplie la texture : les zones noires restent noires,
 * les zones claires prennent la couleur choisie.
 * Les coeurs et la barre de faim sont traites a part (voir SpriteRecolor) :
 * contour inchange, zones recoloriees une par une.
 */
@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsMixin {

    // Sprite simple avec couleur : (pipeline, sprite, x, y, w, h, color)
    @WrapMethod(method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V")
    private void hudcolor$sprite(RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color,
                                 Operation<Void> original) {
        Element element = Element.forPath(sprite.getPath());
        if (element == Element.HEARTS || element == Element.HUNGER) {
            if (SpriteRecolor.draw((GuiGraphics) (Object) this, element, sprite, x, y, w, h, color)) {
                return;
            }
            // fonds vides et effets (poison, wither, faim...) : aspect d'origine
            original.call(pipeline, sprite, x, y, w, h, color);
            return;
        }
        int tinted = HudColorConfig.tint(element, color);
        original.call(pipeline, sprite, x, y, w, h, tinted);
    }

    // Sprite partiel avec couleur : (pipeline, sprite, texW, texH, u, v, x, y, w, h, color)
    @WrapMethod(method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIIII)V")
    private void hudcolor$spritePart(RenderPipeline pipeline, Identifier sprite, int texW, int texH, int u, int v,
                                     int x, int y, int w, int h, int color, Operation<Void> original) {
        int tinted = HudColorConfig.tint(Element.forPath(sprite.getPath()), color);
        original.call(pipeline, sprite, texW, texH, u, v, x, y, w, h, tinted);
    }

    // Texture complete (inventaire, coffres...) :
    // (pipeline, texture, x, y, u, v, w, h, regionW, regionH, texW, texH, color)
    @WrapMethod(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V")
    private void hudcolor$blit(RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v,
                               int w, int h, int regionW, int regionH, int texW, int texH, int color,
                               Operation<Void> original) {
        int tinted = HudColorConfig.tint(Element.forPath(texture.getPath()), color);
        original.call(pipeline, texture, x, y, u, v, w, h, regionW, regionH, texW, texH, tinted);
    }

    // Texte : toutes les variantes de drawString ont (Font, texte, x, y, color, ...)
    // donc la couleur est toujours le 3e argument de type int (ordinal 2).
    @ModifyVariable(method = "drawString", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int hudcolor$text(int color) {
        return HudColorConfig.tint(Element.TEXT, color);
    }
}
