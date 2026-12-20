package com.starreddebris.ore;

import com.starreddebris.StarRedDebris;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 黑暗血脉合成链：黑暗之球 / 黑影神暗之星 / 黑之心 / 黑暗之影 / 黑暗握把 / 黑暗血脉。
 * 纯增量：自己的 Items 注册器 + 自己的铁砧与暴击监听，不改星红血脉的旧逻辑。
 */
public final class DarkChain {
    private DarkChain() {
    }

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(StarRedDebris.MODID);

    /** 黑暗之球：8 黑暗碎片 + 1 冰晶。 */
    public static final DeferredItem<Item> DARK_ORB = ITEMS.registerSimpleItem("dark_orb");

    /** 黑影神暗之星：下界之星 + 黑色染料。 */
    public static final DeferredItem<Item> SHADOW_STAR = ITEMS.registerSimpleItem("shadow_star");

    /** 黑之心：星红锭 / 黑暗之球 / 下界合金锭 / 黑影神暗之星。 */
    public static final DeferredItem<Item> BLACK_HEART = ITEMS.registerSimpleItem("black_heart");

    /** 黑暗之影：绿宝石 / 黑色染料 / 黑之心 / 木棍。 */
    public static final DeferredItem<Item> SHADOW_OF_DARKNESS = ITEMS.registerSimpleItem("shadow_of_darkness");

    /** 黑暗握把：星红血脉 + 黑色染料（铁砧）。 */
    public static final DeferredItem<Item> DARK_GRIP = ITEMS.registerSimpleItem("dark_grip");

    // ---- 终极武器数值：耐久 987 / 攻击 11 / 暴击 22 / 攻速 1.3 / 攻击距离 5 ----
    public static final int DARK_BLOODLINE_DURABILITY = 987;
    public static final double DARK_BLOODLINE_BASE_DAMAGE = 11.0;
    public static final double DARK_BLOODLINE_BASE_CRIT = 22.0;
    public static final double DARK_BLOODLINE_ATTACK_SPEED = 1.3;
    public static final double DARK_BLOODLINE_REACH = 5.0;

    private static final Identifier DARK_REACH_ID =
            Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "dark_bloodline_entity_interaction_range");

    /**
     * 黑暗血脉：攻击 11 / 攻速 1.3 / 攻击距离 5，暴击倍率由监听器给到 22。
     *
     * <p>用 {@link com.starreddebris.BloodlineItem} 而不是裸 {@code Item}：横扫判定走
     * {@code ItemAbilities.SWORD_SWEEP}，默认实现只查 {@code #minecraft:swords}，
     * 黑暗血脉不进那条标签（避免整条原版剑附魔链），所以必须靠物品类覆写放行横扫。</p>
     */
    public static final DeferredItem<Item> DARK_BLOODLINE = ITEMS.registerItem("dark_bloodline", com.starreddebris.BloodlineItem::new,
            properties -> properties
                    .sword(ToolMaterial.NETHERITE, 10.0F, (float) (DARK_BLOODLINE_ATTACK_SPEED - 4.0))
                    .attributes(darkBloodlineAttributes())
                    .durability(DARK_BLOODLINE_DURABILITY)
                    .rarity(Rarity.EPIC)
                    .fireResistant());

    private static ItemAttributeModifiers darkBloodlineAttributes() {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, DARK_BLOODLINE_BASE_DAMAGE - 1.0,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,
                        new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, DARK_BLOODLINE_ATTACK_SPEED - 4.0,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ENTITY_INTERACTION_RANGE,
                        new AttributeModifier(DARK_REACH_ID, DARK_BLOODLINE_REACH - 3.0,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
    }

    private static final ResourceKey<CreativeModeTab> INGREDIENTS_TAB =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("ingredients"));

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        modEventBus.addListener(DarkChain::addCreativeTabItems);
        NeoForge.EVENT_BUS.addListener(DarkChain::onAnvilUpdate);
        NeoForge.EVENT_BUS.addListener(DarkChain::onCriticalHit);
    }

    private static void addCreativeTabItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == INGREDIENTS_TAB) {
            event.accept(DARK_ORB.get());
            event.accept(SHADOW_STAR.get());
            event.accept(BLACK_HEART.get());
            event.accept(SHADOW_OF_DARKNESS.get());
            event.accept(DARK_GRIP.get());
            event.accept(DARK_BLOODLINE.get());
        }
    }

    /** 铁砧进阶（双向都认）：星红血脉 + 黑色染料 → 黑暗握把；黑暗握把 + 黑暗之影 → 黑暗血脉。 */
    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        if (left.isEmpty() || right.isEmpty()) {
            return;
        }
        StarRedDebris.log("[anvil] left=" + left.getItem() + " right=" + right.getItem());
        tryCombine(event, left, right);
        tryCombine(event, right, left);
    }

    private static boolean tryCombine(AnvilUpdateEvent event, ItemStack left, ItemStack right) {
        if (left.is(StarRedDebris.STAR_RED_BLOODLINE.get()) && right.is(Items.DYE.black())) {
            // 保留星红血脉原有锻造词条/附魔/数据组件（不能洗掉）
            ItemStack output = new ItemStack(DARK_GRIP.get());
            output.applyComponents(left.getComponentsPatch());
            return setResult(event, output);
        }
        if (left.is(DARK_GRIP.get()) && right.is(SHADOW_OF_DARKNESS.get())) {
            // 黑暗握把已携带上一步复制的组件，继续保留到黑暗血脉
            ItemStack output = new ItemStack(DARK_BLOODLINE.get());
            output.applyComponents(left.getComponentsPatch());
            return setResult(event, output);
        }
        return false;
    }

    private static boolean setResult(AnvilUpdateEvent event, ItemStack output) {
        event.setOutput(output);
        event.setXpCost(1);
        event.setMaterialCost(1);
        return true;
    }

    /** 黑暗血脉暴击：11 → 22（倍率 2.0）。 */
    public static void onCriticalHit(CriticalHitEvent event) {
        if (!event.isCriticalHit()) {
            return;
        }
        if (!event.getEntity().getMainHandItem().is(DARK_BLOODLINE.get())) {
            return;
        }
        event.setDamageMultiplier(2.0F);
    }

    /** 供其它地方遍历用（暂无调用，保留扩展点）。 */
    public static List<DeferredItem<Item>> all() {
        return List.of(DARK_ORB, SHADOW_STAR, BLACK_HEART, SHADOW_OF_DARKNESS, DARK_GRIP, DARK_BLOODLINE);
    }
}
