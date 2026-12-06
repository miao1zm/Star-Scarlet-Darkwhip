package com.starreddebris;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.commands.Commands;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * /starreddebris selftest —— 服务端一键跑核心逻辑断言。
 *
 * 为什么不是 GameTest：本机 maven.neoforged.net 不可达、NeoForm 管线跑不起来，
 * runGameTestServer 无法启动；这里改成「进游戏执行一条命令」，同样全自动、可重复，
 * 结果同时回聊天栏和日志（[starreddebris][selftest] PASS/FAIL）。
 */
public final class SelfTestCommand {
    private SelfTestCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("starreddebris")
                .then(Commands.literal("selftest").executes(ctx -> {
                    List<String> lines = run(ctx.getSource().registryAccess());
                    for (String line : lines) {
                        ctx.getSource().sendSuccess(() -> Component.literal(line), false);
                        StarRedDebris.log(line);
                    }
                    return 1;
                })));
    }

    /** 全部断言；返回 PASS/FAIL 行。 */
    public static List<String> run(RegistryAccess registries) {
        List<String> out = new ArrayList<>();
        try {
            caseForge(registries, out);
            caseDuplicate(registries, out);
            caseSlots(registries, out);
            caseCombos(registries, out);
            caseEnchant(registries, out);
            // 黑暗系列（矿石注册 / 黑暗血脉数值 / 铁砧双向 / 进度与配方注册）
            out.addAll(com.starreddebris.ore.DarkChainSelfTest.run(registries));
        } catch (Throwable t) {
            out.add("FAIL exception: " + t);
        }
        return out;
    }

    private static void check(List<String> out, String name, boolean ok, String detail) {
        out.add((ok ? "PASS " : "FAIL ") + name + (detail.isEmpty() ? "" : " | " + detail));
    }

    private static ItemStack bloodline() {
        return new ItemStack(StarRedDebris.STAR_RED_BLOODLINE.get());
    }

    /** 铁锭：攻击 +4 / 暴击 +3；词条、耐久上限、槽位计数都要对。 */
    private static void caseForge(RegistryAccess registries, List<String> out) {
        ItemStack weapon = bloodline();
        Forging.apply(weapon, List.of(new ItemStack(Items.IRON_INGOT)), registries);
        double damage = Forging.totalDamage(weapon);
        int used = Forging.usedSlots(weapon);
        int maxDamage = weapon.getOrDefault(DataComponents.MAX_DAMAGE, 0);
        check(out, "forge.iron.damage", Math.abs(damage - 4.0) < 1e-6, "totalDamage=" + damage);
        check(out, "forge.iron.usedSlots", used == 1, "used=" + used);
        check(out, "forge.iron.maxDamage", maxDamage == StarRedDebris.BLOODLINE_BASE_DURABILITY,
                "maxDamage=" + maxDamage);
        check(out, "forge.iron.glint", Boolean.TRUE.equals(weapon.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE)),
                "glint=" + weapon.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE));
        check(out, "forge.iron.lore", weapon.get(DataComponents.LORE) != null, "lore present");

        // 暴击必须来自材料表的 crit 总和（旧实现误用「已用槽位数」，铁锭 +3 会被算成 +1）
        double totalCrit = Forging.totalCrit(weapon);
        check(out, "forge.iron.totalCrit", Math.abs(totalCrit - 3.0) < 1e-6, "totalCrit=" + totalCrit);

        double expectedCrit = (StarRedDebris.BLOODLINE_BASE_CRIT + totalCrit)
                / (StarRedDebris.BLOODLINE_BASE_DAMAGE + damage);
        check(out, "forge.iron.critMultiplier",
                Math.abs(Forging.critMultiplier(weapon) - expectedCrit) < 1e-4,
                "crit=" + Forging.critMultiplier(weapon) + " expected=" + expectedCrit);

        // 暴击为 0 的材料不能凭空加暴击（绿宝石 +200 耐久 / 速击 / 抢夺 III）
        ItemStack emeraldWeapon = bloodline();
        Forging.apply(emeraldWeapon, List.of(new ItemStack(Items.EMERALD)), registries);
        check(out, "forge.emerald.totalCrit", Math.abs(Forging.totalCrit(emeraldWeapon)) < 1e-6,
                "totalCrit=" + Forging.totalCrit(emeraldWeapon));
        check(out, "forge.emerald.critMultiplier",
                Math.abs(Forging.critMultiplier(emeraldWeapon) - 2.0F) < 1e-4,
                "crit=" + Forging.critMultiplier(emeraldWeapon) + " expected=2.0");
    }

    /** 同类材料只能一次：hasMaterial 必须拦截第二次。 */
    private static void caseDuplicate(RegistryAccess registries, List<String> out) {
        ItemStack weapon = bloodline();
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        check(out, "dup.before", !Forging.hasMaterial(weapon, iron), "fresh weapon");
        Forging.apply(weapon, List.of(iron), registries);
        check(out, "dup.after", Forging.hasMaterial(weapon, iron), "iron applied once");
        ItemStack second = new ItemStack(Items.IRON_INGOT);
        check(out, "dup.blocked", Forging.hasMaterial(weapon, second), "second iron must be rejected by menu");
        check(out, "dup.otherMaterialAllowed", !Forging.hasMaterial(weapon, new ItemStack(Items.DIAMOND)),
                "diamond still allowed");
    }

    /** 头颅：+1 解锁位，封顶 7。 */
    private static void caseSlots(RegistryAccess registries, List<String> out) {
        ItemStack weapon = bloodline();
        check(out, "slots.default", Forging.unlockedSlots(weapon) == Forging.BASE_SLOTS,
                "unlocked=" + Forging.unlockedSlots(weapon));
        Forging.addHeadSlots(weapon, 1);
        check(out, "slots.plusOne", Forging.unlockedSlots(weapon) == 5,
                "unlocked=" + Forging.unlockedSlots(weapon));
        Forging.addHeadSlots(weapon, 10);
        check(out, "slots.cap", Forging.unlockedSlots(weapon) == Forging.MAX_SLOTS,
                "unlocked=" + Forging.unlockedSlots(weapon));
    }

    /** 组合效果：核心+风棒=原版风爆附魔，图腾+下界之星=经验修补。 */
    private static void caseCombos(RegistryAccess registries, List<String> out) {
        ItemStack storm = bloodline();
        Forging.apply(storm, List.of(new ItemStack(Items.HEAVY_CORE)), registries);
        check(out, "combo.windBurst.notYet", windBurstLevel(storm, registries) == 0, "core only");
        Forging.apply(storm, List.of(new ItemStack(Items.BREEZE_ROD)), registries);
        check(out, "combo.windBurst", windBurstLevel(storm, registries) >= 1,
                "level=" + windBurstLevel(storm, registries));
        check(out, "combo.storm.fallDamage", Forging.hasFlag(storm, Forging.Flag.FALL_DAMAGE), "core flag");

        ItemStack bound = bloodline();
        Forging.apply(bound, List.of(new ItemStack(Items.TOTEM_OF_UNDYING),
                new ItemStack(Items.NETHER_STAR)), registries);
        check(out, "combo.keepOnDeath", Forging.hasFlag(bound, Forging.Flag.KEEP_ON_DEATH), "totem/star");
        check(out, "combo.mending", Forging.hasFlag(bound, Forging.Flag.MENDING), "totem + star");
    }

    private static int windBurstLevel(ItemStack stack, RegistryAccess registries) {
        ItemEnchantments enchants = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        var holder = registries.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.WIND_BURST);
        return enchants.getLevel(holder);
    }

    /** 附魔组件：钻石 → 横扫之刃 III。 */
    private static void caseEnchant(RegistryAccess registries, List<String> out) {
        ItemStack weapon = bloodline();
        Forging.apply(weapon, List.of(new ItemStack(Items.DIAMOND)), registries);
        ItemEnchantments enchants = weapon.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        var holder = registries.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.SWEEPING_EDGE);
        check(out, "enchant.sweeping3", enchants.getLevel(holder) == 3,
                "level=" + enchants.getLevel(holder));
        check(out, "enchant.maxDamage", weapon.getOrDefault(DataComponents.MAX_DAMAGE, 0)
                == StarRedDebris.BLOODLINE_BASE_DURABILITY + 673,
                "maxDamage=" + weapon.getOrDefault(DataComponents.MAX_DAMAGE, 0));
    }
}
