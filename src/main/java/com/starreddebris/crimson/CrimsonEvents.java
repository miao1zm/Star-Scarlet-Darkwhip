package com.starreddebris.crimson;

import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.CrimsonWorldData.EntryPortal;
import com.starreddebris.crimson.monster.MiniSunEntity;
import com.starreddebris.crimson.monster.SunBirdEntity;
import com.starreddebris.crimson.worldgen.CrimsonArenaStructure;
import com.starreddebris.crimson.worldgen.CrimsonChunkGenerator;
import com.starreddebris.crimson.worldgen.CrimsonIslandBuilder;
import com.starreddebris.monster.ServerTasks;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 暗红维度的服务端事件集合（PLAN §6.1 §9.8）。
 *
 * <p>逐玩家 tick 由 {@code ServerTickEvent.Post} 驱动。负责：高温、禁水、
 * 星红石传送门点燃/往返、进入维度时铺中心岛 + 基岩祭坛环、太阳鸟常驻、
 * 首杀后开返回门、剧情文本、登录同步。</p>
 *
 * <p><b>本次改动（用户确认的玩法）</b>：</p>
 * <ul>
 *   <li>祭坛 = 末地主岛同款<b>基岩围一圈</b>（{@link CrimsonArenaStructure}），
 *       不再是可右键的祭坛方块；</li>
 *   <li>进入维度即召唤太阳鸟悬停在环上空，无需恒星之心；</li>
 *   <li>返回门<b>只有击杀太阳鸟之后</b>才出现在基岩环里；</li>
 *   <li>进维度的重活只在“刚切进这个维度”那一 tick 做一次，其余每 20 tick 只做
 *       O(1) 的方块探测 —— 修掉原来每 tick 重建竞技场的死循环。</li>
 * </ul>
 */
public final class CrimsonEvents {
    private CrimsonEvents() {
    }

    /** 玩家的上一维度（用于判定“从暗红维度回到主世界”）。 */
    private static final Map<UUID, ResourceKey<Level>> LAST_DIMENSION = new HashMap<>();
    /** 传送冷却（游戏刻，剩余值；缺失或 0 = 可用）。 */
    private static final Map<UUID, Integer> PORTAL_COOLDOWN = new HashMap<>();
    /** 冷却长度：60 tick（3 秒），传送后这段时间内绝不再触发。 */
    private static final int PORTAL_COOLDOWN_TICKS = 60;
    /** 进维度前等待的剩余 tick（主世界侧 60 tick；返回主世界不等待）。 */
    private static final Map<UUID, Integer> ENTRY_WAIT = new HashMap<>();
    private static final net.minecraft.core.particles.DustParticleOptions PORTAL_RED_DUST =
            new net.minecraft.core.particles.DustParticleOptions(0xD0102A, 1.3F);

    /** Boss 竞技场的大致范围（太阳计数用）。 */
    private static final AABB ARENA_BOX = new AABB(-160.0, 0.0, -160.0, 160.0, 256.0, 160.0);

    /** 整维度范围：太阳鸟查重与查找都用它，避免“跑出竞技场就查不到”。 */
    private static final AABB WHOLE_DIMENSION = new AABB(-3.0E7, -1.0E3, -3.0E7, 3.0E7, 1.0E3, 3.0E7);

    /** 注册所有服务端监听。 */
    public static void register() {
        NeoForge.EVENT_BUS.addListener(CrimsonEvents::onServerTick);
        NeoForge.EVENT_BUS.addListener(CrimsonEvents::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(CrimsonEvents::onLogin);
        // 创造模式免伤：26.3 是 LivingIncomingDamageEvent（LivingAttackEvent 已不存在）
        NeoForge.EVENT_BUS.addListener(CrimsonCombatEvents::onIncomingDamage);
        // 维度内死亡重生后送回主世界
        NeoForge.EVENT_BUS.addListener(CrimsonEvents::onRespawn);
    }

    // ------------------------------------------------------------------ 服务端 tick

    /** 服务端全局 tick：逐玩家处理高温 / 传送门 / 剧情 / 进入维度。 */
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        for (ServerPlayer player : players) {
            tickPlayer(server, player);
        }
        // 每 20 tick 全局兜底：维度里没有 boss 就不允许血条挂着
        if (++BAR_SWEEP_TICK >= 20) {
            BAR_SWEEP_TICK = 0;
            ServerLevel crimson = server.getLevel(CrimsonDimension.CRIMSON);
            if (crimson != null && findBoss(crimson) == null && CrimsonBossBar.isVisible()) {
                CrimsonBossBar.clear();
            }
        }
    }

