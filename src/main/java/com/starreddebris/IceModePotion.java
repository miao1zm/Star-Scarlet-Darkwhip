package com.starreddebris;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import com.starreddebris.monster.IceFreezeEffect;

/**
 * 寒冰模式药水：创造模式专用测试道具，右键给自己上一次完整的寒冰状态。
 * 不消耗（方便反复测试）。
 */
public class IceModePotion extends Item {
    public static final int DURATION = 8 * 60 * 20;

    public IceModePotion(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide()) {
            player.addEffect(new MobEffectInstance(StarRedDebris.ICE_FREEZE, DURATION, 0), player);
        }
        ItemStack stack = player.getItemInHand(hand);
        return InteractionResult.SUCCESS.heldItemTransformedTo(stack);
    }

    /** 供断言使用。 */
    public static Class<?> effectType() {
        return IceFreezeEffect.class;
    }
}
