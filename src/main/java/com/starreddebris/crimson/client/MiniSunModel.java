package com.starreddebris.crimson.client;

import com.starreddebris.StarRedDebris;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;

/**
 * 太阳模型：一颗 12×12×12 像素的实心方块（64×64 贴图，UV 从 (0,0) 起）。
 * 自转在渲染器里对 PoseStack 做，模型本身不带骨骼动画。
 */
public class MiniSunModel extends EntityModel<MiniSunRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "mini_sun"), "main");

    public MiniSunModel(ModelPart root) {
        super(root);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("core",
                CubeListBuilder.create().texOffs(0, 0).addBox(-6.0F, -6.0F, -6.0F, 12.0F, 12.0F, 12.0F),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(MiniSunRenderState state) {
        super.setupAnim(state);
        this.root().resetPose();
    }
}
