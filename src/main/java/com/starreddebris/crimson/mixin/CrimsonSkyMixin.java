package com.starreddebris.crimson.mixin;

import com.starreddebris.crimson.CrimsonDimension;
import com.starreddebris.crimson.client.CrimsonClientState;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 天空 Mixin（PLAN §9.9，26.3 签名已 javap 核对）。
 *
 * <p>目标：{@code SkyRenderer#extractRenderState(ClientLevel, float, Camera, SkyRenderState)}，
 * 在 TAIL 处改写 {@code SkyRenderState.skyColor} 与 {@code starBrightness}。</p>
 *
 * <p>为什么必须注入而不是改数据包：{@code dimension_type/crimson.json} 的
 * {@code visual/sky_color} 是静态资源，击杀太阳鸟不会重新加载；状态由服务端
 * {@code crimson_state} payload 下发到 {@link CrimsonClientState}，这里每帧读取。</p>
 *
 * <p><b>Mixin 规范</b>：类里的字段必须全部 {@code private}，否则触发
 * {@code InvalidMixinException ... contains non-private static field}。</p>
 */
@Mixin(SkyRenderer.class)
public class CrimsonSkyMixin {
    /** 未击杀：暗红（与数据包的 #5A0A0A 一致，数据包已负责，这里只做兜底）。 */
    private static final Vector3f SKY_CRIMSON = new Vector3f(0.353F, 0.039F, 0.039F);
    /** 击杀后：深蓝（#061A3A）。 */
    private static final Vector3f SKY_DEFEATED = new Vector3f(0.024F, 0.102F, 0.227F);

    @Inject(method = "extractRenderState(Lnet/minecraft/client/multiplayer/ClientLevel;FLnet/minecraft/client/Camera;"
            + "Lnet/minecraft/client/renderer/state/level/SkyRenderState;)V", at = @At("TAIL"))
    private void starreddebris$applyCrimsonSky(ClientLevel level, float partialTick, Camera camera,
                                               SkyRenderState renderState, CallbackInfo callback) {
        if (level == null || renderState == null || !CrimsonDimension.isCrimson(level)) {
            return;
        }
        boolean defeated = CrimsonClientState.isBossDefeated();
        renderState.skyColor = defeated ? SKY_DEFEATED : SKY_CRIMSON;
        renderState.starBrightness = defeated ? 0.55F : 1.0F;
    }
}
