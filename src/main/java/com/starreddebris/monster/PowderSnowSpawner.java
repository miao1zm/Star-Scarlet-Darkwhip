package com.starreddebris.monster;

import com.starreddebris.StarRedDebris;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * 护符者的"自然刷新"：冰刺之地里，只在**细雪方块附近**小概率冒出。
 *
 * <p>没走 biome_modifier 数据包（26.3 的 spawner 数据格式变了，写错会直接让注册表加载失败），
 * 改成每 5 秒一次的轻量检查：玩家附近 48 格内有合法细雪落点就按概率刷 1 只，附近已有 2 只以上则不刷。</p>
 */
public final class PowderSnowSpawner {
    private static final double SEARCH_RADIUS = 48.0;
    private static final double CAP_RADIUS = 64.0;
    private static final int CAP = 2;
    private static final float CHANCE = 0.08F;

    private PowderSnowSpawner() {
    }

    public static void tick(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension() != Level.OVERWORLD) {
                continue;
            }
            for (ServerPlayer player : level.players()) {
                trySpawn(level, player);
            }
        }
    }

    private static void trySpawn(ServerLevel level, ServerPlayer player) {
        RandomSource random = level.getRandom();
        if (random.nextFloat() >= CHANCE) {
            return;
        }
        AABB capArea = player.getBoundingBox().inflate(CAP_RADIUS);
        List<TalismanKeeper> existing = level.getEntitiesOfClass(TalismanKeeper.class, capArea);
        if (existing.size() >= CAP) {
            return;
        }
        for (int attempt = 0; attempt < 12; attempt++) {
            int dx = (int) (random.nextDouble() * SEARCH_RADIUS * 2 - SEARCH_RADIUS);
            int dz = (int) (random.nextDouble() * SEARCH_RADIUS * 2 - SEARCH_RADIUS);
            BlockPos column = player.blockPosition().offset(dx, 0, dz);
            int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ());
            BlockPos surface = new BlockPos(column.getX(), surfaceY, column.getZ());
            if (!level.getBiome(surface).is(BiomeTags.IS_MOUNTAIN) && !isIceSpikes(level, surface)) {
                continue;
            }
            if (!hasPowderSnowNear(level, surface)) {
                continue;
            }
            TalismanKeeper keeper = StarRedDebris.TALISMAN_KEEPER.get().create(level, EntitySpawnReason.NATURAL);
            if (keeper == null) {
                return;
            }
            keeper.snapTo(surface.getX() + 0.5, surface.getY(), surface.getZ() + 0.5,
                    random.nextFloat() * 360.0F, 0.0F);
            level.addFreshEntity(keeper);
            return;
        }
    }

    private static boolean isIceSpikes(ServerLevel level, BlockPos pos) {
        return level.getBiome(pos).is(net.minecraft.world.level.biome.Biomes.ICE_SPIKES);
    }

    /** 落点下方 3 格内或水平 2 格内有细雪。 */
    private static boolean hasPowderSnowNear(ServerLevel level, BlockPos surface) {
        for (int dy = 0; dy <= 3; dy++) {
            if (level.getBlockState(surface.below(dy)).is(Blocks.POWDER_SNOW)) {
                return true;
            }
        }
        for (BlockPos p : BlockPos.betweenClosed(surface.offset(-2, -1, -2), surface.offset(2, 1, 2))) {
            if (level.getBlockState(p).is(Blocks.POWDER_SNOW)) {
                return true;
            }
        }
        return false;
    }
}
