package com.starreddebris.crimson;

import com.starreddebris.StarRedDebris;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

/**
 * 暗红维度（Crimson Dimension）的键与全部设计数值（B 壳，C 填逻辑）。
 *
 * <p>PLAN.md §17：所有“设计值”（伤害、冷却、概率、半径、经验）都集中放在这里，
 * 便于 D 调参与自测断言。数值改动只改本类，不要散落到实体/方块里。</p>
 *
 * <p>数据包对应关系：</p>
 * <ul>
 *   <li>维度：{@code data/starreddebris/dimension/crimson_dimension.json} → {@link #CRIMSON}</li>
 *   <li>维度类型：{@code data/starreddebris/dimension_type/crimson.json} → {@link #CRIMSON_TYPE}</li>
 *   <li>生物群系：{@code data/starreddebris/worldgen/biome/crimson_wastes.json} → {@link #BIOME_ID}</li>
 *   <li>区块生成器：{@code starreddebris:crimson_islands} → {@link #CHUNK_GENERATOR_ID}</li>
 * </ul>
 */
public final class CrimsonDimension {
    private CrimsonDimension() {
    }

    // ------------------------------------------------------------------ 命名空间

    /** 维度数据包路径：{@code starreddebris:crimson_dimension}。 */
    public static final String PATH = "crimson_dimension";

    /** 维度类型路径：{@code starreddebris:crimson}。 */
    public static final String TYPE_PATH = "crimson";

    /** 自定义区块生成器注册 ID（PLAN §8.2）。 */
    public static final String CHUNK_GENERATOR_ID = StarRedDebris.MODID + ":crimson_islands";

    /** 生物群系 ID（PLAN §8.3）。 */
    public static final String BIOME_ID = StarRedDebris.MODID + ":crimson_wastes";

    /** 主维度键；{@code level.dimension() == CRIMSON} 即“在暗红维度”。 */
    public static final ResourceKey<Level> CRIMSON =
            ResourceKey.create(Registries.DIMENSION, id(PATH));

    /** 维度类型键（对应 dimension_type/crimson.json）。 */
    public static final ResourceKey<DimensionType> CRIMSON_TYPE =
            ResourceKey.create(Registries.DIMENSION_TYPE, id(TYPE_PATH));

