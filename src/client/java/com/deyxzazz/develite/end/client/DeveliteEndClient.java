package com.deyxzazz.develite.end.client;

import com.deyxzazz.develite.end.entity.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;

public class DeveliteEndClient implements ClientModInitializer {
	public static final String MOD_ID = "develite-end";

	private static final ResourceKey<Level> DEVELITE_CHAPTER_1 = ResourceKey.create(
			Registries.DIMENSION,
			Identifier.fromNamespaceAndPath(MOD_ID, "chapter_1_memory")
	);

	private static final Identifier APHEX_19_ID =
			Identifier.fromNamespaceAndPath(MOD_ID, "chapter_1_aphex_19");

	public static final SoundEvent CHAPTER_1_APHEX_19 = Registry.register(
			BuiltInRegistries.SOUND_EVENT,
			APHEX_19_ID,
			SoundEvent.createVariableRangeEvent(APHEX_19_ID)
	);

	private static SoundInstance currentTrack;
	private static boolean wasInChapter1 = false;

	@Override
	public void onInitializeClient() {
		net.minecraft.client.renderer.entity.EntityRenderers.register(
				ModEntities.STALKER,
				ctx -> new StalkerRenderer(ctx)
		);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.level == null || client.player == null) {
				stopChapterTrack(client);
				wasInChapter1 = false;
				return;
			}

			boolean inChapter1 = client.level.dimension().equals(DEVELITE_CHAPTER_1);
			if (!inChapter1) {
				if (wasInChapter1) {
					stopChapterTrack(client);
				}
				wasInChapter1 = false;
				return;
			}

			wasInChapter1 = true;
			var soundManager = client.getSoundManager();

			// Приглушаем/останавливаем ванильную музыку, чтобы #19 не перебивался.
			soundManager.stop(null, SoundSource.MUSIC);

			if (currentTrack == null || !soundManager.isActive(currentTrack)) {
				currentTrack = createChapterTrack();
				soundManager.play(currentTrack);
			}
		});
	}

	private static SoundInstance createChapterTrack() {
		return new SimpleSoundInstance(
				APHEX_19_ID,
				SoundSource.RECORDS,
				0.70f,
				1.0f,
				SoundInstance.createUnseededRandom(),
				true,
				0,
				SoundInstance.Attenuation.NONE,
				0.0,
				0.0,
				0.0,
				true
		);
	}

	private static void stopChapterTrack(final Minecraft client) {
		if (currentTrack != null) {
			client.getSoundManager().stop(currentTrack);
			currentTrack = null;
		}
	}
}