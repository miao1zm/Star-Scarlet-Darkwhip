package com.starreddebris.crimson.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/**
 * 太阳鸟 / 织火鸟的渲染状态（26.3 {@code EntityRenderState} 体系）。
 *
 * <p>渲染器在 {@code extractRenderState} 里把实体数据写进这里，模型在 {@code setupAnim}
 * 里只读这份状态，渲染阶段不再碰实体字段。</p>
 */
public class SunBirdRenderState extends LivingEntityRenderState {
    /** 翅膀拍打相位（tickCount + partialTick 乘角速度）。 */
    public float flapPhase;
    /** 翅膀展开程度：滑翔 1.0，俯冲收拢 0.25。 */
    public float wingSpread = 1.0F;
    /** 尾羽摆动相位。 */
    public float tailPhase;
}