    /** 血条兜底扫描计数器。 */
    private static int BAR_SWEEP_TICK;

    private static void tickPlayer(MinecraftServer server, ServerPlayer player) {
        if (player == null || player.isRemoved()) {
            return;
        }
        Level rawLevel = player.level();
        if (!(rawLevel instanceof ServerLevel level)) {
            return;
        }
        UUID uuid = player.getUUID();
        // 传送冷却按游戏刻递减
        Integer cooldown = PORTAL_COOLDOWN.get(uuid);
        if (cooldown != null && cooldown > 0) {
            PORTAL_COOLDOWN.put(uuid, cooldown - 1);
        }
        ResourceKey<Level> dimension = level.dimension();
        boolean inCrimson = CrimsonDimension.isCrimson(level);

        // 维度切换：记录“从暗红维度回主世界”，用于首杀剧情
        ResourceKey<Level> previous = LAST_DIMENSION.put(uuid, dimension);
        boolean justEntered = !dimension.equals(previous);
        if (inCrimson) {
            if (justEntered) {
                // 重活只在刚进来的那一 tick 做一次
                onPlayerEnterCrimson(player);
            } else if (player.tickCount % 20 == 0) {
                // 轻量维护：O(1) 方块探测 + Boss 在场检查
                maintainArena(level);
            }
            onPlayerTick(player);
        } else if (CrimsonDimension.CRIMSON.equals(previous)
                && Level.OVERWORLD.equals(dimension)) {
            // 只有从星红维度回到主世界才触发剧情，去下界/末地不算
            onChangedDimension(player);
        }
        checkPortal(server, player, level);

        // 兜底：已经击杀过、但玩家是重进存档（没有维度切换事件）时也补一次剧情
        CrimsonWorldData data = CrimsonWorldData.get(server.overworld());
        if (!inCrimson && data.isBossDefeated() && !data.isPoemShown()) {
            data.setPoemShown(true);
            sendPoem(player);
        }
    }

