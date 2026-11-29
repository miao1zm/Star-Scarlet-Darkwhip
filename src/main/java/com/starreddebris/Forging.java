package com.starreddebris;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * 锻造数据模型。
 *
 * 武器上只存「已经锻进去的材料 id 列表」（原版 CUSTOM_DATA，自动同步），
 * 所有数值/附魔都由这张表全量重算 —— 这样加材料、改数值都不用迁移存档。
 *
 * 材料表见 {@link #MATERIALS}；战斗类特殊效果用 {@link Flag} 标记，
 * 主类在伤害事件里按 flag 出手（爆炸/反胃/击退/落差/风暴等）。
 */
public final class Forging {
    public static final int BASE_SLOTS = 4;
    public static final int MAX_SLOTS = 7;
    /** 基础锻造时长：5s；每多占用一个槽位 +2s。 */
    public static final int BASE_DURATION_TICKS = 100;
    public static final int TICKS_PER_USED_SLOT = 40;

    private static final String TAG_MATERIALS = "starreddebris:forgings";
    private static final String TAG_HEADS = "starreddebris:head_slots";

    /** 战斗 / 掉落类特殊效果（数值类不在这里，直接是 Material 的字段）。 */
    public enum Flag {
        /** 爆炸攻击（火焰弹）：火多、炸方块多。 */
        EXPLOSION_FIRE,
        /** 爆炸攻击（恶魂之泪）：火少、炸方块更多。 */
        EXPLOSION_GHOST,
        /** 命中造成反胃 + 虚弱 5 秒。 */
        NAUSEA_WEAKNESS,
        /** 落差伤害（同重锤公式 ×0.9）。 */
        FALL_DAMAGE,
        /** 击退 I。 */
        KNOCKBACK_I,

        /** 红石：首级回收 I，生物头颅掉落 +10%。 */
        HEAD_BONUS,
        /** 图腾 / 下界之星：终誓追随，死亡不掉落。 */
        KEEP_ON_DEATH,
        /** 图腾 + 下界之星：经验修补。 */
        MENDING
    }

    public record EnchantSpec(ResourceKey<Enchantment> key, int level) {
    }

    /** 一种材料的全部贡献。speedMul 是攻速乘算（绿宝石速击），speedAdd 是加算。 */
    public record Material(String id, String label,
                           double damage, double crit,
                           int maxDamage, int repair,
                           double speedAdd, double speedMul,
                           List<EnchantSpec> enchantments,
                           Set<Flag> flags) {
    }

    private static final Map<String, Material> MATERIALS = new LinkedHashMap<>();

    static {
        put(mat("minecraft:cobblestone", "starreddebris.forging.cobblestone", 2, 1, 0, 10, 0, 1));
        put(mat("starreddebris:star_red_ingot", "starreddebris.forging.star_red_ingot",
                2, 1, 150, 0, -0.25, 1));
        put(mat("minecraft:diamond", "starreddebris.forging.diamond",
                2, 1, 673, 0, -0.25, 1, ench(Enchantments.SWEEPING_EDGE, 3)));
        put(mat("minecraft:emerald", "starreddebris.forging.emerald",
                0, 0, 200, 0, 0, 4.0 / 3.0, ench(Enchantments.LOOTING, 3)));
        put(mat("minecraft:iron_ingot", "starreddebris.forging.iron_ingot", 4, 3, 0, 0, 0, 1));
        put(mat("minecraft:gold_ingot", "starreddebris.forging.gold_ingot", 0, 0, 20, 0, -0.6, 1));
        put(mat("minecraft:redstone", "starreddebris.forging.redstone",
                0, 0, 0, 0, 0, 1, List.of(), Flag.HEAD_BONUS));
        put(mat("minecraft:blaze_powder", "starreddebris.forging.blaze_powder",
                0, 0, 150, 0, 0, 1, ench(Enchantments.FIRE_ASPECT, 2)));
        put(mat("minecraft:fire_charge", "starreddebris.forging.fire_charge",
                0, 0, 0, 0, 0, 1, List.of(), Flag.EXPLOSION_FIRE));
        put(mat("minecraft:netherite_ingot", "starreddebris.forging.netherite_ingot",
                6, 4, 0, 1360, 0, 1));
        put(mat("minecraft:obsidian", "starreddebris.forging.obsidian", 7, 6, 0, 300, 0, 1));
        put(mat("minecraft:crying_obsidian", "starreddebris.forging.crying_obsidian",
                7, 6, 300, 0, 0, 1, List.of(), Flag.NAUSEA_WEAKNESS));
        put(mat("minecraft:heavy_core", "starreddebris.forging.heavy_core",
                0, 0, 0, 0, 0, 1, List.of(), Flag.FALL_DAMAGE));
        put(mat("minecraft:breeze_rod", "starreddebris.forging.breeze_rod",
                0, 0, 50, 0, 0, 1, ench(Enchantments.KNOCKBACK, 1), Flag.KNOCKBACK_I));
        put(mat("minecraft:ghast_tear", "starreddebris.forging.ghast_tear",
                0, 0, 0, 0, 0, 1, List.of(), Flag.EXPLOSION_GHOST));
        put(mat("minecraft:quartz_block", "starreddebris.forging.quartz_block",
                3, 0, 0, 0, 0, 1, ench(Enchantments.SHARPNESS, 2)));
        put(mat("minecraft:totem_of_undying", "starreddebris.forging.totem_of_undying",
                0, 0, 0, 0, 0, 1, List.of(), Flag.KEEP_ON_DEATH));
        put(mat("minecraft:nether_star", "starreddebris.forging.nether_star",
                0, 0, 0, 0, 0, 1, List.of(), Flag.KEEP_ON_DEATH));
    }

    private static Material mat(String id, String label, double damage, double crit,
                                int maxDamage, int repair, double speedAdd, double speedMul) {
        return new Material(id, label, damage, crit, maxDamage, repair, speedAdd, speedMul, List.of(), Set.of());
    }

    private static Material mat(String id, String label, double damage, double crit,
                                int maxDamage, int repair, double speedAdd, double speedMul,
                                List<EnchantSpec> enchantments) {
        return new Material(id, label, damage, crit, maxDamage, repair, speedAdd, speedMul, enchantments, Set.of());
    }

    private static Material mat(String id, String label, double damage, double crit,
                                int maxDamage, int repair, double speedAdd, double speedMul,
                                List<EnchantSpec> enchantments, Flag... flags) {
        return new Material(id, label, damage, crit, maxDamage, repair, speedAdd, speedMul,
                enchantments, flags.length == 0 ? Set.of() : Set.of(flags));
    }

    private static List<EnchantSpec> ench(ResourceKey<Enchantment> key, int level) {
        return List.of(new EnchantSpec(key, level));
    }

    private static void put(Material material) {
        MATERIALS.put(material.id(), material);
    }

    private Forging() {
    }

    // ---- 查询 ----

    public static boolean canForge(ItemStack stack) {
        return stack.is(StarRedDebris.STAR_RED_BLOODLINE.get());
    }

    public static Optional<Material> materialOf(ItemStack materialStack) {
        if (materialStack.isEmpty()) {
            return Optional.empty();
        }
        Identifier id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(materialStack.getItem());
        return Optional.ofNullable(MATERIALS.get(id.toString()));
    }

    public static boolean isMaterial(ItemStack materialStack) {
        return materialOf(materialStack).isPresent();
    }

    /** 这把武器里是否已经锻过同一种材料（每种材料只能锻一次）。 */
    public static boolean hasMaterial(ItemStack equipment, ItemStack materialStack) {
        return materialOf(materialStack)
                .map(material -> materialIds(equipment).contains(material.id()))
                .orElse(false);
    }

    public static int usedSlots(ItemStack equipment) {
        return materialIds(equipment).size();
    }

    public static int headSlots(ItemStack equipment) {
        CustomData data = equipment.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        return data.isEmpty() ? 0 : data.copyTag().getIntOr(TAG_HEADS, 0);
    }

    /** 已解锁槽位 = 4 + 头颅数，上限 7。 */
    public static int unlockedSlots(ItemStack equipment) {
        return Math.min(MAX_SLOTS, BASE_SLOTS + headSlots(equipment));
    }

    public static int durationFor(ItemStack equipment) {
        return BASE_DURATION_TICKS + TICKS_PER_USED_SLOT * usedSlots(equipment);
    }

    public static int baseDuration() {
        return BASE_DURATION_TICKS;
    }

    public static List<String> materialIds(ItemStack equipment) {
        CustomData data = equipment.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        if (data.isEmpty()) {
            return List.of();
        }
        ListTag list = data.copyTag().getListOrEmpty(TAG_MATERIALS);
        List<String> out = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            out.add(list.getStringOr(i, ""));
        }
        return out;
    }

    /** 锻造效果标记（含「图腾 + 下界之星 = 经验修补」「核心 + 风棒 = 风暴」这类组合）。 */
    public static Set<Flag> flags(ItemStack equipment) {
        List<String> ids = materialIds(equipment);
        EnumSet<Flag> set = EnumSet.noneOf(Flag.class);
        for (String id : ids) {
            Material material = MATERIALS.get(id);
            if (material != null) {
                set.addAll(material.flags());
            }
        }
        if (ids.contains("minecraft:totem_of_undying") && ids.contains("minecraft:nether_star")) {
            set.add(Flag.MENDING);
        }

        return set;
    }

    public static boolean hasFlag(ItemStack equipment, Flag flag) {
        return flags(equipment).contains(flag);
    }

    /** 给武器追加头颅解锁位（每颗头颅 +1 槽，上限 7）。 */
    public static void addHeadSlots(ItemStack equipment, int amount) {
        if (amount <= 0) {
            return;
        }
        CompoundTag tag = equipment.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        int next = Math.min(MAX_SLOTS - BASE_SLOTS, tag.getIntOr(TAG_HEADS, 0) + amount);
        tag.putInt(TAG_HEADS, next);
        CustomData.set(DataComponents.CUSTOM_DATA, equipment, tag);
    }

    /** 把若干块材料锻进装备：追加记录 → 全量重算组件。 */
    public static void apply(ItemStack equipment, List<ItemStack> materialStacks, RegistryAccess registries) {
        List<String> ids = new ArrayList<>(materialIds(equipment));
        for (ItemStack stack : materialStacks) {
            materialOf(stack).ifPresent(material -> ids.add(material.id()));
        }
        rebuild(equipment, ids, registries);
    }

    private static void rebuild(ItemStack equipment, List<String> ids, RegistryAccess registries) {
        double damage = 0;
        double crit = 0;
        double speedAdd = 0;
        double speedMul = 1;
        int maxDamage = 0;
        int repair = 0;
        List<Component> lore = new ArrayList<>();
        Map<ResourceKey<Enchantment>, Integer> enchantments = new LinkedHashMap<>();
        EnumSet<Flag> flags = EnumSet.noneOf(Flag.class);

        for (String id : ids) {
            Material material = MATERIALS.get(id);
            if (material == null) {
                continue;
            }
            damage += material.damage();
            crit += material.crit();
            speedAdd += material.speedAdd();
            speedMul *= material.speedMul();
            maxDamage += material.maxDamage();
            repair += material.repair();
            flags.addAll(material.flags());
            for (EnchantSpec spec : material.enchantments()) {
                enchantments.merge(spec.key(), spec.level(), Math::max);
            }
            lore.add(Component.translatable(material.label()).withStyle(ChatFormatting.GRAY));
        }

        if (flags.contains(Flag.KEEP_ON_DEATH)) {
            lore.add(Component.translatable("starreddebris.forging.keepsake").withStyle(ChatFormatting.GOLD));
        }
        if (ids.contains("minecraft:totem_of_undying") && ids.contains("minecraft:nether_star")) {
            lore.add(Component.translatable("starreddebris.forging.keepsake.combo").withStyle(ChatFormatting.AQUA));
            enchantments.put(Enchantments.MENDING, 1);
        }
        // 沉重核心 + 风棒 = 原版风爆附魔（词条/光效/触发全走原版）
        if (ids.contains("minecraft:heavy_core") && ids.contains("minecraft:breeze_rod")) {
            enchantments.merge(Enchantments.WIND_BURST, 3, Math::max);
        }

        lore.add(Component.translatable("starreddebris.forging.slots", ids.size(), unlockedSlots(equipment))
                .withStyle(ChatFormatting.DARK_GRAY));

        // 耐久上限 + 立刻修复
        equipment.set(DataComponents.MAX_DAMAGE, StarRedDebris.BLOODLINE_BASE_DURABILITY + maxDamage);
        if (repair > 0) {
            equipment.setDamageValue(Math.max(0, equipment.getDamageValue() - repair));
        }

        // 攻击 / 攻速 / 攻击距离
        double baseSpeed = 4.0;
        double finalSpeed = (baseSpeed + speedAdd) * speedMul;
        ItemAttributeModifiers modifiers = ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID,
                                StarRedDebris.BLOODLINE_BASE_DAMAGE_MODIFIER + damage,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,
                        new AttributeModifier(Item.BASE_ATTACK_SPEED_ID,
                                finalSpeed - baseSpeed,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ENTITY_INTERACTION_RANGE,
                        new AttributeModifier(StarRedDebris.BLOODLINE_REACH_ID,
                                StarRedDebris.BLOODLINE_REACH_MODIFIER,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
        equipment.set(DataComponents.ATTRIBUTE_MODIFIERS, modifiers);

        // 附魔（横扫之刃 / 抢夺 / 火焰附加 / 锋利 / 经验修补）
        if (!enchantments.isEmpty()) {
            Registry<Enchantment> registry = registries.lookupOrThrow(Registries.ENCHANTMENT);
            ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
            for (Map.Entry<ResourceKey<Enchantment>, Integer> entry : enchantments.entrySet()) {
                Holder.Reference<Enchantment> holder = registry.getOrThrow(entry.getKey());
                mutable.set(holder, entry.getValue());
            }
            equipment.set(DataComponents.ENCHANTMENTS, mutable.toImmutable());
        }

        // 词条 + 附魔光
        equipment.set(DataComponents.LORE, new ItemLore(lore));
        equipment.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);

        // 锻造记录
        CompoundTag tag = equipment.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        ListTag list = new ListTag();
        for (String id : ids) {
            list.add(StringTag.valueOf(id));
        }
        tag.put(TAG_MATERIALS, list);
        CustomData.set(DataComponents.CUSTOM_DATA, equipment, tag);
    }

    /** 暴击倍率：让暴击伤害 = 16 + 已用槽位（每块材料只 +1 暴击）。 */
    public static float critMultiplier(ItemStack equipment) {
        int n = Math.min(usedSlots(equipment), MAX_SLOTS);
        double normal = StarRedDebris.BLOODLINE_BASE_DAMAGE + totalDamage(equipment);
        if (normal <= 0) {
            return 2.0F;
        }
        return (float) ((StarRedDebris.BLOODLINE_BASE_CRIT + n) / normal);
    }

    public static double totalDamage(ItemStack equipment) {
        double damage = 0;
        for (String id : materialIds(equipment)) {
            Material material = MATERIALS.get(id);
            if (material != null) {
                damage += material.damage();
            }
        }
        return damage;
    }
}
