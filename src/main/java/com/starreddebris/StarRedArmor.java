package com.starreddebris;

import java.util.Map;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;

/**
 * 星红护甲四件套（头盔 / 胸甲 / 护腿 / 靴子）。
 *
 * 26.3 的护甲不是「ArmorItem 子类 + 材质枚举」，而是三层数据：
 *  1. {@link ArmorMaterial}（record）：耐久基数、护甲值表、韧性、击退抗性、修复材料、装备资源键；
 *  2. {@link Item.Properties#humanoidArmor}：一次性写好耐久 / 属性修饰符 / 附魔能力 / 可穿 / 可修；
 *  3. {@code assets/starreddebris/equipment/star_red.json}：人形层的贴图指向（装备资源，客户端读）。
 *
 * 数值口径（已与用户确认）：
 *  - 护甲值 3 / 8 / 6 / 3 = 20（原版减伤封顶，与下界合金相同）；
 *  - 韧性每件 4（合计 16，高于下界合金的 12）；
 *  - 击退抗性每件 0.1（10%，合计 40%，与下界合金相同）；
 *  - 耐久按件单给：1600 / 2400 / 2200 / 1900（不走材质基数 × 11/16/15/13，凑不出整数）。
 */
public final class StarRedArmor {
    /** 装备资源键：assets/starreddebris/equipment/star_red.json（层贴图由它指向）。 */
    public static final ResourceKey<EquipmentAsset> ASSET = ResourceKey.create(
            EquipmentAssets.ROOT_ID,
            Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "star_red"));

    public static final int HELMET_DURABILITY = 1600;
    public static final int CHESTPLATE_DURABILITY = 2400;
    public static final int LEGGINGS_DURABILITY = 2200;
    public static final int BOOTS_DURABILITY = 1900;

    public static final float TOUGHNESS = 4.0F;
    public static final float KNOCKBACK_RESISTANCE = 0.1F;

    /** 材质基数：每件的真实耐久在下面各 properties() 里用 durability(n) 覆盖，这里只影响别的配方推导。 */
    private static final int BASE_DURABILITY = 145;
    /** 附魔能力：与下界合金同级。 */
    private static final int ENCHANTMENT_VALUE = 15;

    public static final ArmorMaterial MATERIAL = new ArmorMaterial(
            BASE_DURABILITY,
            Map.of(
                    ArmorType.HELMET, 3,
                    ArmorType.CHESTPLATE, 8,
                    ArmorType.LEGGINGS, 6,
                    ArmorType.BOOTS, 3),
            ENCHANTMENT_VALUE,
            SoundEvents.ARMOR_EQUIP_IRON,
            TOUGHNESS,
            KNOCKBACK_RESISTANCE,
            StarRedDebris.STAR_RED_REPAIR_MATERIALS,
            ASSET);

    private StarRedArmor() {
    }

    public static Item.Properties helmet(Item.Properties properties) {
        return armor(properties, ArmorType.HELMET, HELMET_DURABILITY);
    }

    public static Item.Properties chestplate(Item.Properties properties) {
        return armor(properties, ArmorType.CHESTPLATE, CHESTPLATE_DURABILITY);
    }

    public static Item.Properties leggings(Item.Properties properties) {
        return armor(properties, ArmorType.LEGGINGS, LEGGINGS_DURABILITY);
    }

    public static Item.Properties boots(Item.Properties properties) {
        return armor(properties, ArmorType.BOOTS, BOOTS_DURABILITY);
    }

    /**
     * humanoidArmor 会按「材质基数 × 部位倍率」写耐久，之后再用 durability(n) 覆盖成指定的整数值。
     * 两处都写 DataComponents.MAX_DAMAGE，后写的生效。
     */
    private static Item.Properties armor(Item.Properties properties, ArmorType type, int durability) {
        return properties
                .humanoidArmor(MATERIAL, type)
                .durability(durability)
                .rarity(Rarity.RARE)
                .fireResistant();
    }

    /** 是不是本模组的星红护甲。 */
    public static boolean isArmor(ItemStack stack) {
        return !stack.isEmpty()
                && (stack.is(StarRedDebris.STAR_RED_HELMET.get())
                || stack.is(StarRedDebris.STAR_RED_CHESTPLATE.get())
                || stack.is(StarRedDebris.STAR_RED_LEGGINGS.get())
                || stack.is(StarRedDebris.STAR_RED_BOOTS.get()));
    }
}
