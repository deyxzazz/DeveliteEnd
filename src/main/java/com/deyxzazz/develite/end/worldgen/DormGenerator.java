package com.deyxzazz.develite.end.worldgen;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class DormGenerator {
    public static final int MODULE_SIZE = 16;
    public static final int FLOOR_Y = 64;

    private static final Logger LOGGER = LoggerFactory.getLogger("develite-end");

    private final Set<Long> generatedCells = new HashSet<>();
    private final List<BlockPos> exitCenters = new ArrayList<>();
    private final Random random = new Random(26301L);
    private Path loadedStatePath = null;
    private int roomsGenerated = 0;
    private boolean exitSpawned = false;

    public void reset() {
        generatedCells.clear();
        exitCenters.clear();
        roomsGenerated = 0;
        exitSpawned = false;
    }

    public List<BlockPos> getExitCenters() {
        return Collections.unmodifiableList(exitCenters);
    }

    public DormModuleType pickModule(int minRooms, int maxRooms) {
        roomsGenerated++;
        if (!exitSpawned && roomsGenerated >= minRooms && random.nextInt(80) == 0) {
            exitSpawned = true;
            return DormModuleType.EXIT_DOOR;
        }
        int roll = random.nextInt(100);
        if (roll < 40) return DormModuleType.ROOM_EMPTY;
        if (roll < 75) return DormModuleType.CORRIDOR;
        if (roll < 92) return DormModuleType.ROOM_BEDS;
        return DormModuleType.DEAD_END;
    }

    public static long cellKey(int gx, int gz) {
        return (((long) gx) << 32) ^ (gz & 0xffffffffL);
    }

    public boolean isGenerated(ServerLevel level, int gx, int gz) {
        ensureLoaded(level);
        return generatedCells.contains(cellKey(gx, gz));
    }

    public boolean markGenerated(int gx, int gz) {
        return generatedCells.add(cellKey(gx, gz));
    }

    public boolean markGeneratedAndSave(ServerLevel level, int gx, int gz) {
        ensureLoaded(level);
        boolean added = generatedCells.add(cellKey(gx, gz));
        if (added) {
            saveState(level);
        }
        return added;
    }

    private void ensureLoaded(ServerLevel level) {
        if (level == null || level.getServer() == null) {
            return;
        }
        Path statePath = getStatePath(level);
        if (statePath.equals(loadedStatePath)) {
            return;
        }
        loadedStatePath = statePath;
        generatedCells.clear();
        exitCenters.clear();
        roomsGenerated = 0;
        exitSpawned = false;

        if (!Files.exists(statePath)) {
            return;
        }

        try (DataInputStream in = new DataInputStream(Files.newInputStream(statePath))) {
            int magic = in.readInt();
            if (magic != 0x44454D31) { // "DEM1"
                return;
            }
            roomsGenerated = in.readInt();
            exitSpawned = in.readBoolean();
            int cellCount = in.readInt();
            for (int i = 0; i < cellCount; i++) {
                generatedCells.add(in.readLong());
            }
            int exitCount = in.readInt();
            for (int i = 0; i < exitCount; i++) {
                exitCenters.add(new BlockPos(in.readInt(), in.readInt(), in.readInt()));
            }
        } catch (IOException e) {
            LOGGER.warn("Failed to load chapter 1 module state from {}", statePath, e);
        }
    }

    private void saveState(ServerLevel level) {
        if (level == null || level.getServer() == null) {
            return;
        }
        Path statePath = getStatePath(level);
        try {
            Files.createDirectories(statePath.getParent());
            try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(statePath))) {
                out.writeInt(0x44454D31);
                out.writeInt(roomsGenerated);
                out.writeBoolean(exitSpawned);
                out.writeInt(generatedCells.size());
                for (long key : generatedCells) {
                    out.writeLong(key);
                }
                out.writeInt(exitCenters.size());
                for (BlockPos pos : exitCenters) {
                    out.writeInt(pos.getX());
                    out.writeInt(pos.getY());
                    out.writeInt(pos.getZ());
                }
            }
        } catch (IOException e) {
            LOGGER.warn("Failed to save chapter 1 module state to {}", statePath, e);
        }
    }

    private Path getStatePath(ServerLevel level) {
        String dimFolder = level.dimension().identifier().getPath().replace(':', '_');
        return level.getServer()
                .getWorldPath(LevelResource.ROOT)
                .resolve("data")
                .resolve("develite-end")
                .resolve(dimFolder + "_modules.dat");
    }

    public void buildModule(ServerLevel level, int gx, int gz, DormModuleType type) {
        ensureLoaded(level);
        long key = cellKey(gx, gz);
        if (generatedCells.contains(key)) {
            return;
        }

        int startX = gx * MODULE_SIZE;
        int startZ = gz * MODULE_SIZE;

        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int x = 0; x < MODULE_SIZE; x++) {
            for (int z = 0; z < MODULE_SIZE; z++) {
                int wx = startX + x;
                int wz = startZ + z;

                level.setBlock(pos.set(wx, FLOOR_Y - 3, wz), bedrock, 2);
                level.setBlock(pos.set(wx, FLOOR_Y - 2, wz), dirt, 2);
                level.setBlock(pos.set(wx, FLOOR_Y - 1, wz), dirt, 2);
                level.setBlock(pos.set(wx, FLOOR_Y, wz), grass, 2);

                for (int y = 1; y <= 10; y++) {
                    pos.set(wx, FLOOR_Y + y, wz);
                    if (!level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, air, 2);
                    }
                }
            }
        }

        populateModuleGrass(level, startX, startZ, type);

        if (type != DormModuleType.EXIT_DOOR) {
            int treeCount = (type == DormModuleType.ROOM_EMPTY) ? 0 : (1 + random.nextInt(2));
            for (int i = 0; i < treeCount; i++) {
                int tx = startX + 4 + random.nextInt(MODULE_SIZE - 8);
                int tz = startZ + 4 + random.nextInt(MODULE_SIZE - 8);
                buildOldSchoolTree(level, tx, FLOOR_Y + 1, tz);
            }
        }

        if (type == DormModuleType.EXIT_DOOR) {
            int cx = startX + MODULE_SIZE / 2;
            int cz = startZ + MODULE_SIZE / 2;
            buildHollowWhitePortal(level, cx, FLOOR_Y + 1, cz);
            exitCenters.add(new BlockPos(cx, FLOOR_Y + 1, cz));
            LOGGER.info("Chapter 1 exit portal at ({}, {}) -> ({}, {}, {})", gx, gz, cx, FLOOR_Y + 1, cz);
        }

        generatedCells.add(key);
        saveState(level);
    }

    private void populateModuleGrass(ServerLevel level, int startX, int startZ, DormModuleType type) {
        BlockState shortGrass = Blocks.SHORT_GRASS.defaultBlockState();
        BlockState fern = Blocks.FERN.defaultBlockState();
        int centerX = startX + MODULE_SIZE / 2;
        int centerZ = startZ + MODULE_SIZE / 2;

        float chance = switch (type) {
            case ROOM_EMPTY -> 0.22f;
            case CORRIDOR -> 0.30f;
            case ROOM_BEDS -> 0.35f;
            case DEAD_END -> 0.28f;
            case EXIT_DOOR -> 0.15f;
        };

        BlockPos.MutableBlockPos groundPos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos abovePos = new BlockPos.MutableBlockPos();

        for (int x = 0; x < MODULE_SIZE; x++) {
            for (int z = 0; z < MODULE_SIZE; z++) {
                int wx = startX + x;
                int wz = startZ + z;

                if (type == DormModuleType.EXIT_DOOR
                        && Math.abs(wx - centerX) <= 1
                        && Math.abs(wz - centerZ) <= 1) {
                    continue;
                }

                groundPos.set(wx, FLOOR_Y, wz);
                abovePos.set(wx, FLOOR_Y + 1, wz);

                if (level.getBlockState(groundPos).is(Blocks.GRASS_BLOCK)
                        && level.getBlockState(abovePos).isAir()
                        && random.nextFloat() < chance) {
                    BlockState plant = random.nextFloat() < 0.15f ? fern : shortGrass;
                    level.setBlock(abovePos, plant, 2);
                }
            }
        }
    }

    private void buildOldSchoolTree(ServerLevel level, int x, int baseY, int z) {
        int trunkHeight = 4 + random.nextInt(2);
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int y = 0; y < trunkHeight; y++) {
            level.setBlock(pos.set(x, baseY + y, z), log, 2);
        }

        int crownStart = baseY + trunkHeight - 2;
        for (int dy = 0; dy <= 3; dy++) {
            int radius = (dy == 0 || dy == 1) ? 2 : 1;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx == 0 && dz == 0 && dy < 2) {
                        continue;
                    }
                    if (dy < 3 && Math.abs(dx) == radius && Math.abs(dz) == radius && random.nextInt(3) != 0) {
                        continue;
                    }
                    if (dy == 3 && Math.abs(dx) + Math.abs(dz) > 1) {
                        continue;
                    }
                    pos.set(x + dx, crownStart + dy, z + dz);
                    if (level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, leaves, 2);
                    }
                }
            }
        }
    }

    private void buildHollowWhitePortal(ServerLevel level, int cx, int baseY, int cz) {
        BlockState white = Blocks.QUARTZ_BLOCK.defaultBlockState();
        BlockState glow = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 3; dy++) {
                    pos.set(cx + dx, baseY + dy, cz + dz);
                    boolean isCorner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                    boolean isCenterTop = dx == 0 && dz == 0 && dy == 3;

                    if (isCenterTop) {
                        level.setBlock(pos, glow, 2);
                    } else if (dy == 3 || isCorner) {
                        level.setBlock(pos, white, 2);
                    } else {
                        level.setBlock(pos, air, 2);
                    }
                }
            }
        }
    }
}