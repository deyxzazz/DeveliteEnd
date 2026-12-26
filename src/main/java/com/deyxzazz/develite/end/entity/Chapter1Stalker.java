package com.deyxzazz.develite.end.entity;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Chapter1Stalker {
    private enum Phase {
        STALK,
        WINDUP,
        HUNT
    }

    private static final class SharedStalkerState {
        UUID entityId;
        UUID huntTargetId;
        Phase phase = Phase.STALK;
        int phaseTicks = 700;
        int soundCooldown = 25;
        int attackCooldown = 0;
        int vanishGraceTicks = 0;
        int retargetCooldown = 50;
    }

    private static final Map<ResourceKey<Level>, SharedStalkerState> WORLD_STATES = new ConcurrentHashMap<>();

    private Chapter1Stalker() {
    }

    public static void clearPlayer(final UUID playerId, final ServerLevel level) {
        if (level == null) {
            return;
        }
        boolean anyRemaining = level.players().stream().anyMatch(p -> !p.getUUID().equals(playerId) && p.isAlive());
        if (!anyRemaining) {
            clearLevel(level);
        }
    }

    public static void clearLevel(final ServerLevel level) {
        if (level == null) {
            return;
        }
        SharedStalkerState state = WORLD_STATES.remove(level.dimension());
        if (state != null && state.entityId != null) {
            Entity existing = level.getEntity(state.entityId);
            if (existing != null) {
                existing.discard();
            }
        }
        for (StalkerEntity stalker : level.getEntitiesOfClass(StalkerEntity.class, new AABB(-1e7, -1e4, -1e7, 1e7, 1e4, 1e7))) {
            stalker.discard();
        }
    }

    public static void tick(final ServerLevel level, final ServerPlayer player) {
        tickLevel(level);
    }

    public static void tickLevel(final ServerLevel level) {
        List<ServerPlayer> players = level.players().stream()
                .filter(ServerPlayer::isAlive)
                .toList();

        if (players.isEmpty()) {
            clearLevel(level);
            return;
        }

        RandomSource random = level.getRandom();
        SharedStalkerState state = WORLD_STATES.computeIfAbsent(level.dimension(), k -> {
            SharedStalkerState s = new SharedStalkerState();
            s.phaseTicks = 600 + random.nextInt(600);
            return s;
        });

        StalkerEntity stalker = getOrSpawnSharedStalker(level, players, state, random);
        if (stalker == null) {
            return;
        }

        cleanupDuplicates(level, stalker);

        ServerPlayer nearest = players.stream()
                .min(Comparator.comparingDouble(p -> p.distanceToSqr(stalker)))
                .orElse(players.get(0));

        if (state.vanishGraceTicks > 0) {
            state.vanishGraceTicks--;
        }
        if (state.attackCooldown > 0) {
            state.attackCooldown--;
        }

        state.phaseTicks--;
        if (state.phaseTicks <= 0) {
            switch (state.phase) {
                case STALK -> {
                    state.phase = Phase.WINDUP;
                    state.phaseTicks = 24;
                    state.huntTargetId = pickHuntTarget(players, nearest, random).getUUID();
                    stalker.getNavigation().stop();
                    level.playSound(null, stalker.blockPosition(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 1.0f, 0.55f);
                }
                case WINDUP -> {
                    state.phase = Phase.HUNT;
                    state.phaseTicks = 130 + random.nextInt(60);
                    state.soundCooldown = 0;
                    state.retargetCooldown = 45 + random.nextInt(30);
                    ServerPlayer huntTarget = resolveTarget(players, state.huntTargetId, nearest);
                    state.huntTargetId = huntTarget.getUUID();
                    level.playSound(null, stalker.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 1.2f, 0.6f);
                    level.sendParticles(ParticleTypes.SOUL, stalker.getX(), stalker.getY() + 1.0, stalker.getZ(), 16, 0.35, 0.55, 0.35, 0.03);
                }
                case HUNT -> {
                    state.phase = Phase.STALK;
                    state.phaseTicks = 700 + random.nextInt(600);
                    state.vanishGraceTicks = 40;
                    state.huntTargetId = null;
                    teleportBehindPlayer(level, nearest, stalker, 18.0 + random.nextDouble() * 6.0);
                }
            }
        }

        switch (state.phase) {
            case STALK -> tickStalkPhase(level, players, nearest, stalker, state, random);
            case WINDUP -> {
                ServerPlayer target = resolveTarget(players, state.huntTargetId, nearest);
                stalker.getNavigation().stop();
                stalker.getLookControl().setLookAt(target, 60.0f, 60.0f);
                level.sendParticles(ParticleTypes.SMOKE, stalker.getX(), stalker.getY() + 1.0, stalker.getZ(), 3, 0.25, 0.45, 0.25, 0.01);
            }
            case HUNT -> tickHuntPhase(level, players, nearest, stalker, state, random);
        }
    }

    private static ServerPlayer pickHuntTarget(
            final List<ServerPlayer> players,
            final ServerPlayer fallback,
            final RandomSource random
    ) {
        if (players.size() == 1) {
            return players.get(0);
        }
        return random.nextInt(100) < 65 ? fallback : players.get(random.nextInt(players.size()));
    }

    private static ServerPlayer resolveTarget(
            final List<ServerPlayer> players,
            final UUID targetId,
            final ServerPlayer fallback
    ) {
        if (targetId != null) {
            for (ServerPlayer p : players) {
                if (p.getUUID().equals(targetId)) {
                    return p;
                }
            }
        }
        return fallback;
    }

    private static void tickStalkPhase(
            final ServerLevel level,
            final List<ServerPlayer> players,
            final ServerPlayer target,
            final StalkerEntity stalker,
            final SharedStalkerState state,
            final RandomSource random
    ) {
        boolean watchedUpClose = false;
        for (ServerPlayer p : players) {
            Vec3 toStalker = stalker.position().subtract(p.position());
            double dSq = toStalker.lengthSqr();
            if (dSq < 18.0 * 18.0 && dSq > 1.0e-4) {
                Vec3 look = p.getLookAngle();
                Vec3 flatLook = new Vec3(look.x, 0.0, look.z);
                if (flatLook.lengthSqr() > 1.0e-4) {
                    flatLook = flatLook.normalize();
                    if (toStalker.normalize().dot(flatLook) > 0.72) {
                        watchedUpClose = true;
                        break;
                    }
                }
            }
        }

        if (state.vanishGraceTicks <= 0 && watchedUpClose && random.nextInt(12) == 0) {
            state.vanishGraceTicks = 50;
            teleportBehindPlayer(level, target, stalker, 18.0 + random.nextDouble() * 6.0);
            return;
        }

        double distSq = stalker.distanceToSqr(target);
        if (distSq > 44.0 * 44.0) {
            teleportBehindPlayer(level, target, stalker, 18.0);
            return;
        }

        Vec3 look = target.getLookAngle();
        Vec3 flatLook = new Vec3(look.x, 0.0, look.z);
        if (flatLook.lengthSqr() < 1.0e-4) {
            flatLook = new Vec3(0.0, 0.0, 1.0);
        } else {
            flatLook = flatLook.normalize();
        }

        Vec3 anchor = target.position().subtract(flatLook.scale(18.0));
        if (stalker.distanceToSqr(anchor) > 49.0 && stalker.tickCount % 25 == 0) {
            stalker.getNavigation().moveTo(anchor.x, target.getY(), anchor.z, 0.75);
        } else if (stalker.distanceToSqr(anchor) <= 16.0) {
            stalker.getNavigation().stop();
        }

        stalker.getLookControl().setLookAt(target, 35.0f, 35.0f);
        if (random.nextInt(18) == 0) {
            level.sendParticles(ParticleTypes.SMOKE, stalker.getX(), stalker.getY() + 1.0, stalker.getZ(), 1, 0.15, 0.35, 0.15, 0.005);
        }
    }

    private static void tickHuntPhase(
            final ServerLevel level,
            final List<ServerPlayer> players,
            final ServerPlayer nearest,
            final StalkerEntity stalker,
            final SharedStalkerState state,
            final RandomSource random
    ) {
        state.retargetCooldown--;
        if (state.retargetCooldown <= 0 && players.size() > 1) {
            state.retargetCooldown = 45 + random.nextInt(35);
            ServerPlayer nextTarget = players.get(random.nextInt(players.size()));
            if (!nextTarget.getUUID().equals(state.huntTargetId) && random.nextInt(100) < 55) {
                state.huntTargetId = nextTarget.getUUID();
                level.playSound(null, stalker.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 1.15f, 0.75f);
                level.sendParticles(ParticleTypes.SOUL, stalker.getX(), stalker.getY() + 1.0, stalker.getZ(), 12, 0.3, 0.5, 0.3, 0.03);
            }
        }

        ServerPlayer target = resolveTarget(players, state.huntTargetId, nearest);

        if (stalker.distanceToSqr(target) > 48.0 * 48.0) {
            teleportBehindPlayer(level, target, stalker, 16.0);
        }

        if (stalker.tickCount % 4 == 0) {
            stalker.getNavigation().moveTo(target.getX(), target.getY(), target.getZ(), 1.38);
        }
        stalker.getLookControl().setLookAt(target, 50.0f, 50.0f);

        state.soundCooldown--;
        if (state.soundCooldown <= 0) {
            state.soundCooldown = 26 + random.nextInt(24);
            level.playSound(null, stalker.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 1.05f, 0.55f + random.nextFloat() * 0.3f);
        }

        if (stalker.distanceToSqr(target) <= 5.2 && state.attackCooldown <= 0) {
            target.hurtServer(level, level.damageSources().mobAttack(stalker), 4.0f);
            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false, true));
            target.sendSystemMessage(
                    Component.literal("умри").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                    false
            );
            state.attackCooldown = 25;
            level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_HURT, SoundSource.HOSTILE, 0.9f, 0.8f);
            state.phase = Phase.STALK;
            state.phaseTicks = 600 + random.nextInt(500);
            state.vanishGraceTicks = 40;
            state.huntTargetId = null;
            teleportBehindPlayer(level, target, stalker, 19.0);
        }
    }

    private static void teleportBehindPlayer(
            final ServerLevel level,
            final ServerPlayer player,
            final StalkerEntity stalker,
            final double distance
    ) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0e-4) {
            flat = new Vec3(0.0, 0.0, 1.0);
        } else {
            flat = flat.normalize();
        }
        Vec3 pos = player.position().subtract(flat.scale(distance));
        stalker.getNavigation().stop();
        stalker.teleportTo(level, pos.x, player.getY(), pos.z, Set.of(), stalker.getYRot(), stalker.getXRot(), false);
        level.sendParticles(ParticleTypes.SMOKE, pos.x, player.getY() + 1.0, pos.z, 10, 0.3, 0.5, 0.3, 0.02);
    }

    private static StalkerEntity getOrSpawnSharedStalker(
            final ServerLevel level,
            final List<ServerPlayer> players,
            final SharedStalkerState state,
            final RandomSource random
    ) {
        if (state.entityId != null) {
            Entity existing = level.getEntity(state.entityId);
            if (existing instanceof StalkerEntity stalker && stalker.isAlive()) {
                return stalker;
            }
            state.entityId = null;
        }

        List<StalkerEntity> existingAll = level.getEntitiesOfClass(
                StalkerEntity.class,
                new AABB(-1e7, -1e4, -1e7, 1e7, 1e4, 1e7),
                Entity::isAlive
        );
        if (!existingAll.isEmpty()) {
            StalkerEntity adopted = existingAll.get(0);
            state.entityId = adopted.getUUID();
            return adopted;
        }

        ServerPlayer anchor = players.get(random.nextInt(players.size()));
        Vec3 look = anchor.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0e-4) {
            flat = new Vec3(0.0, 0.0, 1.0);
        } else {
            flat = flat.normalize();
        }
        Vec3 spawnPos = anchor.position().subtract(flat.scale(18.0 + random.nextDouble() * 6.0));

        StalkerEntity stalker = ModEntities.STALKER.create(level, EntitySpawnReason.EVENT);
        if (stalker == null) {
            return null;
        }

        stalker.setPos(spawnPos.x, anchor.getY(), spawnPos.z);
        level.addFreshEntity(stalker);
        state.entityId = stalker.getUUID();
        return stalker;
    }

    private static void cleanupDuplicates(final ServerLevel level, final StalkerEntity keep) {
        for (StalkerEntity other : level.getEntitiesOfClass(
                StalkerEntity.class,
                new AABB(-1e7, -1e4, -1e7, 1e7, 1e4, 1e7)
        )) {
            if (other != keep) {
                other.discard();
            }
        }
    }
}