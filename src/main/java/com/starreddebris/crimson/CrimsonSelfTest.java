package com.starreddebris.crimson;

import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.block.CrimsonPortalBlock;
import com.starreddebris.crimson.block.SanmeiFireBlock;
import com.starreddebris.crimson.monster.MiniSunEntity;
import com.starreddebris.crimson.monster.SunBirdEntity;
import com.starreddebris.crimson.monster.WeaverBirdEntity;
import com.starreddebris.crimson.worldgen.CrimsonArenaStructure;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 暗红维度的最小自测桩（B 骨架，D 可以直接跑）。
 *
 * <p>为什么是 main() + 命令双入口：本机 {@code gradlew build} 不可用（maven 不可达），
 * 没有 JUnit 运行环境；{@code Verify-Compile.ps1} 把 class 编到
 * {@code build/classes/java/main}，D 可以直接：</p>
 *
 * <pre>
 * java -cp build/classes/java/main com.starreddebris.crimson.CrimsonSelfTest
 * </pre>
 *
 * <p>也可以进游戏执行 {@code /starreddebris crimson assert}（见 {@link CrimsonCommands}），
 * 结果同时进聊天栏与日志，风格与现有 {@code SelfTestCommand} 一致。</p>
 *
 * <p>这里<b>只断言纯常量与纯函数</b>（不碰注册表、不碰 ServerLevel），
 * 因此在任何环境都能跑；真正的游戏内断言由 C/D 在后续里程碑补充。</p>
 */
public final class CrimsonSelfTest {
    private CrimsonSelfTest() {
    }

