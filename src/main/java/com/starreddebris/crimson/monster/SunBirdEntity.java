package com.starreddebris.crimson.monster;

import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.CrimsonBossBar;
import com.starreddebris.crimson.CrimsonDimension;
import com.starreddebris.crimson.CrimsonNetwork;
import com.starreddebris.crimson.CrimsonWorldData;
import com.starreddebris.crimson.worldgen.CrimsonArenaStructure;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 太阳鸟 Boss（{@code starreddebris:sun_bird}，PLAN §9.3–§9.6）。
 *
 * <p>实现口径：飞行控制 + 自定义状态机（环绕 → 俯冲 → 施法），十日环绕、
 * ≥2 个太阳存活时回血、三昧真火射线、天火（陨石波）、召唤织火鸟、
 * 首杀掉落鸟蛋与分批经验。位置/血条/技能全部在服务端 tick 里算，
 * 客户端只负责渲染。</p>
 *
 * <p><b>血条生命周期（已修）</b>：{@link ServerBossEvent} 必须由服务端主动
 * {@link ServerBossEvent#removeAllPlayers()} 才会从客户端消失，实体死亡本身不会。
 * 之前死亡动画的 20 tick 里 {@code aiStep} 仍在跑，把玩家又加回血条，
 * 于是“血条一直留在天上”。现在三处兜底：</p>
 * <ol>
 *   <li>{@code aiStep} 一开始就判 {@link #isDeadOrDying()}，死了只清血条；</li>
 *   <li>{@link #die(DamageSource)} 结算完立刻 {@code setVisible(false) + removeAllPlayers()}；</li>
 *   <li>{@link #remove(RemovalReason)} 再清一次（卸载/清除/换维度都不会留残影）。</li>
 * </ol>
 */
public class SunBirdEntity extends Monster {
    // 血条不再由实体自己持有：见 com.starreddebris.crimson.CrimsonBossBar（固定 UUID 的单例）

    private int rayCooldown;
    private int meteorCooldown;
    private int weaverCooldown;
    /** 三昧真火射线前摇剩余 tick（PLAN §9.5：15 tick）。 */
    private int rayTelegraphTicks;
    private static final int PHASE_ORBIT = 0;
    private static final int PHASE_HOVER = 1;
    private static final int PHASE_DIVE = 2;
    private static final int PHASE_RETURN = 3;
    /** 当前飞行阶段（0 盘旋 / 1 停留 / 2 冲撞 / 3 拉起）。 */
    private int bossPhase = PHASE_ORBIT;
    private int bossPhaseTicks;
    /** 十日是否已经为这场战斗生成过（只生成一次，打爆不再补）。 */
    private boolean sunsInitialized;
    /** 已击破的太阳数（仅统计用）。 */
    private int sunsDestroyed;

    /** 十日环绕覆盖的区块半径（42 格 ≈ 3 区块）。 */
    private static final int ARENA_CHUNK_RADIUS = 3;
    /** 竞技场区块是否已经强制加载。 */
    private boolean arenaForced;

    /** 查重用的整维度范围。 */
    private static final net.minecraft.world.phys.AABB WHOLE_DIMENSION =
            new net.minecraft.world.phys.AABB(-3.0E7, -1.0E3, -3.0E7, 3.0E7, 1.0E3, 3.0E7);

    public SunBirdEntity(EntityType<? extends SunBirdEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        // FlyingMoveControl 需要 FLYING_SPEED 属性，缺了会直接抛异常（护符者已踩过）
        this.moveControl = new FlyingMoveControl<>(this, 20, true);
        this.setNoGravity(true);
        this.setPersistenceRequired();
    }

    /** 属性表（在 {@code StarRedDebris#onEntityAttributes} 里注册）。 */
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, CrimsonDimension.SUN_BIRD_MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FLYING_SPEED, 0.8)
                .add(Attributes.FOLLOW_RANGE, 64.0)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.ARMOR, 6.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
    }

    /** 共用血条（固定 UUID，避免换实体实例后旧血条留在客户端）。 */
    public ServerBossEvent getBossEvent() {
        return CrimsonBossBar.event();
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void tick() {
        // 太阳鸟是飞行 Boss：任何情况下都不累计摔落距离（俯冲/撞墙/被击退都不摔死）
        this.fallDistance = 0.0F;
        super.tick();
        this.fallDistance = 0.0F;
    }

    /** 免疫摔落伤害：避免环境击杀导致“恒星坠地”无法归属玩家。 */
    @Override
    public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
        return false;
    }

    @Override
    public void aiStep() {
        this.fallDistance = 0.0F;
        super.aiStep();
        // 死亡动画期间 aiStep 仍会被调用：此时绝不能再往血条里加人，否则血条留屏
        if (this.isDeadOrDying()) {
            if (!this.level().isClientSide()) {
                this.hideBossBar();
            }
            return;
        }
        if (this.level() instanceof ServerLevel guardLevel) {
            // 十日环绕半径 42 格：不把这些区块钉住，太阳会被扔进未加载区块直接消失
            this.keepArenaLoaded(guardLevel);
        }

        if (this.level().isClientSide()) {
            // 每 tick 一簇火花：随机速度，颜色只用 FLAME / SOUL_FIRE_FLAME
            for (int i = 0; i < 4; i++) {
                this.level().addParticle(ParticleTypes.FLAME,
                        this.getRandomX(1.6), this.getY() + 0.4 + this.random.nextDouble() * 1.6,
                        this.getRandomZ(1.6),
                        (this.random.nextDouble() - 0.5) * 0.06, 0.02 + this.random.nextDouble() * 0.04,
                        (this.random.nextDouble() - 0.5) * 0.06);
            }
            if (this.tickCount % 3 == 0) {
                this.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        this.getRandomX(1.2), this.getY() + 0.6, this.getRandomZ(1.2),
                        0.0, 0.03, 0.0);
            }
            return;
        }
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        this.rayCooldown = Math.max(0, this.rayCooldown - 1);
        this.meteorCooldown = Math.max(0, this.meteorCooldown - 1);
        this.weaverCooldown = Math.max(0, this.weaverCooldown - 1);

        this.updateBossBar(server);
        List<MiniSunEntity> suns = this.scanSuns(server);
        this.spawnMissingSuns(server, suns);
        this.updateSunPositions(suns);
        this.regenFromSuns(suns);

        // 目标选择阶段就排除创造/旁观玩家（不锁定、不俯冲、不放技能、不触发战斗）；
        // 注意：战斗目标排除创造玩家，但不影响创造玩家主动攻击 Boss 时的击杀归属。
        Player target = null;
        double bestDistSqr = 64.0D * 64.0D;
        for (Player candidate : server.players()) {
            if (!com.starreddebris.crimson.CrimsonCombatEvents.isTargetable(candidate)) {
                continue;
            }
            double distSqr = candidate.distanceToSqr(this);
            if (distSqr <= bestDistSqr) {
                bestDistSqr = distSqr;
                target = candidate;
            }
        }
        this.setTarget(target);
        if (target != null) {
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        }
        this.fly(server, target);
        this.castRay(server, target);
        this.summonWeavers(server);
        this.tryMeteorShower(server, target);
    }

    /** 环绕 / 俯冲：竞技场半径 28，最低不低于主岛顶面 +8。 */
    /**
     * 末影龙式飞行阶段：盘旋 → 停留（射击窗口）→ 俯冲冲撞（带击退）→ 拉起回祭坛上空。
     * 只在有可攻击目标（非创造/旁观）时才进入俯冲。
     */
    private void fly(ServerLevel server, Player target) {
        double orbitY = CrimsonDimension.MAIN_TOP_Y + CrimsonDimension.BOSS_ORBIT_HEIGHT;
        double x = 0.5D;
        double z = 0.5D;
        double y = orbitY;
        if (this.bossPhase != PHASE_DIVE) {
            this.bossPhaseTicks++;
        }
        if (this.bossPhase == PHASE_ORBIT) {
            double angle = Math.toRadians(this.tickCount * CrimsonDimension.SUN_SPIN_PER_TICK * 0.5);
            x = Math.cos(angle) * CrimsonDimension.BOSS_ORBIT_RADIUS;
            z = Math.sin(angle) * CrimsonDimension.BOSS_ORBIT_RADIUS;
            if (this.bossPhaseTicks >= CrimsonDimension.BOSS_ORBIT_TICKS) {
                this.bossPhase = PHASE_HOVER;
                this.bossPhaseTicks = 0;
            }
        } else if (this.bossPhase == PHASE_HOVER) {
            // 停在祭坛上方：高度压低一点，玩家有稳定射击窗口
            x = 0.5D;
            z = 0.5D;
            y = CrimsonDimension.MAIN_TOP_Y + CrimsonDimension.BOSS_HOVER_HEIGHT;
            if (this.bossPhaseTicks >= CrimsonDimension.BOSS_HOVER_TICKS) {
                this.bossPhase = target != null ? PHASE_DIVE : PHASE_ORBIT;
                this.bossPhaseTicks = 0;
            }
        } else if (this.bossPhase == PHASE_DIVE) {
            if (target == null || this.bossPhaseTicks >= CrimsonDimension.BOSS_DIVE_TICKS) {
                this.bossPhase = PHASE_RETURN;
                this.bossPhaseTicks = 0;
            } else {
                this.bossPhaseTicks++;
                x = target.getX();
                z = target.getZ();
                y = target.getY() + 1.5D;
                if (this.distanceToSqr(target) <= CrimsonDimension.BOSS_DIVE_HIT_RANGE
                        * CrimsonDimension.BOSS_DIVE_HIT_RANGE) {
                    // 冲撞：26.3 的 knockback(double strength, double x, double z, DamageSource, float amount)
                    target.knockback(CrimsonDimension.BOSS_KNOCKBACK,
                            this.getX() - target.getX(), this.getZ() - target.getZ(),
                            server.damageSources().mobAttack(this), 6.0F);
                    this.bossPhase = PHASE_RETURN;
                    this.bossPhaseTicks = 0;
                }
            }
        } else {
            // PHASE_RETURN：拉起回祭坛上空
            x = 0.5D;
            z = 0.5D;
            y = orbitY;
            if (this.bossPhaseTicks >= CrimsonDimension.BOSS_RETURN_TICKS) {
                this.bossPhase = PHASE_ORBIT;
                this.bossPhaseTicks = 0;
            }
        }
        // 不坠入虚空
        if (this.getY() < CrimsonDimension.MAIN_TOP_Y + CrimsonDimension.BOSS_MIN_Y_ABOVE_MAIN_TOP) {
            this.setPos(this.getX(), CrimsonDimension.MAIN_TOP_Y + CrimsonDimension.BOSS_MIN_Y_ABOVE_MAIN_TOP + 2.0, this.getZ());
        }
        // 超出竞技场半径 80 时拉回
        double fromCenter = Math.sqrt(this.getX() * this.getX() + this.getZ() * this.getZ());
        if (fromCenter > CrimsonDimension.ARENA_RADIUS) {
            this.setPos(this.getX() * CrimsonDimension.ARENA_RADIUS / fromCenter, this.getY(),
                    this.getZ() * CrimsonDimension.ARENA_RADIUS / fromCenter);
        }
        this.getMoveControl().setWantedPosition(x, y, z, 1.2);
    }

    /** 还应当存在的小太阳数量 = 10 - 已被玩家打爆的（意外消失的会补生，打爆的不重生）。 */
    public static int expectedAliveSuns(int destroyed) {
        return Math.max(0, CrimsonDimension.SUN_COUNT - destroyed);
    }

    /** 十日生成只看太阳鸟存活（与是否触发战斗、玩家是否创造无关）。 */
    public static boolean shouldSpawnSuns(boolean bossAlive, boolean anyCreative) {
        return bossAlive;
    }

    /** 立刻补齐应存活的太阳（进入维度 / Boss 刚生成时调用）。 */
    public void ensureBattleSuns(ServerLevel server) {
        this.spawnMissingSuns(server, this.scanSuns(server));
    }

    /** 只锁定可攻击玩家（非创造、非旁观）。 */
    @Override
    public boolean canAttack(net.minecraft.world.entity.LivingEntity target) {
        if (target instanceof Player player) {
            return com.starreddebris.crimson.CrimsonCombatEvents.isTargetable(player);
        }
        return super.canAttack(target);
    }
    // ------------------------------------------------------------------ 十日

    /** 场上所有太阳（按实体 id 排序，保证角度稳定）。 */
    private List<MiniSunEntity> scanSuns(ServerLevel server) {
        List<MiniSunEntity> suns = new java.util.ArrayList<>(server.getEntitiesOfClass(MiniSunEntity.class,
                new net.minecraft.world.phys.AABB(-200.0, 0.0, -200.0, 200.0, 256.0, 200.0)));
        suns.sort((a, b) -> Integer.compare(a.getId(), b.getId()));
        return suns;
    }

    /**
     * 十日重召：只有全部被射落、且冷却结束后才重召一轮。
     * 旧实现每 tick 补满到 10 颗，射落一颗立刻补回来，玩家看到的就是“太阳打不掉”。
     */
    private void spawnMissingSuns(ServerLevel server, List<MiniSunEntity> suns) {
        // 应存活 = 10 - 已被打爆数；数量不足时补的是“意外消失”的，不是被打爆的。
        // 与玩家是否创造模式无关（Boss 存活且战斗开始就生成）。
        if (!shouldSpawnSuns(this.isAlive(), false)) {
            return;
        }
        this.sunsInitialized = true;
        int missing = expectedAliveSuns(this.sunsDestroyed) - suns.size();
        if (missing <= 0) {
            return;
        }
        for (int i = 0; i < missing; i++) {
            MiniSunEntity sun = StarRedDebris.MINI_SUN.get().create(server, EntitySpawnReason.MOB_SUMMONED);
            if (sun == null) {
                return;
            }
            sun.setBoss(this);
            sun.setOrbit(0.0, CrimsonDimension.SUN_ORBIT_Y, 0.0);
            server.addFreshEntity(sun);
        }
    }

    /** 十日环绕：半径 42、高 160、每 tick 0.3°。 */
    private void updateSunPositions(List<MiniSunEntity> suns) {
        for (int i = 0; i < suns.size(); i++) {
            MiniSunEntity sun = suns.get(i);
            sun.setBoss(this);
            double angle = Math.toRadians(i * CrimsonDimension.SUN_ANGLE_STEP
                    + this.tickCount * CrimsonDimension.SUN_SPIN_PER_TICK);
            double x = Math.cos(angle) * CrimsonDimension.SUN_ORBIT_RADIUS_SHOOTABLE;
            double z = Math.sin(angle) * CrimsonDimension.SUN_ORBIT_RADIUS_SHOOTABLE;
            sun.setOrbit(x, CrimsonDimension.SUN_ORBIT_Y, z);
        }
    }

    /** 存活太阳 ≥2 → 每 20 tick 回 1 HP；≤1 停止。 */
    private void regenFromSuns(List<MiniSunEntity> suns) {
        if (suns.size() >= CrimsonDimension.SUN_REGEN_THRESHOLD
                && this.tickCount % CrimsonDimension.SUN_REGEN_INTERVAL == 0
                && this.getHealth() < this.getMaxHealth()) {
            this.heal(CrimsonDimension.SUN_REGEN_AMOUNT);
        }
    }

    /** 某颗太阳被射掉时回调（爆炸由太阳自己处理）。 */
    public void onSunDestroyed(MiniSunEntity sun) {
        this.sunsDestroyed++;
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.EXPLOSION,
                    sun.getX(), sun.getY(), sun.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    // ------------------------------------------------------------------ 技能

    /** 三昧真火射线：前摇 15 tick（PLAN §9.5）→ 64 格射线；命中方块留火，命中玩家造成 3 HP。 */
    private void castRay(ServerLevel server, Player target) {
        if (this.rayTelegraphTicks > 0) {
            this.rayTelegraphTicks--;
            // 前摇：头部红色尘埃
            Vec3 head = this.getEyePosition();
            server.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFF2020, 1.6F),
                    head.x, head.y + 0.8, head.z, 6, 0.45, 0.45, 0.45, 0.02);
            if (this.rayTelegraphTicks == 0 && target != null && target.isAlive()) {
                this.fireRay(server, target);
            }
            return;
        }
        if (this.rayCooldown > 0 || target == null || !target.isAlive()
                || this.distanceTo(target) > CrimsonDimension.SANMEI_RAY_RANGE) {
            return;
        }
        this.rayCooldown = CrimsonDimension.SANMEI_RAY_COOLDOWN_TICKS;
        this.rayTelegraphTicks = CrimsonDimension.SANMEI_RAY_TELEGRAPH_TICKS;
        server.playSound(null, this.blockPosition(), net.minecraft.sounds.SoundEvents.BLAZE_SHOOT,
                net.minecraft.sounds.SoundSource.HOSTILE, 0.8F, 1.4F);
    }

    /** 射线本体（前摇结束后执行）。 */
    private void fireRay(ServerLevel server, Player target) {
        Vec3 from = this.getEyePosition();
        Vec3 to = target.getEyePosition();
        Vec3 dir = to.subtract(from).normalize();
        Vec3 end = from.add(dir.scale(CrimsonDimension.SANMEI_RAY_RANGE));

        // 紫色尘埃粒子束：每 0.5 格一颗（PLAN §9.5）
        for (double d = 0.5; d < CrimsonDimension.SANMEI_RAY_RANGE; d += 0.5) {
            Vec3 point = from.add(dir.scale(d));
            server.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x8A2BE2, 1.2F),
                    point.x, point.y, point.z, 1, 0.0, 0.0, 0.0, 0.0);
        }

        HitResult hit = server.clip(new ClipContext(from, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit instanceof BlockHitResult blockHit) {
            BlockPos firePos = blockHit.getBlockPos().relative(blockHit.getDirection());
            if (com.starreddebris.crimson.block.SanmeiFireBlock.canPlaceAt(server, firePos)) {
                server.setBlock(firePos, StarRedDebris.SANMEI_FIRE.get().defaultBlockState(), 3);
            }
        } else if (this.hasLineOfSight(target)) {
            target.hurtServer(server, server.damageSources().indirectMagic(this, this),
                    CrimsonDimension.SANMEI_RAY_DAMAGE);
            BlockPos feet = target.blockPosition();
            if (com.starreddebris.crimson.block.SanmeiFireBlock.canPlaceAt(server, feet)) {
                server.setBlock(feet, StarRedDebris.SANMEI_FIRE.get().defaultBlockState(), 3);
            }
        }
        server.playSound(null, this.blockPosition(), net.minecraft.sounds.SoundEvents.BLAZE_SHOOT,
                net.minecraft.sounds.SoundSource.HOSTILE, 1.0F, 1.0F);
    }

    /** 召唤织火鸟：每 30 秒，场上 <3 时召唤 2 只。 */
    private void summonWeavers(ServerLevel server) {
        if (this.weaverCooldown > 0) {
            return;
        }
        int alive = server.getEntitiesOfClass(WeaverBirdEntity.class,
                new net.minecraft.world.phys.AABB(-200.0, 0.0, -200.0, 200.0, 256.0, 200.0)).size();
        if (alive >= CrimsonDimension.WEAVER_MAX_ALIVE) {
            return;
        }
        this.weaverCooldown = CrimsonDimension.WEAVER_SUMMON_COOLDOWN_TICKS;
        for (int i = 0; i < CrimsonDimension.WEAVER_SUMMON_COUNT; i++) {
            WeaverBirdEntity bird = StarRedDebris.WEAVER_BIRD.get().create(server, EntitySpawnReason.MOB_SUMMONED);
            if (bird == null) {
                return;
            }
            bird.snapTo(this.getX() + (this.random.nextDouble() - 0.5) * 8.0,
                    this.getY() - 2.0,
                    this.getZ() + (this.random.nextDouble() - 0.5) * 8.0, 0.0F, 0.0F);
            server.addFreshEntity(bird);
        }
        server.playSound(null, this.blockPosition(), net.minecraft.sounds.SoundEvents.ENDER_DRAGON_GROWL,
                net.minecraft.sounds.SoundSource.HOSTILE, 1.0F, 1.2F);
    }

    /** 天火降临：1/1800 概率 + 5 分钟冷却；3 波 × 6 颗，落在玩家附近 ±24 格。 */
    private void tryMeteorShower(ServerLevel server, Player target) {
        if (this.meteorCooldown > 0 || target == null
                || this.random.nextInt(CrimsonDimension.METEOR_CHANCE_DENOMINATOR) != 0) {
            return;
        }
        this.meteorCooldown = CrimsonDimension.METEOR_COOLDOWN_TICKS;
        final double tx = target.getX();
        final double tz = target.getZ();
        for (int wave = 0; wave < CrimsonDimension.METEOR_WAVES; wave++) {
            final int waveIndex = wave;
            com.starreddebris.monster.ServerTasks.schedule(
                    () -> dropMeteorWave(server, tx, tz, waveIndex),
                    1 + wave * CrimsonDimension.METEOR_WAVE_INTERVAL_TICKS);
        }
        server.playSound(null, this.blockPosition(), net.minecraft.sounds.SoundEvents.ENDER_DRAGON_GROWL,
                net.minecraft.sounds.SoundSource.HOSTILE, 1.0F, 0.6F);
    }

    private void dropMeteorWave(ServerLevel server, double centerX, double centerZ, int wave) {
        // PLAN §9.5：TPS < 15（平均 tick > 66.7ms）时跳过本波
        if (server.getServer().getAverageTickTimeNanos() > 66_666_666L) {
            return;
        }
        for (int i = 0; i < CrimsonDimension.METEOR_PER_WAVE; i++) {
            double x = centerX + (this.random.nextDouble() - 0.5) * 2.0 * CrimsonDimension.METEOR_SPREAD;
            double z = centerZ + (this.random.nextDouble() - 0.5) * 2.0 * CrimsonDimension.METEOR_SPREAD;
            // 不砸祭坛 / 返回门 6 格内
            if (Math.abs(x) < 6.0 && Math.abs(z) < 6.0) {
                x += 8.0;
                z += 8.0;
            }
            MeteorEntity meteor = StarRedDebris.METEOR.get().create(server, EntitySpawnReason.MOB_SUMMONED);
            if (meteor == null) {
                return;
            }
            meteor.snapTo(x, MeteorEntity.SPAWN_Y, z, 0.0F, 0.0F);
            server.addFreshEntity(meteor);
        }
        server.sendParticles(ParticleTypes.FLAME, centerX, CrimsonDimension.MAIN_TOP_Y + 20.0, centerZ,
                30, 8.0, 4.0, 8.0, 0.02);
    }

    // ------------------------------------------------------------------ 渲染状态数据

    /** 拍翼相位（渲染器写进 RenderState，模型只读状态）。 */
    public float flapPhase(float partialTick) {
        return (this.tickCount + partialTick) * 0.6F;
    }

    /** 翅膀展开程度：俯冲时收拢。 */
    public float wingSpread() {
        return this.bossPhase == PHASE_DIVE ? 0.25F : 1.0F;
    }

    /** 尾羽摆动相位。 */
    public float tailPhase(float partialTick) {
        return (this.tickCount + partialTick) * 0.35F;
    }

    // ------------------------------------------------------------------ 血条

    private void updateBossBar(ServerLevel server) {
        // 死亡后一律不再维护血条（这是血条留屏的第一道防线）
        if (this.isDeadOrDying() || !this.isAlive()) {
            this.hideBossBar();
            return;
        }
        CrimsonBossBar.update(server, this);
    }

    /** 彻底摘掉血条：共用同一条固定 UUID 的事件，清空对所有玩家生效。 */
    private void hideBossBar() {
        CrimsonBossBar.clear();
    }

    // ------------------------------------------------------------------ 死亡

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel server) {
            CrimsonWorldData data = CrimsonWorldData.get(server);
            boolean firstKill = !data.isBossDefeated();
            data.setBossDefeated(true);
            data.setBossEverSpawned(true);
            // 立刻落盘：setDirty() 后再同步写一次，崩服/强退也不会把击杀状态丢掉
            data.flush(server);

            // 鸟蛋：先记下这次要不要掉，等返回门开完再放到柱顶（active 版祭坛会清掉上方方块）
            boolean dropEgg = firstKill || this.random.nextFloat() < CrimsonDimension.EGG_DROP_CHANCE_REROLL;

            // 恒星之心：必掉 10 个由实体战利品表 starreddebris:entities/sun_bird 负责，
            // 这里不能再手动 pop，避免双倍掉落。

            // 经验：18020 点分 40 球
            int perOrb = CrimsonDimension.BOSS_EXPERIENCE_TOTAL / CrimsonDimension.BOSS_EXPERIENCE_ORB_COUNT;
            for (int i = 0; i < CrimsonDimension.BOSS_EXPERIENCE_ORB_COUNT; i++) {
                server.addFreshEntity(new ExperienceOrb(server, this.getX(), this.getY() + 0.5, this.getZ(), perOrb));
            }
            int remainder = CrimsonDimension.BOSS_EXPERIENCE_TOTAL
                    - perOrb * CrimsonDimension.BOSS_EXPERIENCE_ORB_COUNT;
            if (remainder > 0) {
                server.addFreshEntity(new ExperienceOrb(server, this.getX(), this.getY() + 0.5, this.getZ(), remainder));
            }

            // 十日静默消失（不爆炸）—— 环绕实体不清理干净会让血条/竞技场状态卡住
            this.clearSuns(server);

            // 血条：立即从服务器 Boss 列表摘除
            this.hideBossBar();

            // 返回门：打完才把原版末地祭坛切到 active（祭坛变传送门 + 中心基岩柱）
            CrimsonArenaStructure.openReturnPortal(server);

            // 鸟蛋落柱顶：顺序必须在开门之后
            if (dropEgg) {
                if (!CrimsonArenaStructure.placeEggOnAltar(server)) {
                    Block.popResource(server, this.blockPosition(),
                            new ItemStack(StarRedDebris.BURNING_EGG_ITEM.get()));
                }
            }

            // 天空换色：把“已击杀”同步给客户端
            CrimsonNetwork.broadcastState(server, true);

            server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY(), this.getZ(),
                    1, 0.0, 0.0, 0.0, 0.0);
            this.releaseArena(server);
            StarRedDebris.log("[crimson] 太阳鸟被击杀，首杀=" + firstKill);
        }
        super.die(source);
    }

    /** 把竞技场区块钉住（太阳鸟存活期间）。 */
    private void keepArenaLoaded(ServerLevel server) {
        if (this.arenaForced) {
            return;
        }
        for (int cx = -ARENA_CHUNK_RADIUS; cx <= ARENA_CHUNK_RADIUS; cx++) {
            for (int cz = -ARENA_CHUNK_RADIUS; cz <= ARENA_CHUNK_RADIUS; cz++) {
                server.setChunkForced(cx, cz, true);
            }
        }
        this.arenaForced = true;
    }

    /** 释放竞技场区块（死亡 / 移除时）。 */
    private void releaseArena(ServerLevel server) {
        if (!this.arenaForced) {
            return;
        }
        for (int cx = -ARENA_CHUNK_RADIUS; cx <= ARENA_CHUNK_RADIUS; cx++) {
            for (int cz = -ARENA_CHUNK_RADIUS; cz <= ARENA_CHUNK_RADIUS; cz++) {
                server.setChunkForced(cx, cz, false);
            }
        }
        this.arenaForced = false;
    }

    /** 同维度里是否还有更早生成的活体太阳鸟。 */
    private boolean hasOlderBoss(ServerLevel server) {
        for (SunBirdEntity other : server.getEntitiesOfClass(SunBirdEntity.class, WHOLE_DIMENSION)) {
            if (other != this && other.isAlive() && other.getId() < this.getId()) {
                return true;
            }
        }
        return false;
    }

    /** 同维度里是否还有其他活体太阳鸟（去重时不能清血条）。 */
    private boolean hasOtherAliveBoss(ServerLevel server) {
        for (SunBirdEntity other : server.getEntitiesOfClass(SunBirdEntity.class, WHOLE_DIMENSION)) {
            if (other != this && other.isAlive()) {
                return true;
            }
        }
        return false;
    }

    /** 清掉场上所有小太阳（关掉爆炸后直接 discard）。 */
    private void clearSuns(ServerLevel server) {
        for (MiniSunEntity sun : this.scanSuns(server)) {
            sun.setExplodeOnDeath(false);
            sun.discard();
        }
    }

    /**
     * 任何移除路径（死亡动画结束 KILLED / 卸载 DISCARDED / 换维度）都再清一次血条，
     * 保证客户端不会残留血条。
     */
    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide()) {
            boolean otherAlive = this.level() instanceof ServerLevel server && this.hasOtherAliveBoss(server);
            // 只有最后一只被移除时才清血条：重复实例自毁不能把活着的 boss 血条一起清掉
            if (!otherAlive) {
                this.hideBossBar();
            }
            if (this.level() instanceof ServerLevel server) {
                this.clearSuns(server);
                this.releaseArena(server);
            }
        }
        super.remove(reason);
    }

    // ------------------------------------------------------------------ 存档

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("RayCooldown", this.rayCooldown);
        output.putInt("MeteorCooldown", this.meteorCooldown);
        output.putInt("WeaverCooldown", this.weaverCooldown);
        output.putBoolean("SunsInitialized", this.sunsInitialized);
        output.putInt("SunsDestroyed", this.sunsDestroyed);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.rayCooldown = input.getIntOr("RayCooldown", 0);
        this.meteorCooldown = input.getIntOr("MeteorCooldown", 0);
        this.weaverCooldown = input.getIntOr("WeaverCooldown", 0);
        this.sunsInitialized = input.getBooleanOr("SunsInitialized", false);
        this.sunsDestroyed = input.getIntOr("SunsDestroyed", 0);
    }
}
