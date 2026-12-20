package com.starreddebris.crimson;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.LivingEntity;

/**
 * 全模组唯一的一条 Boss 血条（固定 UUID）。
 *
 * <p>为什么不用每个实体一份 {@code ServerBossEvent}：客户端是按 <b>UUID</b> 认血条的。
 * 实体被卸载/重开世界后再生成一只新的太阳鸟时，新实体换了新的 UUID，
 * 旧的那条在客户端就永远没人来 remove —— 这就是“血条怎么都不消失、还能叠出好几条”的根因。
 * 这里改成固定 UUID 的单例事件：所有太阳鸟共用一条，任何清理路径都能用同一个对象
 * 给所有玩家发 remove 包。</p>
 *
 * <p>26.3 相关签名（javap 核对）：{@code ServerBossEvent(UUID, Component, BossBarColor, BossBarOverlay)}、
 * {@code addPlayer/removePlayer/removeAllPlayers/setVisible/setProgress}。</p>
 */
public final class CrimsonBossBar {
    /** 固定 UUID：跨存档、跨实体实例都指向同一条客户端血条。 */
    private static final UUID BAR_ID = UUID.nameUUIDFromBytes(
            "starreddebris:sun_bird_boss_bar".getBytes(StandardCharsets.UTF_8));

    /** 玩家能看到血条的最大距离（平方）。 */
    private static final double VIEW_RANGE_SQR = 96.0D * 96.0D;

    private static final ServerBossEvent EVENT = new ServerBossEvent(
            BAR_ID,
            Component.translatable("entity.starreddebris.sun_bird"),
            BossEvent.BossBarColor.RED,
            BossEvent.BossBarOverlay.PROGRESS);

    private CrimsonBossBar() {
    }

    static {
        // 26.3 的 ServerBossEvent 默认 visible=true；不主动关掉，isVisible() 兜底判断就失真
        EVENT.setVisible(false);
    }

    /** 供 {@code SunBirdEntity#getBossEvent()} 暴露同一条事件。 */
    public static ServerBossEvent event() {
        return EVENT;
    }

    /** 每 tick：推进度条 + 只把“同维度且在范围内”的玩家挂在血条上。 */
    public static void update(ServerLevel level, LivingEntity boss) {
        float max = boss.getMaxHealth();
        float progress = max <= 0.0F ? 0.0F : boss.getHealth() / max;
        EVENT.setProgress(Math.max(0.0F, Math.min(1.0F, progress)));
        if (!EVENT.isVisible()) {
            EVENT.setVisible(true);
        }
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            boolean track = boss.isAlive()
                    && player.level() == level
                    && player.distanceToSqr(boss) <= VIEW_RANGE_SQR;
            if (track) {
                EVENT.addPlayer(player);
            } else {
                EVENT.removePlayer(player);
            }
        }
    }

    /** 彻底清空：先隐藏再清玩家列表（客户端才会收到 remove 包）。 */
    public static void clear() {
        EVENT.setVisible(false);
        EVENT.removeAllPlayers();
    }

    /** 单个玩家退出（下线 / 换维度）。 */
    public static void clearFor(ServerPlayer player) {
        EVENT.removePlayer(player);
    }

    /** 兜底扫描用：血条是否还挂着。 */
    public static boolean isVisible() {
        return EVENT.isVisible();
    }
}
