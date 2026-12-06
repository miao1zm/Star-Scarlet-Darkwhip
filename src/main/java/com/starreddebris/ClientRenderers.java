package com.starreddebris;

import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * 客户端注册（实体渲染器，只在客户端加载）。
 *
 * <p><b>刻意不注册任何 GUI 层 / 屏幕覆盖特效。</b>寒冰状态只保留纯粹的 MobEffect 效果，
 * 不做屏幕染色：之前的冰霜遮罩在部分显卡上会画成满屏绿色条纹，宁可没有边缘特效也不花屏。</p>
 */
public final class ClientRenderers {
    private ClientRenderers() {
    }

    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(StarRedDebris.TALISMAN_KEEPER.get(), TalismanKeeperRenderer::new);
        event.registerEntityRenderer(StarRedDebris.ICE_SPIKE.get(), IceSpikeRenderer::new);
        // 冰球用"投掷物 + 物品模型"渲染：贴图 = textures/item/ice_ball.png
        event.registerEntityRenderer(StarRedDebris.ICE_BALL_ENTITY.get(), ThrownItemRenderer::new);
    }
}
