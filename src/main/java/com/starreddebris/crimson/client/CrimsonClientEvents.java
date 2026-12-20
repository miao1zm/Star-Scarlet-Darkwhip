package com.starreddebris.crimson.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 客户端侧的事件接线（PLAN §6.5）。
 *
 * <p>由 {@code StarRedDebris} 在客户端分支里调用 {@link #bootstrap()}：</p>
 * <ul>
 *   <li>击杀后把雾色调成深蓝（{@code ViewportEvent.ComputeFogColor}，26.3 已 javap 核对）；</li>
 *   <li>断开连接时清掉 {@link CrimsonClientState}，避免串档。</li>
 * </ul>
 *
 * <p>天空圆盘本身由 {@code com.starreddebris.crimson.mixin.CrimsonSkyMixin}
 * 注入 {@code SkyRenderer#extractRenderState} 改色。</p>
 */
public final class CrimsonClientEvents {
    private CrimsonClientEvents() {
    }

    /** 击杀后的深蓝配色（天空 + 雾一致）。 */
    private static final float SKY_RED = 0.024F;
    private static final float SKY_GREEN = 0.102F;
    private static final float SKY_BLUE = 0.227F;

    /** 客户端初始化入口。 */
    public static void bootstrap() {
        NeoForge.EVENT_BUS.addListener(CrimsonClientEvents::onComputeFogColor);
        NeoForge.EVENT_BUS.addListener(CrimsonClientEvents::onCameraAngles);
        NeoForge.EVENT_BUS.addListener(CrimsonClientEvents::onLoggingOut);
    }

    /** 击杀后雾色换深蓝（只在暗红维度、且已击杀时生效）。 */
    /** 玩家是否正站在星红传送门方块里（等待传送期间用于视角扭曲 + 红色雾气）。 */
    private static boolean inCrimsonPortal() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return false;
        }
        return minecraft.level.getBlockState(minecraft.player.blockPosition())
                .is(com.starreddebris.StarRedDebris.CRIMSON_PORTAL.get());
    }

    /** 原版下界传送门式视角扭曲（红色版）：镜头滚转 + 轻微偏摆。 */
    private static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!inCrimsonPortal()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        float phase = (minecraft.player.tickCount % 1000) * 0.25F;
        event.setRoll(event.getRoll() + (float) Math.sin(phase) * 12.0F);
        event.setYaw(event.getYaw() + (float) Math.sin(phase * 0.7F) * 2.5F);
        event.setPitch(event.getPitch() + (float) Math.cos(phase * 0.9F) * 1.5F);
    }

    private static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (inCrimsonPortal()) {
            // 传送等待期间：红色笼罩，和漩涡粒子/音效同步
            event.setRed(0.55F);
            event.setGreen(0.06F);
            event.setBlue(0.09F);
            return;
        }
        if (minecraft.level == null || !CrimsonClientState.levelIsCrimson(minecraft.level)) {
            return;
        }
        if (!CrimsonClientState.isBossDefeated()) {
            return;
        }
        event.setRed(SKY_RED);
        event.setGreen(SKY_GREEN);
        event.setBlue(SKY_BLUE);
    }

    /** 断开连接：清掉彩蛋状态，避免串档。 */
    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        CrimsonClientState.reset();
    }

    /** 收到剧情 payload 后弹出剧情屏幕（PLAN §9.7 主方案）。 */
    public static void openPoemScreen() {
        CrimsonPoemScreen.open();
    }
}
