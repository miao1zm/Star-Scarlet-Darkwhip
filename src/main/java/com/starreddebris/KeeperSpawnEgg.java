package com.starreddebris;

import com.starreddebris.monster.TalismanKeeper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** 护符者刷怪蛋（26.3 的 SpawnEggItem 依赖 ENTITY_DATA 组件，这里直接自己实现，稳）。 */
public class KeeperSpawnEgg extends Item {
    public KeeperSpawnEgg(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        TalismanKeeper keeper = StarRedDebris.TALISMAN_KEEPER.get().create(server, EntitySpawnReason.SPAWN_ITEM_USE);
        if (keeper == null) {
            return InteractionResult.FAIL;
        }
        Player player = context.getPlayer();
        keeper.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                player == null ? 0.0F : player.getYRot(), 0.0F);
        keeper.setPersistenceRequired();
        keeper.setCityBox(null);
        server.addFreshEntity(keeper);
        return InteractionResult.SUCCESS;
    }
}
