package com.starreddebris.crimson.mixin;

import com.starreddebris.crimson.CrimsonDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 火持久 Mixin —— 暗红维度核心机制（C 实现，PLAN §4 “火不自然熄灭”、§8.8）。
 *
 * <p>26.3 的目标方法已用 javap 核对（{@code build/javap2.txt}）：
 * {@code protected void tick(BlockState, ServerLevel, BlockPos, RandomSource)}。</p>
 *
 * <p>暗红维度内直接取消 {@code FireBlock.tick}：火不随机熄灭、不蔓延；
 * 玩家手动打掉仍然可以清除（PLAN §13-R13 已接受）。三昧真火
 * （{@code SanmeiFireBlock extends BaseFireBlock}）本身没有 tick，同样不会熄灭。</p>
 *
 * <p><b>Mixin 规范</b>：本类没有字段；注入方法必须是 {@code private}。
 * 之前踩过的 {@code InvalidMixinException: contains non-private static field}
 * 就是字段可见性造成的，这里从结构上避免。</p>
 */
@Mixin(FireBlock.class)
public class CrimsonFireMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void starreddebris$keepCrimsonFire(BlockState state, ServerLevel level, BlockPos pos,
                                               RandomSource random, CallbackInfo callback) {
        if (CrimsonDimension.isCrimson(level)) {
            callback.cancel();
        }
    }
}
