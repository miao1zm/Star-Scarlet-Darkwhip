package com.starreddebris.ore;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * 黑暗矿石的唯一生成方式：区块生成后由代码埋矿。
 *
 * <p>为什么不用 datapack：实测 {@code neoforge:add_features} 在整合包里会触发
 * FeatureSorter 的 "Feature order cycle found"（同一个 placed_feature 被多个 biome
 * 标签重复注入 deep_dark 一类的 biome 时排序成环），直接崩服。改成区块级注入后
 * 与 biome、mod 排序完全解耦，且数量可精确控制。
 *
 * <p>规则：每个区块深板岩层 2 处、石头层 2 处；落点上方 16 格内有岩浆再各补 1 处。
 */
public final class DarkOreRetrogen {
    private DarkOreRetrogen() {
    }

    private static final int DEEP_COUNT = 2;
    private static final int UPPER_COUNT = 2;
    private static final int RETRIES = 12;

    private static final Block[] DEEP_TARGETS = {Blocks.DEEPSLATE, Blocks.TUFF, Blocks.STONE};
    private static final Block[] UPPER_TARGETS = {Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE};

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !event.isNewChunk()) {
            return;
        }
        if (!(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        ChunkPos chunkPos = chunk.getPos();
        RandomSource random = RandomSource.create(level.getSeed()
                ^ ((long) chunkPos.getMinBlockX() * 341873128712L)
                ^ ((long) chunkPos.getMinBlockZ() * 132897987541L));

        for (int i = 0; i < DEEP_COUNT; i++) {
            BlockPos placed = place(level, chunkPos, random, -62, -4,
                    DarkOre.DEEPSLATE_DARK_ORE.get().defaultBlockState(), DEEP_TARGETS);
            if (placed != null && hasLavaAbove(level, placed)) {
                place(level, chunkPos, random, -62, -4,
                        DarkOre.DEEPSLATE_DARK_ORE.get().defaultBlockState(), DEEP_TARGETS);
            }
        }
        for (int i = 0; i < UPPER_COUNT; i++) {
            BlockPos placed = place(level, chunkPos, random, 1, 96,
                    DarkOre.DARK_ORE.get().defaultBlockState(), UPPER_TARGETS);
            if (placed != null && hasLavaAbove(level, placed)) {
                place(level, chunkPos, random, 1, 96, DarkOre.DARK_ORE.get().defaultBlockState(), UPPER_TARGETS);
            }
        }
    }

    private static BlockPos place(ServerLevel level, ChunkPos chunkPos, RandomSource random,
                                  int minY, int maxY, BlockState ore, Block[] replaceable) {
        for (int attempt = 0; attempt < RETRIES; attempt++) {
            int x = chunkPos.getMinBlockX() + random.nextInt(16);
            int z = chunkPos.getMinBlockZ() + random.nextInt(16);
            int y = minY + random.nextInt(maxY - minY + 1);
            BlockPos pos = new BlockPos(x, y, z);
            BlockState current = level.getBlockState(pos);
            for (Block block : replaceable) {
                if (!current.is(block)) {
                    continue;
                }
                level.setBlock(pos, ore, 3);
                return pos;
            }
        }
        return null;
    }

    private static boolean hasLavaAbove(ServerLevel level, BlockPos pos) {
        int maxY = level.getMaxY();
        for (int i = 1; i <= 16; i++) {
            BlockPos above = pos.above(i);
            if (above.getY() > maxY) {
                return false;
            }
            if (level.getBlockState(above).is(Blocks.LAVA)) {
                return true;
            }
        }
        return false;
    }
}
