package com.starreddebris;

import com.mojang.logging.LogUtils;
import com.starreddebris.monster.IceBallEntity;
import com.starreddebris.monster.IceFreezeEffect;
import com.starreddebris.monster.IceSpikeEntity;
import com.starreddebris.monster.ServerTasks;
import com.starreddebris.monster.TalismanKeeper;
import com.starreddebris.worldgen.StarRedCityPiece;
import com.starreddebris.worldgen.StarRedCityStructure;
// ---- 1.5.0 暗红维度（Crimson Dimension）----
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.starreddebris.crimson.CrimsonCommands;
import com.starreddebris.crimson.CrimsonEvents;
import com.starreddebris.crimson.CrimsonNetwork;
import com.starreddebris.crimson.block.BurningEggBlock;
import com.starreddebris.crimson.block.CrimsonPortalBlock;
import com.starreddebris.crimson.block.SanmeiFireBlock;
import com.starreddebris.crimson.client.CrimsonClientEvents;
import com.starreddebris.crimson.monster.MeteorEntity;
import com.starreddebris.crimson.monster.MiniSunEntity;
import com.starreddebris.crimson.monster.SunBirdEntity;
import com.starreddebris.crimson.monster.WeaverBirdEntity;
import com.starreddebris.crimson.worldgen.CrimsonCityStructure;
import net.minecraft.world.level.chunk.ChunkGenerator;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

/**
 * 星红残骸（Star Red Debris）—— 26.3 线。
 *
 * 26.3 移植/踩坑要点：
 *  - ResourceLocation 已改名 net.minecraft.resources.Identifier；
 *  - CreativeModeTab.builder() 需要 (Row, int)，withTabsBefore(...) 已移除；
 *  - CreativeModeTabs.NATURAL_BLOCKS / INGREDIENTS 变成 private，只能按注册名重建 key；
 *  - Block 必须用 registerSimpleBlock/registerBlock（内部会 Properties.setId），
 *    否则构造 Block 时 effectiveDrops() 抛 "Block id not set"；
 *  - 26.3 没有 SwordItem，剑 = Item + Properties.sword(ToolMaterial, 伤害加成, 攻速)，
 *    再用 .attributes(...) 覆盖成自定义属性。
 */
@Mod(StarRedDebris.MODID)
public class StarRedDebris {
    public static final String MODID = "starreddebris";
    private static final Logger LOGGER = LogUtils.getLogger();

