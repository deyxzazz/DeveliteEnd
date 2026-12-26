package com.deyxzazz.develite.end.client.mixin;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class SkyRenderStateMixin {
    @Shadow
    private LevelRenderState levelRenderState;

    @Unique
    private static final ResourceKey<Level> DEVELITE_CHAPTER_1 = ResourceKey.create(
            Registries.DIMENSION,
            Identifier.fromNamespaceAndPath("develite-end", "chapter_1_memory")
    );

    @Inject(method = "addSkyPass", at = @At("HEAD"))
    private void develite$patchChapter1Sky(
            final FrameGraphBuilder frame,
            final CameraRenderState cameraState,
            final GpuBufferSlice skyFog,
            final CallbackInfo ci
    ) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().equals(DEVELITE_CHAPTER_1)) {
            return;
        }

        SkyRenderState sky = this.levelRenderState.skyRenderState;
        sky.skybox = DimensionType.Skybox.OVERWORLD;
        sky.skyColor = new Vector3f(0.047f, 0.114f, 0.369f);
        sky.shouldRenderDarkDisc = false;
        sky.starBrightness = 0.0f;
        sky.sunriseAndSunsetColor = new Vector4f(0.0f, 0.0f, 0.0f, 0.0f);

        if (cameraState != null && cameraState.fogData != null) {
            FogData fog = cameraState.fogData;
            fog.color.set(0.047f, 0.114f, 0.369f, 1.0f);
            if (fog.environmentalEnd > fog.environmentalStart) {
                fog.skyEnd = fog.environmentalEnd;
                fog.cloudEnd = fog.environmentalEnd;
            }
        }
    }
}