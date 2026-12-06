package com.starreddebris.monster;

import com.starreddebris.Forging;
import com.starreddebris.StarRedDebris;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.List;

/**
 * 火属性双倍克制：护符者受任何"火"相关的伤害时，伤害 ×2。
 *
 * <p>判定来源（任一满足即可）：</p>
 * <ul>
 *   <li>伤害类型属于 {@code #minecraft:is_fire}（火、岩浆、岩浆块、着火的实体等）</li>
 *   <li>受伤者自身在燃烧 / 在岩浆里</li>
 *   <li>直接命中物（箭/投射物）在燃烧，或弓带【火矢】</li>
 *   <li>攻击者主手武器带【火焰附加】</li>
 *   <li>攻击者主手武器用【烈焰弹】或【恶魂之泪】锻造过（{@link Forging#materialIds(ItemStack)}）</li>
 * </ul>
 */
public final class KeeperFireWeakness {
    /** 能被判定为"火属性"的锻造材料 id（与 {@link Forging} 的 MATERIALS 键一致）。 */
    private static final List<String> FIRE_FORGING_MATERIALS = List.of(
            "minecraft:fire_charge",     // 火焰弹
            "minecraft:blaze_powder",    // 烈焰粉
            "minecraft:ghast_tear");     // 恶魂之泪

    private KeeperFireWeakness() {
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof TalismanKeeper keeper)) {
            return;
        }
        if (!isFireAttack(event.getSource(), keeper)) {
            return;
        }
        float before = event.getAmount();
        event.setAmount(before * 2.0F);
        StarRedDebris.log("[护符者] 火属性克制触发：" + before + " → " + event.getAmount());
    }

    /** 公开给断言用：这把武器是否带火属性锻造材料。 */
    public static boolean isFireForged(ItemStack weapon) {
        List<String> materials = Forging.materialIds(weapon);
        for (String id : FIRE_FORGING_MATERIALS) {
            if (materials.contains(id)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isFireAttack(DamageSource source, TalismanKeeper keeper) {
        // 1) 原版火焰伤害类型（火 / 岩浆 / 岩浆块 / 燃烧）
        if (source.is(DamageTypeTags.IS_FIRE)) {
            return true;
        }
        // 2) 自身正在燃烧 / 泡在岩浆里
        if (keeper.isOnFire() || keeper.isInLava()) {
            return true;
        }
        // 3) 直接命中物在燃烧（燃烧的箭、火球等）
        Entity direct = source.getDirectEntity();
        if (direct != null && direct.isOnFire()) {
            return true;
        }
        // 4) 攻击者侧判定
        Entity attackerEntity = source.getEntity();
        if (attackerEntity instanceof LivingEntity attacker) {
            ItemStack weapon = attacker.getMainHandItem();
            // 4a) 火焰附加
            var fireAspect = keeper.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                    .getOrThrow(Enchantments.FIRE_ASPECT);
            if (EnchantmentHelper.getItemEnchantmentLevel(fireAspect, weapon) > 0) {
                return true;
            }
            // 4b) 火矢：带 Flame 的箭命中时一定在燃烧，已由上面的 isOnFire() 覆盖
            // 4c) 锻造材料：火焰弹 / 烈焰粉 / 恶魂之泪（Forging 存在 "starreddebris:forgings" 列表里）
            if (isFireForged(weapon)) {
                return true;
            }
            // 4d) 武器本身在燃烧（极少数情况）
            if (weapon.has(DataComponents.DAMAGE) && attacker.isOnFire()) {
                return true;
            }
        }
        return false;
    }
}
