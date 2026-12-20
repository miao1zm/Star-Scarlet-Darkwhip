package com.starreddebris.crimson.item;

import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.block.SanmeiFireBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * 星红打火石（{@code starreddebris:crimson_flint_and_steel}）。
 *
 * <p>右键点击方块面：在点击面的相邻位置生成 <b>三昧真火</b>
 * （{@code starreddebris:sanmei_fire}），不是原版 {@code Blocks.FIRE}。
 * 放置前走 {@link SanmeiFireBlock#canPlaceAt}，悬空/下方是空气时直接失败。</p>
 *
 * <p>26.3 签名（javap 核对）：{@code Item#useOn(UseOnContext)}、
 * {@code ItemStack#hurtAndBreak(int, ServerLevel, ServerPlayer, Consumer<ItemStack>)}、
 * {@code UseOnContext#getClickedPos/getClickedFace/getItemInHand/getPlayer}。</p>
 */
public class CrimsonFlintAndSteelItem extends Item {
    public CrimsonFlintAndSteelItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        if (!SanmeiFireBlock.canPlaceAt(level, pos)) {
            return InteractionResult.FAIL;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        // flag 11 = 通知客户端 + 不做邻块更新（火焰自己不需要连锁）
        level.setBlock(pos, StarRedDebris.SANMEI_FIRE.get().defaultBlockState(), 11);
        level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F,
                level.getRandom().nextFloat() * 0.4F + 0.8F);
        if (context.getPlayer() instanceof ServerPlayer player && level instanceof ServerLevel serverLevel) {
            // 记录火源归属，供“灼烧吧”成就只发给点火者
            com.starreddebris.crimson.advancement.CrimsonAdvancements.setFireOwner(serverLevel, pos, player.getUUID());
            context.getItemInHand().hurtAndBreak(1, serverLevel, player, stack -> {
            });
        }
        return InteractionResult.SUCCESS;
    }
}
