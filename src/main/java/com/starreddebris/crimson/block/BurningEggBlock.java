package com.starreddebris.crimson.block;

import com.starreddebris.StarRedDebris;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 太阳鸟蛋（{@code starreddebris:burning_egg}）。
 *
 * <p>模型是原版 {@code minecraft:block/dragon_egg} 的五层堆叠改成尖顶（见
 * {@code assets/starreddebris/models/block/burning_egg.json}），碰撞箱按 14/16 高、
 * 1 格略小的方柱收窄（{@link #SHAPE}）。</p>
 *
 * <p>着火规则：蛋旁边出现<b>原版火</b>时，把那些火直接换成三昧真火
 * （{@link StarRedDebris#SANMEI_FIRE}），绝不留下 {@code Blocks.FIRE}。</p>
 */
public class BurningEggBlock extends Block {
    /** 收窄后的碰撞/选取箱：1..15 (x/z)、0..14 (y)。 */
    public static final VoxelShape SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 14.0, 15.0);

    public BurningEggBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (!level.isClientSide()) {
            convertVanillaFireAround(level, pos);
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbour,
                                   Orientation orientation, boolean movedByPiston) {
        if (!level.isClientSide()) {
            convertVanillaFireAround(level, pos);
        }
    }

    /** 六邻位的原版火 → 三昧真火。 */
    private static void convertVanillaFireAround(Level level, BlockPos pos) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (Direction direction : Direction.values()) {
            cursor.setWithOffset(pos, direction);
            if (!level.getBlockState(cursor).is(Blocks.FIRE)) {
                continue;
            }
            level.setBlock(cursor.immutable(), StarRedDebris.SANMEI_FIRE.get().defaultBlockState(), 3);
        }
    }
}