    /** 本模组命名空间下的 Identifier（26.3：旧的资源位置类已整体改名 Identifier）。 */
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(StarRedDebris.MODID, path);
    }

    /** 是否处于暗红维度。 */
    public static boolean isCrimson(Level level) {
        return level != null && CRIMSON.equals(level.dimension());
    }

    // ------------------------------------------------------------------ 地形布局（PLAN §9.1）

    /** 维度底部高度（末地式区间 0..256）。 */
    public static final int MIN_Y = 0;
    /** 维度总高度。 */
    public static final int HEIGHT = 256;
    /** 逻辑高度（与 height 一致）。 */
    public static final int LOGICAL_HEIGHT = 256;

    /** 中心主岛：中心 y。 */
    public static final int MAIN_ISLAND_CENTER_Y = 64;
    /** 中心主岛：水平半径。 */
    public static final int MAIN_ISLAND_RADIUS = 44;
    /** 中心主岛：垂直半厚。 */
    public static final int MAIN_ISLAND_HALF_THICKNESS = 12;
    /** 主岛顶面参考高度（祭坛 / 返回门 / Boss 竞技场都以它为基准）。 */
    public static final int MAIN_TOP_Y = 76;

    /** 返回门（固定回程门）水平位置。 */
    public static final int RETURN_PORTAL_X = 10;
    public static final int RETURN_PORTAL_Z = 0;

    /** 小浮空岛：数量 / 半径下限 / 半径上限 / 顶部高度下限 / 高度上限 / 距原点下限 / 上限。 */
    public static final int SMALL_ISLAND_COUNT = 8;
    public static final int SMALL_ISLAND_RADIUS_MIN = 8;
    public static final int SMALL_ISLAND_RADIUS_MAX = 18;
    public static final int SMALL_ISLAND_TOP_MIN = 60;
    public static final int SMALL_ISLAND_TOP_MAX = 120;
    public static final int ISLAND_DISTANCE_MIN = 70;
    public static final int ISLAND_DISTANCE_MAX = 180;

    /** 大型浮空岛：数量 / 半径 / 距离区间（星红之城只长在这些岛上）。 */
    public static final int LARGE_ISLAND_COUNT = 2;
    public static final int LARGE_ISLAND_RADIUS_MIN = 24;
    public static final int LARGE_ISLAND_RADIUS_MAX = 30;
    public static final int LARGE_ISLAND_DISTANCE_MIN = 100;
    public static final int LARGE_ISLAND_DISTANCE_MAX = 160;

    /** 岛底星红残骸层数（最下 2 层全覆盖，再上 1 层 50% 概率）。 */
    public static final int DEBRIS_FULL_LAYERS = 2;

    /** 星红之城：距原点最小距离（保护主岛祭坛）。 */
    public static final double CITY_MIN_DISTANCE = 64.0;

    // ------------------------------------------------------------------ 传送门（PLAN §9.2）

    /** 门框内部尺寸：宽 2 / 高 3（外层星红石框 4×5，与下界门同尺寸）。 */
    public static final int PORTAL_INNER_WIDTH = 2;
    public static final int PORTAL_INNER_HEIGHT = 3;
    /** 每个实体的传送冷却（tick）。 */
    public static final int PORTAL_COOLDOWN_TICKS = 80;
    /** 进维度前等待 60 tick（3 秒，原版下界传送门式红色漩涡 + 音效）；返回主世界不等待。 */
    public static final int PORTAL_ENTRY_WAIT_TICKS = 60;
    public static final int PORTAL_RETURN_WAIT_TICKS = 0;
    /** 原版下界传送门等待：生存/冒险 80 tick（4 秒），创造/旁观 0（秒传）。 */
    public static final int PORTAL_WAIT_SURVIVAL_TICKS = 80;
    public static final int PORTAL_WAIT_CREATIVE_TICKS = 0;
    /** 祭坛/返回门不自动重建（玩家挖掉后不会长回来，避免刷火把）。 */
    public static final boolean ALTAR_AUTO_REBUILD = false;
    /** 进入维度的“平台补缺口”不做（会把玩家挖掉的基岩回填成星红石）。 */
    public static final boolean PLATFORM_REFILL_ON_ENTRY = false;

    // ------------------------------------------------------------------ 太阳鸟 / 十日（PLAN §9.3 §9.4）

    /** Boss 最大生命。 */
    public static final double SUN_BIRD_MAX_HEALTH = 300.0;
    /** 十日数量。 */
    public static final int SUN_COUNT = 10;
    /** 十日环绕：圆心高度 / 半径 / 初始角度间隔（度）。 */
    /** 十日环绕高度：主岛顶面 +30（约 y=106），生存弓箭可正常瞄准（原 160 太高）。 */
    public static final int SUN_ORBIT_Y = MAIN_TOP_Y + 30;
    /** 十日环绕半径（旧常量保留给老断言）。 */
    public static final double SUN_ORBIT_RADIUS = 42.0;
    /** 十日实际环绕半径：22 格（原 42 太远，弓箭难瞄准）。 */
    public static final double SUN_ORBIT_RADIUS_SHOOTABLE = 22.0;
    public static final double SUN_ANGLE_STEP = 36.0;
    /** 十日旋转角速度（度 / tick）。 */
    public static final double SUN_SPIN_PER_TICK = 0.3;
    /** 小太阳实体/渲染尺寸（原版末影水晶 2.0，这里 2.6，生存模式肉眼可辨）。 */
    public static final float SUN_SIZE = 2.6F;

    /** 主岛上空强制空气禁区半径（祭坛 + 太阳鸟 28 格环绕都在里面）。 */
    public static final int AIR_ZONE_RADIUS = 32;
    /** 空气禁区外沿：主岛半径 + 10 格（周围浮空岛至少离主岛 10 格）。 */
    public static final int AIR_ZONE_OUTER_RADIUS = MAIN_ISLAND_RADIUS + 10;
    /** 空气禁区清除到的最高 y（太阳环绕高度 160 以下都清）。 */
    public static final int AIR_ZONE_TOP_Y = 160;
    /** 平滑过渡外沿：地形高度上限从主岛顶面 76 按 smoothstep 降到 0，到此外完全虚空（避免竖直空气墙）。 */
    public static final int AIR_ZONE_TAPER_RADIUS = MAIN_ISLAND_RADIUS + 20;

    /** 十日打完不会重生（PLAN 修订：战斗内一次性生成）。 */
    public static final boolean SUN_RESPAWN_ENABLED = false;
    /** 终末之诗滚动速度（像素 / 秒）。 */
    public static final double POEM_SCROLL_SPEED = 16.0;
    /** 太阳鸟常态盘旋半径（祭坛上空）与高度（相对主岛顶面）。 */
    public static final double BOSS_ORBIT_RADIUS = 16.0;
    /** 盘旋高度（主岛顶面之上）：4 格，近战可打到（玩家站主岛时攻击距离 3 格 + 实体高度）。 */
    /** 盘旋高度：主岛顶面之上 12 格（主要在空中飞行，不再贴地）。 */
    public static final int BOSS_ORBIT_HEIGHT = 12;
    /** 停留高度（主岛顶面之上）：2 格，玩家拿剑就能砍到。 */
    public static final int BOSS_HOVER_HEIGHT = 2;
    /** 太阳鸟俯冲间隔 / 俯冲持续 / 拉起持续（tick）。 */
    public static final int BOSS_DIVE_INTERVAL_TICKS = 160;
    public static final int BOSS_DIVE_TICKS = 25;
    public static final int BOSS_RETURN_TICKS = 30;
    /** 末影龙式阶段时长：盘旋 / 停留（给玩家射击窗口）/ 冲撞命中距离 / 击退力度。 */
    public static final int BOSS_ORBIT_TICKS = 140;
    public static final int BOSS_HOVER_TICKS = 40;
    public static final double BOSS_DIVE_HIT_RANGE = 3.0;
    public static final double BOSS_KNOCKBACK = 1.2;

    /** 十日全部被射落后，重新召唤的冷却（tick）—— 不然射掉的太阳立刻补满，等于打不掉。 */
    public static final int SUN_RESPAWN_COOLDOWN_TICKS = 300;

    /** 存活太阳 ≥ 该值时 Boss 回血。 */
    public static final int SUN_REGEN_THRESHOLD = 2;
    /** 回血间隔（tick）与每次回复量（HP）。 */
    public static final int SUN_REGEN_INTERVAL = 20;
    public static final float SUN_REGEN_AMOUNT = 1.0F;
    /** 射日爆炸：半径与实体伤害（不破坏方块）。 */
    public static final float SUN_EXPLOSION_RADIUS = 4.0F;
    public static final float SUN_EXPLOSION_DAMAGE = 6.0F;
    /** Boss 竞技场半径 / 最低高度（不低于主岛顶面 + 8）。 */
    public static final double ARENA_RADIUS = 80.0;
    public static final int BOSS_MIN_Y_ABOVE_MAIN_TOP = 1;
    /** 战斗中不再自动补刷太阳鸟（只有首次生成 / reset 重置后的新战斗才生成）。 */
    public static final boolean BOSS_AUTO_RESPAWN = false;

    // ------------------------------------------------------------------ 技能（PLAN §9.5）

    /** 三昧真火射线：冷却 / 前摇 / 最大射程 / 直伤。 */
    public static final int SANMEI_RAY_COOLDOWN_TICKS = 160;
    public static final int SANMEI_RAY_TELEGRAPH_TICKS = 15;
    public static final double SANMEI_RAY_RANGE = 64.0;
    public static final float SANMEI_RAY_DAMAGE = 3.0F;

    /** 三昧真火方块：每秒伤害（≈3 HP/s）与烧甲耐久（每件每秒）。 */
    public static final float SANMEI_FIRE_DAMAGE_PER_SECOND = 3.0F;
    public static final int SANMEI_FIRE_ARMOR_DAMAGE_PER_SECOND = 5;

    /** 天火降临：每 tick 触发概率分母 / 全局冷却 / 波数 / 每波陨石数 / 波间隔 / 散布半径。 */
    public static final int METEOR_CHANCE_DENOMINATOR = 1800;
    public static final int METEOR_COOLDOWN_TICKS = 6000;
    public static final int METEOR_WAVES = 3;
    public static final int METEOR_PER_WAVE = 6;
    public static final int METEOR_WAVE_INTERVAL_TICKS = 20;
    public static final int METEOR_SPREAD = 24;
    /** 陨石：落地爆炸半径（破坏地形）与铺火半径。 */
    public static final float METEOR_EXPLOSION_RADIUS = 2.5F;
    public static final int METEOR_FIRE_RADIUS = 4;

    /** 织火鸟：召唤冷却 / 场上上限 / 每次召唤数量 / 生命。 */
    public static final int WEAVER_SUMMON_COOLDOWN_TICKS = 600;
    public static final int WEAVER_MAX_ALIVE = 3;
    public static final int WEAVER_SUMMON_COUNT = 2;
    public static final double WEAVER_MAX_HEALTH = 20.0;

    // ------------------------------------------------------------------ 掉落与状态（PLAN §9.6）

    /** 80 级所需总经验（0–15:352，16–30:1155，31–79:16513）。 */
    public static final int BOSS_EXPERIENCE_TOTAL = 18_020;
    /** 经验球个数（避免单球过大掉帧）。 */
    public static final int BOSS_EXPERIENCE_ORB_COUNT = 40;
    /** 恒星之心必掉数量。 */
    public static final int STAR_HEART_DROP_COUNT = 10;
    /** 再次召唤消耗的恒星之心数量。 */
    public static final int STAR_HEART_RESUMMON_COST = 10;
    /** 首次击杀 100% 掉鸟蛋；此后 50%。 */
    public static final float EGG_DROP_CHANCE_REROLL = 0.5F;

    // ------------------------------------------------------------------ 维度规则（PLAN §4 §9.8）

    /** 高温伤害：每 tick 触发概率分母（1/900 ≈ 每 30–60 秒一次）。 */
    public static final int HEAT_DAMAGE_CHANCE_DENOMINATOR = 900;
    /** 高温伤害量（1 点 = 半颗心）。 */
    public static final float HEAT_DAMAGE = 1.0F;
}
