package com.starreddebris.crimson.monster;

import com.starreddebris.crimson.CrimsonDimension;
import java.util.EnumSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 织火鸟（{@code starreddebris:weaver_bird}，C 实现，PLAN §9.5）。
 *
 * <p>20 HP 飞行小怪，由太阳鸟每 30 秒召唤 2 只（场上上限 3）；近战 3 点，
 * 被击杀掉火羽 1–2（走 {@code loot_table/entities/weaver_bird.json}）。
 * 不自然消失：召唤时 {@code setPersistenceRequired()}。</p>
 */
public class WeaverBirdEntity extends Monster {
    private int attackCooldown;

    public WeaverBirdEntity(EntityType<? extends WeaverBirdEntity> type, Level level) {
        super(type, level);
        this.xpReward = 5;
        this.moveControl = new FlyingMoveControl<>(this, 20, true);
        this.setNoGravity(true);
        this.setPersistenceRequired();
    }

    /** 属性表（在 {@code StarRedDebris#onEntityAttributes} 里注册）。 */
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, CrimsonDimension.WEAVER_MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FLYING_SPEED, 0.6)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.ATTACK_DAMAGE, 3.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.targetSelector.addGoal(0, new NearestPlayerGoal(this));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide()) {
            if (this.tickCount % 3 == 0) {
                this.level().addParticle(ParticleTypes.FLAME,
                        this.getRandomX(0.4), this.getY() + 0.2, this.getRandomZ(0.4), 0.0, 0.01, 0.0);
            }
            return;
        }
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        // 飞行生物：击落后也不该摔死，每 tick 清空坠落距离
        this.resetFallDistance();
        this.attackCooldown = Math.max(0, this.attackCooldown - 1);
        LivingEntity target = this.getTarget();
        if (target instanceof Player player && !com.starreddebris.crimson.CrimsonCombatEvents.isTargetable(player)) {
            this.setTarget(null);
            target = null;
        }
        // 不坠入虚空：贴地主岛顶面以上
        double minY = CrimsonDimension.MAIN_TOP_Y + 3.0;
        if (this.getY() < minY) {
            Vec3 movement = this.getDeltaMovement();
            this.setDeltaMovement(movement.x, 0.12, movement.z);
        }
        if (target == null || !target.isAlive()) {
            return;
        }
        double distance = this.distanceTo(target);
        this.getMoveControl().setWantedPosition(target.getX(), target.getY() + 1.5, target.getZ(), 1.0);
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (distance <= 3.0 && this.attackCooldown <= 0) {
            this.attackCooldown = 40;
            this.doHurtTarget(server, target);
            server.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + 1.0, target.getZ(),
                    8, 0.3, 0.3, 0.3, 0.02);
        }
    }

    /** 只攻击可攻击玩家（非创造/旁观）。 */
    @Override
    public boolean canAttack(net.minecraft.world.entity.LivingEntity target) {
        if (target instanceof Player player) {
            return com.starreddebris.crimson.CrimsonCombatEvents.isTargetable(player);
        }
        return super.canAttack(target);
    }

    /** 免疫摔落伤害（26.3：{@code causeFallDamage(double, float, DamageSource)}）。 */
    @Override
    public boolean causeFallDamage(double fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    /** 拍翼相位（渲染器写进 RenderState）。 */
    public float flapPhase(float partialTick) {
        return (this.tickCount + partialTick) * 0.9F;
    }

    /** 尾羽摆动相位。 */
    public float tailPhase(float partialTick) {
        return (this.tickCount + partialTick) * 0.5F;
    }

    /** 索敌：48 格内最近的玩家。 */
    static class NearestPlayerGoal extends Goal {
        private final WeaverBirdEntity bird;

        NearestPlayerGoal(WeaverBirdEntity bird) {
            this.bird = bird;
            this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            LivingEntity current = this.bird.getTarget();
            if (current != null && current.isAlive() && this.bird.distanceTo(current) <= 48.0) {
                return false;
            }
            // 织火鸟也只锁定可攻击玩家（排除创造/旁观）
            Player nearest = null;
            double bestSqr = 48.0D * 48.0D;
            for (Player candidate : this.bird.level().players()) {
                if (!com.starreddebris.crimson.CrimsonCombatEvents.isTargetable(candidate)) {
                    continue;
                }
                double distSqr = candidate.distanceToSqr(this.bird);
                if (distSqr <= bestSqr) {
                    bestSqr = distSqr;
                    nearest = candidate;
                }
            }
            if (nearest == null) {
                return false;
            }
            this.bird.setTarget(nearest);
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }
}
