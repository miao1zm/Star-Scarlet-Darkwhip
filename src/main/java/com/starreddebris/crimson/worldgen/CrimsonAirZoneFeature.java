package com.starreddebris.crimson.worldgen;

import com.mojang.serialization.MapCodec;
import com.starreddebris.crimson.CrimsonDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

/**
 * 主岛上空“平滑空气区”特征（{@code starreddebris:crimson_air_zone}）。
 *
 * <p>不再用硬切圆盘（那会在半径边界留下竖直空气墙/断层）。改为按水平距离给出一个
 * <b>连续的高度上限</b>：</p>
 * <ul>
 *   <li>r ≤ 主岛半径(44)：上限 = 主岛顶面 76 → 只清 y≥77 的遮挡地形；</li>
 *   <li>44 &lt; r &lt; 64：上限按 smoothstep 从 76 平滑降到 0，地形越往外越低、最终沉入虚空；</li>
 *   <li>r ≥ 64：整列清空 → 主岛周围 20 格完全是虚空，没有任何竖直切面。</li>
 * </ul>
 */
public class CrimsonAirZoneFeature implements Feature {
    public static final MapCodec<CrimsonAirZoneFeature> CODEC = MapCodec.unit(new CrimsonAirZoneFeature());

    @Override
    public MapCodec<? extends Feature> codec() {
        return CODEC;
    }

    /** 该列允许保留的最高 y（高于它的方块全部清除）。连续函数，无断层。 */
    public static int heightCap(double radius) {
        int inner = CrimsonDimension.MAIN_ISLAND_RADIUS;
        int outer = CrimsonDimension.AIR_ZONE_TAPER_RADIUS;
        if (radius <= inner) {
            return CrimsonDimension.MAIN_TOP_Y;
        }
        if (radius >= outer) {
            return 0;
        }
        double t = (radius - inner) / (double) (outer - inner);
        double s = t * t * (3.0 - 2.0 * t);
        return (int) Math.round(CrimsonDimension.MAIN_TOP_Y * (1.0 - s));
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        int minX = Math.floorDiv(origin.getX(), 16) * 16;
        int minZ = Math.floorDiv(origin.getZ(), 16) * 16;
        int outer = CrimsonDimension.AIR_ZONE_TAPER_RADIUS;
        int topY = CrimsonDimension.AIR_ZONE_TOP_Y;
        boolean changed = false;
        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                double r = Math.sqrt((double) x * x + (double) z * z);
                if (r > outer) {
                    continue;
                }
                int cap = heightCap(r);
                for (int y = cap + 1; y <= topY; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                        changed = true;
                    }
                }
            }
        }
        return changed;
    }
}