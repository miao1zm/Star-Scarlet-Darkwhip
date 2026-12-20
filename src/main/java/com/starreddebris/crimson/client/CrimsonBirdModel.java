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
import net.minecraft.util.Mth;

/**
 * 鸟形模型（太阳鸟 / 织火鸟共用，26.3 代码模型 {@code LayerDefinition}）。
 *
 * <p>Java 版的实体模型不是 JSON：{@code models/entity/*.json} 在 Minecraft Java 里不存在，
 * 只有方块/物品模型才有 {@code elements}。所以“末影龙那种长身尖嘴”的造型由这里
 * 的 {@link CubeListBuilder} 盒子表实现，贴图 UV 必须与表一一对应（见
 * {@code tools/Make-CrimsonTextures.ps1} 里同一张表）。</p>
 *
 * <p>纹理布局 128×128（每块盒子的 texOffs / 尺寸）：</p>
 * <pre>
 * body       texOffs(0,0)    10×8×12
 * head       texOffs(44,0)    8×8×8
 * beak       texOffs(44,16)   4×4×8
 * crest      texOffs(0,36)    2×5×8
 * tail       texOffs(68,0)    6×3×10
 * left_wing  texOffs(0,52)   16×2×12
 * right_wing texOffs(0,68)   16×2×12
 * </pre>
 */
public class CrimsonBirdModel extends EntityModel<SunBirdRenderState> {
    /** 模型层注册键：{@code starreddebris:sun_bird#main}。 */
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "sun_bird"), "main");

    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart beak;
    private final ModelPart crest;
    private final ModelPart tail;
    private final ModelPart leftWing;
    private final ModelPart rightWing;

    public CrimsonBirdModel(ModelPart root) {
        super(root);
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.beak = this.head.getChild("beak");
        this.crest = this.head.getChild("crest");
        this.tail = this.body.getChild("tail");
        this.leftWing = this.body.getChild("left_wing");
        this.rightWing = this.body.getChild("right_wing");
    }

    /** 盒子表：改这里必须同步改贴图生成脚本。 */
    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(0, 0).addBox(-5.0F, -4.0F, -6.0F, 10.0F, 8.0F, 12.0F),
                PartPose.ZERO);
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(44, 0).addBox(-4.0F, -4.0F, -8.0F, 8.0F, 8.0F, 8.0F),
                PartPose.offset(0.0F, -3.0F, -6.0F));
        head.addOrReplaceChild("beak",
                CubeListBuilder.create().texOffs(44, 16).addBox(-2.0F, -2.0F, -8.0F, 4.0F, 4.0F, 8.0F),
                PartPose.offset(0.0F, 0.0F, -8.0F));
        head.addOrReplaceChild("crest",
                CubeListBuilder.create().texOffs(0, 36).addBox(-1.0F, -6.0F, -6.0F, 2.0F, 5.0F, 8.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("tail",
                CubeListBuilder.create().texOffs(68, 0).addBox(-3.0F, -1.0F, 0.0F, 6.0F, 3.0F, 10.0F),
                PartPose.offset(0.0F, 0.0F, 6.0F));
        body.addOrReplaceChild("left_wing",
                CubeListBuilder.create().texOffs(0, 52).addBox(0.0F, -1.0F, 0.0F, 16.0F, 2.0F, 12.0F),
                PartPose.offset(4.0F, -1.0F, 0.0F));
        body.addOrReplaceChild("right_wing",
                CubeListBuilder.create().texOffs(0, 68).addBox(-16.0F, -1.0F, 0.0F, 16.0F, 2.0F, 12.0F),
                PartPose.offset(-4.0F, -1.0F, 0.0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(SunBirdRenderState state) {
        super.setupAnim(state);
        float flap = Mth.sin(state.flapPhase) * 0.62F * state.wingSpread;
        this.leftWing.zRot = flap;
        this.rightWing.zRot = -flap;
        // 翼尖轻微上下错开，避免两片翅膀完全镜像
        this.leftWing.yRot = -0.08F;
        this.rightWing.yRot = 0.08F;
        this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
        this.head.xRot = -state.xRot * Mth.DEG_TO_RAD;
        this.beak.xRot = 0.06F + Mth.cos(state.flapPhase * 0.5F) * 0.05F;
        this.crest.xRot = -0.12F + Mth.sin(state.flapPhase) * 0.08F;
        this.tail.xRot = 0.18F + Mth.sin(state.tailPhase) * 0.12F;
        this.tail.yRot = Mth.cos(state.tailPhase * 0.7F) * 0.08F;
        this.body.xRot = 0.06F * Mth.cos(state.flapPhase);
    }
}
