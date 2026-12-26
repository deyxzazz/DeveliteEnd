package com.deyxzazz.develite.end;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

public final class Chapter1Ambience {
    private static final Map<UUID, Integer> NEXT_SOUND_TICKS = new ConcurrentHashMap<>();

    private Chapter1Ambience() {
    }

    public static void clearPlayer(final UUID playerId) {
        NEXT_SOUND_TICKS.remove(playerId);
    }

    public static void tick(final ServerLevel level, final ServerPlayer player) {
        RandomSource random = player.getRandom();
        UUID id = player.getUUID();

        int timer = NEXT_SOUND_TICKS.getOrDefault(id, 120 + random.nextInt(180));
        timer--;

        if (timer > 0) {
            NEXT_SOUND_TICKS.put(id, timer);
            return;
        }

        // Следующий звук через 10-25 секунд
        NEXT_SOUND_TICKS.put(id, 200 + random.nextInt(300));

        int roll = random.nextInt(100);
        if (roll < 35) {
            // Шаги по снегу прямо за спиной
            playBehind(level, player, random, SoundEvents.SNOW_STEP, 5.0 + random.nextDouble() * 4.0, 0.7f, 0.8f + random.nextFloat() * 0.25f);
        } else if (roll < 60) {
            // Далёкий скрип/хлопок двери сбоку или сзади
            playAround(level, player, random, SoundEvents.WOODEN_DOOR_CLOSE, 10.0 + random.nextDouble() * 8.0, 0.55f, 0.55f + random.nextFloat() * 0.2f);
        } else if (roll < 80) {
            // Глухой треск/дыхание в пещерном стиле
            playAround(level, player, random, SoundEvents.AMBIENT_CAVE.value(), 8.0, 0.5f, 0.65f + random.nextFloat() * 0.2f);
        } else {
            // Тихий далёкий скрежет камня/эндера
            playAround(level, player, random, SoundEvents.ENDERMAN_AMBIENT, 12.0 + random.nextDouble() * 8.0, 0.45f, 0.5f + random.nextFloat() * 0.15f);
        }
    }

    private static void playBehind(
            final ServerLevel level,
            final ServerPlayer player,
            final RandomSource random,
            final SoundEvent sound,
            final double dist,
            final float volume,
            final float pitch
    ) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0e-4) {
            flat = new Vec3(0.0, 0.0, 1.0);
        } else {
            flat = flat.normalize();
        }
        double side = (random.nextDouble() - 0.5) * 3.0;
        Vec3 right = new Vec3(-flat.z, 0.0, flat.x);
        Vec3 pos = player.position().subtract(flat.scale(dist)).add(right.scale(side));
        level.playSound(null, BlockPos.containing(pos), sound, SoundSource.AMBIENT, volume, pitch);
    }

    private static void playAround(
            final ServerLevel level,
            final ServerPlayer player,
            final RandomSource random,
            final SoundEvent sound,
            final double dist,
            final float volume,
            final float pitch
    ) {
        double angle = random.nextDouble() * Math.PI * 2.0;
        Vec3 pos = player.position().add(Math.cos(angle) * dist, 0.0, Math.sin(angle) * dist);
        level.playSound(null, BlockPos.containing(pos), sound, SoundSource.AMBIENT, volume, pitch);
    }
}