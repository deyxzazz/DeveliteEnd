package com.deyxzazz.develite.end.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(WeatherEffectRenderer.class)
public abstract class WeatherEffectRendererMixin {
    @Unique
    private static final ResourceKey<Level> DEVELITE_CHAPTER_1 = ResourceKey.create(
            Registries.DIMENSION,
            Identifier.fromNamespaceAndPath("develite-end", "chapter_1_memory")
    );

    @Redirect(
            method = "prepareInstances",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/util/ARGB;white(F)I"
            )
    )
    private int develite$tintChapter1Weather(final float alpha) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && level.dimension().equals(DEVELITE_CHAPTER_1)) {
            int r = 110;
            int g = 165;
            int b = 255;
            int a = Math.round(alpha * 255.0f) & 0xFF;
            return ARGB.color(a, r, g, b);
        }
        return ARGB.white(alpha);
    }
}