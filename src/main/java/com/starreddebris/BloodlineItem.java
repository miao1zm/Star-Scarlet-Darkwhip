package com.starreddebris;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemInstance;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

/**
 * 星红血脉（鞭子）。
 *
 * 它**不在** {@code #minecraft:swords} 标签里：那条标签会把原版剑的整条附魔链
 * （锋利 / 火焰附加 / 耐久 / 横扫之刃 …）一起带过来，而这个模组的装备只能通过
 * 铸造台和专用附魔书获得强化。
 *
 * 但横扫要保留。NeoForge 的横扫判定是
 * {@code ItemStack.canPerformAction(ItemAbilities.SWORD_SWEEP)}，其默认实现只查
 * {@code ItemTags.SWORDS}；{@code Item} 实现了 {@code IItemExtension}，这里覆写这个方法
 * 显式放行横扫，于是「不入标签」和「能横扫」可以同时成立。
 *
 * 注意：这里不能用 {@code super.canPerformAction(...)} ——Java 里 {@code super.} 只查父类，
 * 不会调用接口的 default 方法。本物品不在任何能力标签里，其它能力本来就都是 false。
 */
public class BloodlineItem extends Item {
    public BloodlineItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean canPerformAction(ItemInstance stack, ItemAbility ability) {
        return ability == ItemAbilities.SWORD_SWEEP;
    }
}