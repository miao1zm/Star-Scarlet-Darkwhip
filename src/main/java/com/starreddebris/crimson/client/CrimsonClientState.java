package com.starreddebris.crimson.client;

import com.starreddebris.crimson.CrimsonDimension;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * 客户端缓存的维度状态（B 壳 / C 逻辑，PLAN §9.9）。
 *
 * <p>客户端<b>不读存档</b>：只认服务端下发的 {@code CrimsonPayloads.State} 布尔。
 * 天空 Mixin 每帧都会读这里，所以字段是 {@code static volatile}。</p>
 */
public final class CrimsonClientState {
    private CrimsonClientState() {
    }

    /** 是否已击杀太阳鸟（决定天空深红 / 深蓝、星空亮度）。 */
    private static volatile boolean bossDefeated = false;

    public static boolean isBossDefeated() {
        return bossDefeated;
    }

    public static void setBossDefeated(boolean value) {
        bossDefeated = value;
    }

    /** 当前所在维度是否暗红维度（null 安全）。 */
    public static boolean levelIsCrimson(ClientLevel level) {
        return CrimsonDimension.isCrimson(level);
    }

    /** 断开连接 / 切换服务器时清状态，避免串档。 */
    public static void reset() {
        bossDefeated = false;
    }
}
