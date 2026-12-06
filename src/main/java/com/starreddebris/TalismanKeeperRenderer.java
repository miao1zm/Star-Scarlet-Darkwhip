package com.starreddebris;

import com.starreddebris.monster.TalismanKeeper;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.breeze.BreezeModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.BreezeRenderState;
import net.minecraft.resources.Identifier;

/**
 * 护符者渲染器：模型用原版旋风人（{@link ModelLayers#BREEZE}），
 * 贴图是本模组的冰蓝白色版本（{@code textures/entity/talisman_keeper.png}）。
 */
public class TalismanKeeperRenderer
        extends MobRenderer<TalismanKeeper, BreezeRenderState, BreezeModel> {
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "textures/entity/talisman_keeper.png");

    public TalismanKeeperRenderer(EntityRendererProvider.Context context) {
        super(context, new BreezeModel(context.bakeLayer(ModelLayers.BREEZE)), 0.5F);
    }

    @Override
    public BreezeRenderState createRenderState() {
        return new BreezeRenderState();
    }

    @Override
    public Identifier getTextureLocation(BreezeRenderState state) {
        return TEXTURE;
    }
}
