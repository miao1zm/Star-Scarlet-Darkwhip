package com.starreddebris.crimson.monster;

import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.CrimsonDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 天火陨石（{@code starreddebris:meteor}，C 实现，PLAN §9.5 技能二）。
 *
 * <p>从 y≈200 垂直下落；落地产生半径 2.5 的破坏性爆炸（小坑）并在半径 4 内
 * 铺三昧真火。祭坛 3 格内与返回门附近不铺火。</p>
 */
public class MeteorEntity extends ThrowableItemProjectile {
    /** 出生高度（PLAN §9.5：从 y=200 下落）。 */
    public static final int SPAWN_Y = 200;
    /** 下落速度（格 / tick）。 */
    private static final double FALL_SPEED = 1.2;

    public MeteorEntity(EntityType<? extends MeteorEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    @Override
    protected Item getDefaultItem() {
        return Items.FIRE_CHARGE;
    }

    @Override
    public void tick() {
        if (!this.level().isClientSide()) {
            this.setDeltaMovement(0.0, -FALL_SPEED, 0.0);
            Vec3 from = this.position();
            Vec3 to = from.add(0.0, -FALL_SPEED, 0.0);
            HitResult hit = this.level().clip(new ClipContext(from, to,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (hit.getType() != HitResult.Type.MISS && hit instanceof BlockHitResult blockHit) {
                this.onHitBlock(blockHit);
                return;
            }
        }
        super.tick();
        if (this.level().isClientSide()) {
            this.level().addParticle(ParticleTypes.FLAME, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
            this.level().addParticle(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        if (this.level() instanceof ServerLevel server) {
            BlockPos impact = hit.getBlockPos();
            server.explode(this, impact.getX() + 0.5, impact.getY() + 0.5, impact.getZ() + 0.5,
                    CrimsonDimension.METEOR_EXPLOSION_RADIUS, false, Level.ExplosionInteraction.MOB);
            placeFire(server, impact);
        }
        this.discard();
    }

    /** 在落点周围铺三昧真火（只铺在“实心地面 + 上方空气”的列上）。 */
    private void placeFire(ServerLevel server, BlockPos impact) {
        int radius = CrimsonDimension.METEOR_FIRE_RADIUS;
        // 祭坛（基岩环）与返回门都不铺火：一个结构不能被打坏
        BlockPos altar = com.starreddebris.crimson.worldgen.CrimsonArenaStructure.origin();
        BlockPos portal = com.starreddebris.crimson.worldgen.CrimsonArenaStructure.arrivalPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) {
                    continue;
                }
                int x = impact.getX() + dx;
                int z = impact.getZ() + dz;
                if (Math.abs(x - altar.getX()) <= 4 && Math.abs(z - altar.getZ()) <= 4) {
                    continue;
                }
                if (Math.abs(x - portal.getX()) <= 2 && Math.abs(z - portal.getZ()) <= 2) {
                    continue;
                }
                // 从撞击点向下/向上找 6 格内的落脚面
                for (int dy = 2; dy >= -6; dy--) {
                    BlockPos pos = new BlockPos(x, impact.getY() + dy, z);
                    if (!com.starreddebris.crimson.block.SanmeiFireBlock.canPlaceAt(server, pos)) {
                        continue;
                    }
                    server.setBlock(pos, StarRedDebris.SANMEI_FIRE.get().defaultBlockState(), 3);
                    break;
                }
            }
        }
        server.sendParticles(ParticleTypes.LAVA, impact.getX() + 0.5, impact.getY() + 0.5, impact.getZ() + 0.5,
                20, 2.0, 0.5, 2.0, 0.0);
    }
}
