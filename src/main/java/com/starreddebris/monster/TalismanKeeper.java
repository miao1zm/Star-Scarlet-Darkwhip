package com.starreddebris.monster;

import com.starreddebris.StarRedDebris;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 护符者（Talisman Keeper）— 暗红之城的核心怪物。
 *
 * <p>规则要点：</p>
 * <ul>
 *   <li>只在暗红之城生成（由 {@code StarRedCityStructure#afterPlace} 投放，带城市包围盒）</li>
 *   <li>对任何生物无主动敌意；但任何生物进入城市范围即开战。索敌 25 格，且自身周围必须有细雪方块</li>
 *   <li>血量 96；放完技能 4 秒冷却；惧怕火把 / 营火 / 岩浆，靠近火时禁用技能</li>
 *   <li>命中目标后附加 8 分钟「寒冰状态」（{@link IceFreezeEffect}）</li>
 * </ul>
 */
public class TalismanKeeper extends Monster {
    /** 技能冷却：4 秒。 */
    private static final int SKILL_COOLDOWN_TICKS = 60;   // 全局冷却 3 秒
    /** 技能抽取失败后的重试间隔。 */
    private static final int SKILL_RETRY_TICKS = 6;
    /** 施法前摇：12 tick = 0.6 秒。 */
    private static final int TELEGRAPH_TICKS = 12;
    /** 索敌半径。 */
    private static final double TARGET_RANGE = 32.0;
    /** 近身距离（缝间水隙）。 */
    private static final double MELEE_RANGE = 5.0;
    /** 冰球：每方向数量 / 伤害。 */
    private static final int ICE_BALLS_PER_DIRECTION = 6;
    private static final float ICE_BALL_DAMAGE = 8.0F;
    /** 寒冰尖刺伤害。 */
    private static final float SPIKE_DAMAGE = 6.0F;
    /** 寒冰突爆伤害。 */
    private static final float BURST_DAMAGE = 21.0F;
    /** 寒冰状态时长：8 分钟。 */
    private static final int FREEZE_DURATION = 8 * 60 * 20;

    private int skillCooldown = 0;
    /** 城市范围；为 null 时按"无城市限制"处理（理论上不会发生）。 */
    private BoundingBox cityBox = null;
    private boolean powderSnowNearby = false;
    private boolean nearFire = false;
    /** 上次打印过的目标 id，避免每 tick 刷屏。 */
    private int lastLoggedTargetId = -1;
    /** 施法前摇中挂着待执行的技能。 */
    private Runnable pendingCast = null;
    private int castDelay = 0;
    /** 测试用：只放某一种技能。 */
    private SkillMode skillMode = SkillMode.ALL;

    public enum SkillMode {
        /** 正常随机。 */
        ALL,
        /** 只放尖牙。 */
        FANGS,
        /** 只朝玩家射冰球。 */
        BALLS,
        /** 只朝天上射冰球。 */
        SKY,
        /** 只放寒冰突爆。 */
        BURST
    }

    public TalismanKeeper(EntityType<? extends TalismanKeeper> type, Level level) {
        super(type, level);
        this.xpReward = 60;
        // 飞行：最高悬停到地面以上 5 格（在 aiStep 里夹紧）
        this.moveControl = new net.minecraft.world.entity.ai.control.FlyingMoveControl<>(this, 20, true);
        this.setNoGravity(true);
    }

    public void setSkillMode(SkillMode mode) {
        this.skillMode = mode;
    }

    public SkillMode getSkillMode() {
        return this.skillMode;
    }

    /** 细雪 / 冰冻完全免疫。 */
    @Override
    public boolean canFreeze() {
        return false;
    }

    /** 免疫摔落伤害：法师不会摔死自己。 */
    @Override
    public boolean causeFallDamage(double fallDistance, float damageMultiplier,
                                   net.minecraft.world.damagesource.DamageSource source) {
        return false;
    }

    /** 防挤压：不去推玩家和其它实体。 */
    @Override
    protected void pushEntities() {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 96.0)
                .add(Attributes.MOVEMENT_SPEED, 0.16)   // 行动迟缓
                .add(Attributes.FLYING_SPEED, 0.6)      // 飞行移动控制必需，缺了会直接抛异常
                .add(Attributes.FOLLOW_RANGE, TARGET_RANGE)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
    }

    public void setCityBox(BoundingBox box) {
        this.cityBox = box;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new SkillGoal(this));
        this.targetSelector.addGoal(0, new CityTargetGoal(this));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide()) {
            // 持续的白色雪花 / 冰晶粒子
            if (this.random.nextInt(3) == 0) {
                this.level().addParticle(ParticleTypes.SNOWFLAKE,
                        this.getRandomX(0.7), this.getY() + 0.4 + this.random.nextDouble() * 1.4, this.getRandomZ(0.7),
                        0.0, -0.02, 0.0);
            }
            return;
        }
        if (this.tickCount % 10 == 0) {
            this.nearFire = this.scanNearFire(4);
            this.powderSnowNearby = this.scanPowderSnow(4);
        }
        // 飞行高度控制：免疫摔落 + 被击退/掉落后立刻接管垂直速度，绝不放任自由落体
        this.fallDistance = 0.0F;
        BlockPos below = this.blockPosition();
        int ground = this.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                below.getX(), below.getZ());
        Vec3 movement = this.getDeltaMovement();
        if (this.getY() > ground + 5.0) {
            this.setDeltaMovement(movement.x, Math.min(movement.y, -0.06), movement.z);   // 太高，缓缓下降
        } else if (this.getY() < ground + 1.2) {
            this.setDeltaMovement(movement.x, Math.max(movement.y, 0.16), movement.z);    // 被拍下来，立刻抬起
        } else if (movement.y < -0.12) {
            this.setDeltaMovement(movement.x, -0.12, movement.z);                          // 下落限速，优雅悬停
        }
        // 走位（参考旋风人）：保持中距离，玩家贴脸就后撤，太远就靠近，中距离绕圈拉扯
        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive()) {
            double dist = this.distanceTo(target);
            Vec3 toTarget = new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ()).normalize();
            if (dist < 6.0) {
                // 玩家太近 → 后撤
                this.getMoveControl().setWantedPosition(
                        this.getX() - toTarget.x * 8.0, this.getY() + 1.0, this.getZ() - toTarget.z * 8.0, 1.3);
            } else if (dist > 18.0) {
                // 太远 → 靠近到施法距离
                this.getMoveControl().setWantedPosition(target.getX(), target.getY() + 2.0, target.getZ(), 1.2);
            } else {
                // 中距离 → 横向绕圈
                this.getMoveControl().setWantedPosition(
                        this.getX() - toTarget.z * 5.0, this.getY(), this.getZ() + toTarget.x * 5.0, 0.8);
            }
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        } else if (this.tickCount % 40 == 0) {
            double wx = this.getX() + (this.random.nextDouble() - 0.5) * 16.0;
            double wz = this.getZ() + (this.random.nextDouble() - 0.5) * 16.0;
            int wy = this.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                    (int) Math.floor(wx), (int) Math.floor(wz));
            this.getMoveControl().setWantedPosition(wx, wy + 1.5, wz, 0.6);
        }
    }

    // ------------------------------------------------------------------ 感知

    private boolean scanNearFire(int radius) {
        BlockPos base = this.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-radius, -2, -radius), base.offset(radius, 2, radius))) {
            BlockState state = this.level().getBlockState(p);
            if (state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.LAVA)
                    || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)
                    || state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)
                    || state.is(Blocks.SOUL_TORCH) || state.is(Blocks.SOUL_WALL_TORCH)
                    || state.is(Blocks.MAGMA_BLOCK)) {
                return true;
            }
        }
        return false;
    }

    private boolean scanPowderSnow(int radius) {
        BlockPos base = this.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-radius, -2, -radius), base.offset(radius, 2, radius))) {
            if (this.level().getBlockState(p).is(Blocks.POWDER_SNOW)) {
                return true;
            }
        }
        return false;
    }

    private boolean isInsideCity(Entity entity) {
        return this.cityBox == null || this.cityBox.isInside(entity.blockPosition());
    }

    private void applyFreeze(LivingEntity target) {
        target.addEffect(new MobEffectInstance(StarRedDebris.ICE_FREEZE, FREEZE_DURATION, 0), this);
    }

    // ------------------------------------------------------------------ 攻击

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity living) {
            this.applyFreeze(living);
        }
        return hit;
    }

    // ------------------------------------------------------------------ 技能

    /**
     * 尝试放一个技能。由 {@link SkillGoal#canUse()} 每 tick 调用一次。
     *
     * <p>节奏：先起 0.6 秒前摇（{@link #TELEGRAPH_TICKS}，有粒子提示），到点才真正出手，
     * 出手后进入 3 秒全局冷却；每次只挑一个技能，不会连发。</p>
     */
    public boolean tryCastSkill() {
        if (!(this.level() instanceof ServerLevel server)) {
            return false;
        }
        // 前摇中：推进计时，到点执行
        if (this.pendingCast != null) {
            if (--this.castDelay <= 0) {
                Runnable cast = this.pendingCast;
                this.pendingCast = null;
                cast.run();
                this.skillCooldown = SKILL_COOLDOWN_TICKS;
            } else {
                this.telegraphEffect(server);
            }
            return false;
        }
        if (this.skillCooldown > 0) {
            this.skillCooldown--;
            return false;
        }
        if (this.nearFire) {
            return false;
        }
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            if (this.tickCount % 200 == 0) {
                debug("无目标（tick=" + this.tickCount + "），等待 CityTargetGoal 锁定");
            }
            return false;
        }
        double dist = this.distanceTo(target);
        if (dist > TARGET_RANGE && this.skillMode == SkillMode.ALL) {
            if (this.tickCount % 40 == 0) {
                debug("目标 " + target.getName().getString() + " 距离 " + Math.round(dist) + " 格，超出 32 格射程");
            }
            return false;
        }
        boolean los = this.hasLineOfSight(target);
        // 隔墙绝对不许出手（SKY 是朝天打，不需要视线）
        if (!los && this.skillMode != SkillMode.SKY) {
            this.skillCooldown = SKILL_RETRY_TICKS;
            if (this.tickCount % 40 == 0) {
                debug("视线被挡，禁止施法（dist=" + Math.round(dist) + "）");
            }
            return false;
        }
        debug("决定施法：目标=" + target.getName().getString() + " dist=" + Math.round(dist)
                + " LOS=" + los + " mode=" + this.skillMode);

        // ---- 测试模式：只放固定技能 ----
        if (this.skillMode == SkillMode.FANGS) {
            this.beginCast(() -> this.castIceSpikes(server, target, dist));
            return true;
        }
        if (this.skillMode == SkillMode.BALLS) {
            if (!los) {
                this.debug("无视线，改为尖牙");
                this.beginCast(() -> this.castIceSpikes(server, target, dist));
                return true;
            }
            this.beginCast(() -> this.castIceBalls(server, target));
            return true;
        }
        if (this.skillMode == SkillMode.SKY) {
            this.beginCast(() -> this.castIceBallsSky(server));
            return true;
        }
        if (this.skillMode == SkillMode.BURST) {
            this.beginCast(() -> this.castIceBurst(server, target));
            return true;
        }

        // ---- 正常：一次只挑一个 ----
        if (dist <= MELEE_RANGE && this.random.nextFloat() < 0.35F) {
            this.beginCast(() -> this.castGapFreeze(server, target));
            return true;
        }
        float roll = this.random.nextFloat();
        if (roll < 0.20F) {
            this.beginCast(() -> this.castIceSpikes(server, target, dist));
            return true;
        }
        if (roll < 0.55F) {
            // 冰球要先有视线；被墙挡住就改成尖牙，避免"干了半天什么都不放"
            if (!los) {
                this.beginCast(() -> this.castIceSpikes(server, target, dist));
                return true;
            }
            this.beginCast(() -> this.castIceBalls(server, target));
            return true;
        }
        if (roll < 0.80F) {
            this.beginCast(() -> this.castIceBurst(server, target));
            return true;
        }
        this.skillCooldown = SKILL_RETRY_TICKS;
        return false;
    }

    private void debug(String message) {
        StarRedDebris.log("[护符者] " + message);
        System.out.println("[护符者] " + message);
    }

    private void beginCast(Runnable cast) {
        this.pendingCast = cast;
        this.castDelay = TELEGRAPH_TICKS;
        this.debug("准备攻击（前摇 " + TELEGRAPH_TICKS + " tick，mode=" + this.skillMode + "）");
        if (this.level() instanceof ServerLevel server) {
            this.telegraphEffect(server);
        }
    }

    /** 施法前摇特效：脚下冒一圈雪花，给玩家反应时间。 */
    private void telegraphEffect(ServerLevel level) {
        level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 1.0, this.getZ(),
                4, 0.45, 0.45, 0.45, 0.01);
    }

    /** 技能 1：寒冰尖刺（实体版，蓝色尖牙）。近距离 75% 打 5x5，任意距离 20% 打一条指向玩家的 25 格尖刺线。 */
    private void castIceSpikes(ServerLevel level, LivingEntity target, double dist) {
        boolean cast = false;
        if (dist <= 10.0 && this.random.nextFloat() < 0.75F) {
            ServerTasks.spikeField(level, this.blockPosition());
            cast = true;
        }
        if (this.random.nextFloat() < 0.20F) {
            Vec3 dir = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0).normalize();
            ServerTasks.spikeLine(level, this.position(), dir, 25);
            cast = true;
        }
        if (!cast) {
            level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 1.0, this.getZ(),
                    20, 0.5, 0.8, 0.5, 0.05);
        }
    }

    private void collectAround(ServerLevel level, BlockPos p, List<LivingEntity> out) {
        AABB area = new AABB(p).inflate(1.0);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (entity != this && entity.isAlive() && !out.contains(entity)) {
                out.add(entity);
            }
        }
    }

    /** 技能 2：冰球（实体）。直射玩家 → 一条直线串射，不再向左右乱喷。 */
    private void castIceBalls(ServerLevel level, LivingEntity target) {
        Vec3 eye = this.getEyePosition();
        Vec3 aim = target.getEyePosition().subtract(eye).normalize();
        ServerTasks.launchIceBalls(level, this, eye, aim, 6);
    }

    /** 测试模式：朝天上打 8 方向的扇形（方向写死朝上，不看玩家位置）。 */
    private void castIceBallsSky(ServerLevel level) {
        Vec3 eye = this.getEyePosition();
        for (int i = 0; i < 8; i++) {
            double angle = Math.toRadians(i * 45.0);
            Vec3 dir = new Vec3(Math.cos(angle) * 0.55, 1.0, Math.sin(angle) * 0.55).normalize();
            ServerTasks.launchIceBalls(level, this, eye, dir, 2);
        }
    }

    /**
     * 只出画面 / 音效、不伤方块也不产生爆炸伤害的计算器。
     * 伤害由 {@link #BURST_DAMAGE} 精确给。
     */
    private static final net.minecraft.world.level.ExplosionDamageCalculator NO_ENTITY_DAMAGE =
            new net.minecraft.world.level.ExplosionDamageCalculator() {
                @Override
                public float getEntityDamageAmount(net.minecraft.world.level.Explosion explosion,
                        Entity entity, float amount) {
                    return 0.0F;
                }
            };

    /** 技能 3：寒冰突爆。在玩家脚下炸一发"原版爆炸"（只有粒子+音效，不破坏方块），21 伤害 + 寒冰 + 微弹飞。 */
    private void castIceBurst(ServerLevel level, LivingEntity target) {
        BlockPos feet = target.blockPosition();
        // 原版爆炸：粒子/音效同 TNT，会真的炸出坑（MOB 交互），但实体伤害交给下面的 21 点
        level.explode(this, level.damageSources().explosion(this, this), NO_ENTITY_DAMAGE,
                feet.getX() + 0.5, feet.getY() + 0.1, feet.getZ() + 0.5,
                1.2F, false, Level.ExplosionInteraction.MOB);

        // 冰雪主题：施法处 + 爆炸处各一圈白色雪花
        snowflakeRing(level, this.blockPosition());
        snowflakeRing(level, feet);

        if (target.isAlive()) {
            target.hurtServer(level, level.damageSources().indirectMagic(this, this), BURST_DAMAGE);
            this.applyFreeze(target);
            // 微微弹飞：离爆心水平方向推一点 + 向上
            Vec3 away = new Vec3(target.getX() - feet.getX(), 0.0, target.getZ() - feet.getZ());
            away = away.lengthSqr() > 1.0E-4 ? away.normalize() : new Vec3(0.0, 0.0, 1.0);
            target.push(away.x * 0.35, 0.45, away.z * 0.35);
        }
    }

    /** 一圈白色雪花粒子（半径 3，24 个点）。 */
    private void snowflakeRing(ServerLevel level, BlockPos center) {
        for (int i = 0; i < 24; i++) {
            double angle = Math.toRadians(i * 15.0);
            double x = center.getX() + 0.5 + Math.cos(angle) * 3.0;
            double z = center.getZ() + 0.5 + Math.sin(angle) * 3.0;
            level.sendParticles(ParticleTypes.SNOWFLAKE, x, center.getY() + 0.6, z, 3, 0.1, 0.2, 0.1, 0.01);
        }
    }

    /** 技能 4：缝间水隙。把目标用细雪围住，离开/超时自动收掉。 */
    private void castGapFreeze(ServerLevel level, LivingEntity target) {
        BlockPos base = target.blockPosition();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 1; dy++) {
                    BlockPos p = base.offset(dx, dy, dz);
                    if (!level.getBlockState(p).isAir()) {
                        continue;
                    }
                    level.setBlock(p, Blocks.POWDER_SNOW.defaultBlockState(), 3);
                    ServerTasks.scheduleSnowRemoval(level, p, 100);
                }
            }
        }
        level.sendParticles(ParticleTypes.SNOWFLAKE, base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5,
                40, 0.8, 0.8, 0.8, 0.05);
    }

    // ------------------------------------------------------------------ 目标

    /** 只打"踏进城里"的生物；自身周围必须有细雪。 */
    private LivingEntity findIntruder() {
        boolean testing = this.skillMode != SkillMode.ALL;
        // 细雪不再是硬条件（否则玩家站在没雪的地方它就不出手）

        double range = testing ? 64.0 : TARGET_RANGE;
        AABB area = this.getBoundingBox().inflate(range);
        List<Entity> candidates = this.level().getEntities(this, area,
                e -> e instanceof LivingEntity living && living.isAlive() && !(e instanceof TalismanKeeper));
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity candidate : candidates) {
            if (!testing && !this.isInsideCity(candidate)) {
                continue;
            }
            double d = this.distanceToSqr(candidate);
            if (d < bestDist) {
                bestDist = d;
                best = (LivingEntity) candidate;
            }
        }
        return best;
    }

    /** 目标选择：城内任意生物，25 格内。 */
    public static class CityTargetGoal extends Goal {
        private final TalismanKeeper keeper;

        public CityTargetGoal(TalismanKeeper keeper) {
            this.keeper = keeper;
            this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            LivingEntity current = this.keeper.getTarget();
            if (current != null && current.isAlive() && this.keeper.distanceTo(current) <= TARGET_RANGE + 5.0
                    && this.keeper.isInsideCity(current)) {
                return false;
            }
            LivingEntity found = this.keeper.findIntruder();
            if (found == null) {
                if (current != null && (!current.isAlive() || this.keeper.distanceTo(current) > TARGET_RANGE + 5.0)) {
                    this.keeper.setTarget(null);
                }
                return false;
            }
            this.keeper.setTarget(found);
            if (found.getId() != this.keeper.lastLoggedTargetId) {
                this.keeper.lastLoggedTargetId = found.getId();
                this.keeper.debug("锁定目标 " + found.getName().getString());
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }

    /** 技能驱动：冷却结束后掷一次技能。 */
    public static class SkillGoal extends Goal {
        private final TalismanKeeper keeper;

        public SkillGoal(TalismanKeeper keeper) {
            this.keeper = keeper;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return this.keeper.tryCastSkill();
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }

    // ------------------------------------------------------------------ 存档

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("SkillCooldown", this.skillCooldown);
        if (this.cityBox != null) {
            output.putInt("CityMinX", this.cityBox.minX());
            output.putInt("CityMinY", this.cityBox.minY());
            output.putInt("CityMinZ", this.cityBox.minZ());
            output.putInt("CityMaxX", this.cityBox.maxX());
            output.putInt("CityMaxY", this.cityBox.maxY());
            output.putInt("CityMaxZ", this.cityBox.maxZ());
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.skillCooldown = input.getIntOr("SkillCooldown", 0);
        int minX = input.getIntOr("CityMinX", Integer.MIN_VALUE);
        if (minX != Integer.MIN_VALUE) {
            this.cityBox = new BoundingBox(minX,
                    input.getIntOr("CityMinY", 0),
                    input.getIntOr("CityMinZ", 0),
                    input.getIntOr("CityMaxX", 0),
                    input.getIntOr("CityMaxY", 0),
                    input.getIntOr("CityMaxZ", 0));
        }
    }
}
