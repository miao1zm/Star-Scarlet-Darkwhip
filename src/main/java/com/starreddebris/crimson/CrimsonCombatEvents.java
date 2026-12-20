package com.starreddebris.crimson;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 暗红维度的战斗规则。
 *
 * <p>26.3 没有 {@code LivingAttackEvent}，等价的是 {@link LivingIncomingDamageEvent}</p>
 *
 * <p>创造/旁观玩家在暗红维度内对<b>所有</b>伤害免疫（太阳鸟、十日、三昧真火、高温都一样）。</p>
 */
public final class CrimsonCombatEvents {
    private CrimsonCombatEvents() {
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!isCreativeImmune(player.isCreative() || player.isSpectator(), player.level())) {
            return;
        }
        event.setCanceled(true);
    }

    /** 敌对生物能不能把这个玩家当目标（创造 / 旁观 / 已死亡 都不算）。 */
    public static boolean isTargetable(Player player) {
        return player != null && player.isAlive() && !player.isCreative() && !player.isSpectator();
    }

    /** 纯布尔重载（供断言测试直接调用）。 */
    public static boolean isTargetable(boolean creative, boolean spectator, boolean alive) {
        return alive && !creative && !spectator;
    }

    /** 纯逻辑：创造/旁观 + 在暗红维度内 → 免伤（供断言测试直接调用）。 */
    public static boolean isCreativeImmune(boolean creativeOrSpectator, Level level) {
        return isCreativeImmune(creativeOrSpectator, CrimsonDimension.isCrimson(level));
    }

    /** 纯布尔重载，断言测试可直接传 true/false。 */
    public static boolean isCreativeImmune(boolean creativeOrSpectator, boolean inCrimson) {
        return creativeOrSpectator && inCrimson;
    }
}