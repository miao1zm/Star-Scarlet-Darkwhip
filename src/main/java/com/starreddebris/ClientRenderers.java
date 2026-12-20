package com.starreddebris;

import com.starreddebris.crimson.client.CrimsonBirdModel;
import com.starreddebris.crimson.client.MiniSunModel;
import com.starreddebris.crimson.client.MiniSunRenderer;
import com.starreddebris.crimson.client.SunBirdRenderer;
import com.starreddebris.crimson.client.WeaverBirdRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * 客户端注册（实体渲染器 + 模型层，只在客户端加载）。
 *
 * <p>26.3 分工：模型层走 {@code EntityRenderersEvent.RegisterLayerDefinitions}
 * （{@code registerLayerDefinition(ModelLayerLocation, Supplier<LayerDefinition>)}），
 * 渲染器走 {@code EntityRenderersEvent.RegisterRenderers.registerEntityRenderer(...)}。</p>
 */
public final class ClientRenderers {
    private ClientRenderers() {
    }

    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(StarRedDebris.TALISMAN_KEEPER.get(), TalismanKeeperRenderer::new);
        event.registerEntityRenderer(StarRedDebris.ICE_SPIKE.get(), IceSpikeRenderer::new);
        // 冰球用"投掷物 + 物品模型"渲染：贴图 = textures/item/ice_ball.png
        event.registerEntityRenderer(StarRedDebris.ICE_BALL_ENTITY.get(), ThrownItemRenderer::new);

        // ---- 1.5.0 暗红维度 ----
        event.registerEntityRenderer(StarRedDebris.SUN_BIRD.get(), SunBirdRenderer::new);
        event.registerEntityRenderer(StarRedDebris.WEAVER_BIRD.get(), WeaverBirdRenderer::new);
        // 十日：自定义实体 + 自定义模型（不再借用投掷物渲染）
        event.registerEntityRenderer(StarRedDebris.MINI_SUN.get(), MiniSunRenderer::new);
        event.registerEntityRenderer(StarRedDebris.METEOR.get(), ThrownItemRenderer::new);
    }

    /** 模型层定义：太阳鸟/织火鸟共用一套，太阳单独一套。 */
    public static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(CrimsonBirdModel.LAYER, CrimsonBirdModel::createBodyLayer);
        event.registerLayerDefinition(MiniSunModel.LAYER, MiniSunModel::createBodyLayer);
    }
}
