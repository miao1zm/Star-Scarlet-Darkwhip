package com.starreddebris.crimson.block;

import com.starreddebris.crimson.CrimsonDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * 暗红传送门方块（{@code starreddebris:crimson_portal}）。
 *
 * <p>带 {@link #AXIS} 方向属性：</p>
 * <ul>
 *   <li>{@code axis=X} → 门面朝 Z（单面向竖门，模型 {@code crimson_portal_ns}）；</li>
 *   <li>{@code axis=Z} → 门面朝 X（单面向竖门，模型 {@code crimson_portal_ew}）；</li>
 *   <li>{@code axis=Y} → 平放（末地传送门风格，模型 {@code crimson_portal_flat}）。</li>
 * </ul>
 *
 * <p>旧存档里没有 AXIS 的门方块会走默认值 {@code Y}（平放），不会出现十字交叉模型。</p>
 */
public class CrimsonPortalBlock extends Block {
    /** 门面朝向（X/Z 竖门，Y 平放）。 */
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;

    /** 红色传送门粒子。 */
    private static final DustParticleOptions RED_DUST = new DustParticleOptions(0xE01B2B, 1.2F);

    public CrimsonPortalBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(AXIS, Direction.Axis.Y));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS);
    }

    /** 站在门里的粒子氛围：红色尘埃 + 灵魂火苗。 */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(3) != 0) {
            return;
        }
        double x = pos.getX() + random.nextDouble();
        double y = pos.getY() + random.nextDouble();
        double z = pos.getZ() + random.nextDouble();
        level.addParticle(RED_DUST, x, y, z, 0.0D, 0.02D, 0.0D);
        if (random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 0.0D, 0.01D, 0.0D);
        }
    }

    /** 冷却常量对外暴露（供事件层使用，避免两处不一致）。 */
    public static int cooldownTicks() {
        return CrimsonDimension.PORTAL_COOLDOWN_TICKS;
    }
}
