package com.starreddebris.crimson.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.monster.MiniSunEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * 太阳渲染器（26.3 {@code EntityRenderer} + {@code EntityRenderState} + {@code SubmitNodeCollector}）。
 *
 * <p>自转/呼吸缩放都在 {@link #submit} 里对 PoseStack 施加，模型只有一个方块，
 * 因此和 {@code EndCrystalModel} 的“水晶底座”完全无关——底座不存在。</p>
 */
public class MiniSunRenderer extends EntityRenderer<MiniSunEntity, MiniSunRenderState> {
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "textures/entity/mini_sun.png");

    /** 模型是 12px 立方（0.75 格），×2.6 ≈ 1.95 格，比原版末影水晶（2.0 格）略大。 */
    private static final float RENDER_SCALE = 2.6F;
    /** 实体高度 2.6 的一半，放大后抬到体心。 */
    private static final float CENTER_Y = 1.3F;

    private final MiniSunModel model;

    public MiniSunRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new MiniSunModel(context.bakeLayer(MiniSunModel.LAYER));
    }

    @Override
    public MiniSunRenderState createRenderState() {
        return new MiniSunRenderState();
    }

    @Override
    public void extractRenderState(MiniSunEntity entity, MiniSunRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.spin = entity.getYRot() + partialTick * entity.spinSpeed();
        state.pulse = 1.0F + Mth.sin((entity.tickCount + partialTick) * 0.15F) * 0.07F;
        state.bob = Mth.sin((entity.tickCount + partialTick) * (float) MiniSunEntity.BOB_SPEED) * 0.05F;
    }

    @Override
    public void submit(MiniSunRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
                       CameraRenderState camera) {
        poseStack.pushPose();
        // 实体原点在脚底，方块模型以原点为中心：抬到实体体心
        poseStack.translate(0.0F, CENTER_Y + state.bob, 0.0F);
        poseStack.rotateDegrees(Axis.YP, state.spin);
        float scale = RENDER_SCALE * state.pulse;
        poseStack.scale(scale, scale, scale);
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        collector.submitModel(this.model, state, poseStack, TEXTURE, state.lightCoords,
                OverlayTexture.NO_OVERLAY, state.outlineColor);
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
}
