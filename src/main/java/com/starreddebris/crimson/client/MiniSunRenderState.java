package com.starreddebris.crimson.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** 太阳的渲染状态：自转角 + 呼吸缩放 + 浮动相位。 */
public class MiniSunRenderState extends EntityRenderState {
    /** 当前自转角度（度，含插值）。 */
    public float spin;
    /** 呼吸缩放倍率。 */
    public float pulse = 1.0F;
    /** 上下浮动量（格，用于上浮一点避免插进方块）。 */
    public float bob;
}
