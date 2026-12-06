package com.starreddebris.monster;

import com.starreddebris.StarRedDebris;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

/**
 * 寒冰状态（ice_freeze）：8 分钟，行动迟缓 + 像在细雪里一样持续掉血。
 *
 * <p>解除条件（任一）：</p>
 * <ul>
 *   <li>贴着火把 / 营火 / 火 / 岩浆（效果立刻消失）</li>
 *   <li>穿了任意部位皮革护甲（掉血与减速都被豁免，直到脱下；效果本身保留到时间结束）</li>
 * </ul>
 */
public class IceFreezeEffect extends MobEffect {
    public static final Identifier SPEED_MODIFIER_ID =
            Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "ice_freeze_slow");

    public IceFreezeEffect() {
        super(MobEffectCategory.HARMFUL, 0x8FD8FF);
        this.addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_MODIFIER_ID, -0.5,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % 20 == 0;
    }

    @Override
    public boolean applyEffectTick(ServerLevel level, LivingEntity entity, int amplifier) {
        // 碰到任何火种 → 直接解除
        if (isNearHeat(entity)) {
            entity.removeEffect(StarRedDebris.ICE_FREEZE);
            return true;
        }
        // 任一件皮革护甲 → 立刻解除（移速 / FOV 立即恢复）
        if (hasLeatherArmor(entity)) {
            entity.removeEffect(StarRedDebris.ICE_FREEZE);
            return true;
        }
        entity.hurtServer(level, level.damageSources().freeze(), 1.0F);
        return true;
    }

    private static boolean isNearHeat(LivingEntity entity) {
        if (entity.isOnFire()) {
            return true;
        }
        BlockPos base = entity.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-2, -1, -2), base.offset(2, 2, 2))) {
            var state = entity.level().getBlockState(p);
            if (state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.LAVA)
                    || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)
                    || state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)
                    || state.is(Blocks.SOUL_TORCH) || state.is(Blocks.SOUL_WALL_TORCH)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasLeatherArmor(LivingEntity entity) {
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (stack.is(Items.LEATHER_HELMET) || stack.is(Items.LEATHER_CHESTPLATE)
                    || stack.is(Items.LEATHER_LEGGINGS) || stack.is(Items.LEATHER_BOOTS)) {
                return true;
            }
        }
        return false;
    }
}
