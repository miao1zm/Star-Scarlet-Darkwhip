package com.starreddebris.crimson;

import com.starreddebris.StarRedDebris;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 星红石门框识别（C 实现，PLAN §9.2，框架材质按用户要求从黑曜石改为星红石）。
 *
 * <pre>
 *   X 轴（门面朝 Z）            Z 轴（门面朝 X）
 *   S S S S                    S S S S
 *   S . . S                    S . . S
 *   S . . S                    S . . S
 *   S . . S                    S . . S
 *   S S S S                    S S S S
 * </pre>
 *
 * <p><b>只认星红石 / 星红残骸</b>（{@code starreddebris:star_crimson_stone} 或
 * {@code starreddebris:star_red_debris}）：用黑曜石搭的框架不会被本模组激活
 * （原版下界门行为不受影响）。内部必须是空气或可替换方块。</p>
 */
public final class CrimsonPortalShape {
    private CrimsonPortalShape() {
    }

    /** 门框外沿：宽 4 / 高 5。 */
    public static final int FRAME_WIDTH = CrimsonDimension.PORTAL_INNER_WIDTH + 2;
    public static final int FRAME_HEIGHT = CrimsonDimension.PORTAL_INNER_HEIGHT + 2;

    /** 框架方块：只认星红石或星红残骸（黑曜石不激活）。 */
    public static boolean isFrameBlock(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(StarRedDebris.STAR_CRIMSON_STONE.get())
                || state.is(StarRedDebris.STAR_RED_DEBRIS.get());
    }

    /** 沿轴的“宽”方向单位向量。 */
    private static Direction widthDirection(Direction.Axis axis) {
        return axis == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
    }

    /**
     * 校验从 {@code base}（门框外沿左下角）出发的框架是否合法。
     *
     * @param axis 门的朝向轴：X 或 Z
     */
    public static boolean isValidFrame(Level level, BlockPos base, Direction.Axis axis) {
        if (axis != Direction.Axis.X && axis != Direction.Axis.Z) {
            return false;
        }
        Direction width = widthDirection(axis);
        int w = FRAME_WIDTH;
        int h = FRAME_HEIGHT;
        // 外沿一圈：底、顶、左、右
        for (int i = 0; i < w; i++) {
            BlockPos bottom = base.relative(width, i);
            BlockPos top = bottom.above(h - 1);
            if (!isFrameBlock(level, bottom) || !isFrameBlock(level, top)) {
                return false;
            }
        }
        for (int j = 0; j < h; j++) {
            BlockPos left = base.above(j);
            BlockPos right = left.relative(width, w - 1);
            if (!isFrameBlock(level, left) || !isFrameBlock(level, right)) {
                return false;
            }
        }
        // 内部 2×3 必须是空气 / 可替换
        for (int i = 1; i < w - 1; i++) {
            for (int j = 1; j < h - 1; j++) {
                BlockPos inside = base.above(j).relative(width, i);
                BlockState state = level.getBlockState(inside);
                if (!state.isAir()) {
                    return false;
                }
            }
        }
        return true;
    }

    /** 框架内部第一个传送门方块的位置（左下内角）。 */
    public static BlockPos innerBottom(BlockPos base, Direction.Axis axis) {
        return base.above().relative(widthDirection(axis), 1);
    }

    /**
     * 在一片区域里找可以点燃的门框：{@code around} 附近 ±2 格、上下 ±1 格内，
     * 两个轴都试一遍。找到返回门框外沿左下角，否则返回 {@code null}。
     */
    public static Found findFrameAround(Level level, BlockPos around) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos base = around.offset(dx, dy, dz);
                    for (Direction.Axis axis : new Direction.Axis[]{Direction.Axis.X, Direction.Axis.Z}) {
                        if (isValidFrame(level, base, axis)) {
                            return new Found(base, axis);
                        }
                    }
                }
            }
        }
        return null;
    }

    /** 找到的门框：外沿左下角 + 朝向轴。 */
    public record Found(BlockPos base, Direction.Axis axis) {
    }
}
