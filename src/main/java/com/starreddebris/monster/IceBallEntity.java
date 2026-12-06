package com.starreddebris.monster;

import com.starreddebris.StarRedDebris;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 冰球（实体版）：飞行逻辑照抄恶魂火球（无重力、无阻力、匀速直线），
 * <b>落地绝不爆炸、绝不破坏方块</b>，只在周围一圈长得住的地方生成冰晶。
 */
public class IceBallEntity extends ThrowableItemProjectile {
    private static final float DAMAGE = 8.0F;
    private static final int FREEZE_DURATION = 8 * 60 * 20;
    /** 落地后冰晶外圈半径。 */
    private static final int RING_RADIUS = 3;
    /** 飞行寿命上限（1.2 格/tick × 200 = 240 格）；到点自动消散，杜绝任何原因导致的长期 tick。 */
    private static final int MAX_LIFETIME_TICKS = 200;

    public IceBallEntity(EntityType<? extends IceBallEntity> type, Level level) {
        super(type, level);
    }

    public IceBallEntity(Level level, LivingEntity owner, ItemStack stack) {
        super(StarRedDebris.ICE_BALL_ENTITY.get(), owner, level, stack);
    }

    @Override
    protected Item getDefaultItem() {
        return StarRedDebris.ICE_BALL.get();
    }

    // ---- 火球物理：固定方向 + 固定速度（对齐恶魂火球手感）----

    private Vec3 launchDirection = Vec3.ZERO;
    private double flightSpeed = 1.2;

    /** 由发射方指定方向与速度，之后每 tick 强制按这个速度直线飞。 */
    public void setLaunch(Vec3 direction, double speed) {
        this.launchDirection = direction.normalize();
        this.flightSpeed = speed;
    }

    @Override
    public void tick() {
        // 入水即散 + 寿命兜底：绝不允许在水里悬停，也不允许因任何原因长期占 tick。
        // （原来的实现把方块射线检测设成 Fluid.NONE，水不算碰撞体，冰球进水会一直飞/卡住。）
        if (!this.level().isClientSide()) {
            boolean inFluid = this.isInWater()
                    || !this.level().getFluidState(this.blockPosition()).isEmpty();
            if (inFluid || this.tickCount > MAX_LIFETIME_TICKS) {
                if (this.level() instanceof ServerLevel server) {
                    server.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY(), this.getZ(),
                            12, 0.3, 0.3, 0.3, 0.05);
                }
                this.discard();
                return;
            }
        }
        if (this.launchDirection.lengthSqr() > 0.0) {
            this.setDeltaMovement(this.launchDirection.scale(this.flightSpeed));
        }
        // 刚出膛的前 2 tick 不做方块判定：否则会被自己脚下/身边的方块立刻吃掉
        if (!this.level().isClientSide() && this.tickCount >= 2 && this.launchDirection.lengthSqr() > 0.0) {
            Vec3 from = this.position();
            Vec3 to = from.add(this.getDeltaMovement());
            var hit = this.level().clip(new net.minecraft.world.level.ClipContext(
                    from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, this));
            if (hit.getType() != HitResult.Type.MISS) {
                this.onHitBlock(hit);
                return;
            }
        }
        super.tick();
        // 飞行拖尾（客户端可见）
        if (this.level().isClientSide()) {
            this.level().addParticle(ParticleTypes.SNOWFLAKE, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
        }
    }

    /** 撞到方块：立刻碎裂、生成冰晶，绝不穿墙。 */
    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SNOWFLAKE, hit.getLocation().x, hit.getLocation().y, hit.getLocation().z,
                    18, 0.3, 0.3, 0.3, 0.05);
            this.spawnCrystalRing(server, hit);
        }
        this.discard();
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    @Override
    protected float getAirDrag() {
        return 1.0F;
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        if (result.getEntity() instanceof LivingEntity living) {
            Entity owner = this.getOwner();
            living.hurtServer(server, server.damageSources().indirectMagic(this, owner == null ? this : owner), DAMAGE);
            if (owner instanceof TalismanKeeper keeper) {
                living.addEffect(new MobEffectInstance(StarRedDebris.ICE_FREEZE, FREEZE_DURATION, 0), keeper);
            }
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        server.sendParticles(ParticleTypes.SNOWFLAKE,
                result.getLocation().x, result.getLocation().y, result.getLocation().z,
                18, 0.3, 0.3, 0.3, 0.05);
        if (result instanceof BlockHitResult blockHit) {
            // 不爆炸、不改方块：只在"看得见的实体方块"周围一圈长冰晶
            spawnCrystalRing(server, blockHit);
        }
        this.discard();
    }

    /**
     * 严苛判定：冰晶只能贴在实心方块的上表面，且该处要露天（上方是空气），
     * 绝不会生成在空气里或悬空。
     */
    private void spawnCrystalRing(ServerLevel server, BlockHitResult hit) {
        BlockPos impact = hit.getBlockPos();
        for (int dx = -RING_RADIUS; dx <= RING_RADIUS; dx++) {
            for (int dz = -RING_RADIUS; dz <= RING_RADIUS; dz++) {
                if (dx * dx + dz * dz > RING_RADIUS * RING_RADIUS) {
                    continue;
                }
                if (dx == 0 && dz == 0) {
                    continue;
                }
                BlockPos columnTop = server.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                        impact.getX() + dx, impact.getZ() + dz) > 0
                        ? new BlockPos(impact.getX() + dx,
                                server.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                                        impact.getX() + dx, impact.getZ() + dz),
                                impact.getZ() + dz)
                        : null;
                if (columnTop == null) {
                    continue;
                }
                BlockPos ground = columnTop.below();
                if (!isSupportBlock(server, ground)) {
                    continue;
                }
                if (!server.getBlockState(columnTop).isAir()) {
                    continue;
                }
                server.setBlock(columnTop, spikeBlock().defaultBlockState(), 3);
            }
        }
        // 命中点正上方也长一根
        BlockPos above = impact.relative(hit.getDirection());
        if (server.getBlockState(above).isAir() && isSupportBlock(server, above.below())) {
            server.setBlock(above, spikeBlock().defaultBlockState(), 3);
        }
    }

    /** 能"托住"冰晶的方块：实心、不透明、且不是液体/空气。 */
    /** 玩家投掷 → 玩家冰刺（不掉冰晶）；护符者 → 普通冰刺（掉冰晶）。 */
    private net.minecraft.world.level.block.Block spikeBlock() {
        return this.getOwner() instanceof net.minecraft.world.entity.player.Player
                ? com.starreddebris.ore.DarkOre.PLAYER_ICE_SPIKE.get()
                : StarRedDebris.ICE_SPIKE_BLOCK.get();
    }
    private static boolean isSupportBlock(ServerLevel server, BlockPos pos) {
        var state = server.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty()) {
            return false;
        }
        return state.isSolid() || state.is(net.minecraft.tags.BlockTags.DIRT) || state.is(net.minecraft.tags.BlockTags.STONE_ORE_REPLACEABLES);
    }

    /** 朝向（用于调试）。 */
    private static Direction unused() {
        return Direction.NORTH;
    }
}