    /** 跑一遍全部断言。 */
    public static List<String> run() {
        List<String> out = new ArrayList<>();
        check(out, "维度键存在", CrimsonDimension.CRIMSON != null, "crimson_dimension");
        check(out, "维度类型键存在", CrimsonDimension.CRIMSON_TYPE != null, "crimson");
        check(out, "生物群系 ID",
                "starreddebris:crimson_wastes".equals(CrimsonDimension.BIOME_ID), CrimsonDimension.BIOME_ID);
        check(out, "生成器 ID",
                "starreddebris:crimson_islands".equals(CrimsonDimension.CHUNK_GENERATOR_ID),
                CrimsonDimension.CHUNK_GENERATOR_ID);
        check(out, "空维度判定安全", !CrimsonDimension.isCrimson(null), "isCrimson(null) == false");
        check(out, "Boss 生命 300", CrimsonDimension.SUN_BIRD_MAX_HEALTH == 300.0, "300 HP");
        check(out, "十日数量 10", CrimsonDimension.SUN_COUNT == 10, "10");
        check(out, "十日环绕半径 42", CrimsonDimension.SUN_ORBIT_RADIUS == 42.0, "42");
        check(out, "十日间隔 36°", CrimsonDimension.SUN_ANGLE_STEP == 36.0, "36");
        check(out, "回血阈值 2", CrimsonDimension.SUN_REGEN_THRESHOLD == 2, ">=2 太阳存活时回血");
        check(out, "80 级经验 18020", CrimsonDimension.BOSS_EXPERIENCE_TOTAL == 18_020, "18020");
        check(out, "经验球 40 个",
                CrimsonDimension.BOSS_EXPERIENCE_ORB_COUNT == 40, "40");
        check(out, "恒星之心 ×10",
                CrimsonDimension.STAR_HEART_DROP_COUNT == 10, "10");
        check(out, "主岛顶面 76", CrimsonDimension.MAIN_TOP_Y == 76, "y=76");
        check(out, "维度高度 256",
                CrimsonDimension.MIN_Y == 0 && CrimsonDimension.HEIGHT == 256, "0..256");
        check(out, "传送门内部 2×3",
                CrimsonDimension.PORTAL_INNER_WIDTH == 2 && CrimsonDimension.PORTAL_INNER_HEIGHT == 3, "2x3");
        check(out, "高温概率分母 900", CrimsonDimension.HEAT_DAMAGE_CHANCE_DENOMINATOR == 900, "1/900");
        check(out, "天火概率分母 1800", CrimsonDimension.METEOR_CHANCE_DENOMINATOR == 1800, "1/1800");
        // ---- 近期新增（PLAN 补齐项）纯常量断言 ----
        check(out, "小太阳尺寸 2.6", CrimsonDimension.SUN_SIZE == 2.6F, "SUN_SIZE=" + CrimsonDimension.SUN_SIZE);
        check(out, "主岛空气禁区半径 16~32",
                CrimsonDimension.AIR_ZONE_RADIUS >= 16 && CrimsonDimension.AIR_ZONE_RADIUS <= 32,
                "radius=" + CrimsonDimension.AIR_ZONE_RADIUS);
        check(out, "浮空岛离主岛至少 10 格",
                CrimsonDimension.AIR_ZONE_OUTER_RADIUS == CrimsonDimension.MAIN_ISLAND_RADIUS + 10,
                "outer=" + CrimsonDimension.AIR_ZONE_OUTER_RADIUS);
        check(out, "传送门三方向属性 X/Y/Z",
                CrimsonPortalBlock.AXIS.getPossibleValues().size() == 3, "AXIS=" + CrimsonPortalBlock.AXIS.getPossibleValues());
        check(out, "三昧真火护甲 100 tick 一跳",
                SanmeiFireBlock.ARMOR_INTERVAL_TICKS == 100, "interval=" + SanmeiFireBlock.ARMOR_INTERVAL_TICKS);
        check(out, "十日全灭重召冷却 300 tick",
                CrimsonDimension.SUN_RESPAWN_COOLDOWN_TICKS == 300, "cooldown=" + CrimsonDimension.SUN_RESPAWN_COOLDOWN_TICKS);

        // ---- 本轮新增 ----
        check(out, "空气禁区平滑衰减（无竖直断层）",
                com.starreddebris.crimson.worldgen.CrimsonAirZoneFeature.heightCap(44) == CrimsonDimension.MAIN_TOP_Y
                        && com.starreddebris.crimson.worldgen.CrimsonAirZoneFeature.heightCap(54)
                            < com.starreddebris.crimson.worldgen.CrimsonAirZoneFeature.heightCap(44)
                        && com.starreddebris.crimson.worldgen.CrimsonAirZoneFeature.heightCap(54) > 0
                        && com.starreddebris.crimson.worldgen.CrimsonAirZoneFeature.heightCap(64) == 0,
                "cap44=" + com.starreddebris.crimson.worldgen.CrimsonAirZoneFeature.heightCap(44)
                        + " cap54=" + com.starreddebris.crimson.worldgen.CrimsonAirZoneFeature.heightCap(54)
                        + " cap64=" + com.starreddebris.crimson.worldgen.CrimsonAirZoneFeature.heightCap(64));
        check(out, "十日打爆后不重生（战斗内一次性生成）",
                !CrimsonDimension.SUN_RESPAWN_ENABLED, "SUN_RESPAWN_ENABLED=false");
        check(out, "终末之诗连续滚动速度 > 0",
                CrimsonDimension.POEM_SCROLL_SPEED > 0.0D, "speed=" + CrimsonDimension.POEM_SCROLL_SPEED);
        check(out, "太阳鸟盘旋/俯冲/拉起参数",
                CrimsonDimension.BOSS_ORBIT_RADIUS > 0.0D && CrimsonDimension.BOSS_ORBIT_HEIGHT > 0
                        && CrimsonDimension.BOSS_DIVE_INTERVAL_TICKS > 0 && CrimsonDimension.BOSS_DIVE_TICKS > 0
                        && CrimsonDimension.BOSS_RETURN_TICKS > 0,
                "orbit=" + CrimsonDimension.BOSS_ORBIT_RADIUS + "/" + CrimsonDimension.BOSS_ORBIT_HEIGHT
                        + " dive=" + CrimsonDimension.BOSS_DIVE_TICKS + " return=" + CrimsonDimension.BOSS_RETURN_TICKS);
        check(out, "创造/旁观免伤逻辑",
                CrimsonCombatEvents.isCreativeImmune(true, true)
                        && !CrimsonCombatEvents.isCreativeImmune(false, true)
                        && !CrimsonCombatEvents.isCreativeImmune(true, false),
                "creative+inCrimson=true");
        check(out, "创造/旁观玩家不被锁定为目标",
                !CrimsonCombatEvents.isTargetable(true, false, true)
                        && !CrimsonCombatEvents.isTargetable(false, true, true)
                        && !CrimsonCombatEvents.isTargetable(false, false, false)
                        && CrimsonCombatEvents.isTargetable(false, false, true),
                "creative/spectator/dead=false, normal=true");
        check(out, "十日应存活数量 = 10 - 已打爆",
                SunBirdEntity.expectedAliveSuns(0) == 10
                        && SunBirdEntity.expectedAliveSuns(4) == 6
                        && SunBirdEntity.expectedAliveSuns(10) == 0,
                "0->10, 4->6, 10->0");
        check(out, "盘旋/停留/冲撞/拉起阶段参数",
                CrimsonDimension.BOSS_ORBIT_TICKS > 0 && CrimsonDimension.BOSS_HOVER_TICKS > 0
                        && CrimsonDimension.BOSS_DIVE_TICKS > 0 && CrimsonDimension.BOSS_RETURN_TICKS > 0
                        && CrimsonDimension.BOSS_DIVE_HIT_RANGE > 0.0D && CrimsonDimension.BOSS_KNOCKBACK > 0.0D,
                "orbit=" + CrimsonDimension.BOSS_ORBIT_TICKS + " hover=" + CrimsonDimension.BOSS_HOVER_TICKS
                        + " dive=" + CrimsonDimension.BOSS_DIVE_TICKS + " return=" + CrimsonDimension.BOSS_RETURN_TICKS);
        check(out, "太阳鸟空中盘旋 + 停留近战可达",
                CrimsonDimension.BOSS_HOVER_HEIGHT <= 3 && CrimsonDimension.BOSS_ORBIT_HEIGHT >= 8
                        && CrimsonDimension.BOSS_MIN_Y_ABOVE_MAIN_TOP <= 1,
                "hover=+" + CrimsonDimension.BOSS_HOVER_HEIGHT + " orbit=+" + CrimsonDimension.BOSS_ORBIT_HEIGHT);
        check(out, "小太阳高度/半径弓箭可射",
                CrimsonDimension.SUN_ORBIT_Y - CrimsonDimension.MAIN_TOP_Y <= 40
                        && CrimsonDimension.SUN_ORBIT_RADIUS_SHOOTABLE <= 26.0,
                "y=+" + (CrimsonDimension.SUN_ORBIT_Y - CrimsonDimension.MAIN_TOP_Y)
                        + " r=" + CrimsonDimension.SUN_ORBIT_RADIUS_SHOOTABLE);
        check(out, "战斗中不自动补刷太阳鸟",
                !CrimsonDimension.BOSS_AUTO_RESPAWN, "BOSS_AUTO_RESPAWN=false");
        check(out, "进维度等待 60 tick / 返回不等待",
                CrimsonDimension.PORTAL_ENTRY_WAIT_TICKS == 60 && CrimsonDimension.PORTAL_RETURN_WAIT_TICKS == 0,
                "entry=" + CrimsonDimension.PORTAL_ENTRY_WAIT_TICKS + " return=" + CrimsonDimension.PORTAL_RETURN_WAIT_TICKS);
        check(out, "十日生成只看太阳鸟存活（与创造/战斗触发无关）",
                SunBirdEntity.shouldSpawnSuns(true, true) && SunBirdEntity.shouldSpawnSuns(true, false)
                        && !SunBirdEntity.shouldSpawnSuns(false, true),
                "alive=true -> spawn");
        check(out, "祭坛/返回门不自动重建（不刷火把）",
                !CrimsonDimension.ALTAR_AUTO_REBUILD, "ALTAR_AUTO_REBUILD=false");
        check(out, "进入维度不回填平台（基岩挖掉不变星红石）",
                !CrimsonDimension.PLATFORM_REFILL_ON_ENTRY, "PLATFORM_REFILL_ON_ENTRY=false");
        check(out, "无入口记录走兜底落点（改名/离线名不卡）",
                CrimsonEvents.needsFallback(null)
                        && !CrimsonEvents.needsFallback(new CrimsonWorldData.EntryPortal("minecraft:overworld", 0, 0, 0)),
                "null->fallback");
        check(out, "传送等待对齐原版（生存80/创造0）",
                CrimsonEvents.portalWaitTicks(false) == 80 && CrimsonEvents.portalWaitTicks(true) == 0,
                "survival=80 creative=0");

        // ---- 成就/进度系统断言（保留以上全部旧断言）----
        check(out, "怪物持血脉概率：简单 0% / 普通 10% / 困难 20%",
                com.starreddebris.crimson.advancement.CrimsonAdvancements.mobBloodlineChance(
                        net.minecraft.world.Difficulty.EASY) == 0.0D
                        && com.starreddebris.crimson.advancement.CrimsonAdvancements.mobBloodlineChance(
                        net.minecraft.world.Difficulty.NORMAL) == 0.10D
                        && com.starreddebris.crimson.advancement.CrimsonAdvancements.mobBloodlineChance(
                        net.minecraft.world.Difficulty.HARD) == 0.20D
                        && com.starreddebris.crimson.advancement.CrimsonAdvancements.mobBloodlineChance(
                        net.minecraft.world.Difficulty.PEACEFUL) == 0.0D,
                "easy=0 normal=0.1 hard=0.2");
        check(out, "三人同行判定：两两 ≤10 格",
                com.starreddebris.crimson.advancement.CrimsonAdvancements.trioWithinRange(10.0, 9.5, 10.0)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.trioWithinRange(10.1, 5.0, 5.0),
                "10/9.5/10 ok, 10.1 fail");
        check(out, "红移/蓝移净位移 ±200 与时间窗口 1200 tick",
                com.starreddebris.crimson.advancement.CrimsonAdvancements.redshiftReached(200.0)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.redshiftReached(199.9)
                        && com.starreddebris.crimson.advancement.CrimsonAdvancements.blueshiftReached(-200.0)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.blueshiftReached(-199.9)
                        && com.starreddebris.crimson.advancement.CrimsonAdvancements.MOVE_WINDOW_TICKS == 1200,
                "±200 / 1200 tick");
        check(out, "伤害对比判定（黑暗 > 星红）",
                com.starreddebris.crimson.advancement.CrimsonAdvancements.damageComparison(8.0F, 11.0F)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.damageComparison(11.0F, 11.0F),
                "11>8 true, 11>11 false");
        check(out, "灼烧判定时间窗口 600 tick",
                com.starreddebris.crimson.advancement.CrimsonAdvancements.burnWindowActive(0L, 600L)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.burnWindowActive(0L, 601L),
                "600 ok, 601 expired");
        check(out, "夜穹之下条件（主世界 + 高度上限 + 手持血脉 + 抬头 + 夜晚 + 露天）",
                com.starreddebris.crimson.advancement.CrimsonAdvancements.nightSkyQualifies(
                        true, true, true, true, true, true)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.nightSkyQualifies(
                        false, true, true, true, true, true)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.nightSkyQualifies(
                        true, true, true, true, false, true)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.nightSkyQualifies(
                        true, true, true, true, true, false)
                        && com.starreddebris.crimson.advancement.CrimsonAdvancements.NIGHT_SKY_TICKS == 100,
                "100 tick = 5s");
        check(out, "夜晚时钟判定 13000~23000",
                com.starreddebris.crimson.advancement.CrimsonAdvancements.isNightTime(18000L)
                        && com.starreddebris.crimson.advancement.CrimsonAdvancements.isNightTime(13000L)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.isNightTime(12999L)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.isNightTime(23000L)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.isNightTime(6000L),
                "13000..22999");
        check(out, "尖牙包围判定（≥4 根 + 四象限 + 连续 1 tick）",
                com.starreddebris.crimson.advancement.CrimsonAdvancements.fangSurrounded(4, 4)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.fangSurrounded(3, 4)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.fangSurrounded(4, 3)
                        && com.starreddebris.crimson.advancement.CrimsonAdvancements.FANG_CONFIRM_TICKS == 1,
                "4/4/1tick");
        check(out, "三昧真火 5×5 竹板判定常量",
                com.starreddebris.crimson.advancement.CrimsonAdvancements.BAMBOO_SQUARE == 5
                        && SanmeiFireBlock.ARMOR_INTERVAL_TICKS == 100,
                "square=5 window=" + com.starreddebris.crimson.advancement.CrimsonAdvancements.BURN_WINDOW_TICKS);
        check(out, "三人同行：三者都必须离开初始位置 ≥10 格",
                com.starreddebris.crimson.advancement.CrimsonAdvancements.trioAllMoved(10.0, 10.0, 10.0)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.trioAllMoved(10.0, 9.9, 10.0)
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.trioAllMoved(10.0, 10.0, 0.0),
                "10/10/10 ok, 10/9.9/10 fail");
        check(out, "黑暗很强大：累计至少 2 个非星红锭材料",
                com.starreddebris.crimson.advancement.CrimsonAdvancements.darkMightyQualifies(
                        java.util.List.of("minecraft:diamond", "minecraft:iron_ingot"))
                        && com.starreddebris.crimson.advancement.CrimsonAdvancements.darkMightyQualifies(
                        java.util.List.of("starreddebris:star_red_ingot", "minecraft:diamond", "minecraft:iron_ingot"))
                        && !com.starreddebris.crimson.advancement.CrimsonAdvancements.darkMightyQualifies(
                        java.util.List.of("starreddebris:star_red_ingot", "minecraft:diamond")),
                "2 non-star ok, 1 non-star fail");
        return out;
    }

