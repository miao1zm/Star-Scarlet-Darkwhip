package com.starreddebris.crimson.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.monster.WeaverBirdEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

/**
 * 织火鸟渲染器：同一个 {@link CrimsonBirdModel}，用 {@link #scale} 缩到 0.55，
 * 贴图单独一张（{@code textures/entity/weaver_bird.png}，UV 布局与太阳鸟一致）。
 */
public class WeaverBirdRenderer extends MobRenderer<WeaverBirdEntity, SunBirdRenderState, CrimsonBirdModel> {
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "textures/entity/weaver_bird.png");

    private static final float SCALE = 0.55F;

    public WeaverBirdRenderer(EntityRendererProvider.Context context) {
        super(context, new CrimsonBirdModel(context.bakeLayer(CrimsonBirdModel.LAYER)), 0.7F);
    }

    @Override
    public SunBirdRenderState createRenderState() {
        return new SunBirdRenderState();
    }

    @Override
    public void extractRenderState(WeaverBirdEntity entity, SunBirdRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.flapPhase = entity.flapPhase(partialTick);
        state.wingSpread = 1.0F;
        state.tailPhase = entity.tailPhase(partialTick);
    }

    @Override
    public Identifier getTextureLocation(SunBirdRenderState state) {
        return TEXTURE;
    }

    @Override
    protected void scale(SunBirdRenderState state, PoseStack poseStack) {
        poseStack.scale(SCALE, SCALE, SCALE);
    }
}
