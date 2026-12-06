package com.starreddebris.ore;

import com.mojang.serialization.MapCodec;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;

/**
 * 岩浆池下方加成：放置位置上方 16 格内存在岩浆时，额外再放一条矿脉（生成频率翻倍）。
 *
 * <p>注册名 {@code starreddebris:lava_above_boost}，在 placed_feature 的 height_range 之后、
 * biome 之前使用。26.3 里 {@link PlacementModifier} 是接口：实现 {@code modify} + {@code codec}。
 */
public class LavaAboveBoostPlacement implements PlacementModifier {
    public static final LavaAboveBoostPlacement INSTANCE = new LavaAboveBoostPlacement();
    public static final MapCodec<LavaAboveBoostPlacement> CODEC = MapCodec.unit(INSTANCE);

    /** 向上扫描多少格找岩浆池。 */
    private static final int SCAN_HEIGHT = 16;

    @Override
    public void modify(PlacementContext context, RandomSource random, BlockPos pos, Consumer<BlockPos> consumer) {
        consumer.accept(pos);
        if (hasLavaAbove(context, pos)) {
            // 第二条矿脉稍微错开，避免和第一条完全重叠
            consumer.accept(pos.offset(random.nextInt(5) - 2, random.nextInt(3) - 1, random.nextInt(5) - 2));
        }
    }

    private static boolean hasLavaAbove(PlacementContext context, BlockPos pos) {
        int maxY = context.getLevel().getMaxY();
        for (int i = 1; i <= SCAN_HEIGHT; i++) {
            BlockPos above = pos.above(i);
            if (above.getY() > maxY) {
                return false;
            }
            BlockState state = context.getLevel().getBlockState(above);
            if (state.getFluidState().is(FluidTags.LAVA)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public MapCodec<? extends PlacementModifier> codec() {
        return CODEC;
    }
}