    /** 运行时断言（需要已加载的暗红维度；由 /starreddebris crimson assert 调用）。 */
    public static List<String> runRuntime(ServerLevel level) {
        List<String> out = new ArrayList<>();
        // 1) 空气禁区：祭坛上方 / 太阳鸟生成点必须是空气
        boolean airZone = level.getBlockState(new BlockPos(0, 90, 0)).isAir()
                && level.getBlockState(new BlockPos(0, 110, 0)).isAir()
                && level.getBlockState(new BlockPos(10, 90, 10)).isAir()
                && level.getBlockState(new BlockPos(0, CrimsonDimension.MAIN_TOP_Y + 22, 0)).isAir();
        check(out, "主岛上空空气禁区（祭坛/太阳鸟露天）", airZone, "y90/y110/太阳鸟生成点");
        boolean airTaper = level.getBlockState(new BlockPos(48, 100, 0)).isAir()
                && level.getBlockState(new BlockPos(60, 40, 0)).isAir()
                && level.getBlockState(new BlockPos(0, 0, 0)).isAir();
        check(out, "主岛周围平滑衰减到虚空（无竖直空气墙）", airTaper, "r48/r60/r0 虚空");

        // 2) 祭坛与返回门朝向
        check(out, "原版末地祭坛就位", CrimsonArenaStructure.isAltarPresent(level), "基岩环");
        boolean portalOpen = CrimsonArenaStructure.isReturnPortalOpen(level);
        BlockState gate = level.getBlockState(CrimsonArenaStructure.origin().offset(1, 0, 0));
        boolean flatGate = !portalOpen || (gate.is(StarRedDebris.CRIMSON_PORTAL.get())
                && gate.getValue(CrimsonPortalBlock.AXIS) == Direction.Axis.Y);
        check(out, "返回门单方向且平放(axis=y)", flatGate, "open=" + portalOpen + " axis="
                + (gate.is(StarRedDebris.CRIMSON_PORTAL.get()) ? gate.getValue(CrimsonPortalBlock.AXIS) : "-"));

        // 3) 小太阳：尺寸 / 可被攻击
        check(out, "小太阳碰撞箱 = SUN_SIZE",
                Math.abs(StarRedDebris.MINI_SUN.get().getWidth() - CrimsonDimension.SUN_SIZE) < 0.001F,
                "width=" + StarRedDebris.MINI_SUN.get().getWidth());
        MiniSunEntity sun = StarRedDebris.MINI_SUN.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        boolean sunHurt = false;
        if (sun != null) {
            sun.snapTo(0.5, CrimsonDimension.MAIN_TOP_Y + 30.0, 0.5, 0.0F, 0.0F);
            sunHurt = sun.hurtServer(level, level.damageSources().magic(), 1.0F);
            if (!sun.isRemoved()) {
                sun.discard();
            }
        }
        check(out, "小太阳可被攻击", sunHurt, "magic damage -> " + sunHurt);

        // 4) 太阳鸟唯一 + 血条状态
        int bosses = level.getEntitiesOfClass(SunBirdEntity.class,
                new net.minecraft.world.phys.AABB(-3.0E7, -1.0E3, -3.0E7, 3.0E7, 1.0E3, 3.0E7)).size();
        check(out, "太阳鸟最多一只", bosses <= 1, "count=" + bosses);

        // 5) 织火鸟免疫摔落
        WeaverBirdEntity weaver = StarRedDebris.WEAVER_BIRD.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        boolean weaverFall = weaver != null && weaver.causeFallDamage(12.0D, 1.0F, level.damageSources().fall());
        check(out, "织火鸟免疫摔落伤害", weaver != null && !weaverFall, "causeFallDamage=" + weaverFall);

        // 6) 三昧真火放置规则（临时方块，用完还原）
        BlockPos base = new BlockPos(20, CrimsonDimension.MAIN_TOP_Y, 20);
        BlockState savedBase = level.getBlockState(base);
        level.setBlock(base, Blocks.BEDROCK.defaultBlockState(), 3);
        boolean onGround = SanmeiFireBlock.canPlaceAt(level, base.above());
        level.setBlock(base.above(), StarRedDebris.SANMEI_FIRE.get().defaultBlockState(), 3);
        boolean onFire = SanmeiFireBlock.canPlaceAt(level, base.above());
        boolean stacked = SanmeiFireBlock.canPlaceAt(level, base.above(2));
        boolean inAir = SanmeiFireBlock.canPlaceAt(level, base.above(5));
        level.setBlock(base.above(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(base, savedBase, 3);
        check(out, "三昧真火仅可放实体方块上（火/空气不可）",
                onGround && !onFire && !stacked && !inAir,
                "ground=" + onGround + " fire=" + onFire + " stack=" + stacked + " air=" + inAir);

        // 7) 掉落物/物品注册 + 存档状态可读
        check(out, "掉落物已注册（恒星之心/鸟蛋/火羽）",
                StarRedDebris.STAR_HEART.get() != null && StarRedDebris.BURNING_EGG_ITEM.get() != null
                        && StarRedDebris.FIRE_FEATHER.get() != null, "3 items");
        CrimsonWorldData data = CrimsonWorldData.get(level);
        check(out, "星红返回传送门方块已是正式物品", StarRedDebris.CRIMSON_PORTAL_ITEM.get() != null,
                "item registered");
        check(out, "SavedData 可读（击杀状态/主岛/空气禁区标记）",
                CrimsonWorldData.TYPE != null,
                "bossDefeated=" + data.isBossDefeated() + " islandBuilt=" + data.isMainIslandBuilt()
                        + " airZone=" + data.isAirZoneCleared());
        // 29 个星红进度节点（28 成就 + 星红血脉分类根）必须全部已加载（holder 非空），否则 award 会静默失败
        int loadedAdv = 0;
        for (String key : com.starreddebris.crimson.advancement.CrimsonAdvancements.ALL_KEYS) {
            if (level.getServer().getAdvancements().get(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(
                            StarRedDebris.MODID,
                            com.starreddebris.crimson.advancement.CrimsonAdvancements.PREFIX + key)) != null) {
                loadedAdv++;
            }
        }
        check(out, "29 个星红进度节点全部已加载",
                loadedAdv == com.starreddebris.crimson.advancement.CrimsonAdvancements.ALL_KEYS.size(),
                loadedAdv + "/" + com.starreddebris.crimson.advancement.CrimsonAdvancements.ALL_KEYS.size());

        // ---- 太阳鸟不摔死 + 玩家击杀归属（恒星坠地）----
        SunBirdEntity fallBird = StarRedDebris.SUN_BIRD.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        boolean fallImmune = fallBird != null
                && !fallBird.causeFallDamage(1000.0D, 1.0F, level.damageSources().fall());
        if (fallBird != null) {
            fallBird.discard();
        }
        check(out, "太阳鸟免疫摔落（不会摔死）", fallImmune, "causeFallDamage(1000)=false");
        if (!level.getServer().getPlayerList().getPlayers().isEmpty()) {
            ServerPlayer tester = level.getServer().getPlayerList().getPlayers().get(0);
            SunBirdEntity testBird = StarRedDebris.SUN_BIRD.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            boolean attributed = false;
            if (testBird != null) {
                net.neoforged.neoforge.event.entity.living.LivingDeathEvent death =
                        new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(
                                testBird, level.damageSources().playerAttack(tester));
                attributed = com.starreddebris.crimson.advancement.CrimsonAdvancements
                        .resolveKillerForTest(death, testBird) == tester;
                testBird.discard();
            }
            check(out, "太阳鸟玩家击杀归属（恒星坠地触发条件）", attributed, "playerAttack -> " + tester.getName().getString());
        } else {
            out.add("SKIP 太阳鸟玩家击杀归属 | 当前没有在线玩家");
        }

        // ---- 星红维度可定位星红之城 ----
        boolean cityLocatable = false;
        try {
            var structureLookup = level.registryAccess().lookupOrThrow(
                    net.minecraft.core.registries.Registries.STRUCTURE);
            var cityKey = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.STRUCTURE,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "crimson_city"));
            var cityHolder = structureLookup.getOrThrow(cityKey);
            BlockPos near = level.findNearestMapStructure(
                    net.minecraft.core.HolderSet.direct(cityHolder), BlockPos.ZERO, 64, false);
            cityLocatable = near != null;
        } catch (RuntimeException e) {
            out.add("SKIP 星红维度可定位星红之城 | " + e.getMessage());
        }
        check(out, "星红维度可定位星红之城", cityLocatable, "findNearestMapStructure radius=64");
        return out;
    }

    /** 断言全过返回 true。 */
    public static boolean passes() {
        for (String line : run()) {
            if (line.startsWith("FAIL")) {
                return false;
            }
        }
        return true;
    }

    private static void check(List<String> out, String name, boolean ok, String detail) {
        out.add((ok ? "PASS " : "FAIL ") + name + (detail.isEmpty() ? "" : " | " + detail));
    }

    /** D 的离线入口：退出码 0 = 全过。 */
    public static void main(String[] args) {
        // 离线运行（javac + java，不经游戏启动）需要先引导原版注册表，
        // 否则 Blocks/属性常量会抛“Not bootstrapped”。
        net.minecraft.server.Bootstrap.bootStrap();
        List<String> lines = run();
        boolean ok = true;
        for (String line : lines) {
            System.out.println("[starreddebris][crimson] " + line);
            if (line.startsWith("FAIL")) {
                ok = false;
            }
        }
        System.out.println(ok ? "[starreddebris][crimson] ALL PASS" : "[starreddebris][crimson] HAS FAILURE");
        if (!ok) {
            System.exit(1);
        }
    }
}
