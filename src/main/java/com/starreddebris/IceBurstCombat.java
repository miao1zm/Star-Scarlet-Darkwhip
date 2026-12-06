package com.starreddebris;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

/**
 * 两条冰系锻造词条的战斗结算。
 *
 *  - {@code Flag.ICE_BURST}（冰晶）：命中在对手脚下铺 3×3 单层细雪 + 4 点寒冰伤害；
 *  - {@code Flag.ICE_BALL}（冰球）：命中在对手脚下铺 **3×3×3** 细雪柱（脚下必须有实体方块），
 *    并施加自定义寒冰状态（与护符者命中玩家的是同一个 effect），不加额外伤害。
 *
 * 与火系词条（火焰附加 / 火焰弹 / 恶魂之泪）互不排斥，各走各的监听器。
 */
public final class IceBurstCombat {
    private IceBurstCombat() {
    }

    /** 额外寒冰伤害（仅冰晶）。 */
    private static final float FROST_DAMAGE = 4.0F;
    /** 寒冰状态时长（tick）。 */
    private static final int FREEZE_TICKS = 200;
    /** 冰球的细雪柱高度。 */
    private static final int BALL_SNOW_HEIGHT = 3;

    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) {
            return;
        }
        ItemStack weapon = player.getMainHandItem();
        if (!Forging.canForge(weapon)) {
            return;
        }
        boolean burst = Forging.hasFlag(weapon, Forging.Flag.ICE_BURST);
        boolean ball = Forging.hasFlag(weapon, Forging.Flag.ICE_BALL);
        if (!burst && !ball) {
            return;
        }
        if (!(event.getTarget() instanceof LivingEntity target) || !(player.level() instanceof ServerLevel level)) {
            return;
        }

        if (ball) {
            boolean placed = powderSnowColumn(level, target, BALL_SNOW_HEIGHT);
            target.addEffect(new MobEffectInstance(StarRedDebris.ICE_FREEZE, FREEZE_TICKS, 0), player);
            StarRedDebris.log("[ice_ball] " + target.getName().getString()
                    + " 细雪柱=" + (placed ? "已生成" : "脚下无实体方块，跳过") + " 寒冰状态已施加");
            return;
        }

        // 冰晶：3×3 单层细雪，只填空气/可替换方块，不破坏原有地形
        BlockPos feet = target.blockPosition();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos pos = feet.offset(dx, 0, dz);
                BlockState state = level.getBlockState(pos);
                if (state.isAir() || state.canBeReplaced()) {
                    level.setBlock(pos, Blocks.POWDER_SNOW.defaultBlockState(), 3);
                }
            }
        }

        target.hurtServer(level, level.damageSources().indirectMagic(player, player), FROST_DAMAGE);
        target.addEffect(new MobEffectInstance(StarRedDebris.ICE_FREEZE, FREEZE_TICKS, 0), player);
        StarRedDebris.log("[ice_burst] " + target.getName().getString() + " 触发细雪+寒冰伤害");
    }

    /**
     * 以目标所在列为基准，向下最多 4 格找实体方块；找到就在它上面铺
     * {@code 3×3 × height} 的细雪柱。悬空（下方没有实体方块）时整条不铺。
     *
     * @return 是否铺了雪
     */
    private static boolean powderSnowColumn(ServerLevel level, LivingEntity target, int height) {
        BlockPos feet = target.blockPosition();
        BlockPos ground = null;
        for (int dy = 0; dy >= -4; dy--) {
            BlockPos pos = feet.offset(0, dy, 0);
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && !state.canBeReplaced()) {
                ground = pos;
                break;
            }
        }
        if (ground == null) {
            return false;
        }
        int baseY = ground.getY() + 1;
        boolean placed = false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy < height; dy++) {
                    BlockPos pos = new BlockPos(ground.getX() + dx, baseY + dy, ground.getZ() + dz);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || state.canBeReplaced()) {
                        level.setBlock(pos, Blocks.POWDER_SNOW.defaultBlockState(), 3);
                        placed = true;
                    }
                }
            }
        }
        return placed;
    }
}