    /** 每 tick：维度内 1/900 概率 1 点高温伤害；创造/旁观免疫；首杀后停止。 */
    public static void onPlayerTick(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level) || !CrimsonDimension.isCrimson(level)) {
            return;
        }
        CrimsonWorldData data = CrimsonWorldData.get(level);
        if (data.isBossDefeated()) {
            return;
        }
        if (player.isCreative() || player.isSpectator()) {
            return;
        }
        if (player.getRandom().nextInt(CrimsonDimension.HEAT_DAMAGE_CHANCE_DENOMINATOR) == 0) {
            player.hurtServer(level, level.damageSources().magic(), CrimsonDimension.HEAT_DAMAGE);
        }
    }

    /**
     * 玩家进入暗红维度：保证中心岛 / 基岩祭坛环 / （已击杀则）返回门存在，
     * 太阳鸟不在场就召唤它悬停在环上空。
     */
    public static void onPlayerEnterCrimson(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        ensureArena(level);

        CrimsonWorldData data = CrimsonWorldData.get(level);
        // 存档里的返回门是持久标记：服务器重启后据此恢复“已击杀”
        if (!data.isBossDefeated() && CrimsonArenaStructure.isReturnPortalOpen(level)) {
            data.setBossDefeated(true);
            data.setBossEverSpawned(true);
            StarRedDebris.log("[crimson] 从世界方块恢复状态：太阳鸟已被击杀过");
        }
        // 客户端同步（决定天空深红 / 深蓝 + 雾色）
        CrimsonNetwork.sendState(player, data.isBossDefeated());

        if (data.isBossDefeated()) {
            // 已经打过：血条一律不挂，天空由 sendState 直接变蓝
            CrimsonBossBar.clear();
            return;
        }
        SunBirdEntity current = findBoss(level);
        if (current != null) {
            // 已有太阳鸟：进入维度就立刻保证 10 颗小太阳在场（不看创造模式、不等战斗触发）
            current.ensureBattleSuns(level);
            return;
        }
        if (data.isBossEverSpawned()) {
            // 已经生成过但实体不在：不自动补刷，等 reset / 新战斗
            return;
        }
        SunBirdEntity boss = spawnBoss(level, 0.5, CrimsonDimension.MAIN_TOP_Y + CrimsonDimension.BOSS_ORBIT_HEIGHT, 0.5);
        data.setBossEverSpawned(true);
        if (boss != null) {
            boss.ensureBattleSuns(level);
            StarRedDebris.log("[crimson] 玩家进入维度：太阳鸟已在祭坛上空就位");
        }
    }

    /** 轻量维护（每 20 tick）：岛/环没了就补，Boss 死了不补，Boss 逃了补回。 */
    private static void maintainArena(ServerLevel level) {
        ensureArena(level);
        CrimsonWorldData data = CrimsonWorldData.get(level);
        if (data.isBossDefeated()) {
            // 已击杀：绝不再生成；顺手清掉残留实例与血条
            SunBirdEntity stray = findBoss(level);
            if (stray != null) {
                stray.discard();
            }
            CrimsonBossBar.clear();
            return;
        }
        SunBirdEntity current = findBoss(level);
        if (current != null) {
            current.ensureBattleSuns(level);
            return;
        }
        // 战斗中不自动补刷（BOSS_AUTO_RESPAWN=false）：只有首次进入 / reset 后的新战斗才生成
        if (CrimsonDimension.BOSS_AUTO_RESPAWN) {
            spawnBoss(level, 0.5, CrimsonDimension.MAIN_TOP_Y + CrimsonDimension.BOSS_ORBIT_HEIGHT, 0.5);
        }
    }

    /** 在暗红维度死亡：重生后一律送回主世界（绝不回末地，也不留在维度里）。 */
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level) || !CrimsonDimension.isCrimson(level)) {
            return;
        }
        MinecraftServer server = level.getServer();
        if (server == null) {
            return;
        }
        ServerLevel overworld = server.overworld();
        EntryPortal entry = CrimsonWorldData.get(server).getEntryPortal(player.getUUID());
        double x;
        double y;
        double z;
        if (entry != null && "minecraft:overworld".equals(entry.dimension())) {
            x = entry.x();
            y = entry.y();
            z = entry.z();
        } else {
            BlockPos spawn = overworld.getRespawnData().pos();
            x = spawn.getX() + 0.5D;
            y = spawn.getY();
            z = spawn.getZ() + 0.5D;
        }
        player.teleportTo(overworld, x, y, z, Set.<Relative>of(), player.getYRot(), player.getXRot(), false);
        CrimsonBossBar.clearFor(player);
        player.sendSystemMessage(Component.translatable("starreddebris.crimson.return"));
    }

    /** 维度切换：首杀后从暗红维度回主世界，触发一次剧情文本。 */    public static void onChangedDimension(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (!Level.OVERWORLD.equals(level.dimension())) {
            return;
        }
        CrimsonWorldData data = CrimsonWorldData.get(level);
        if (data.isBossDefeated() && !data.isPoemShown()) {
            data.setPoemShown(true);
            sendPoem(player);
        }
    }

    /** 登录：同步客户端状态；首杀后且剧情未播时补播（走聊天文本）。 */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        CrimsonWorldData data = CrimsonWorldData.get(level);
        if (CrimsonDimension.isCrimson(level)) {
            // 若存档里返回门已开，恢复状态
            if (!data.isBossDefeated() && CrimsonArenaStructure.isReturnPortalOpen(level)) {
                data.setBossDefeated(true);
            }
        }
        CrimsonNetwork.sendState(player, data.isBossDefeated());
        if (data.isBossDefeated() && !data.isPoemShown()) {
            data.setPoemShown(true);
            sendPoem(player);
        }
    }

    // ------------------------------------------------------------------ 中心岛 / 基岩祭坛 / 返回门

    /**
     * 保证中心岛、基岩祭坛环、返回门就位（幂等；正常情况下只有 3 次方块读取）。
     *
     * <p>判定依据是主岛顶面下方 4 格的方块：只有那里都不是星红石/星红残骸时才铺岛，
     * 避免读档后把玩家在主岛上的建筑覆盖掉。</p>
     */
    public static void ensureArena(ServerLevel level) {
        CrimsonWorldData data = CrimsonWorldData.get(level);
        // 主岛只铺一次：用存档标记判断，不再“看地形像不像”
        if (!data.isMainIslandBuilt()) {
            CrimsonIslandBuilder.buildMainIsland(level);
            clearArenaAir(level);
            // 祭坛只在首次初始化时生成一次（之后玩家破坏不再自动重建，杜绝刷火把）
            CrimsonArenaStructure.ensureAltar(level);
            ensureSpawnPlatform(level);
            data.setMainIslandBuilt(true);
            StarRedDebris.log("[crimson] 中心主岛已生成并记录标记");
        }
        // 出生平台：不再每次进入补缺口（否则玩家挖掉的基岩会被回填成星红石）
        // 主岛上空空气禁区（旧存档一次性清理；新生成区块由 Feature 保证）
        ensureAirZone(level);
        // 旧存档可能残留原版 END_PORTAL（自带“进末地”传送）：只转换/清理，不新建祭坛
        int sanitized = CrimsonArenaStructure.sanitizeExitPortal(level, data.isBossDefeated());
        sanitized += CrimsonArenaStructure.sanitizeLegacyArrivalPortal(level);
        if (sanitized > 0) {
            StarRedDebris.log("[crimson] 清理了 " + sanitized + " 个原版末地门方块");
        }
        // 祭坛/返回门自动重建开关：默认 false —— 玩家挖掉后不会长回来，也不会刷火把
        if (CrimsonDimension.PLATFORM_REFILL_ON_ENTRY) {
            ensureSpawnPlatform(level);
        }
        if (CrimsonDimension.ALTAR_AUTO_REBUILD && !data.isBossDefeated()) {
            CrimsonArenaStructure.ensureAltar(level);
        }
    }
    /** 出生平台半径（13×13）。 */
    private static final int SPAWN_PLATFORM_RADIUS = 6;

    /**
     * 保证 (0,0) 周围 13×13 有一层实心星红石台：玩家出生/传送落点绝不会悬空。
     * 只往空气里填，不覆盖任何已有方块。
     */
    private static void ensureSpawnPlatform(ServerLevel level) {
        BlockState stone = StarRedDebris.STAR_CRIMSON_STONE.get().defaultBlockState();
        int top = CrimsonDimension.MAIN_TOP_Y;
        for (int dx = -SPAWN_PLATFORM_RADIUS; dx <= SPAWN_PLATFORM_RADIUS; dx++) {
            for (int dz = -SPAWN_PLATFORM_RADIUS; dz <= SPAWN_PLATFORM_RADIUS; dz++) {
                for (int y = top - 1; y <= top; y++) {
                    BlockPos pos = new BlockPos(dx, y, dz);
                    if (level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, stone, 3);
                    }
                }
            }
        }
        // 落点正上方两格必须是空气，避免传进来卡住
        BlockPos arrival = CrimsonChunkGenerator.arrivalPos();
        for (int dy = 0; dy < 3; dy++) {
            BlockPos pos = arrival.above(dy);
            if (!level.getBlockState(pos).isAir()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    /**
     * 主岛上空空气禁区（旧存档一次性清理）：半径 54、y 77..160 全部空气。
     * 新生成的区块由 Feature {@code starreddebris:crimson_air_zone} 在生成时保证。
     */
    private static void ensureAirZone(ServerLevel level) {
        CrimsonWorldData data = CrimsonWorldData.get(level);
        if (data.isAirZoneCleared()) {
            return;
        }
        int outer = CrimsonDimension.AIR_ZONE_TAPER_RADIUS;
        int topY = CrimsonDimension.AIR_ZONE_TOP_Y;
        int cleared = 0;
        for (int x = -outer; x <= outer; x++) {
            for (int z = -outer; z <= outer; z++) {
                double r = Math.sqrt((double) x * x + (double) z * z);
                if (r > outer) {
                    continue;
                }
                if (r <= 4.0D) {
                    continue; // 祭坛/基岩柱区域保留（别把祭坛当遮挡地形清掉）
                }
                int cap = com.starreddebris.crimson.worldgen.CrimsonAirZoneFeature.heightCap(r);
                for (int y = cap + 1; y <= topY; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                        cleared++;
                    }
                }
            }
        }
        data.setAirZoneCleared(true);
        StarRedDebris.log("[crimson] 主岛上空空气禁区已清理（" + cleared + " 方块）");
    }

    /** 首次铺岛时清出竞技场空域（祭坛 + 基岩柱 + 出生区），只清一次。 */
    private static void clearArenaAir(ServerLevel level) {
        int top = CrimsonDimension.MAIN_TOP_Y;
        for (int dx = -SPAWN_PLATFORM_RADIUS; dx <= SPAWN_PLATFORM_RADIUS; dx++) {
            for (int dz = -SPAWN_PLATFORM_RADIUS; dz <= SPAWN_PLATFORM_RADIUS; dz++) {
                for (int dy = 1; dy <= 12; dy++) {
                    BlockPos pos = new BlockPos(dx, top + dy, dz);
                    if (!level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }
    }

    /** 清出一块空气（只清非空气方块），用于祭坛头顶 / 传送落点。 */
    private static void clearAirAround(ServerLevel level, BlockPos center, int radiusXZ, int height) {
        for (int dx = -radiusXZ; dx <= radiusXZ; dx++) {
            for (int dz = -radiusXZ; dz <= radiusXZ; dz++) {
                for (int dy = 0; dy < height; dy++) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    if (!level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ 传送门

    /**
     * 往框内填 2×3 传送门方块并播放音效（手搓门框 / 进维度入口门共用）。
     */
    private static void lightPortal(ServerLevel level, BlockPos base, Direction.Axis axis) {
        BlockPos inner = CrimsonPortalShape.innerBottom(base, axis);
        Direction width = axis == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        // 按门框实际朝向设置 AXIS：X → ns 面，Z → ew 面（只生成单一方向的平面）
        net.minecraft.world.level.block.state.BlockState portalState =
                StarRedDebris.CRIMSON_PORTAL.get().defaultBlockState()
                        .setValue(com.starreddebris.crimson.block.CrimsonPortalBlock.AXIS, axis);
        for (int i = 0; i < CrimsonDimension.PORTAL_INNER_WIDTH; i++) {
            for (int j = 0; j < CrimsonDimension.PORTAL_INNER_HEIGHT; j++) {
                level.setBlock(inner.relative(width, i).above(j), portalState, 3);
            }
        }
        level.playSound(null, base, SoundEvents.PORTAL_TRIGGER, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    /** 清掉框内的火方块（打火石点燃时会在内部留火）。 */
    private static void clearFireInside(ServerLevel level, BlockPos base, Direction.Axis axis) {
        BlockPos inner = CrimsonPortalShape.innerBottom(base, axis);
        Direction width = axis == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        for (int i = 0; i < CrimsonDimension.PORTAL_INNER_WIDTH; i++) {
            for (int j = 0; j < CrimsonDimension.PORTAL_INNER_HEIGHT; j++) {
                BlockPos pos = inner.relative(width, i).above(j);
                if (level.getBlockState(pos).is(Blocks.FIRE)) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    /**
     * 用打火石点燃星红石门框（供事件调用）。
     *
     * @return 是否成功点燃
     */
    public static boolean tryLightPortal(ServerLevel level, BlockPos pos, Player player) {
        CrimsonPortalShape.Found found = CrimsonPortalShape.findFrameAround(level, pos);
        if (found == null) {
            return false;
        }
        lightPortal(level, found.base(), found.axis());
        // 成就：星轨出现（开启通往星红世界的传送门）
        if (player instanceof ServerPlayer serverPlayer) {
            com.starreddebris.crimson.advancement.CrimsonAdvancements.award(serverPlayer, "portal_star_trail");
        }
        final BlockPos base = found.base();
        final Direction.Axis axis = found.axis();
        ServerTasks.schedule(() -> clearFireInside(level, base, axis), 1);
        StarRedDebris.log("[crimson] 传送门点燃 @" + base.toShortString() + " axis=" + axis);
        return true;
    }

    /** 站在传送门方块里 → 80 tick 冷却后往返传送。 */
    private static void checkPortal(MinecraftServer server, ServerPlayer player, ServerLevel level) {
        BlockState feet = level.getBlockState(player.blockPosition());
        UUID uuid = player.getUUID();
        if (!feet.is(StarRedDebris.CRIMSON_PORTAL.get())) {
            ENTRY_WAIT.remove(uuid);
            return;
        }
        Integer cooldown = PORTAL_COOLDOWN.get(uuid);
        if (cooldown != null && cooldown > 0) {
            return; // 冷却中
        }
        if (CrimsonDimension.isCrimson(level)) {
            // 返回主世界：不等待，直接传送
            returnHome(server, player, uuid);
            return;
        }
        // 主世界侧：原版下界传送门同款等待（生存/冒险 80 tick，创造/旁观 0 tick 秒传）
        int totalWait = portalWaitTicks(player.isCreative() || player.isSpectator());
        if (totalWait <= 0) {
            PORTAL_COOLDOWN.put(uuid, PORTAL_COOLDOWN_TICKS);
            enterCrimson(server, player, level);
            return;
        }
        int wait = ENTRY_WAIT.getOrDefault(uuid, 0);
        if (wait <= 0) {
            ENTRY_WAIT.put(uuid, totalWait);
            level.playSound(null, player.blockPosition(), SoundEvents.PORTAL_TRIGGER, SoundSource.BLOCKS, 1.0F, 1.0F);
            return;
        }
        wait--;
        spawnPortalSwirl(level, player);
        if (wait % 20 == 0) {
            level.playSound(null, player.blockPosition(), SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS, 0.8F, 1.0F);
        }
        if (wait <= 0) {
            ENTRY_WAIT.remove(uuid);
            PORTAL_COOLDOWN.put(uuid, PORTAL_COOLDOWN_TICKS);
            enterCrimson(server, player, level);
        } else {
            ENTRY_WAIT.put(uuid, wait);
        }
    }

    /** 原版下界传送门等待：创造/旁观 0 tick（秒传），生存/冒险 80 tick。 */
    public static int portalWaitTicks(boolean creativeOrSpectator) {
        return creativeOrSpectator ? CrimsonDimension.PORTAL_WAIT_CREATIVE_TICKS
                : CrimsonDimension.PORTAL_WAIT_SURVIVAL_TICKS;
    }

    /** 没有入口记录（改名/离线名导致 UUID 变化）需要走兜底落点。 */
    public static boolean needsFallback(EntryPortal entry) {
        return entry == null;
    }

    /** 无入口记录时的兜底落点：出生点附近最近的星红传送门；找不到就用出生点。 */
    private static Vec3 findFallbackReturn(ServerLevel overworld) {
        BlockPos spawn = overworld.getRespawnData().pos();
        BlockPos portal = null;
        double bestSq = Double.MAX_VALUE;
        for (int dx = -48; dx <= 48; dx++) {
            for (int dz = -48; dz <= 48; dz++) {
                if (dx * dx + dz * dz > 48 * 48) {
                    continue;
                }
                for (int dy = -8; dy <= 8; dy++) {
                    BlockPos pos = spawn.offset(dx, dy, dz);
                    if (overworld.getBlockState(pos).is(StarRedDebris.CRIMSON_PORTAL.get())) {
                        double distSq = pos.distSqr(spawn);
                        if (distSq < bestSq) {
                            bestSq = distSq;
                            portal = pos;
                        }
                    }
                }
            }
        }
        if (portal != null) {
            for (BlockPos candidate : BlockPos.betweenClosed(portal.offset(-2, -1, -2), portal.offset(2, 2, 2))) {
                if (!candidate.equals(portal) && isSafeStand(overworld, candidate.immutable())) {
                    return new Vec3(candidate.getX() + 0.5D, candidate.getY(), candidate.getZ() + 0.5D);
                }
            }
            return new Vec3(portal.getX() + 0.5D, portal.getY() + 1.0D, portal.getZ() + 0.5D);
        }
        return new Vec3(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D);
    }

    /** 返回主世界：立即传送（无等待）。 */
    private static void returnHome(MinecraftServer server, ServerPlayer player, UUID uuid) {
        PORTAL_COOLDOWN.put(uuid, PORTAL_COOLDOWN_TICKS);
        CrimsonWorldData data = CrimsonWorldData.get(server.overworld());
        EntryPortal entry = data.getEntryPortal(uuid);
        ServerLevel overworld = server.overworld();
        // 没有入口记录（改名/离线模式导致 UUID 变了）也绝不阻断：回退到出生点/最近星红传送门
        Vec3 safe = needsFallback(entry) ? findFallbackReturn(overworld) : findSafeReturn(overworld, entry);
        player.teleportTo(overworld, safe.x, safe.y, safe.z,
                Set.<Relative>of(), player.getYRot(), player.getXRot(), false);
        PORTAL_COOLDOWN.put(uuid, PORTAL_COOLDOWN_TICKS);
        player.sendSystemMessage(Component.translatable("starreddebris.crimson.return"));
        overworld.playSound(null, player.blockPosition(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    /** 红色漩涡粒子（原版下界传送门 swirl 的红色版）。 */
    private static void spawnPortalSwirl(ServerLevel level, ServerPlayer player) {
        for (int i = 0; i < 3; i++) {
            double angle = (player.tickCount * 0.35D) + i * 2.094D;
            double radius = 0.8D;
            double px = player.getX() + Math.cos(angle) * radius;
            double pz = player.getZ() + Math.sin(angle) * radius;
            double py = player.getY() + 0.2D + (i % 2) * 0.9D;
            level.sendParticles(PORTAL_RED_DUST, px, py, pz, 1,
                    -Math.cos(angle) * 0.06D, 0.08D, -Math.sin(angle) * 0.06D, 0.0D);
        }
        if (player.tickCount % 4 == 0) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIMSON_SPORE,
                    player.getX(), player.getY() + 1.0D, player.getZ(), 2, 0.4D, 0.6D, 0.4D, 0.0D);
        }
    }
    /** 找一个“脚下实心 + 两格空气 + 不是传送门方块”的落点，取离记录点最近的一个。 */
    private static Vec3 findSafeReturn(ServerLevel overworld, EntryPortal entry) {
        BlockPos origin = BlockPos.containing(entry.x(), entry.y(), entry.z());
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int dy = -2; dy <= 3; dy++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    if (!isSafeStand(overworld, pos)) {
                        continue;
                    }
                    double dist = pos.distSqr(origin);
                    if (dist < bestDist) {
                        bestDist = dist;
                        best = pos;
                    }
                }
            }
        }
        if (best == null) {
            return new Vec3(origin.getX() + 0.5D, origin.getY() + 1.0D, origin.getZ() + 0.5D);
        }
        return new Vec3(best.getX() + 0.5D, best.getY(), best.getZ() + 0.5D);
    }

    /** 该位置能不能站人（两格空气 + 脚下实体方块 + 脚下不是传送门）。 */
    private static boolean isSafeStand(ServerLevel level, BlockPos pos) {
        BlockState feet = level.getBlockState(pos);
        BlockState head = level.getBlockState(pos.above());
        if (!feet.isAir() || !head.isAir()) {
            return false;
        }
        BlockPos belowPos = pos.below();
        BlockState below = level.getBlockState(belowPos);
        if (below.isAir() || below.is(StarRedDebris.CRIMSON_PORTAL.get())) {
            return false;
        }
        return below.isFaceSturdy(level, belowPos, Direction.UP);
    }

    /** 从主世界踩进传送门：记录入口 + 送到主岛基岩环旁的落点。 */
    private static void enterCrimson(MinecraftServer server, ServerPlayer player, ServerLevel from) {
        CrimsonWorldData data = CrimsonWorldData.get(server.overworld());
        data.setEntryPortal(player.getUUID(), new EntryPortal(
                from.dimension().identifier().toString(), player.getX(), player.getY(), player.getZ()));
        ServerLevel crimson = server.getLevel(CrimsonDimension.CRIMSON);
        if (crimson == null) {
            return;
        }
        // 先保证落点有岛（首次进入时同步生成中心岛，避免掉进虚空）
        ensureArena(crimson);
        BlockPos arrival = CrimsonChunkGenerator.arrivalPos();
        clearAirAround(crimson, arrival, 2, 3);
        player.teleportTo(crimson, arrival.getX() + 0.5, arrival.getY(), arrival.getZ() + 0.5,
                Set.<Relative>of(), player.getYRot(), player.getXRot(), false);
        player.sendSystemMessage(Component.translatable("starreddebris.crimson.enter"));
        crimson.playSound(null, arrival, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ 右键（禁水 / 点门）

    /** 维度内禁止放水（下一 tick 清掉水方块）；任意维度可用打火石点燃星红石门框。 */
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Level raw = event.getLevel();
        if (!(raw instanceof ServerLevel level)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }

        // 1) 禁水：维度内且未击杀时，水桶放下后立刻清掉（26.3 事件不可取消）
        if (stack.is(Items.WATER_BUCKET) && event.getHand() == InteractionHand.MAIN_HAND) {
            if (CrimsonDimension.isCrimson(level) && !CrimsonWorldData.get(level).isBossDefeated()) {
                player.sendSystemMessage(Component.translatable("starreddebris.crimson.no_water"));
                final BlockPos clicked = event.getPos();
                ServerTasks.schedule(() -> removeWaterAround(level, clicked), 1);
            }
            return;
        }

        // 2) 打火石：点燃星红石门框（主世界与维度内都可用）
        if (stack.is(Items.FLINT_AND_STEEL) || stack.is(StarRedDebris.CRIMSON_FLINT_AND_STEEL.get())) {
            if (tryLightPortal(level, event.getPos(), player)) {
                // 26.3 的 RightClickBlock 实现 ICancellableEvent：点门框时别再触发物品 useOn 放火
                event.setCanceled(true);
            }
        }
    }

    /** 清掉点击位置附近刚放下的水（只清 source 方块）。 */
    private static void removeWaterAround(ServerLevel level, BlockPos center) {
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-2, 0, -2), center.offset(2, 2, 2))) {
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.WATER)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    /** 旧接口保留：是否允许在该位置放水。 */
    public static boolean canPlaceWater(Level level, Player player, BlockPos pos) {
        if (!CrimsonDimension.isCrimson(level) || !(level instanceof ServerLevel serverLevel)) {
            return true;
        }
        return CrimsonWorldData.get(serverLevel).isBossDefeated();
    }

    // ------------------------------------------------------------------ Boss / 剧情

    /** 在指定坐标召唤太阳鸟；已有 Boss 时返回已有的那只。 */
    public static SunBirdEntity spawnBoss(ServerLevel level, double x, double y, double z) {
        // 严格查重：整维度里已经有一只，就绝不再生成第二只
        List<SunBirdEntity> existing = level.getEntitiesOfClass(SunBirdEntity.class, WHOLE_DIMENSION);
        if (!existing.isEmpty()) {
            return null;
        }
        SunBirdEntity boss = StarRedDebris.SUN_BIRD.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (boss == null) {
            return null;
        }
        boss.snapTo(x, y, z, 0.0F, 0.0F);
        level.addFreshEntity(boss);
        return boss;
    }

    /** 找场上的太阳鸟（整片竞技场空域）。 */
    public static SunBirdEntity findBoss(ServerLevel level) {
        List<SunBirdEntity> bosses = level.getEntitiesOfClass(SunBirdEntity.class, WHOLE_DIMENSION);
        return bosses.isEmpty() ? null : bosses.get(0);
    }

    /** 场上存活太阳数。 */
    public static int countSuns(ServerLevel level) {
        return level.getEntitiesOfClass(MiniSunEntity.class, ARENA_BOX).size();
    }

    /** 首杀后的剧情文本（PLAN §15 逐字文案；无 payload 时走聊天栏）。 */
    public static void sendPoem(ServerPlayer player) {
        // PLAN §9.7：走 S2C payload 弹剧情屏幕（聊天栏只留一条日志）
        CrimsonNetwork.openPoem(player);
        StarRedDebris.log("[crimson] 剧情屏幕 payload 已发送给 " + player.getName().getString());
    }

    /** 进入维度用的公开入口（供传送门与命令复用）。 */
    public static void teleportIntoCrimson(MinecraftServer server, ServerPlayer player, ServerLevel from) {
        enterCrimson(server, player, from);
    }
}
