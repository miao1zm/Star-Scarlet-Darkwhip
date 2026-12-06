package com.starreddebris.monster;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/**
 * 冰刺（实体版）：就是"唤魔者尖牙改成冰蓝色"。
 *
 * <p>时序固定，所以不需要同步数据：</p>
 * <ul>
 *   <li>0 ~ {@link #WARMUP} tick：从地面钻出</li>
 *   <li>第 {@link #WARMUP} tick：咬一次（6 点魔法伤害）</li>
 *   <li>第 {@link #WARMUP} + {@link #RETRACT} tick：消失</li>
 * </ul>
 */
public class IceSpikeEntity extends Entity {
    /** 钻出所需 tick。 */
    public static final int WARMUP = 8;
    /** 咬完到消失的 tick。 */
    public static final int RETRACT = 20;
    /** 咬的伤害。 */
    private static final float DAMAGE = 6.0F;

    private boolean attacked = false;

    public IceSpikeEntity(EntityType<? extends IceSpikeEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            if (this.tickCount == WARMUP) {
                this.level().addParticle(ParticleTypes.SNOWFLAKE,
                        this.getX(), this.getY() + 0.3, this.getZ(), 0.0, 0.05, 0.0);
            }
            return;
        }
        if (!this.attacked && this.tickCount >= WARMUP) {
            this.attacked = true;
            this.bite();
        }
        if (this.tickCount > WARMUP + RETRACT) {
            this.discard();
        }
    }

    private void bite() {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        AABB area = new AABB(this.getX() - 0.9, this.getY() - 0.2, this.getZ() - 0.9,
                this.getX() + 0.9, this.getY() + 1.2, this.getZ() + 0.9);
        for (LivingEntity target : server.getEntitiesOfClass(LivingEntity.class, area)) {
            if (target instanceof TalismanKeeper || !target.isAlive()) {
                continue;
            }
            target.hurtServer(server, server.damageSources().magic(), DAMAGE);
        }
        server.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.4, this.getZ(),
                12, 0.35, 0.35, 0.35, 0.03);
    }

    /** 给渲染器用：0 = 还没出来，1 = 完全伸出。 */
    public float getAnimationProgress(float partialTick) {
        return Mth.clamp(((float) this.tickCount + partialTick) / (float) WARMUP, 0.0F, 1.0F);
    }

    @Override
    public boolean hurtServer(ServerLevel level, net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
    }
}
