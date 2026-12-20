package com.starreddebris.crimson.worldgen;

import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.CrimsonDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 暗红维度的“中心主岛”生成器（C 实现，PLAN §9.1 的降级落地）。
 *
 * <p>维度的浮空岛由数据包噪声生成器（{@code starreddebris:crimson_islands}，
 * 抄自 26.3 的 {@code minecraft:floating_islands} 预设，材质换成星红石）负责；
 * 本类只负责<b>保证出生点有一座可站立、可放祭坛的中心岛</b>：
 * 用 Java 循环按圆域铺一个上表面平坦、底部呈半球状收拢的星红石岛，
 * 最下 2 层换成星红残骸（PLAN §9.1）。</p>
 *
 * <p>只在主岛祭坛不存在时调用一次（语义见 {@code CrimsonEvents#ensureArena}），
 * 使用 {@code flag = 2}（只发客户端更新，不做邻块更新），避免一次性铺方块时
 * 触发海量方块更新。</p>
 */
public final class CrimsonIslandBuilder {
    private CrimsonIslandBuilder() {
    }

    /** 中心主岛：上表面 y = {@link CrimsonDimension#MAIN_TOP_Y}，半径 44，底部半球状收拢。 */
    public static void buildMainIsland(ServerLevel level) {
        int radius = CrimsonDimension.MAIN_ISLAND_RADIUS;
        int top = CrimsonDimension.MAIN_TOP_Y;
        int radiusSq = radius * radius;
        // 主岛整块都是星红石：残骸不再整片替换岛底（那是“主岛下方几乎全是残骸”的根因），
        // 残骸改由矿脉特征 starreddebris:star_red_debris_crimson 每区块随机生成 5~6 块。
        BlockState stone = StarRedDebris.STAR_CRIMSON_STONE.get().defaultBlockState();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int distanceSq = dx * dx + dz * dz;
                if (distanceSq > radiusSq) {
                    continue;
                }
                double factor = Math.sqrt(1.0 - distanceSq / (double) radiusSq);
                int depth = 2 + (int) Math.round(9.0 * factor);
                int bottom = Math.max(CrimsonDimension.MIN_Y, top - depth);
                for (int y = bottom; y <= top; y++) {
                    level.setBlock(new BlockPos(dx, y, dz), stone, 2);
                }
            }
        }
        StarRedDebris.log("[crimson] 中心主岛已生成：半径 " + radius + "，顶面 y=" + top);
    }
}
