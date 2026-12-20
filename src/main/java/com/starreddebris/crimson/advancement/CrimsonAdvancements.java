package com.starreddebris.crimson.advancement;

import com.starreddebris.Forging;
import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.monster.SunBirdEntity;
import com.starreddebris.crimson.monster.WeaverBirdEntity;
import com.starreddebris.monster.IceSpikeEntity;
import com.starreddebris.monster.TalismanKeeper;
import com.starreddebris.ore.DarkChain;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 星红宇宙成就/进度系统的触发逻辑。
 *
 * <p>所有 Advancement JSON 都使用 {@code minecraft:impossible} 触发器，
 * 由本类判定条件后通过 {@link ServerPlayer#getAdvancements()}
 * {@code award(holder, "code")} 解锁。这样时间窗口/组合条件都集中在这里，</p>
 * <ul>
 *   <li>红移/蓝移：{@link #MOVE_WINDOW_TICKS} = 1200 tick（60 秒）窗口内净位移达到 ±200 格，超时重置。</li>
 *   <li>黑暗真的更强大：{@link #DAMAGE_COMPARE_WINDOW_TICKS} = 600 tick（30 秒）内
 *       先后的星红/黑暗血脉伤害做对比，超时清零。</li>
 *   <li>三人同行：{@link #TRIO_WINDOW_TICKS} = 600 tick（30 秒）内保持 10 格内同行 10 格，超时重置。</li>
 *   <li>夜穹之下：连续 {@link #NIGHT_SKY_TICKS} = 100 tick（5 秒）保持条件。</li>
 *   <li>灼烧吧：{@link #BURN_WINDOW_TICKS} = 600 tick（30 秒）内烧掉完整 5×5 竹板。</li>
 *   <li>前怕狼后怕虎：{@link #FANG_CONFIRM_TICKS} = 1 tick 连续被四象限尖牙包围。</li>
 * </ul>
 */
public final class CrimsonAdvancements {
    private CrimsonAdvancements() {
    }

    public static final String PREFIX = "crimson/";

    /** 全部成就 key（供断言测试检查数据包是否全部加载）。 */
    public static final List<String> ALL_KEYS = List.of(
            "bloodline", "root", "sleeper", "first_debris", "first_ingot", "star_bloodline", "star_upgrade",
            "dark_orb", "shadow_star", "black_heart", "shadow_of_darkness", "dark_bloodline",
            "dark_supremacy", "swallow_starlight", "dark_mighty", "dark_stronger",
            "portal_star_trail", "boss_fallen", "trio_travel", "mod_serious", "redshift",
            "blueshift", "night_skies", "resonance", "dark_over_light", "star_armor",
            "burn_5x5", "ice_thought", "surrounded_fangs");

    /** 红移/蓝移判定时间窗口：60 秒。 */
    public static final int MOVE_WINDOW_TICKS = 1200;
    /** 红移/蓝移需要的净位移（格）。 */
    public static final double MOVE_DISTANCE = 200.0D;
    /** 夜穹之下：连续仰望 5 秒。 */
    public static final int NIGHT_SKY_TICKS = 100;
    /** 黑暗更强大：两次伤害对比时间窗口 30 秒。 */
    public static final int DAMAGE_COMPARE_WINDOW_TICKS = 600;
    /** 三人同行：保持队形的时间窗口 30 秒。 */
    public static final int TRIO_WINDOW_TICKS = 600;
    /** 三人同行：实体两两最大距离（格）。 */
    public static final double TRIO_MAX_DISTANCE = 10.0D;
    /** 三人同行：需要同行移动的距离（格）。 */
    public static final double TRIO_TRAVEL_DISTANCE = 10.0D;
    /** 前怕狼后怕虎：尖牙最少数量。 */
    public static final int FANG_MIN_COUNT = 4;
    /** 前怕狼后怕虎：需要覆盖的象限数。 */
    public static final int FANG_MIN_QUADRANTS = 4;
    /** 前怕狼后怕虎：连续确认 tick（按用户要求调为 1 tick，降低难度）。 */
    public static final int FANG_CONFIRM_TICKS = 1;
    /** 夜穹之下：夜晚时间范围（主世界时钟 tick）。 */
    public static final long NIGHT_START_TICK = 13000L;
    public static final long NIGHT_END_TICK = 23000L;
    /** 秒杀标记有效期：10 tick 内未死亡即作废，避免旧标记误判。 */
    public static final int ONESHOT_TTL_TICKS = 10;
    /** 灼烧吧：5×5 竹板烧毁的时间窗口 30 秒。 */
    public static final int BURN_WINDOW_TICKS = 600;
    /** 灼烧吧：需要烧毁的竹板正方形边长。 */
    public static final int BAMBOO_SQUARE = 5;
    /** 怪物持血脉：普通 10% / 困难 20% / 简单与和平 0%。 */
    public static final double MOB_BLOODLINE_NORMAL = 0.10D;
    public static final double MOB_BLOODLINE_HARD = 0.20D;

    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();
    private static final WeakHashMap<LivingEntity, OneshotMark> ONESHOT = new WeakHashMap<>();
    private static final WeakHashMap<ServerLevel, Map<BlockPos, Long>> BURNED_BAMBOO = new WeakHashMap<>();
    /** 三昧真火方块 → 点火玩家（用于成就归属；无主火不记录）。 */
    private static final WeakHashMap<ServerLevel, Map<BlockPos, UUID>> FIRE_OWNERS = new WeakHashMap<>();
    /** 玩家丢出的血脉掉落物（全局追踪，不再限制在玩家 16 格内）。 */
    private static final Set<ItemEntity> DROPPED_BLOODLINES =
            Collections.newSetFromMap(new WeakHashMap<>());
    private static int scanTimer;

    private record OneshotMark(UUID player, long tick) {
    }

    private static final class State {
        boolean rootChecked;
        ResourceKey<Level> moveDimension;
        long moveStartTick = -1L;
        double moveStartX;
        int nightTicks;
        int fangTicks;
        boolean trioActive;
        LivingEntity trioA;
        LivingEntity trioB;
        long trioDeadline;
        double trioPlayerStartX;
        double trioPlayerStartZ;
        double trioAStartX;
        double trioAStartZ;
        double trioBStartX;
        double trioBStartZ;
        float starDamage;
        float darkDamage;
        long starDamageTick = -1L;
        long darkDamageTick = -1L;
        boolean sleepSafe;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(CrimsonAdvancements::onServerTick);
        NeoForge.EVENT_BUS.addListener(CrimsonAdvancements::onEntityJoinLevel);
        NeoForge.EVENT_BUS.addListener(CrimsonAdvancements::onLivingDamagePost);
        NeoForge.EVENT_BUS.addListener(CrimsonAdvancements::onLivingDamagePre);
        NeoForge.EVENT_BUS.addListener(CrimsonAdvancements::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(CrimsonAdvancements::onCanPlayerSleep);
        NeoForge.EVENT_BUS.addListener(CrimsonAdvancements::onWakeUp);
        NeoForge.EVENT_BUS.addListener(CrimsonAdvancements::onLogin);
        NeoForge.EVENT_BUS.addListener(CrimsonAdvancements::onLogout);
    }

    // ------------------------------------------------------------------ 发放

    public static boolean award(ServerPlayer player, String key) {
        if (player == null || player.isRemoved()) {
            return false;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        AdvancementHolder holder = level.getServer().getAdvancements()
                .get(Identifier.fromNamespaceAndPath(StarRedDebris.MODID, PREFIX + key));
        if (holder == null) {
            return false;
        }
        return player.getAdvancements().award(holder, "code");
    }

    private static State state(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), id -> new State());
    }

    // ------------------------------------------------------------------ 事件

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            STATES.remove(player.getUUID());
            award(player, "bloodline");
            award(player, "root");
            State st = state(player);
            st.rootChecked = true;
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            STATES.remove(player.getUUID());
        }
    }

    /** 开始睡觉时记录“这张床是否在封闭安全空间”，避免只依赖唤醒事件导致漏触发。 */
    public static void onCanPlayerSleep(CanPlayerSleepEvent event) {
        ServerPlayer player = event.getEntity();
        if (player == null || event.getProblem() != null) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (isEnclosedSafeSpace(level, event.getPos())) {
            State st = state(player);
            st.sleepSafe = true;
        }
    }

    public static void onWakeUp(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        State st = STATES.get(player.getUUID());
        if (st != null && st.sleepSafe) {
            award(player, "sleeper");
        }
        if (st != null) {
            st.sleepSafe = false;
        }
    }

    /** 怪物生成时按难度概率替换主手武器为随机宠锻血脉；同时登记掉落的血脉。 */
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        // 全局登记血脉掉落物（无论玩家在哪、是否读档），供怪物拾取逻辑消费
        if (event.getEntity() instanceof ItemEntity item && isBloodlineStack(item.getItem())) {
            DROPPED_BLOODLINES.add(item);
            return;
        }
        if (event.loadedFromDisk()) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }
        if (!(mob instanceof Monster) || isExcludedMob(mob)) {
            return;
        }
        ItemStack weapon = mob.getMainHandItem();
        if (weapon.isEmpty() || isBloodlineStack(weapon)) {
            return;
        }
        double chance = mobBloodlineChance(level.getDifficulty());
        if (chance <= 0.0D || mob.getRandom().nextDouble() >= chance) {
            return;
        }
        mob.setItemSlot(EquipmentSlot.MAINHAND,
                randomForgedBloodline(mob.getRandom(), level.registryAccess()));
    }

    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        LivingEntity damaged = event.getEntity();
        // 目标吃了这次伤害还活着（护盾/吸收/图腾/回血）：秒杀标记立即作废
        if (damaged != null && damaged.isAlive() && damaged.getHealth() > 0.0F) {
            ONESHOT.remove(damaged);
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack weapon = player.getMainHandItem();
        boolean star = weapon.is(StarRedDebris.STAR_RED_BLOODLINE.get());
        boolean dark = weapon.is(DarkChain.DARK_BLOODLINE.get());
        if (!star && !dark) {
            return;
        }
        State st = state(player);
        long now = event.getEntity().level().getGameTime();
        float damage = event.getHealthDamage();
        // 按最近一次命中比较（不再取窗口内最大值，避免旧高伤害卡住后续解锁）
        if (star) {
            st.starDamage = damage;
            st.starDamageTick = now;
        } else {
            st.darkDamage = damage;
            st.darkDamageTick = now;
        }
        if (st.starDamageTick >= 0L && st.darkDamageTick >= 0L
                && now - st.starDamageTick <= DAMAGE_COMPARE_WINDOW_TICKS
                && now - st.darkDamageTick <= DAMAGE_COMPARE_WINDOW_TICKS) {
            if (damageComparison(st.starDamage, st.darkDamage)) {
                award(player, "dark_stronger");
            }
        }
    }

    /** 秒杀预判：本次伤害足以清空目标生命时打标记，死亡事件里确认。 */
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!player.getMainHandItem().is(DarkChain.DARK_BLOODLINE.get())) {
            return;
        }
        LivingEntity target = event.getEntity();
        if (target != null && event.getNewDamage() >= target.getHealth()) {
            ONESHOT.put(target, new OneshotMark(player.getUUID(), target.level().getGameTime()));
        }
    }

    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead == null) {
            return;
        }
        OneshotMark mark = ONESHOT.remove(dead);
        long now = dead.level().getGameTime();
        if (mark != null && now - mark.tick() <= ONESHOT_TTL_TICKS
                && event.getSource().getEntity() instanceof ServerPlayer player
                && mark.player().equals(player.getUUID())
                && player.getMainHandItem().is(DarkChain.DARK_BLOODLINE.get())) {
            award(player, "dark_supremacy");
        }
        if (dead instanceof SunBirdEntity) {
            ServerPlayer killer = resolvePlayerKiller(event, dead);
            if (killer != null) {
                award(killer, "boss_fallen");
                if (killer.getMainHandItem().is(DarkChain.DARK_BLOODLINE.get())) {
                    award(killer, "dark_over_light");
                }
            }
        }
    }

    /**
     * 解析太阳鸟的击杀玩家：兼容近战、弓箭/投掷物、玩家驯服的生物，以及
     * 创造模式/和平模式测试下玩家实际参与击杀（lastHurtByPlayer）的归属。
     */
    /** 断言测试入口：只解析击杀玩家，不改变成就状态。 */
    public static ServerPlayer resolveKillerForTest(LivingDeathEvent event, LivingEntity dead) {
        return resolvePlayerKiller(event, dead);
    }

    private static ServerPlayer resolvePlayerKiller(LivingDeathEvent event, LivingEntity dead) {
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            return player;
        }
        if (event.getSource().getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile projectile
                && projectile.getOwner() instanceof ServerPlayer player) {
            return player;
        }
        LivingEntity credit = dead.getKillCredit();
        if (credit instanceof ServerPlayer player) {
            return player;
        }
        if (credit instanceof net.minecraft.world.entity.TamableAnimal tame
                && tame.getOwner() instanceof ServerPlayer player) {
            return player;
        }
        if (dead.getLastHurtByPlayer() instanceof ServerPlayer player) {
            return player;
        }
        return null;
    }

    /** 铸造台结算回调：判定星红/黑暗血脉的锻造类成就。 */
    public static void onForgingFinished(ServerLevel level, BlockPos pos, ItemStack forged, List<ItemStack> materials) {
        if (materials == null || materials.isEmpty()) {
            return;
        }
        List<ServerPlayer> nearby = level.getEntitiesOfClass(ServerPlayer.class,
                new AABB(pos).inflate(8.0D));
        if (nearby.isEmpty()) {
            return;
        }
        // 选离铸造台最近的玩家，避免多人同台时发给列表里第一个旁观者
        ServerPlayer player = null;
        double bestSq = Double.MAX_VALUE;
        for (ServerPlayer candidate : nearby) {
            double d = candidate.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
            if (d < bestSq) {
                bestSq = d;
                player = candidate;
            }
        }
        if (player == null) {
            return;
        }
        if (forged.is(StarRedDebris.STAR_RED_BLOODLINE.get())) {
            award(player, "star_upgrade");
            return;
        }
        if (!forged.is(DarkChain.DARK_BLOODLINE.get())) {
            return;
        }
        boolean hasStarIngot = materials.stream()
                .anyMatch(m -> m.is(StarRedDebris.STAR_RED_INGOT.get()));
        if (hasStarIngot) {
            award(player, "swallow_starlight");
        }
        // 按装备上累计的全部材料判定（支持分批锻造）
        if (darkMightyQualifies(Forging.materialIds(forged))) {
            award(player, "dark_mighty");
        }
    }

    // ------------------------------------------------------------------ 服务端每 tick

    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        for (ServerPlayer player : players) {
            tickPlayer(player);
        }
        if (++scanTimer >= 10) {
            scanTimer = 0;
            for (ServerPlayer player : players) {
                tickInventory(player);
            }
            tickMobPickup(server);
        }
    }

    private static void tickPlayer(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level) || player.isRemoved()) {
            return;
        }
        State st = state(player);
        long now = level.getGameTime();
        if (!st.rootChecked) {
            award(player, "bloodline");
            award(player, "root");
            st.rootChecked = true;
        }
        tickMovement(player, level, st, now);
        tickNightSky(player, level, st);
        tickTrio(player, level, st, now);
        tickFangs(player, level, st);

        if (player.isSleeping()) {
            Optional<BlockPos> sleepPos = player.getSleepingPos();
            if (sleepPos.isPresent() && isEnclosedSafeSpace(level, sleepPos.get())) {
                st.sleepSafe = true;
            }
            if (st.sleepSafe) {
                // 睡着期间直接发；不依赖唤醒事件（单人跳过夜晚时可能没有可用的唤醒 tick）
                award(player, "sleeper");
            }
        }
    }

    /** 红移/蓝移：60 秒窗口内的净 X 位移，超时或切换维度时重置。 */
    private static void tickMovement(ServerPlayer player, ServerLevel level, State st, long now) {
        ResourceKey<Level> dimension = level.dimension();
        if (st.moveDimension == null || !st.moveDimension.equals(dimension)
                || st.moveStartTick < 0L || now - st.moveStartTick > MOVE_WINDOW_TICKS) {
            st.moveDimension = dimension;
            st.moveStartTick = now;
            st.moveStartX = player.getX();
            return;
        }
        double dx = player.getX() - st.moveStartX;
        if (dx >= MOVE_DISTANCE) {
            award(player, "redshift");
            st.moveStartTick = now;
            st.moveStartX = player.getX();
        } else if (dx <= -MOVE_DISTANCE) {
            award(player, "blueshift");
            st.moveStartTick = now;
            st.moveStartX = player.getX();
        }
    }

    /** 夜穹之下：仅主世界、站在建筑高度上限、手持任意血脉、露天、夜晚、抬头连续 5 秒。 */
    private static void tickNightSky(ServerPlayer player, ServerLevel level, State st) {
        boolean overworld = Level.OVERWORLD.equals(level.dimension());
        boolean atTop = overworld && player.blockPosition().getY() >= level.getMaxY() - 1;
        boolean holding = isHoldingBloodline(player);
        boolean lookingUp = player.getXRot() <= -60.0F;
        boolean night = isNightTime(level.getOverworldClockTime());
        boolean openSky = level.canSeeSky(player.blockPosition());
        if (nightSkyQualifies(overworld, atTop, holding, lookingUp, night, openSky)) {
            st.nightTicks++;
            if (st.nightTicks >= NIGHT_SKY_TICKS) {
                award(player, "night_skies");
                st.nightTicks = 0;
            }
        } else {
            st.nightTicks = 0;
        }
    }

    /** 三人同行：玩家与另外两个手持血脉的实体两两 ≤10 格，30 秒内三者都离开各自初始位置至少 10 格。 */
    private static void tickTrio(ServerPlayer player, ServerLevel level, State st, long now) {
        boolean holding = isHoldingBloodline(player);
        LivingEntity pickA = null;
        LivingEntity pickB = null;
        if (holding) {
            List<LivingEntity> others = level.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(TRIO_MAX_DISTANCE),
                    e -> e != player && e.isAlive() && isHoldingBloodline(e));
            outer:
            for (int i = 0; i < others.size(); i++) {
                LivingEntity a = others.get(i);
                if (a.distanceToSqr(player) > TRIO_MAX_DISTANCE * TRIO_MAX_DISTANCE) {
                    continue;
                }
                for (int j = i + 1; j < others.size(); j++) {
                    LivingEntity b = others.get(j);
                    if (b.distanceToSqr(player) <= TRIO_MAX_DISTANCE * TRIO_MAX_DISTANCE
                            && a.distanceToSqr(b) <= TRIO_MAX_DISTANCE * TRIO_MAX_DISTANCE) {
                        pickA = a;
                        pickB = b;
                        break outer;
                    }
                }
            }
        }
        if (pickA == null || pickB == null) {
            st.trioActive = false;
            st.trioA = null;
            st.trioB = null;
            return;
        }
        if (!st.trioActive || st.trioA != pickA || st.trioB != pickB || now > st.trioDeadline) {
            st.trioActive = true;
            st.trioA = pickA;
            st.trioB = pickB;
            st.trioDeadline = now + TRIO_WINDOW_TICKS;
            st.trioPlayerStartX = player.getX();
            st.trioPlayerStartZ = player.getZ();
            st.trioAStartX = pickA.getX();
            st.trioAStartZ = pickA.getZ();
            st.trioBStartX = pickB.getX();
            st.trioBStartZ = pickB.getZ();
            return;
        }
        double playerMoved = horizontalDistance(player.getX(), player.getZ(), st.trioPlayerStartX, st.trioPlayerStartZ);
        double aMoved = horizontalDistance(pickA.getX(), pickA.getZ(), st.trioAStartX, st.trioAStartZ);
        double bMoved = horizontalDistance(pickB.getX(), pickB.getZ(), st.trioBStartX, st.trioBStartZ);
        if (trioAllMoved(playerMoved, aMoved, bMoved)) {
            award(player, "trio_travel");
            award(player, "mod_serious");
            st.trioActive = false;
            st.trioA = null;
            st.trioB = null;
        }
    }

    /** 前怕狼后怕虎：四象限都有尖牙且数量 ≥4，连续 1 tick 确认（按用户要求降低难度）。 */
    private static void tickFangs(ServerPlayer player, ServerLevel level, State st) {
        List<IceSpikeEntity> spikes = level.getEntitiesOfClass(IceSpikeEntity.class,
                player.getBoundingBox().inflate(5.0D));
        int count = 0;
        boolean[] quadrants = new boolean[4];
        for (IceSpikeEntity spike : spikes) {
            double dx = spike.getX() - player.getX();
            double dz = spike.getZ() - player.getZ();
            if (dx * dx + dz * dz > 25.0D) {
                continue;
            }
            count++;
            int quadrant = (dx >= 0.0D ? 1 : 0) + (dz >= 0.0D ? 2 : 0);
            quadrants[quadrant] = true;
        }
        int covered = 0;
        for (boolean q : quadrants) {
            if (q) {
                covered++;
            }
        }
        if (fangSurrounded(count, covered)) {
            st.fangTicks++;
            if (st.fangTicks >= FANG_CONFIRM_TICKS) {
                award(player, "surrounded_fangs");
                st.fangTicks = 0;
            }
        } else {
            st.fangTicks = 0;
        }
    }

    // ------------------------------------------------------------------ 背包/穿戴/共鸣

    private static void tickInventory(ServerPlayer player) {
        boolean debris = false;
        boolean ingot = false;
        boolean starBlood = false;
        boolean darkBlood = false;
        boolean blackHeart = false;
        boolean shadowStar = false;
        boolean shadow = false;
        boolean darkOrb = false;
        boolean ice = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.is(StarRedDebris.STAR_RED_DEBRIS_ITEM.get())) debris = true;
            if (stack.is(StarRedDebris.STAR_RED_INGOT.get())) ingot = true;
            if (stack.is(StarRedDebris.STAR_RED_BLOODLINE.get())) starBlood = true;
            if (stack.is(DarkChain.DARK_BLOODLINE.get())) darkBlood = true;
            if (stack.is(DarkChain.BLACK_HEART.get())) blackHeart = true;
            if (stack.is(DarkChain.SHADOW_STAR.get())) shadowStar = true;
            if (stack.is(DarkChain.SHADOW_OF_DARKNESS.get())) shadow = true;
            if (stack.is(DarkChain.DARK_ORB.get())) darkOrb = true;
            if (stack.is(StarRedDebris.ICE_CRYSTAL.get())) ice = true;
        }
        if (debris) award(player, "first_debris");
        if (ingot) award(player, "first_ingot");
        if (starBlood) award(player, "star_bloodline");
        if (blackHeart) award(player, "black_heart");
        if (shadowStar) award(player, "shadow_star");
        if (shadow) award(player, "shadow_of_darkness");
        if (darkBlood) award(player, "dark_bloodline");
        if (darkOrb) award(player, "dark_orb");
        if (ice) award(player, "ice_thought");
        if (starBlood && darkBlood) award(player, "resonance");
        if (player.getItemBySlot(EquipmentSlot.HEAD).is(StarRedDebris.STAR_RED_HELMET.get())
                && player.getItemBySlot(EquipmentSlot.CHEST).is(StarRedDebris.STAR_RED_CHESTPLATE.get())
                && player.getItemBySlot(EquipmentSlot.LEGS).is(StarRedDebris.STAR_RED_LEGGINGS.get())
                && player.getItemBySlot(EquipmentSlot.FEET).is(StarRedDebris.STAR_RED_BOOTS.get())) {
            award(player, "star_armor");
        }
    }

    // ------------------------------------------------------------------ 怪物持血脉

    /** 全局追踪的血脉掉落物，被附近空手怪物捡起并装备到主手（不再依赖玩家附近 16 格）。 */
    private static void tickMobPickup(MinecraftServer server) {
        List<ItemEntity> snapshot = new ArrayList<>(DROPPED_BLOODLINES);
        for (ItemEntity item : snapshot) {
            if (item == null || !item.isAlive() || item.isRemoved() || !isBloodlineStack(item.getItem())) {
                DROPPED_BLOODLINES.remove(item);
                continue;
            }
            if (!(item.level() instanceof ServerLevel level)) {
                continue;
            }
            List<Mob> mobs = level.getEntitiesOfClass(Mob.class, item.getBoundingBox().inflate(4.0D),
                    m -> m.isAlive() && m instanceof Monster && !isExcludedMob(m)
                            && m.getMainHandItem().isEmpty());
            for (Mob mob : mobs) {
                ItemStack stack = item.getItem();
                ItemStack one = stack.copy();
                one.setCount(1);
                mob.setItemSlot(EquipmentSlot.MAINHAND, one);
                mob.setCanPickUpLoot(true);
                stack.shrink(1);
                if (stack.isEmpty()) {
                    item.discard();
                    DROPPED_BLOODLINES.remove(item);
                } else {
                    item.setItem(stack);
                }
                break;
            }
        }
    }

    public static double mobBloodlineChance(Difficulty difficulty) {
        if (difficulty == Difficulty.HARD) {
            return MOB_BLOODLINE_HARD;
        }
        if (difficulty == Difficulty.NORMAL) {
            return MOB_BLOODLINE_NORMAL;
        }
        return 0.0D;
    }

    private static boolean isExcludedMob(Mob mob) {
        return mob instanceof SunBirdEntity || mob instanceof WeaverBirdEntity || mob instanceof TalismanKeeper;
    }

    public static boolean isBloodlineStack(ItemStack stack) {
        return stack.is(StarRedDebris.STAR_RED_BLOODLINE.get()) || stack.is(DarkChain.DARK_BLOODLINE.get());
    }

    private static boolean isHoldingBloodline(LivingEntity entity) {
        return isBloodlineStack(entity.getMainHandItem()) || isBloodlineStack(entity.getOffhandItem());
    }

    /** 随机类型 + 随机 0~4 种材料锻造的血脉，供怪物主手使用。 */
    public static ItemStack randomForgedBloodline(RandomSource random, net.minecraft.core.RegistryAccess registries) {
        Item item = random.nextBoolean() ? StarRedDebris.STAR_RED_BLOODLINE.get() : DarkChain.DARK_BLOODLINE.get();
        ItemStack stack = new ItemStack(item);
        List<String> all = new ArrayList<>(Forging.materialIdsAll());
        Collections.shuffle(all, new java.util.Random(random.nextLong()));
        int count = random.nextInt(Forging.BASE_SLOTS + 1);
        List<ItemStack> materials = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (String id : all) {
            if (materials.size() >= count) {
                break;
            }
            if (!used.add(id)) {
                continue;
            }
            Item material = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
            if (material != null && material != net.minecraft.world.item.Items.AIR) {
                materials.add(new ItemStack(material));
            }
        }
        if (!materials.isEmpty()) {
            Forging.apply(stack, materials, registries);
        }
        return stack;
    }

    // ------------------------------------------------------------------ 三昧真火

    /** 记录三昧真火方块的来源玩家，供“灼烧吧”成就归属使用。 */
    public static void setFireOwner(ServerLevel level, BlockPos pos, UUID owner) {
        if (level == null || pos == null || owner == null) {
            return;
        }
        FIRE_OWNERS.computeIfAbsent(level, k -> new WeakHashMap<>()).put(pos.immutable(), owner);
    }

    public static UUID fireOwner(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return null;
        }
        Map<BlockPos, UUID> owners = FIRE_OWNERS.get(level);
        return owners == null ? null : owners.get(pos);
    }

    /** 三昧真火随机 tick 烧毁竹板时记录；30 秒内凑满 5×5 即解锁（只给点火者/最近一名玩家）。 */
    public static void recordBambooBurned(ServerLevel level, BlockPos pos, UUID owner) {
        long now = level.getGameTime();
        Map<BlockPos, Long> burned = BURNED_BAMBOO.computeIfAbsent(level, k -> new WeakHashMap<>());
        burned.put(pos.immutable(), now);
        burned.entrySet().removeIf(e -> now - e.getValue() > BURN_WINDOW_TICKS);
        for (Map.Entry<BlockPos, Long> entry : new ArrayList<>(burned.entrySet())) {
            if (now - entry.getValue() > BURN_WINDOW_TICKS) {
                continue;
            }
            BlockPos corner = entry.getKey();
            if (!fullBambooSquare(burned, corner, now)) {
                continue;
            }
            double cx = corner.getX() + 2.0D;
            double cy = corner.getY();
            double cz = corner.getZ() + 2.0D;
            ServerPlayer receiver = null;
            if (owner != null) {
                receiver = level.getServer().getPlayerList().getPlayer(owner);
            }
            if (receiver == null && owner == null) {
                // 无主火（Boss 火焰等）：只发给最近的一名玩家，避免多人同时解锁
                double bestSq = 64.0D * 64.0D;
                for (ServerPlayer player : level.players()) {
                    double d = player.distanceToSqr(cx, cy, cz);
                    if (d <= bestSq) {
                        bestSq = d;
                        receiver = player;
                    }
                }
            }
            if (receiver != null) {
                award(receiver, "burn_5x5");
            }
            burned.clear();
            return;
        }
    }

    private static boolean fullBambooSquare(Map<BlockPos, Long> burned, BlockPos corner, long now) {
        for (int dx = 0; dx < BAMBOO_SQUARE; dx++) {
            for (int dz = 0; dz < BAMBOO_SQUARE; dz++) {
                Long at = burned.get(corner.offset(dx, 0, dz));
                if (at == null || now - at > BURN_WINDOW_TICKS) {
                    return false;
                }
            }
        }
        return true;
    }

    public static boolean burnWindowActive(long burnedAt, long now) {
        return now - burnedAt <= BURN_WINDOW_TICKS;
    }

    // ------------------------------------------------------------------ 纯函数（断言测试用）

    public static boolean damageComparison(float starDamage, float darkDamage) {
        return darkDamage > starDamage;
    }

    public static boolean fangSurrounded(int count, int quadrants) {
        return count >= FANG_MIN_COUNT && quadrants >= FANG_MIN_QUADRANTS;
    }

    public static boolean trioWithinRange(double d12, double d13, double d23) {
        return d12 <= TRIO_MAX_DISTANCE && d13 <= TRIO_MAX_DISTANCE && d23 <= TRIO_MAX_DISTANCE;
    }

    /** 三者都必须离开各自初始位置至少 {@link #TRIO_TRAVEL_DISTANCE} 格。 */
    public static boolean trioAllMoved(double playerMoved, double aMoved, double bMoved) {
        return playerMoved >= TRIO_TRAVEL_DISTANCE
                && aMoved >= TRIO_TRAVEL_DISTANCE
                && bMoved >= TRIO_TRAVEL_DISTANCE;
    }

    private static double horizontalDistance(double x1, double z1, double x2, double z2) {
        double dx = x1 - x2;
        double dz = z1 - z2;
        return Math.sqrt(dx * dx + dz * dz);
    }

    public static boolean nightSkyQualifies(boolean overworld, boolean atTop, boolean holding,
                                            boolean lookingUp, boolean night, boolean openSky) {
        return overworld && atTop && holding && lookingUp && night && openSky;
    }

    /** 主世界夜晚：时钟 tick 落在 13000~23000。 */
    public static boolean isNightTime(long clockTime) {
        long t = Math.floorMod(clockTime, 24000L);
        return t >= NIGHT_START_TICK && t < NIGHT_END_TICK;
    }

    /** “黑暗很强大？”：装备累计材料里至少 2 个不是星红锭。 */
    public static boolean darkMightyQualifies(List<String> materialIds) {
        int count = 0;
        for (String id : materialIds) {
            if (!"starreddebris:star_red_ingot".equals(id)) {
                count++;
            }
        }
        return count >= 2;
    }

    public static boolean redshiftReached(double dx) {
        return dx >= MOVE_DISTANCE;
    }

    public static boolean blueshiftReached(double dx) {
        return dx <= -MOVE_DISTANCE;
    }

    /** 睡觉的“封闭安全空间”：头顶 16 格内有顶棚，四个水平方向 4 格内都有床高/头部高度的遮挡。 */
    public static boolean isEnclosedSafeSpace(LevelReader level, BlockPos pos) {
        boolean roof = false;
        for (int y = pos.getY() + 2; y <= pos.getY() + 16 && y < level.getMaxY(); y++) {
            if (!level.getBlockState(new BlockPos(pos.getX(), y, pos.getZ())).isAir()) {
                roof = true;
                break;
            }
        }
        if (!roof) {
            return false;
        }
        for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            boolean blocked = false;
            for (int i = 1; i <= 4; i++) {
                BlockPos check = pos.relative(dir, i);
                if (!level.getBlockState(check).isAir() || !level.getBlockState(check.above()).isAir()) {
                    blocked = true;
                    break;
                }
            }
            if (!blocked) {
                return false;
            }
        }
        return true;
    }
}

