package com.starreddebris;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;

/** 护符者：允许在细雪方块附近自然刷新。 */
public final class KeeperSpawnPlacements {
    private KeeperSpawnPlacements() {
    }

    public static void onRegisterSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(StarRedDebris.TALISMAN_KEEPER.get(),
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.WORLD_SURFACE,
                KeeperSpawnPlacements::canSpawnNearPowderSnow,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    /** 只认"脚下是细雪或旁边 2 格内有细雪"的落点。 */
    private static <T extends net.minecraft.world.entity.Entity> boolean canSpawnNearPowderSnow(
            EntityType<T> type, ServerLevelAccessor accessor, EntitySpawnReason reason,
            BlockPos pos, RandomSource random) {
        if (!SpawnPlacements.checkSpawnRules(type, accessor, reason, pos, random)) {
            return false;
        }
        if (accessor.getBlockState(pos.below()).is(Blocks.POWDER_SNOW)) {
            return true;
        }
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 1, 2))) {
            if (accessor.getBlockState(p).is(Blocks.POWDER_SNOW)) {
                return true;
            }
        }
        return false;
    }

    /** 未使用时也保持对 ServerLevel 的引用（调试用）。 */
    static ServerLevel levelOf(ServerLevelAccessor accessor) {
        return accessor == null ? null : (ServerLevel) accessor;
    }
}