    /** 终誓追随：死亡时把武器写进玩家持久数据的键。 */
    private static final String SOULBOUND_TAG = "starreddebris:soulbound";

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, MODID);

    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    // ---- 世界生成：星红之城（冰刺平原，每 4×4 区块 10% 概率）----
    public static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, MODID);
    public static final DeferredRegister<StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, MODID);

    public static final DeferredHolder<StructureType<?>, StructureType<StarRedCityStructure>> STAR_RED_CITY_STRUCTURE_TYPE =
            STRUCTURE_TYPES.register("star_red_city", () -> () -> StarRedCityStructure.CODEC);

    /** 片段类型必须注册：片段会连类型一起写进区块存档，重载时要靠它还原。 */
    public static final DeferredHolder<StructurePieceType, StructurePieceType> STAR_RED_CITY_PIECE =
            STRUCTURE_PIECES.register("star_red_city", () -> (StructurePieceType) StarRedCityPiece::new);

    // ---- 模块一：护符者（Core Monster）----
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<TalismanKeeper>> TALISMAN_KEEPER =
            ENTITY_TYPES.register("talisman_keeper",
                    id -> EntityType.Builder.of(TalismanKeeper::new, MobCategory.MONSTER)
                            .sized(0.7F, 2.1F)
                            .eyeHeight(1.9F)
                            .clientTrackingRange(10)
                            .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    /** 寒冰状态：8 分钟减速 + 细雪式掉血。 */
    public static final DeferredHolder<MobEffect, MobEffect> ICE_FREEZE =
            MOB_EFFECTS.register("ice_freeze", IceFreezeEffect::new);

    /** 冰晶：护符者 1% 掉落。 */
    public static final DeferredItem<Item> ICE_CRYSTAL = ITEMS.registerSimpleItem("ice_crystal");

    /** 冰刺（实体）：唤魔者尖牙的蓝色版，只在冰刺技能里出现。 */
    public static final DeferredHolder<EntityType<?>, EntityType<IceSpikeEntity>> ICE_SPIKE =
            ENTITY_TYPES.register("ice_spike",
                    id -> EntityType.Builder.<IceSpikeEntity>of(IceSpikeEntity::new, MobCategory.MISC)
                            .sized(0.9F, 1.0F)
                            .clientTrackingRange(6)
                            .updateInterval(2)
                            .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    /** 冰球（实体）。贴图载体是 ice_ball 物品，换美术直接替换贴图即可。 */
    public static final DeferredHolder<EntityType<?>, EntityType<IceBallEntity>> ICE_BALL_ENTITY =
            ENTITY_TYPES.register("ice_ball",
                    id -> EntityType.Builder.<IceBallEntity>of(IceBallEntity::new, MobCategory.MISC)
                            .sized(0.25F, 0.25F)
                            .clientTrackingRange(4)
                            .updateInterval(10)
                            .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    public static final DeferredItem<Item> ICE_BALL = ITEMS.registerItem("ice_ball", IceBallThrowItem::new);

    /** 寒冰模式药水（创造模式测试道具）。 */
    public static final DeferredItem<Item> ICE_MODE_POTION =
            ITEMS.registerItem("ice_mode_potion", IceModePotion::new);

    /** 护符者刷怪蛋。 */
    public static final DeferredItem<Item> TALISMAN_KEEPER_SPAWN_EGG =
            ITEMS.registerItem("talisman_keeper_spawn_egg", KeeperSpawnEgg::new);

    /** 冰刺方块：冰球砸到方块后留下，木镐及以上可挖，掉落冰晶。 */
    public static final DeferredBlock<IceSpikeBlock> ICE_SPIKE_BLOCK =
            BLOCKS.registerBlock("ice_spike", IceSpikeBlock::new,
                    properties -> properties
                            .mapColor(MapColor.ICE)
                            .strength(1.2F)
                            .sound(SoundType.GLASS)
                            .requiresCorrectToolForDrops()
                            .noOcclusion()
                            .dynamicShape());

    public static final DeferredItem<BlockItem> ICE_SPIKE_BLOCK_ITEM =
            ITEMS.registerSimpleBlockItem("ice_spike", ICE_SPIKE_BLOCK);

    // ---- 星红血脉的数值（都基于玩家基础属性：攻击 1.0 / 攻速 4.0 / 攻击距离 3.0）----
    /** 639 点耐久。 */
    public static final int BLOODLINE_BASE_DURABILITY = 639;
    /** 普通攻击 8 = 玩家基础 1.0 + 7.0。 */
    public static final double BLOODLINE_BASE_DAMAGE_MODIFIER = 7.0;
    /** 攻击速度 1.7 次/秒：材料自带 4.0 的基础攻速，加 -2.3。 */
    public static final double BLOODLINE_BASE_SPEED_MODIFIER = 1.7 - 4.0;
    /** 攻击距离 5 = 默认 3.0 + 2.0。 */
    public static final double BLOODLINE_REACH_MODIFIER = 2.0;
    /** 基础攻击 8 / 基础暴击 16（原版倍率 2.0）。锻造后按已用槽位重算。 */
    public static final double BLOODLINE_BASE_DAMAGE = 8.0;
    public static final double BLOODLINE_BASE_CRIT = 16.0;

    public static final Identifier BLOODLINE_REACH_ID =
            Identifier.fromNamespaceAndPath(MODID, "bloodline_entity_interaction_range");
    public static final TagKey<Item> STAR_RED_REPAIR_MATERIALS =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MODID, "star_red_repair_materials"));

    /** 星红残骸矿石：硬度 3.0，抗爆 6.0，亮度 9（与红石矿石一致），需正确工具才掉落。 */
    public static final DeferredBlock<Block> STAR_RED_DEBRIS = BLOCKS.registerSimpleBlock("star_red_debris",
            properties -> properties
                    .mapColor(MapColor.COLOR_RED)
                    .strength(3.0F, 6.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.STONE)
                    .lightLevel(state -> 9)
                    .explosionResistance(6.0F));

    public static final DeferredItem<Item> STAR_RED_FRAGMENT =
            ITEMS.registerSimpleItem("star_red_fragment", properties -> properties.fireResistant());

    public static final DeferredItem<Item> STAR_RED_INGOT =
            ITEMS.registerSimpleItem("star_red_ingot", properties -> properties.fireResistant());

    public static final DeferredItem<BlockItem> STAR_RED_DEBRIS_ITEM =
            ITEMS.registerSimpleBlockItem("star_red_debris", STAR_RED_DEBRIS);

    // ---- 星红护甲四件套（数值见 StarRedArmor：护甲 3/8/6/3、韧性 4、击退抗性 10%）----
    public static final DeferredItem<Item> STAR_RED_HELMET =
            ITEMS.registerItem("star_red_helmet", Item::new, StarRedArmor::helmet);

    public static final DeferredItem<Item> STAR_RED_CHESTPLATE =
            ITEMS.registerItem("star_red_chestplate", Item::new, StarRedArmor::chestplate);

    public static final DeferredItem<Item> STAR_RED_LEGGINGS =
            ITEMS.registerItem("star_red_leggings", Item::new, StarRedArmor::leggings);

    public static final DeferredItem<Item> STAR_RED_BOOTS =
            ITEMS.registerItem("star_red_boots", Item::new, StarRedArmor::boots);

    /** 星红血脉：耐久 639 / 普通攻击 8 / 攻击速度 1.7 / 攻击距离 5 / 暴击 16。 */
    public static final DeferredItem<Item> STAR_RED_BLOODLINE = ITEMS.registerItem("star_red_bloodline",
            BloodlineItem::new,
            properties -> properties
                    // 剑的公共部分（耐久、可修复、TOOL/WEAPON 组件）由材料给出，随后再逐项覆盖
                    .sword(ToolMaterial.DIAMOND, 4.0F, (float) BLOODLINE_BASE_SPEED_MODIFIER)
                    .attributes(bloodlineAttributes())
                    .durability(BLOODLINE_BASE_DURABILITY)
                    // 原版附魔一个都上不去的关键：本物品不在 #minecraft:swords 等任何可附魔标签里
                    // （enchantable 组件必须是正数，所以不能靠 .enchantable(0) 来关）。
                    // 后续的强化只走铸造台与专用附魔书。
                    .repairable(STAR_RED_REPAIR_MATERIALS)
                    .rarity(Rarity.RARE)
                    .fireResistant());

    /** 铸造台：锻造装备用。 */
    public static final DeferredBlock<Block> CASTING_TABLE = BLOCKS.registerBlock("casting_table", CastingTableBlock::new,
            properties -> properties
                    .mapColor(MapColor.STONE)
                    .strength(3.0F, 6.0F)
                    .sound(SoundType.STONE));

    public static final DeferredItem<BlockItem> CASTING_TABLE_ITEM =
            ITEMS.registerSimpleBlockItem("casting_table", CASTING_TABLE);

    public static final DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>, net.minecraft.world.level.block.entity.BlockEntityType<CastingTableBlockEntity>> CASTING_TABLE_BE =
            BLOCK_ENTITIES.register("casting_table",
                    () -> new net.minecraft.world.level.block.entity.BlockEntityType<>(CastingTableBlockEntity::new, CASTING_TABLE.get()));

    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<CastingTableMenu>> CASTING_TABLE_MENU =
            MENUS.register("casting_table",
                    () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(CastingTableMenu::new));

    // ==================== 1.5.0：暗红维度（Crimson Dimension）====================
    //
    // 骨架约定（PLAN §6.1 / §11）：主类只负责“字段 + 注册器 + 监听器挂接”，
    // 所有玩法逻辑都在 com.starreddebris.crimson.* 里由 C 填充。
    // 凡是被 PLAN §10.2 列为“未核对”的 API（SavedData / CustomPacketPayload /
    // ChunkGenerator 抽象方法），这里一律不写死签名，只留 TODO。

    /**
     * 自定义区块生成器注册器。
     *
     * <p>26.3 的 {@code Registries.CHUNK_GENERATOR} 存的是 {@code Codec<? extends ChunkGenerator>}。</p>
     *
     * <p>TODO(C)：{@code com.starreddebris.crimson.worldgen.CrimsonChunkGenerator} 改成真正
     * {@code extends ChunkGenerator} 并给出 {@code CODEC} 之后，在这里补一行：</p>
     * <pre>
     * public static final DeferredHolder&lt;Codec&lt;? extends ChunkGenerator&gt;, MapCodec&lt;CrimsonChunkGenerator&gt;&gt;
     *         CRIMSON_ISLANDS = CRIMSON_GENERATORS.register("crimson_islands", () -&gt; CrimsonChunkGenerator.CODEC);
     * </pre>
     * <p>在此之前不要注册空 Codec——否则数据包会解析出一个“假生成器”，维度加载必然崩。</p>
     */
    /** 暗红维度的自定义 Feature 类型注册器（26.3：类型注册表是 FEATURE_TYPE，值是 MapCodec）。 */
    public static final DeferredRegister<com.mojang.serialization.MapCodec<
            ? extends net.minecraft.world.level.levelgen.feature.Feature>> CRIMSON_FEATURES =
            DeferredRegister.create(Registries.FEATURE_TYPE, MODID);

    public static final DeferredHolder<com.mojang.serialization.MapCodec<
            ? extends net.minecraft.world.level.levelgen.feature.Feature>,
            com.mojang.serialization.MapCodec<com.starreddebris.crimson.worldgen.CrimsonAirZoneFeature>> CRIMSON_AIR_ZONE =
            CRIMSON_FEATURES.register("crimson_air_zone",
                    () -> com.starreddebris.crimson.worldgen.CrimsonAirZoneFeature.CODEC);

    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CRIMSON_GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, MODID);

    /** 暗红维度版星红之城的结构类型（是否真的长出来由 {@link CrimsonCityStructure} 决定）。 */
    public static final DeferredHolder<StructureType<?>, StructureType<CrimsonCityStructure>> CRIMSON_CITY_STRUCTURE_TYPE =
            STRUCTURE_TYPES.register("crimson_city", () -> () -> CrimsonCityStructure.CODEC);

    // ---- 方块（贴图/模型/掉落表由 C 出；这里只保证注册存在）----

    /** 星红石：浮空岛主体方块。 */
    public static final DeferredBlock<Block> STAR_CRIMSON_STONE =
            BLOCKS.registerSimpleBlock("star_crimson_stone",
                    properties -> properties
                            .mapColor(MapColor.COLOR_RED)
                            .strength(1.5F, 6.0F)
                            .requiresCorrectToolForDrops()
                            .sound(SoundType.STONE));

    public static final DeferredItem<BlockItem> STAR_CRIMSON_STONE_ITEM =
            ITEMS.registerSimpleBlockItem("star_crimson_stone", STAR_CRIMSON_STONE);

    /**
     * 三昧真火：无碰撞、无物品形态（不注册 BlockItem）。
     */
    public static final DeferredBlock<Block> SANMEI_FIRE =
            BLOCKS.registerBlock("sanmei_fire", SanmeiFireBlock::new,
                    properties -> properties
                            .mapColor(MapColor.COLOR_PURPLE)
                            .noCollision()
                            .instabreak()
                            .sound(SoundType.WOOL)
                            .lightLevel(state -> 12)
                            .noOcclusion());

    /** 着火的鸟蛋：首杀掉落的装饰方块。 */
    public static final DeferredBlock<Block> BURNING_EGG =
            BLOCKS.registerBlock("burning_egg", BurningEggBlock::new,
                    properties -> properties
                            .mapColor(MapColor.COLOR_RED)
                            .strength(0.5F)
                            .sound(SoundType.STONE));

    public static final DeferredItem<BlockItem> BURNING_EGG_ITEM =
            ITEMS.registerItem("burning_egg",
                    props -> new com.starreddebris.crimson.item.BurningEggItem(BURNING_EGG.get(), props),
                    properties -> properties);

    /** 传送门方块：无碰撞、亮度 11、无物品形态（不注册 BlockItem）。 */
    public static final DeferredBlock<Block> CRIMSON_PORTAL =
            BLOCKS.registerBlock("crimson_portal", CrimsonPortalBlock::new,
                    properties -> properties
                            .mapColor(MapColor.COLOR_PURPLE)
                            .noCollision()
                            .strength(-1.0F)
                            .lightLevel(state -> 11)
                            .noOcclusion());

    /** 星红返回传送门方块物品（创造模式可直接拿/放置测试）。 */
    public static final DeferredItem<BlockItem> CRIMSON_PORTAL_ITEM =
            ITEMS.registerSimpleBlockItem("crimson_portal", CRIMSON_PORTAL);

    // ---- 物品 ----

    /** 恒星之心：Boss 必掉 ×10，再召唤消耗 10。 */
    public static final DeferredItem<Item> STAR_HEART =
            ITEMS.registerSimpleItem("star_heart", properties -> properties.fireResistant());

    /** 火羽：织火鸟掉落，用于合成星红打火石。 */
    public static final DeferredItem<Item> FIRE_FEATHER = ITEMS.registerSimpleItem("fire_feather");

    /**
     * 星红打火石：点燃黑曜石框架。
     *
     * <p>TODO(C)：{@code FlintAndSteelItem} 在 26.3 是否仍可继承未核对（PLAN §10.2），
     * 先用普通 {@code Item} 占位；确认后改成 {@code FlintAndSteelItem::new}。</p>
     */
    public static final DeferredItem<Item> CRIMSON_FLINT_AND_STEEL =
            ITEMS.registerItem("crimson_flint_and_steel", com.starreddebris.crimson.item.CrimsonFlintAndSteelItem::new,
                    properties -> properties.durability(64));

    // ---- 实体 ----

    /** 太阳鸟 Boss（300 HP，属性表见 {@link SunBirdEntity#createAttributes()}）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<SunBirdEntity>> SUN_BIRD =
            ENTITY_TYPES.register("sun_bird",
                    id -> EntityType.Builder.of(SunBirdEntity::new, MobCategory.MONSTER)
                            .sized(2.5F, 1.2F)
                            .clientTrackingRange(16)
                            .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    /** 十日之一：渲染复用 {@code ThrownItemRenderer}（默认物品 fire_charge）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<MiniSunEntity>> MINI_SUN =
            ENTITY_TYPES.register("mini_sun",
                    id -> EntityType.Builder.<MiniSunEntity>of(MiniSunEntity::new, MobCategory.MISC)
                            .sized(com.starreddebris.crimson.CrimsonDimension.SUN_SIZE,
                                    com.starreddebris.crimson.CrimsonDimension.SUN_SIZE)
                            .clientTrackingRange(10)
                            .updateInterval(10)
                            .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    /** 织火鸟：Boss 召唤的飞行小怪。 */
    public static final DeferredHolder<EntityType<?>, EntityType<WeaverBirdEntity>> WEAVER_BIRD =
            ENTITY_TYPES.register("weaver_bird",
                    id -> EntityType.Builder.of(WeaverBirdEntity::new, MobCategory.MONSTER)
                            .sized(1.4F, 0.7F)
                            .clientTrackingRange(10)
                            .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    /** 天火陨石：从天空落下，落地开坑 + 铺三昧真火。 */
    public static final DeferredHolder<EntityType<?>, EntityType<MeteorEntity>> METEOR =
            ENTITY_TYPES.register("meteor",
                    id -> EntityType.Builder.<MeteorEntity>of(MeteorEntity::new, MobCategory.MISC)
                            .sized(0.6F, 0.6F)
                            .clientTrackingRange(10)
                            .updateInterval(2)
                            .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    private static ItemAttributeModifiers bloodlineAttributes() {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, BLOODLINE_BASE_DAMAGE_MODIFIER,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,
                        new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, BLOODLINE_BASE_SPEED_MODIFIER,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ENTITY_INTERACTION_RANGE,
                        new AttributeModifier(BLOODLINE_REACH_ID, BLOODLINE_REACH_MODIFIER,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
    }

    /** 26.3 里 CreativeModeTabs 的常量是 private，这里按原版的注册名重建等价 key。 */
    private static final ResourceKey<CreativeModeTab> NATURAL_BLOCKS_TAB =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("natural_blocks"));
    private static final ResourceKey<CreativeModeTab> INGREDIENTS_TAB =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("ingredients"));
    private static final ResourceKey<CreativeModeTab> COMBAT_TAB =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("combat"));
    private static final ResourceKey<CreativeModeTab> FUNCTIONAL_BLOCKS_TAB =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("functional_blocks"));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> STAR_RED_TAB =
            CREATIVE_MODE_TABS.register("star_red_tab", () -> CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
                    .title(Component.translatable("itemGroup.starreddebris"))
                    .icon(() -> STAR_RED_FRAGMENT.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        output.accept(STAR_RED_DEBRIS_ITEM.get());
                        output.accept(STAR_RED_INGOT.get());
                        output.accept(STAR_RED_FRAGMENT.get());
                        output.accept(STAR_RED_BLOODLINE.get());
                        output.accept(STAR_RED_HELMET.get());
                        output.accept(STAR_RED_CHESTPLATE.get());
                        output.accept(STAR_RED_LEGGINGS.get());
                        output.accept(STAR_RED_BOOTS.get());
                        output.accept(CASTING_TABLE_ITEM.get());
                        output.accept(ICE_CRYSTAL.get());
                        output.accept(ICE_SPIKE_BLOCK_ITEM.get());
                        output.accept(ICE_BALL.get());
                        output.accept(TALISMAN_KEEPER_SPAWN_EGG.get());
                        output.accept(ICE_MODE_POTION.get());
                        output.accept(com.starreddebris.ore.DarkOre.DARK_ORE_ITEM.get());
                        output.accept(com.starreddebris.ore.DarkOre.DEEPSLATE_DARK_ORE_ITEM.get());
                        output.accept(com.starreddebris.ore.DarkOre.DARK_FRAGMENT.get());
                        output.accept(com.starreddebris.ore.DarkChain.DARK_ORB.get());
                        output.accept(com.starreddebris.ore.DarkChain.SHADOW_STAR.get());
                        output.accept(com.starreddebris.ore.DarkChain.BLACK_HEART.get());
                        output.accept(com.starreddebris.ore.DarkChain.SHADOW_OF_DARKNESS.get());
                        output.accept(com.starreddebris.ore.DarkChain.DARK_GRIP.get());
                        output.accept(com.starreddebris.ore.DarkChain.DARK_BLOODLINE.get());
                        // ---- 1.5.0 暗红维度 ----
                        output.accept(STAR_CRIMSON_STONE_ITEM.get());
                        output.accept(BURNING_EGG_ITEM.get());
                        output.accept(STAR_HEART.get());
                        output.accept(FIRE_FEATHER.get());
                        output.accept(CRIMSON_FLINT_AND_STEEL.get());
                        output.accept(CRIMSON_PORTAL_ITEM.get());
                    })
                    .build());

    public StarRedDebris(IEventBus modEventBus) {
        modEventBus.addListener(this::commonSetup);

        // 黑暗矿石（世界生成模块）：方块 / 物品 / 创造模式物品栏都在 DarkOre 里，纯增量注册
        com.starreddebris.ore.DarkOre.register(modEventBus);
        // 黑暗血脉合成链（黑暗之球 → … → 黑暗血脉）：物品、铁砧进阶、暴击都在 DarkChain 里
        com.starreddebris.ore.DarkChain.register(modEventBus);

        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);

        STRUCTURE_TYPES.register(modEventBus);
        STRUCTURE_PIECES.register(modEventBus);
        ENTITY_TYPES.register(modEventBus);
        MOB_EFFECTS.register(modEventBus);

        // ---- 1.5.0 暗红维度 ----
        // 生成器注册器先挂上总线（此时无条目，见字段注释里的 TODO）；
        // 事件/网络/命令都只是空壳，真正的监听由 C 补。
        CRIMSON_GENERATORS.register(modEventBus);
        CRIMSON_FEATURES.register(modEventBus);
        CrimsonEvents.register();
        CrimsonNetwork.register(modEventBus);
        // ---- 成就/进度系统（纯增量）：事件监听 + 成就图标物品 ----
        com.starreddebris.crimson.advancement.CrimsonAdvancements.register();
        com.starreddebris.crimson.advancement.CrimsonAdvancementIcons.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(CrimsonCommands::onRegisterCommands);

        modEventBus.addListener(StarRedDebris::onEntityAttributes);
        modEventBus.addListener(KeeperSpawnPlacements::onRegisterSpawnPlacements);

        // 界面只在客户端注册（26.3: MenuScreens.register 是 private，必须走事件）
        // 注意：这里刻意不注册任何 GUI 层 / 屏幕覆盖（寒冰状态不做全屏染色，只留 MobEffect 本身）
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) {
            modEventBus.addListener(ClientScreens::onRegisterScreens);
            modEventBus.addListener(ClientRenderers::onRegisterRenderers);
            modEventBus.addListener(ClientRenderers::onRegisterLayerDefinitions);
            // 客户端状态缓存 / 剧情屏幕（骨架阶段为空实现，见 CrimsonClientEvents）
            CrimsonClientEvents.bootstrap();
        }

        NeoForge.EVENT_BUS.register(this);
        NeoForge.EVENT_BUS.addListener(SelfTestCommand::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(com.starreddebris.ore.DarkOreCommand::onRegisterCommands);
        // 兜底生成：新区块载入时直接埋矿（不依赖 biome 标签，整合包自定义 biome 也能出矿）
        NeoForge.EVENT_BUS.addListener(com.starreddebris.ore.DarkOreRetrogen::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(com.starreddebris.IceBurstCombat::onAttackEntity);
        NeoForge.EVENT_BUS.addListener(StarRedDebris::onServerTick);
        NeoForge.EVENT_BUS.addListener(ServerTasks::onServerStopping);
        NeoForge.EVENT_BUS.addListener(KeeperTestCommand::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(KeeperAssertCommand::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(com.starreddebris.monster.KeeperFireWeakness::onIncomingDamage);
        modEventBus.addListener(this::addCreative);
    }

    /** 供自测命令写日志。 */
    public static void log(String message) {
        LOGGER.info(message);
    }

    /** 护符者的属性注册（mod bus）。 */
    public static void onEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(TALISMAN_KEEPER.get(), TalismanKeeper.createAttributes().build());
        // ---- 1.5.0 暗红维度 ----
        event.put(SUN_BIRD.get(), SunBirdEntity.createAttributes().build());
        event.put(WEAVER_BIRD.get(), WeaverBirdEntity.createAttributes().build());
    }

    /** 冰球 / 延迟任务的服务端 tick 驱动；顺便每 5 秒兜底检查一次城里的护符者。 */
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerTasks.tick();
        if (++keeperCheckTimer >= 100) {
            keeperCheckTimer = 0;
            com.starreddebris.monster.CityKeeperSpawner.tick(event.getServer());
            com.starreddebris.monster.PowderSnowSpawner.tick(event.getServer());
        }
    }

    private static int keeperCheckTimer = 0;

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("星红残骸模组已加载（Star Red Debris mod loaded）!");
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == NATURAL_BLOCKS_TAB) {
            event.accept(STAR_RED_DEBRIS_ITEM.get());
        }
        if (event.getTabKey() == INGREDIENTS_TAB) {
            event.accept(STAR_RED_FRAGMENT.get());
            event.accept(STAR_RED_INGOT.get());
        }
        if (event.getTabKey() == COMBAT_TAB) {
            event.accept(STAR_RED_BLOODLINE.get());
            event.accept(STAR_RED_HELMET.get());
            event.accept(STAR_RED_CHESTPLATE.get());
            event.accept(STAR_RED_LEGGINGS.get());
            event.accept(STAR_RED_BOOTS.get());
        }
        if (event.getTabKey() == FUNCTIONAL_BLOCKS_TAB) {
            event.accept(CASTING_TABLE_ITEM.get());
        }
    }

    /**
     * 星红血脉的暴击伤害。
     *
     * 原版暴击是「基础伤害 × 1.5」，8 点只会打 12；这里把倍率提到 2.0，
     * 于是普通攻击 8 → 暴击 16。倍率作用在未暴击伤害上，所以锋利等加成也会一起翻倍。
     */
    @SubscribeEvent
    public void onCriticalHit(CriticalHitEvent event) {
        if (!event.isCriticalHit()) {
            return;
        }
        Player player = event.getEntity();
        if (!player.getMainHandItem().is(STAR_RED_BLOODLINE.get())) {
            return;
        }
        event.setDamageMultiplier(Forging.critMultiplier(player.getMainHandItem()));
    }

    /**
     * 铁砧拦截：
     *  1) 带「风爆（wind_burst）」的附魔书/物品一律不能在铁砧上合并 —— 风爆只能从铸造台锻进去；
     *  2) 星红血脉不接受任何原版附魔（强化只走铸造台）。
     */
    @SubscribeEvent
    public void onAnvilUpdate(AnvilUpdateEvent event) {
        if (hasWindBurst(event.getRight())) {
            event.setCanceled(true);
            return;
        }
        if (!event.getLeft().is(STAR_RED_BLOODLINE.get())) {
            return;
        }
        var right = event.getRight();
        if (right.has(DataComponents.STORED_ENCHANTMENTS) || right.has(DataComponents.ENCHANTMENTS)) {
            event.setCanceled(true);
        }
    }

    /** 物品（含附魔书）上是否带原版风爆。 */
    private static boolean hasWindBurst(ItemStack stack) {
        return containsEnchantment(stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY))
                || containsEnchantment(stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY));
    }

    private static boolean containsEnchantment(ItemEnchantments enchantments) {
        for (var entry : enchantments.entrySet()) {
            if (entry.getKey().is(Enchantments.WIND_BURST)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 锻进武器的战斗类效果（AttackEntityEvent 在伤害结算前触发）。
     *
     *  - 火焰弹 / 恶魂之泪：命中点产生爆炸（火焰弹带火、恶魂之泪威力大但火少）；
     *  - 哭泣的黑曜石：命中造成反胃 + 虚弱 5 秒（100 tick）。
     */
    @SubscribeEvent
    public void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        ItemStack weapon = player.getMainHandItem();
        if (!Forging.canForge(weapon) || !(event.getTarget() instanceof LivingEntity target)) {
            return;
        }
        if (player.level().isClientSide()) {
            return;
        }
        java.util.Set<Forging.Flag> flags = Forging.flags(weapon);
        boolean fiery = flags.contains(Forging.Flag.EXPLOSION_FIRE);
        if (fiery || flags.contains(Forging.Flag.EXPLOSION_GHOST)) {
            float power = fiery ? 2.2F : 2.6F;
            player.level().explode(player, target.getX(), target.getY(), target.getZ(),
                    power, fiery, Level.ExplosionInteraction.MOB);
        }
        if (flags.contains(Forging.Flag.NAUSEA_WEAKNESS)) {
            target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.NAUSEA, 100, 0));
            target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.WEAKNESS, 100, 0));
        }
        // 风暴：沉重核心 + 风棒。改到 onLivingDamage 里触发（那里已经确认是「砸中」）
    }

    /**
     * 沉重核心：落差伤害，公式直接照抄原版 {@code MaceItem#getAttackDamageBonus}：
     * fall ≤ 3 → 4×fall；3 < fall ≤ 8 → 12 + 2×(fall-3)；fall > 8 → 22 + (fall-8)。
     * 本武器整体再 ×0.9（比同高度重锤低一两点）。触发条件是原版 {@link MaceItem#canSmashAttack}。
     */
    @SubscribeEvent
    public void onLivingDamage(LivingDamageEvent.Pre event) {
        if (!(event.getSource().getDirectEntity() instanceof Player player)) {
            return;
        }
        ItemStack weapon = player.getMainHandItem();
        if (!Forging.canForge(weapon) || !Forging.hasFlag(weapon, Forging.Flag.FALL_DAMAGE)) {
            return;
        }
        if (!MaceItem.canSmashAttack(player)) {
            return;
        }
        float bonus = (float) (maceFallBonus(player.fallDistance) * 0.9);
        event.setNewDamage(event.getNewDamage() + bonus);
        LOGGER.info("[starreddebris] smash: fall={} bonus={} flags={}",
                player.fallDistance, bonus, Forging.flags(weapon));
    }

    /** 原版重锤落差加成（1.21+）。 */
    private static double maceFallBonus(double fall) {
        if (fall <= 3.0) {
            return 4.0 * fall;
        }
        if (fall <= 8.0) {
            return 12.0 + 2.0 * (fall - 3.0);
        }
        return 22.0 + (fall - 8.0);
    }

    /** 首级回收（头颅掉落 +10%）与终誓追随（死亡不掉落）。 */
    @SubscribeEvent
    public void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            // 终誓追随：从掉落里摘掉并写进玩家持久数据（崩服/重启也不丢）
            List<ItemStack> kept = new ArrayList<>();
            Iterator<ItemEntity> it = event.getDrops().iterator();
            while (it.hasNext()) {
                ItemStack stack = it.next().getItem();
                if (Forging.canForge(stack) && Forging.hasFlag(stack, Forging.Flag.KEEP_ON_DEATH)) {
                    kept.add(stack.copy());
                    it.remove();
                }
            }
            if (!kept.isEmpty()) {
                saveSoulbound(player, kept);
            }
            return;
        }
        if (!(event.getSource().getEntity() instanceof Player killer)) {
            return;
        }
        ItemStack weapon = killer.getMainHandItem();
        if (!Forging.canForge(weapon) || !Forging.hasFlag(weapon, Forging.Flag.HEAD_BONUS)) {
            return;
        }
        LivingEntity dead = event.getEntity();
        ItemStack skull = skullFor(dead);
        if (skull.isEmpty() || dead.getRandom().nextFloat() >= 0.1F) {
            return;
        }
        event.getDrops().add(new ItemEntity(killer.level(), dead.getX(), dead.getY(), dead.getZ(), skull));
    }

    /** 终誓追随：死亡重生 / 重新进服时归还。 */
    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) {
            return;
        }
        Player fresh = (Player) event.getEntity();
        ListTag stored = readSoulbound(fresh);
        if (stored == null) {
            stored = readSoulbound(event.getOriginal());
        }
        if (stored != null) {
            giveBack(fresh, stored);
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof Player player) {
            ListTag stored = readSoulbound(player);
            if (stored != null) {
                giveBack(player, stored);
            }
        }
    }

    /** 把武器序列化进玩家持久数据（NBT 会随存档保存）。 */
    private static void saveSoulbound(Player player, List<ItemStack> stacks) {
        var ops = player.level().registryAccess().createSerializationContext(
                net.minecraft.nbt.NbtOps.INSTANCE);
        ListTag list = new ListTag();
        for (ItemStack stack : stacks) {
            ItemStack.CODEC.encodeStart(ops, stack).result().ifPresent(list::add);
        }
        player.getPersistentData().put(SOULBOUND_TAG, list);
    }

    /** 取出并清空标记；没有就返回 null。 */
    private static ListTag readSoulbound(Player player) {
        var data = player.getPersistentData();
        if (!data.contains(SOULBOUND_TAG)) {
            return null;
        }
        ListTag list = data.getListOrEmpty(SOULBOUND_TAG);
        data.remove(SOULBOUND_TAG);
        return list;
    }

    private static void giveBack(Player player, ListTag list) {
        var ops = player.level().registryAccess().createSerializationContext(
                net.minecraft.nbt.NbtOps.INSTANCE);
        for (int i = 0; i < list.size(); i++) {
            ItemStack stack = ItemStack.CODEC.parse(ops, list.get(i)).result().orElse(ItemStack.EMPTY);
            if (stack.isEmpty()) {
                continue;
            }
            if (!player.getInventory().add(stack)) {
                player.level().addFreshEntity(new ItemEntity(player.level(),
                        player.getX(), player.getY(), player.getZ(), stack));
            }
        }
    }

    private static ItemStack skullFor(LivingEntity entity) {
        var key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        String path = key == null ? "" : key.getPath();
        return switch (path) {
            case "wither_skeleton" -> new ItemStack(net.minecraft.world.item.Items.WITHER_SKELETON_SKULL);
            case "skeleton", "stray", "bogged" -> new ItemStack(net.minecraft.world.item.Items.SKELETON_SKULL);
            case "zombie", "husk", "drowned", "zombie_villager" -> new ItemStack(net.minecraft.world.item.Items.ZOMBIE_HEAD);
            case "creeper" -> new ItemStack(net.minecraft.world.item.Items.CREEPER_HEAD);
            case "piglin", "piglin_brute" -> new ItemStack(net.minecraft.world.item.Items.PIGLIN_HEAD);
            case "ender_dragon" -> new ItemStack(net.minecraft.world.item.Items.DRAGON_HEAD);
            case "player" -> new ItemStack(net.minecraft.world.item.Items.PLAYER_HEAD);
            default -> ItemStack.EMPTY;
        };
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("星红残骸 - 服务端启动完成。");
    }
}
