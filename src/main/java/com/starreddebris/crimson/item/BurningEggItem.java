package com.starreddebris.crimson.item;

import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.block.SanmeiFireBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * 太阳鸟蛋（物品形态）。
 *
 * <p>26.3 的 {@code Item#inventoryTick(ItemStack, ServerLevel, Entity, EquipmentSlot)}
 * 是<b>服务端</b>回调（javap 核对），正好拿来当“随身火种”：</p>
 * <ul>
 *   <li>每 40 tick 给持有者点火 3 秒（{@link LivingEntity#igniteForSeconds(float)}）；</li>
 *   <li>每 100 tick 在脚下放一块三昧真火（仅在 {@link SanmeiFireBlock#canPlaceAt} 允许时）。</li>
 * </ul>
 */
public class BurningEggItem extends BlockItem {
    private static final int IGNITE_INTERVAL_TICKS = 40;
    private static final int FIRE_INTERVAL_TICKS = 100;

    public BurningEggItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        super.inventoryTick(stack, level, entity, slot);
        if (!(entity instanceof LivingEntity holder)) {
            return;
        }
        int tick = holder.tickCount;
        if (tick % IGNITE_INTERVAL_TICKS == 0) {
            holder.igniteForSeconds(3.0F);
            level.sendParticles(ParticleTypes.FLAME,
                    holder.getX(), holder.getY() + 1.0D, holder.getZ(),
                    4, 0.3D, 0.4D, 0.3D, 0.01D);
        }
        if (tick % FIRE_INTERVAL_TICKS == 0) {
            BlockPos feet = holder.blockPosition();
            if (SanmeiFireBlock.canPlaceAt(level, feet)) {
                level.setBlock(feet, StarRedDebris.SANMEI_FIRE.get().defaultBlockState(), 3);
            }
        }
    }
}
