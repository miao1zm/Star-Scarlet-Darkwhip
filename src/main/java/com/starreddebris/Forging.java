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
        MENDING,

        /** ice_crystal: 3x3 powder snow under target + frost damage */
        ICE_BURST,

        /** 冰球：命中后在对手脚下铺 3×3×3 细雪，并附加寒冰状态（不加额外伤害）。 */
        ICE_BALL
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
        put(mat("starreddebris:ice_crystal", "starreddebris.forging.ice_crystal", 1, 2, 10, 0, 0, 1, List.of(), Flag.ICE_BURST));
        // 冰球：护符者 10% 掉落的战斗材料。材料本身不加数值，进的是 ICE_BALL 战斗 flag。
        // 没有这一行，冰球就只是「能放进材料槽」的普通物品 —— isMaterial 判 false，
        // 铸造台永远凑不出材料数，进度条自然一动不动。
        put(mat("starreddebris:ice_ball", "starreddebris.forging.ice_ball",
                0, 0, 0, 0, 0, 1, List.of(), Flag.ICE_BALL));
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

    /** 铸造台受理的装备：两把血脉武器 + 星红护甲四件套。 */
    public static boolean canForge(ItemStack stack) {
        return stack.is(StarRedDebris.STAR_RED_BLOODLINE.get())
                || stack.is(com.starreddebris.ore.DarkChain.DARK_BLOODLINE.get())
                || StarRedArmor.isArmor(stack);
    }

    /**
     * 护甲能吃的材料白名单：终誓追随（不死图腾 / 下界之星）与纯耐久向的金锭。
     * 其余材料全部带攻击 / 暴击 / 攻速 / 附魔 / 战斗 flag，属于「攻击向锻造」，护甲一口都不吃。
     */
    private static final Set<String> ARMOR_MATERIALS = Set.of(
            "minecraft:totem_of_undying",
            "minecraft:nether_star",
            "minecraft:gold_ingot");

    /** 这件材料能不能锻到这件装备上：武器全收，护甲只收白名单。 */
    public static boolean materialAllowed(ItemStack equipment, ItemStack materialStack) {
        if (!StarRedArmor.isArmor(equipment)) {
            return true;
        }
        return materialOf(materialStack)
                .map(material -> ARMOR_MATERIALS.contains(material.id()))
                .orElse(false);
    }

    /** 全部可锻造材料 id（供怪物随机锻造血脉等逻辑使用）。 */
    public static List<String> materialIdsAll() {
        return List.copyOf(MATERIALS.keySet());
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

    /** 把若干块材料锻进装备：追加记录 → 全量重算组件。护甲走另一套重算，避免属性被武器那套覆盖。 */
    public static void apply(ItemStack equipment, List<ItemStack> materialStacks, RegistryAccess registries) {
        List<String> ids = new ArrayList<>(materialIds(equipment));
        for (ItemStack stack : materialStacks) {
            if (!materialAllowed(equipment, stack)) {
                continue;
            }
            materialOf(stack).ifPresent(material -> ids.add(material.id()));
        }
        if (StarRedArmor.isArmor(equipment)) {
            rebuildArmor(equipment, ids, registries);
        } else {
            rebuild(equipment, ids, registries);
        }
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

        // 数值汇总词条：让 material.crit() 真正被消费（旧代码累加后丢弃）
        lore.add(Component.translatable("starreddebris.forging.stats",
                        fmt(StarRedDebris.BLOODLINE_BASE_DAMAGE + damage),
                        fmt(StarRedDebris.BLOODLINE_BASE_CRIT + crit),
                        fmt(finalSpeed))
                .withStyle(ChatFormatting.DARK_GRAY));

        // 词条 + 附魔光
        equipment.set(DataComponents.LORE, new ItemLore(lore));
        equipment.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);

        // 锻造记录
        writeMaterialIds(equipment, ids);
    }

    /**
     * 护甲专用重算：只动耐久上限、词条、附魔，**不碰 ATTRIBUTE_MODIFIERS**。
     *
     * 武器的 rebuild() 会把属性修饰符整体覆盖成「主手攻击 / 攻速 / 攻击距离」，
     * 直接套到护甲上会把护甲值、韧性、击退抗性一起抹掉。护甲的基础属性来自物品默认组件，
     * 锻造只往上叠耐久与终誓追随，所以这里刻意不重建属性。
     */
    private static void rebuildArmor(ItemStack equipment, List<String> ids, RegistryAccess registries) {
        int extraDurability = 0;
        int repair = 0;
        List<Component> lore = new ArrayList<>();
        EnumSet<Flag> flags = EnumSet.noneOf(Flag.class);

        for (String id : ids) {
            Material material = MATERIALS.get(id);
            if (material == null) {
                continue;
            }
            extraDurability += material.maxDamage();
            repair += material.repair();
            flags.addAll(material.flags());
            lore.add(Component.translatable(armorLabel(id)).withStyle(ChatFormatting.GRAY));
        }

        if (flags.contains(Flag.KEEP_ON_DEATH)) {
            lore.add(Component.translatable("starreddebris.forging.keepsake").withStyle(ChatFormatting.GOLD));
        }

        // 图腾 + 下界之星 = 经验修补：护甲上照样成立，叠加到已有附魔上（不覆盖玩家自己上的附魔）
        ItemEnchantments.Mutable enchantments = null;
        if (ids.contains("minecraft:totem_of_undying") && ids.contains("minecraft:nether_star")) {
            lore.add(Component.translatable("starreddebris.forging.keepsake.combo").withStyle(ChatFormatting.AQUA));
            Registry<Enchantment> registry = registries.lookupOrThrow(Registries.ENCHANTMENT);
            enchantments = new ItemEnchantments.Mutable(
                    equipment.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY));
            enchantments.set(registry.getOrThrow(Enchantments.MENDING), 1);
        }

        lore.add(Component.translatable("starreddebris.forging.slots", ids.size(), unlockedSlots(equipment))
                .withStyle(ChatFormatting.DARK_GRAY));

        // 耐久上限 = 物品默认耐久 + 材料加成（每次全量重算，所以不会叠加）
        int baseDurability = new ItemStack(equipment.getItem()).getMaxDamage();
        equipment.set(DataComponents.MAX_DAMAGE, baseDurability + extraDurability);
        if (repair > 0) {
            equipment.setDamageValue(Math.max(0, equipment.getDamageValue() - repair));
        }
        if (enchantments != null) {
            equipment.set(DataComponents.ENCHANTMENTS, enchantments.toImmutable());
        }

        equipment.set(DataComponents.LORE, new ItemLore(lore));
        equipment.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        writeMaterialIds(equipment, ids);
    }

    /** 护甲的词条用护甲口径（武器词条里写的攻击 / 攻速对护甲没意义）。 */
    private static String armorLabel(String id) {
        return switch (id) {
            case "minecraft:gold_ingot" -> "starreddebris.forging.armor.gold_ingot";
            case "minecraft:totem_of_undying" -> "starreddebris.forging.armor.totem_of_undying";
            case "minecraft:nether_star" -> "starreddebris.forging.armor.nether_star";
            default -> {
                Material material = MATERIALS.get(id);
                yield material != null ? material.label() : id;
            }
        };
    }

    /** 把材料 id 列表写回 CUSTOM_DATA（武器 / 护甲共用）。 */
    private static void writeMaterialIds(ItemStack equipment, List<String> ids) {
        CompoundTag tag = equipment.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        ListTag list = new ListTag();
        for (String id : ids) {
            list.add(StringTag.valueOf(id));
        }
        tag.put(TAG_MATERIALS, list);
        CustomData.set(DataComponents.CUSTOM_DATA, equipment, tag);
    }

    /**
     * 暴击倍率 =（基础暴击 16 + 材料暴击总和）/（基础攻击 8 + 材料攻击总和）。
     *
     * 旧实现写的是「16 + 已用槽位」，而 rebuild() 里累加的 material.crit() 完全没用上；
     * 因为已实现的前三种材料（原石/星红锭/钻石）恰好都是 +1 暴击，所以没暴露。
     * 一旦接上铁锭(+3)、下界合金锭(+4)、黑曜石(+6) 以及暴击为 0 的材料就会全错，
     * 因此改为按材料表求和。
     */
    public static float critMultiplier(ItemStack equipment) {
        double normal = StarRedDebris.BLOODLINE_BASE_DAMAGE + totalDamage(equipment);
        double critDamage = StarRedDebris.BLOODLINE_BASE_CRIT + totalCrit(equipment);
        if (normal <= 0) {
            return (float) (StarRedDebris.BLOODLINE_BASE_CRIT / StarRedDebris.BLOODLINE_BASE_DAMAGE);
        }
        // 暴击伤害不应低于普通攻击
        return (float) Math.max(1.0, critDamage / normal);
    }

    /** 材料暴击加成总和（与 totalDamage 对称，供 critMultiplier 与词条使用）。 */
    public static double totalCrit(ItemStack equipment) {
        double crit = 0;
        for (String id : materialIds(equipment)) {
            Material material = MATERIALS.get(id);
            if (material != null) {
                crit += material.crit();
            }
        }
        return crit;
    }

    /** 数值格式化：整数不带小数点，其余保留一位。 */
    private static String fmt(double value) {
        if (Math.abs(value - Math.rint(value)) < 1.0e-6) {
            return String.valueOf((long) Math.rint(value));
        }
        return String.format(java.util.Locale.ROOT, "%.1f", value);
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
