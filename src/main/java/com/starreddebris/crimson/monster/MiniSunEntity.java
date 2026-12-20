package com.starreddebris.crimson.monster;

import com.starreddebris.crimson.CrimsonDimension;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * 十日之一（{@code starreddebris:mini_sun}）—— 悬浮的“太阳”。
 *
 * <p>26.3 写法：直接继承 {@link Entity}（不是 {@code ThrowableItemProjectile}），
 * 自己实现 {@code defineSynchedData} / {@code readAdditionalSaveData} /
 * {@code addAdditionalSaveData} / {@code hurtServer}。</p>
 *
 * <p>动态：每 tick {@code setYRot(getYRot() + SPIN)} 自转；Y 坐标在轨道基准上叠加
 * {@code Math.sin(tickCount * 0.05) * 2.0} 的上下浮动。位置基准由太阳鸟每 tick 写入
 * {@link #setOrbit}，本实体不参与碰撞与重力。</p>
 */
public class MiniSunEntity extends Entity {
    /** 每 tick 自转角速度（度）。 */
    public static final float SPIN_PER_TICK = 3.0F;
    /** 上下浮动幅度（格）。 */
    public static final double BOB_AMPLITUDE = 2.0D;
    /** 上下浮动角速度（弧度 / tick）。 */
    public static final double BOB_SPEED = 0.05D;

    private SunBirdEntity boss;
    private boolean explodeOnDeath = true;
    private double orbitX;
    private double orbitY;
    private double orbitZ;
    private boolean orbitSet;

    public MiniSunEntity(EntityType<? extends MiniSunEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        // 明确不是无敌：任何非“太阳/太阳鸟自己”的来源都能打掉它
        // 26.3：无敌开关是 setPermanentlyInvulnerable(bool)，这里显式关掉
        this.setPermanentlyInvulnerable(false);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        // 没有需要同步的字段：位置/朝向走实体基础同步
    }

    public void setBoss(SunBirdEntity boss) {
        this.boss = boss;
    }

    public SunBirdEntity getBoss() {
        return this.boss;
    }

    public void setExplodeOnDeath(boolean explodeOnDeath) {
        this.explodeOnDeath = explodeOnDeath;
    }

    /** 太阳鸟每 tick 写一次轨道基准点；首次写入立刻贴过去，避免从 (0,0,0) 飞过去。 */
    public void setOrbit(double x, double y, double z) {
        this.orbitX = x;
        this.orbitY = y;
        this.orbitZ = z;
        if (!this.orbitSet) {
            this.orbitSet = true;
            this.setPos(x, y, z);
        }
    }

    /** 自转角速度（渲染器算插值时用）。 */
    public float spinSpeed() {
        return SPIN_PER_TICK;
    }

    @Override
    public void tick() {
        // 自转
        this.setYRot(this.getYRot() + SPIN_PER_TICK);
        this.setXRot(0.0F);
        // 上下浮动
        if (this.orbitSet) {
            double bob = Math.sin((this.tickCount + 1) * BOB_SPEED) * BOB_AMPLITUDE;
            this.setPos(this.orbitX, this.orbitY + bob, this.orbitZ);
        }
        this.setDeltaMovement(0.0D, 0.0D, 0.0D);
        super.tick();
        if (this.level().isClientSide()) {
            // 客户端的火焰外焰（本体外观由 MiniSunRenderer 的模型负责）
            if (this.tickCount % 2 == 0) {
                this.level().addParticle(ParticleTypes.FLAME,
                        this.getX() + (this.random.nextDouble() - 0.5) * 1.2,
                        this.getY() + (this.random.nextDouble() - 0.5) * 1.2,
                        this.getZ() + (this.random.nextDouble() - 0.5) * 1.2,
                        0.0D, 0.01D, 0.0D);
            }
        }
    }

    /**
     * 可被任何外部来源打掉（箭、近战、爆炸、命令 killing）。
     *
     * <p>唯一免疫的是“太阳之间互相打”和“太阳鸟打自己的太阳”，否则十日会互相引爆。</p>
     */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        Entity direct = source.getDirectEntity();
        Entity attacker = source.getEntity();
        if (direct instanceof MiniSunEntity || attacker instanceof MiniSunEntity
                || direct instanceof SunBirdEntity || attacker instanceof SunBirdEntity) {
            return false;
        }
        // PLAN §9.4：还有别的太阳活着才爆炸；这是最后一颗 → 不爆炸
        if (this.explodeOnDeath && this.hasOtherSunAlive(level)) {
            level.explode(this, this.getX(), this.getY(), this.getZ(),
                    CrimsonDimension.SUN_EXPLOSION_RADIUS, false, Level.ExplosionInteraction.NONE);
        }
        if (this.boss != null) {
            this.boss.onSunDestroyed(this);
        }
        level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY(), this.getZ(),
                1, 0.0D, 0.0D, 0.0D, 0.0D);
        this.discard();
        return true;
    }

    /** 场上是否还有别的太阳（决定死亡是否爆炸，PLAN §9.4）。 */
    private boolean hasOtherSunAlive(ServerLevel level) {
        for (MiniSunEntity other : level.getEntitiesOfClass(MiniSunEntity.class,
                new net.minecraft.world.phys.AABB(-3.0E7, -1.0E3, -3.0E7, 3.0E7, 1.0E3, 3.0E7))) {
            if (other != this && other.isAlive()) {
                return true;
            }
        }
        return false;
    }

    /** 必须可被投射物选中，否则箭会直接穿过去。 */
    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distanceSqr) {
        return distanceSqr < 32768.0D;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        this.orbitX = input.getDoubleOr("OrbitX", 0.0D);
        this.orbitY = input.getDoubleOr("OrbitY", (double) CrimsonDimension.SUN_ORBIT_Y);
        this.orbitZ = input.getDoubleOr("OrbitZ", 0.0D);
        this.orbitSet = input.getBooleanOr("OrbitSet", false);
        this.explodeOnDeath = input.getBooleanOr("ExplodeOnDeath", true);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putDouble("OrbitX", this.orbitX);
        output.putDouble("OrbitY", this.orbitY);
        output.putDouble("OrbitZ", this.orbitZ);
        output.putBoolean("OrbitSet", this.orbitSet);
        output.putBoolean("ExplodeOnDeath", this.explodeOnDeath);
    }
}
