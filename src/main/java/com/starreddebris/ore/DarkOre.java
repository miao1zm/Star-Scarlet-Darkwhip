package com.starreddebris.ore;

import com.starreddebris.StarRedDebris;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 黑暗矿石（Dark Ore）方块与物品注册 —— 纯增量模块，不碰主类里已有的任何注册。
 *
 * <p>两种方块 + 一种掉落物：
 * <ul>
 *   <li>{@code starreddebris:dark_ore} —— 主世界石头层（Y &gt; 0）的黑暗矿石；</li>
 *   <li>{@code starreddebris:deepslate_dark_ore} —— 深板岩层（Y &lt; 0）的深板岩黑暗矿石；</li>
 *   <li>{@code starreddebris:dark_fragment} —— 黑暗碎片，两者共用的掉落物。</li>
 * </ul>
 *
 * <p>世界生成（ConfiguredFeature / PlacedFeature / biome_modifier）见同目录资源：
 * {@code data/starreddebris/worldgen/feature/dark_ore.json}、
 * {@code data/starreddebris/worldgen/placed_feature/dark_ore_upper.json}、
 * {@code data/starreddebris/worldgen/placed_feature/dark_ore_deep.json}、
 * {@code data/starreddebris/neoforge/biome_modifier/add_dark_ore.json}。
 *
 * <p>挖掘/掉落：两者都 {@code requiresCorrectToolForDrops()} 且登记进
 * {@code #minecraft:needs_diamond_tool}，即只有钻石镐（及以上）能挖出东西；
 * 战利品表走精准采集 → 方块本体，否则 → 黑暗碎片 + 时运 ore_drops + 爆炸衰减。
 */
public final class DarkOre {
    private DarkOre() {
    }

    /** 本模块自己的注册器：NeoForge 允许同一注册表存在多个 DeferredRegister 实例。 */
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(StarRedDebris.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(StarRedDebris.MODID);

    /** 黑暗矿石（石头层）：硬度 3.0 / 抗爆 3.0，与钻石矿同硬度，必须钻石镐。 */
    public static final DeferredBlock<Block> DARK_ORE = BLOCKS.registerSimpleBlock("dark_ore",
            properties -> properties
                    .mapColor(MapColor.STONE)
                    .strength(3.0F, 3.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.STONE));

    /** 深板岩黑暗矿石：硬度 4.5 / 抗爆 3.0，与深板岩钻石矿一致，必须钻石镐。 */
    public static final DeferredBlock<Block> DEEPSLATE_DARK_ORE = BLOCKS.registerSimpleBlock("deepslate_dark_ore",
            properties -> properties
                    .mapColor(MapColor.DEEPSLATE)
                    .strength(4.5F, 3.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.DEEPSLATE));

    /** 玩家冰球打出来的冰刺：外观同冰刺，掉落物也照旧不补（悬空碎裂同样不掉冰晶）。 */
    public static final DeferredBlock<Block> PLAYER_ICE_SPIKE = BLOCKS.registerBlock("player_ice_spike",
            properties -> new com.starreddebris.IceSpikeBlock(properties, false),
            properties -> properties
                    .mapColor(MapColor.ICE)
                    .strength(1.2F)
                    .sound(SoundType.GLASS)
                    .noOcclusion()
                    .dynamicShape());

    public static final DeferredItem<BlockItem> DARK_ORE_ITEM =
            ITEMS.registerSimpleBlockItem("dark_ore", DARK_ORE);

    public static final DeferredItem<BlockItem> DEEPSLATE_DARK_ORE_ITEM =
            ITEMS.registerSimpleBlockItem("deepslate_dark_ore", DEEPSLATE_DARK_ORE);

    /** 黑暗碎片：挖黑暗矿石的产物（精准采集掉方块本体，时运提升数量）。 */
    public static final DeferredItem<Item> DARK_FRAGMENT = ITEMS.registerSimpleItem("dark_fragment");

    /** 自定义放置修饰符：岩浆池下方生成频率翻倍（JSON 里写 starreddebris:lava_above_boost）。 */
    public static final DeferredRegister<MapCodec<? extends PlacementModifier>> PLACEMENT_MODIFIER_TYPES =
            DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, StarRedDebris.MODID);

    public static final DeferredHolder<MapCodec<? extends PlacementModifier>, MapCodec<? extends PlacementModifier>>
            LAVA_ABOVE_BOOST = PLACEMENT_MODIFIER_TYPES.register("lava_above_boost",
                    () -> LavaAboveBoostPlacement.CODEC);

    /** 26.3 里 CreativeModeTabs 的常量是 private，按原版注册名重建等价 key。 */
    private static final ResourceKey<CreativeModeTab> NATURAL_BLOCKS_TAB =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("natural_blocks"));
    private static final ResourceKey<CreativeModeTab> INGREDIENTS_TAB =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("ingredients"));

    /** 在主类构造器里调用一次即可。 */
    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        PLACEMENT_MODIFIER_TYPES.register(modEventBus);
        modEventBus.addListener(DarkOre::addCreativeTabItems);
    }

    /** 原版创造模式物品栏：自然方块放两个矿石，原料放黑暗碎片（模组自己的页签在主类里加）。 */
    private static void addCreativeTabItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == NATURAL_BLOCKS_TAB) {
            event.accept(DARK_ORE_ITEM.get());
            event.accept(DEEPSLATE_DARK_ORE_ITEM.get());
        }
        if (event.getTabKey() == INGREDIENTS_TAB) {
            event.accept(DARK_FRAGMENT.get());
        }
    }
}
