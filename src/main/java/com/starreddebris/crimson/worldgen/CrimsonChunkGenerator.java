package com.starreddebris.crimson.worldgen;

import com.starreddebris.crimson.CrimsonDimension;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * 暗红维度区块生成器的“布局纯数学”（PLAN §9.1）。
 *
 * <p><b>本类不是 {@code ChunkGenerator} 子类</b>。维度的浮空岛由数据包噪声生成器
 * {@code starreddebris:crimson_islands}（{@code data/starreddebris/worldgen/noise_settings/}，
 * 基于 26.3 的 {@code minecraft:floating_islands} 预设）生成，
 * {@code default_block} 与 {@code material_rule} 都指向
 * <b>{@code starreddebris:star_crimson_stone}</b>（即本次新贴图
 * {@code textures/block/crimson_stone.png} 的星红石）；
 * 出生点/祭坛所在的中心岛由 {@link CrimsonIslandBuilder} 用 Java 循环铺出。</p>
 *
 * <p>本类提供的是与生成器共享的布局常量：岛表、地表高度、祭坛/返回门坐标，
 * 供结构、命令、调试与 {@link CrimsonArenaStructure} 复用。</p>
 *
 * <p>D 已用 javap 抓到 26.3 的 {@code ChunkGenerator} 签名（{@code build/javap2.txt}）：
 * 抽象方法为 {@code codec()}、{@code spawnOriginalMobs}、{@code getGenDepth}、
 * {@code buildTerrain}、{@code getSeaLevel}、{@code getMinY}、{@code getBaseHeight}、
 * {@code getBaseColumn}、{@code addDebugScreenInfo}。将来若要换成完全自定义的逐列生成器，
 * 按这些方法实现并把 {@link #islands()} 的固定表写进去即可。</p>
 */
public final class CrimsonChunkGenerator {
    private CrimsonChunkGenerator() {
    }

    /** 自定义生成器注册 ID（预留给未来的逐列生成器；当前维度 JSON 用 noise 生成器）。 */
    public static final String ID = CrimsonDimension.CHUNK_GENERATOR_ID;

    /** 祭坛平台边长（5×5，基岩环）。 */
    public static final int ALTAR_PLATFORM_SIZE = 5;

    /** 一座浮空岛的固定布局。 */
    public record Island(double centerX, double centerZ, int topY, int radius, int halfThickness, boolean large) {
        /** 该列是否落在岛的水平圆域内。 */
        public boolean contains(double x, double z) {
            double dx = x - this.centerX;
            double dz = z - this.centerZ;
            return dx * dx + dz * dz <= (double) this.radius * this.radius;
        }

        /** 岛面在该列的高度（球形穹顶，边缘比中心低 3 格）。 */
        public int topAt(double x, double z) {
            double dx = x - this.centerX;
            double dz = z - this.centerZ;
            double d = Math.sqrt(dx * dx + dz * dz) / Math.max(1.0, this.radius);
            return this.topY - (int) Math.round(3.0 * d * d);
        }
    }

    /** 固定布局：中心主岛 + 8 小岛 + 2 大岛（不依赖世界种子，便于复现）。 */
    private static final List<Island> ISLANDS = buildIslands();

    private static List<Island> buildIslands() {
        List<Island> list = new ArrayList<>();
        // 中心主岛：半径 44、顶面 76、半厚 12（PLAN §9.1）
        list.add(new Island(0.0, 0.0, CrimsonDimension.MAIN_TOP_Y,
                CrimsonDimension.MAIN_ISLAND_RADIUS, CrimsonDimension.MAIN_ISLAND_HALF_THICKNESS, false));
        // 8 座小岛：固定角度表，距离 70–180，顶面 60–120
        double[] angles = {15.0, 62.0, 118.0, 171.0, 214.0, 267.0, 309.0, 344.0};
        int[] distances = {78, 112, 150, 96, 168, 134, 88, 176};
        int[] tops = {66, 84, 108, 74, 96, 62, 118, 90};
        int[] radii = {10, 14, 9, 16, 12, 8, 18, 11};
        for (int i = 0; i < CrimsonDimension.SMALL_ISLAND_COUNT; i++) {
            double rad = Math.toRadians(angles[i]);
            list.add(new Island(Math.cos(rad) * distances[i], Math.sin(rad) * distances[i],
                    tops[i], radii[i], 8, false));
        }
        // 2 座大型浮空岛：半径 24–30、顶面平坦（给星红之城用）、距离 100–160
        double[] largeAngles = {38.0, 226.0};
        int[] largeDistances = {120, 148};
        int[] largeTops = {92, 104};
        int[] largeRadii = {27, 30};
        for (int i = 0; i < CrimsonDimension.LARGE_ISLAND_COUNT; i++) {
            double rad = Math.toRadians(largeAngles[i]);
            list.add(new Island(Math.cos(rad) * largeDistances[i], Math.sin(rad) * largeDistances[i],
                    largeTops[i], largeRadii[i], 14, true));
        }
        return List.copyOf(list);
    }

    /** 只读的固定布局（生成器 / 结构 / 调试命令共用）。 */
    public static List<Island> islands() {
        return ISLANDS;
    }

    /** 虚空列的基准高度（{@code getBaseHeight} 对虚空列返回 minY，PLAN §9.1）。 */
    public static int minY() {
        return CrimsonDimension.MIN_Y;
    }

    /**
     * 某个方块列的顶面高度（C 实现）。
     *
     * @return -1 表示该列没有任何岛体（虚空）
     */
    public static int surfaceY(int blockX, int blockZ) {
        int best = -1;
        for (Island island : ISLANDS) {
            if (island.contains(blockX + 0.5, blockZ + 0.5)) {
                best = Math.max(best, island.topAt(blockX + 0.5, blockZ + 0.5));
            }
        }
        return best;
    }

    /** 该列是否落在中心主岛内。 */
    public static boolean isInsideMainIsland(int blockX, int blockZ) {
        double dx = blockX + 0.5;
        double dz = blockZ + 0.5;
        return dx * dx + dz * dz <= (double) CrimsonDimension.MAIN_ISLAND_RADIUS * CrimsonDimension.MAIN_ISLAND_RADIUS;
    }

    /** 该区块是否落在一座“大型浮空岛”上（星红之城只长在这种岛上）。 */
    public static boolean isLargeIsland(int chunkX, int chunkZ) {
        double centerX = chunkX * 16.0 + 8.0;
        double centerZ = chunkZ * 16.0 + 8.0;
        for (Island island : ISLANDS) {
            if (island.large() && island.contains(centerX, centerZ)) {
                return true;
            }
        }
        return false;
    }

    /** 该区块中心到原点的水平距离。 */
    public static double distanceFromOrigin(int chunkX, int chunkZ) {
        double centerX = chunkX * 16.0 + 8.0;
        double centerZ = chunkZ * 16.0 + 8.0;
        return Math.sqrt(centerX * centerX + centerZ * centerZ);
    }

    /** 该坐标是否属于竞技场（Boss 活动范围，用于防止坠入虚空）。 */
    public static boolean isInsideArena(double x, double z) {
        return Math.abs(x) <= CrimsonDimension.ARENA_RADIUS
                && Math.abs(z) <= CrimsonDimension.ARENA_RADIUS;
    }

    /** 祭坛（基岩环）中心：主岛正中央顶面。 */
    public static BlockPos altarPos() {
        return CrimsonArenaStructure.origin();
    }

    /** 玩家从主世界进维度后的落点（基岩环外东南角，避免一落地就踩进返回门）。 */
    public static BlockPos arrivalPos() {
        return CrimsonArenaStructure.arrivalPos();
    }
}
