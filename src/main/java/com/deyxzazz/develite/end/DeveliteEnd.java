package com.deyxzazz.develite.end;

import com.deyxzazz.develite.end.entity.Chapter1Stalker;
import com.deyxzazz.develite.end.entity.Chapter1Whispers;
import com.deyxzazz.develite.end.entity.ModEntities;
import com.deyxzazz.develite.end.worldgen.DormGenerator;
import com.deyxzazz.develite.end.worldgen.DormModuleType;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public class DeveliteEnd implements ModInitializer {
    private static final ResourceKey<Level> DEVELITE_CHAPTER_1 = ResourceKey.create(
            Registries.DIMENSION,
            Identifier.fromNamespaceAndPath("develite-end", "chapter_1_memory")
    );

    private static final DormGenerator DORM_GENERATOR = new DormGenerator();
    private static final Set<Long> QUEUED_CELLS = ConcurrentHashMap.newKeySet();
    private static final Deque<long[]> BUILD_QUEUE = new ArrayDeque<>();
    private static final Set<UUID> WEATHER_TRIGGERED_PLAYERS = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> VANISHED = ConcurrentHashMap.newKeySet();
    private static final int MAX_MODULES_PER_TICK = 4;

    @Override
    public void onInitialize() {
        ModEntities.register();
        registerCommands();

        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, loaded) -> {
            if (!level.dimension().equals(DEVELITE_CHAPTER_1)) {
                return;
            }
            ChunkPos pos = chunk.getPos();
            int baseGx = Math.floorDiv(pos.x(), DormGenerator.MODULE_SIZE / 16);
            int baseGz = Math.floorDiv(pos.z(), DormGenerator.MODULE_SIZE / 16);
            enqueueGrid(level, baseGx, baseGz, 1);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (UUID id : VANISHED) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p != null) {
                    p.setInvisible(true);
                    p.setSilent(true);
                }
            }

            ServerLevel chapter1 = server.getLevel(DEVELITE_CHAPTER_1);
            if (chapter1 == null) {
                return;
            }

            syncChapter1WeatherAndSpawn(chapter1);
            Chapter1Stalker.tickLevel(chapter1);
            Chapter1Whispers.tickLevel(chapter1);

            for (ServerPlayer player : chapter1.players()) {
                Chapter1Ambience.tick(chapter1, player);
                int pgx = Math.floorDiv(player.blockPosition().getX(), DormGenerator.MODULE_SIZE);
                int pgz = Math.floorDiv(player.blockPosition().getZ(), DormGenerator.MODULE_SIZE);
                enqueueGrid(chapter1, pgx, pgz, 2);
            }

            int built = 0;
            int checked = 0;
            int queueSize;
            synchronized (BUILD_QUEUE) {
                queueSize = BUILD_QUEUE.size();
            }

            while (built < MAX_MODULES_PER_TICK && checked < queueSize) {
                long[] cell;
                synchronized (BUILD_QUEUE) {
                    cell = BUILD_QUEUE.pollFirst();
                }
                if (cell == null) {
                    break;
                }
                checked++;

                int gx = (int) cell[0];
                int gz = (int) cell[1];
                long key = DormGenerator.cellKey(gx, gz);

                if (!chapter1.hasChunk(gx, gz)) {
                    synchronized (BUILD_QUEUE) {
                        BUILD_QUEUE.addLast(cell);
                    }
                    continue;
                }

                QUEUED_CELLS.remove(key);
                if (DORM_GENERATOR.isGenerated(chapter1, gx, gz)) {
                    continue;
                }

                DormModuleType type = (gx == 0 && gz == 0)
                        ? DormModuleType.ROOM_EMPTY
                        : DORM_GENERATOR.pickModule(4, 14);
                DORM_GENERATOR.buildModule(chapter1, gx, gz, type);
                built++;
            }
        });
    }

    private static void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(
                    Commands.literal("chapter1")
                            .then(Commands.literal("enter")
                                    .executes(ctx -> teleportToChapter1(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                                    .then(Commands.argument("target", EntityArgument.player())
                                            .executes(ctx -> teleportToChapter1(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
                            .then(Commands.literal("exit")
                                    .executes(ctx -> teleportToOverworld(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                                    .then(Commands.argument("target", EntityArgument.player())
                                            .executes(ctx -> teleportToOverworld(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
            );

            dispatcher.register(
                    Commands.literal("vanish")
                            .executes(ctx -> toggleVanish(ctx.getSource().getPlayerOrException()))
            );

            dispatcher.register(
                    Commands.literal("whispertest")
                            .executes(ctx -> {
                                ServerLevel chapter1 = ctx.getSource().getServer().getLevel(DEVELITE_CHAPTER_1);
                                if (chapter1 == null) {
                                    return 0;
                                }
                                Chapter1Whispers.sendNow(chapter1);
                                return 1;
                            })
            );
        });
    }

    private static int toggleVanish(final ServerPlayer player) {
        UUID id = player.getUUID();
        boolean enabled;
        if (VANISHED.remove(id)) {
            enabled = false;
            player.setInvisible(false);
            player.setSilent(false);
        } else {
            enabled = true;
            VANISHED.add(id);
            player.setInvisible(true);
            player.setSilent(true);
        }
        player.sendSystemMessage(Component.literal(enabled ? "Vanish: ON" : "Vanish: OFF"));
        return 1;
    }

    private static int teleportToChapter1(final CommandSourceStack source, final ServerPlayer player) {
        ServerLevel chapter1 = source.getServer().getLevel(DEVELITE_CHAPTER_1);
        if (chapter1 == null) {
            return 0;
        }
        double y = DormGenerator.FLOOR_Y + 1.0;
        player.teleportTo(chapter1, 8.5, y, 8.5, Set.of(), player.getYRot(), player.getXRot(), false);
        player.fallDistance = 0.0f;
        WEATHER_TRIGGERED_PLAYERS.remove(player.getUUID());
        Chapter1Stalker.clearPlayer(player.getUUID(), chapter1);
        Chapter1Whispers.clearPlayer(player.getUUID());
        return 1;
    }

    private static int teleportToOverworld(final CommandSourceStack source, final ServerPlayer player) {
        ServerLevel overworld = source.getServer().overworld();
        BlockPos spawn = overworld.getLevelData().getRespawnData().pos();
        player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY() + 1.0, spawn.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot(), false);
        player.fallDistance = 0.0f;
        WEATHER_TRIGGERED_PLAYERS.remove(player.getUUID());

        ServerLevel chapter1 = source.getServer().getLevel(DEVELITE_CHAPTER_1);
        Chapter1Stalker.clearPlayer(player.getUUID(), chapter1);
        Chapter1Whispers.clearPlayer(player.getUUID());
        Chapter1Ambience.clearPlayer(player.getUUID());
        return 1;
    }

    private static void enqueueGrid(final ServerLevel level, final int centerGx, final int centerGz, final int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int gx = centerGx + dx;
                int gz = centerGz + dz;
                if (DORM_GENERATOR.isGenerated(level, gx, gz)) {
                    continue;
                }
                long key = DormGenerator.cellKey(gx, gz);
                if (QUEUED_CELLS.add(key)) {
                    synchronized (BUILD_QUEUE) {
                        BUILD_QUEUE.addLast(new long[]{gx, gz});
                    }
                }
            }
        }
    }

    private static void syncChapter1WeatherAndSpawn(final ServerLevel chapter1) {
        boolean anyPlayerInChapter1 = false;
        boolean newlyEntered = false;

        for (ServerPlayer player : chapter1.players()) {
            anyPlayerInChapter1 = true;
            if (WEATHER_TRIGGERED_PLAYERS.add(player.getUUID())) {
                newlyEntered = true;
                Chapter1Stalker.clearPlayer(player.getUUID(), chapter1);
                Chapter1Whispers.clearPlayer(player.getUUID());
                rescuePlayerFromGround(chapter1, player);
            }
        }

        if (!anyPlayerInChapter1) {
            WEATHER_TRIGGERED_PLAYERS.clear();
            Chapter1Stalker.clearLevel(chapter1);
            Chapter1Whispers.clearLevel(chapter1);
            return;
        }

        if (newlyEntered || !chapter1.isRaining()) {
            var server = chapter1.getServer();
            try {
                server.getCommands().performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(),
                        "weather rain 600s"
                );
            } catch (Exception ignored) {
            }
        }
    }

    private static void rescuePlayerFromGround(final ServerLevel level, final ServerPlayer player) {
        BlockPos feet = player.blockPosition();
        BlockPos head = feet.above();
        boolean trapped = player.getY() <= DormGenerator.FLOOR_Y
                || !level.getBlockState(feet).isAir()
                || !level.getBlockState(head).isAir();

        if (!trapped) {
            return;
        }

        int safeY = DormGenerator.FLOOR_Y + 1;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 2; dy++) {
                    level.setBlock(
                            new BlockPos(feet.getX() + dx, safeY + dy, feet.getZ() + dz),
                            Blocks.AIR.defaultBlockState(),
                            2
                    );
                }
            }
        }
        player.teleportTo(level, player.getX(), safeY, player.getZ(), Set.of(), player.getYRot(), player.getXRot(), false);
        player.fallDistance = 0.0f;
    }
}