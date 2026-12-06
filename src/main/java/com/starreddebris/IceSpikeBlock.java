package com.starreddebris;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;

/**
 * 冰刺方块：冰球/护符者砸出来的永久冰刺。
 *
 * <p>三条物理规则：</p>
 * <ol>
 *   <li><b>落刺伤害</b>：公式照抄原版滴水石锥 —— {@code causeFallDamage(fall + 2.5, ×2, stalagmite)}，
 *       走原版落地伤害通道，所以羽毛减伤 / 摔落保护 / 落地缓冲都会正确生效；</li>
 *   <li><b>必须贴着实体方块</b>：{@link #canSurvive} 只认下方是实心/泥土/矿replaceable 方块，
 *       下方一旦变空就碎；</li>
 *   <li><b>悬空碎裂补掉落</b>：正常挖掉走战利品表，但「支撑没了」这种非玩家破坏路径
 *       <b>不会</b>触发战利品表，所以手动 {@link Block#popResource} 补 1 个冰晶
 *       （玩家冰球砸出来的 {@code player_ice_spike} 按设计不掉，构造时关掉）。</li>
 * </ol>
 */
public class IceSpikeBlock extends Block {
    /** 悬空碎裂时是否补掉冰晶：护符者/自然冰刺掉，玩家自己砸出来的不掉。 */
    private final boolean dropsCrystalOnShatter;

    /** 默认掉冰晶（供 {@code IceSpikeBlock::new} 构造引用使用）。 */
    public IceSpikeBlock(Properties properties) {
        this(properties, true);
    }

    public IceSpikeBlock(Properties properties, boolean dropsCrystalOnShatter) {
        super(properties);
        this.dropsCrystalOnShatter = dropsCrystalOnShatter;
    }

    // ---- 一、落刺伤害（滴水石锥口径）----

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
        // 不调 super：super 是普通摔落伤害，这里整段换成石锥公式
        entity.causeFallDamage(fallDistance + 2.5D, 2.0F, level.damageSources().stalagmite());
    }

    // ---- 二、支撑判定 + 悬空碎裂 ----

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return isSupport(level.getBlockState(pos.below()));
    }

    /** 放置时就不允许悬空：下方没东西直接放不下来。 */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return canSurvive(this.defaultBlockState(), context.getLevel(), context.getClickedPos())
                ? this.defaultBlockState()
                : null;
    }

    /** 代码放置（冰球 / 结构）的兜底：放下的一瞬间就检查一次。 */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (!level.isClientSide() && !canSurvive(state, level, pos)) {
            shatter(level, pos);
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                   Orientation orientation, boolean movedByPiston) {
        if (level.isClientSide() || canSurvive(state, level, pos)) {
            return;
        }
        shatter(level, pos);
    }

    // ---- 三、碎裂与掉落 ----

    private void shatter(Level level, BlockPos pos) {
        level.removeBlock(pos, false);
        if (dropsCrystalOnShatter) {
            // 非玩家破坏不触发战利品表，这里手动补 1 个冰晶
            Block.popResource(level, pos, new ItemStack(StarRedDebris.ICE_CRYSTAL.get()));
        }
        if (level instanceof ServerLevel server) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.SNOWFLAKE,
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, 0.2, 0.2, 0.2, 0.02);
        }
    }

    /** 能托住冰刺的方块：非空气、非流体，且是实心 / 泥土类 / 石矿可替换类。 */
    private static boolean isSupport(BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty()) {
            return false;
        }
        return state.isSolid() || state.is(BlockTags.DIRT) || state.is(BlockTags.STONE_ORE_REPLACEABLES);
    }
}
