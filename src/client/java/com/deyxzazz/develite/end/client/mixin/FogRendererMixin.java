package com.deyxzazz.develite.end.client.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @Unique
    private static final ResourceKey<Level> DEVELITE_CHAPTER_1 = ResourceKey.create(
            Registries.DIMENSION,
            Identifier.fromNamespaceAndPath("develite-end", "chapter_1_memory")
    );

    @Inject(method = "setupFog", at = @At("RETURN"))
    private void develite$patchChapter1Fog(
            final Camera camera,
            final int renderDistanceInChunks,
            final DeltaTracker deltaTracker,
            final float darkenWorldAmount,
            final ClientLevel level,
            final CallbackInfoReturnable<FogData> cir
    ) {
        if (level == null || !level.dimension().equals(DEVELITE_CHAPTER_1)) {
            return;
        }

        FogData fog = cir.getReturnValue();
        if (fog == null) {
            return;
        }

        fog.color.set(0.035f, 0.085f, 0.280f, 1.0f);
        fog.environmentalStart = 2.0f;
        fog.environmentalEnd = 20.0f;
        fog.renderDistanceStart = 4.0f;
        fog.renderDistanceEnd = 24.0f;
        fog.skyEnd = 24.0f;
        fog.cloudEnd = 24.0f;
    }
}