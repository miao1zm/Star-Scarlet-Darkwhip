package com.starreddebris.crimson.client;

import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.monster.SunBirdEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

/**
 * 太阳鸟渲染器（26.3 RenderState 体系）。
 *
 * <p>模型 {@link CrimsonBirdModel}（代码 LayerDefinition，128×128 贴图），
 * 渲染器只做三件事：{@link #createRenderState()} 造状态、{@link #extractRenderState}
 * 把拍翼相位/展开度/尾羽相位写进状态、{@link #getTextureLocation} 给贴图。
 * 尺寸由模型盒子和 {@code EntityType.sized} 对齐，不再用倍率硬撑。</p>
 */
public class SunBirdRenderer extends MobRenderer<SunBirdEntity, SunBirdRenderState, CrimsonBirdModel> {
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "textures/entity/sun_bird.png");

    public SunBirdRenderer(EntityRendererProvider.Context context) {
        super(context, new CrimsonBirdModel(context.bakeLayer(CrimsonBirdModel.LAYER)), 1.4F);
    }

    @Override
    public SunBirdRenderState createRenderState() {
        return new SunBirdRenderState();
    }

    @Override
    public void extractRenderState(SunBirdEntity entity, SunBirdRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.flapPhase = entity.flapPhase(partialTick);
        state.wingSpread = entity.wingSpread();
        state.tailPhase = entity.tailPhase(partialTick);
    }

    @Override
    public Identifier getTextureLocation(SunBirdRenderState state) {
        return TEXTURE;
    }
}
