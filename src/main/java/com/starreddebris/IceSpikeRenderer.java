package com.starreddebris;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.starreddebris.monster.IceSpikeEntity;
import net.minecraft.client.model.effects.EvokerFangsModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EvokerFangsRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * 冰刺渲染器：直接用原版唤魔者尖牙的模型（{@link ModelLayers#EVOKER_FANGS}），
 * 只把贴图换成冰蓝色。要换外观就替换 {@code textures/entity/ice_spike.png}。
 */
public class IceSpikeRenderer extends EntityRenderer<IceSpikeEntity, EvokerFangsRenderState> {
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "textures/entity/ice_spike.png");

    private final EvokerFangsModel model;

    public IceSpikeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new EvokerFangsModel(context.bakeLayer(ModelLayers.EVOKER_FANGS));
    }

    @Override
    public EvokerFangsRenderState createRenderState() {
        return new EvokerFangsRenderState();
    }

    @Override
    public void extractRenderState(IceSpikeEntity entity, EvokerFangsRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.yRot = entity.getYRot();
        state.biteProgress = entity.getAnimationProgress(partialTick);
    }

    @Override
    public void submit(EvokerFangsRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
                       CameraRenderState camera) {
        if (state.biteProgress != 0.0F) {
            poseStack.pushPose();
            poseStack.rotateDegrees(Axis.YP, 90.0F - state.yRot);
            poseStack.scale(-1.0F, -1.0F, 1.0F);
            poseStack.translate(0.0F, -1.501F, 0.0F);
            collector.submitModel(this.model, state, poseStack, TEXTURE, state.lightCoords,
                    OverlayTexture.NO_OVERLAY, state.outlineColor);
            poseStack.popPose();
            super.submit(state, poseStack, collector, camera);
        }
    }
}
