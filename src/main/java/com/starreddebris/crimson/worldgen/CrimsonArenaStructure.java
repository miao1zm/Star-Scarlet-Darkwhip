package com.starreddebris.crimson.worldgen;

import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.CrimsonDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.EndPodiumFeature;

/**
 * 主岛中央的祭坛 + 击杀后开启的返回门 —— 结构形状直接用原版 {@link EndPodiumFeature}。
 *
 * <p>26.3 的末地祭坛是 record {@code EndPodiumFeature(active)}，签名
 * {@code place(WorldGenLevel, ChunkGenerator, RandomSource, BlockPos)}（javap 核对）。
 * 字节码还原的形状：{@code origin} 下方半径 2.5 圆盘全基岩 + 半径 3.5 末地石环；
 * {@code origin} 这一层半径 3.5 是基岩环（“基岩围一圈”）、半径 2.5 内
 * {@code active} 时填 <b>原版 END_PORTAL</b>、{@code false} 时是空气；
 * 正中间另有 4 格高基岩柱 + 4 个火把。</p>
 *
 * <p><b>关键修复</b>：原版 {@code END_PORTAL} 方块自带“进末地”的传送逻辑，
 * 用它会把人送去末地。所以这里只用 {@code active=false} 拿结构，
 * 传送门方块换成模组自己的 {@code starreddebris:crimson_portal}，
 * 由 {@code CrimsonEvents#checkPortal} 统一送回主世界。</p>
 */
public final class CrimsonArenaStructure {
    private CrimsonArenaStructure() {
    }

    /** 祭坛结构原点：主岛顶面上一格（顶层的中心）。 */
    public static BlockPos origin() {
        return new BlockPos(0, CrimsonDimension.MAIN_TOP_Y + 1, 0);
    }

    /** 玩家从主世界进来的落点：祭坛外东南 5 格，站在岛面上。 */
    public static BlockPos arrivalPos() {
        return new BlockPos(5, CrimsonDimension.MAIN_TOP_Y + 1, 5);
    }

    /** 祭坛是否已经铺过（顶层半径 3.5 的基岩环上取 (3,0,0)）。 */
    public static boolean isAltarPresent(ServerLevel level) {
        return level.getBlockState(origin().offset(3, 0, 0)).is(Blocks.BEDROCK);
    }

    /** 返回门是否已经开（原点旁 1 格是模组的暗红传送门方块）。 */
    public static boolean isReturnPortalOpen(ServerLevel level) {
        return level.getBlockState(origin().offset(1, 0, 0)).is(StarRedDebris.CRIMSON_PORTAL.get());
    }

    /** 幂等：没有祭坛才铺（inactive 版，形状与原版末地祭坛完全一致）。 */
    public static boolean ensureAltar(ServerLevel level) {
        if (isAltarPresent(level)) {
            return false;
        }
        return placePodium(level);
    }

    /**
     * 清理原版末地门：旧存档/旧版本可能已经把 END_PORTAL 填在祭坛里，
     * 那种方块会把玩家直接送进末地。已击杀 → 换成本模组的返回门；
     * 未击杀 → 清成空气。
     *
     * @return 改动了几个方块
     */
    public static int sanitizeExitPortal(ServerLevel level, boolean bossDefeated) {
        BlockPos origin = origin();
        BlockState portal = StarRedDebris.CRIMSON_PORTAL.get().defaultBlockState()
                .setValue(com.starreddebris.crimson.block.CrimsonPortalBlock.AXIS, net.minecraft.core.Direction.Axis.Y);
        int changed = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx * dx + dz * dz > 6) {
                    continue;
                }
                BlockPos pos = origin.offset(dx, 0, dz);
                if (!level.getBlockState(pos).is(Blocks.END_PORTAL)) {
                    continue;
                }
                level.setBlock(pos, bossDefeated && !(dx == 0 && dz == 0) ? portal
                        : Blocks.AIR.defaultBlockState(), 3);
                changed++;
            }
        }
        return changed;
    }

    /**
     * 击杀太阳鸟后开返回门：先把祭坛重置成 inactive（顺带清掉任何原版末地门），
     * 再把圆形内盘（半径 2.5，中心留给基岩柱）换成模组的暗红传送门。
     */
    public static boolean openReturnPortal(ServerLevel level) {
        if (isReturnPortalOpen(level)) {
            return false;
        }
        // 祭坛被玩家拆掉就不再重建（也不补火把，杜绝刷火把机）：只在祭坛还在时开返回门
        if (!isAltarPresent(level)) {
            return false;
        }
        // 清掉内盘可能残留的原版末地门（只清盘内，不碰火把/装饰）
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx * dx + dz * dz > 6) {
                    continue;
                }
                BlockPos inner = origin().offset(dx, 0, dz);
                if (level.getBlockState(inner).is(net.minecraft.world.level.block.Blocks.END_PORTAL)) {
                    level.setBlock(inner, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        BlockPos origin = origin();
        BlockState portal = StarRedDebris.CRIMSON_PORTAL.get().defaultBlockState()
                .setValue(com.starreddebris.crimson.block.CrimsonPortalBlock.AXIS, net.minecraft.core.Direction.Axis.Y);
        int filled = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) {
                    continue; // 中心是 4 格基岩柱
                }
                if (dx * dx + dz * dz > 6) {
                    continue; // 半径 2.5 的圆盘
                }
                level.setBlock(origin.offset(dx, 0, dz), portal, 3);
                filled++;
            }
        }
        level.playSound(null, origin, SoundEvents.PORTAL_TRIGGER, SoundSource.BLOCKS, 1.0F, 0.8F);
        level.sendParticles(ParticleTypes.PORTAL, origin.getX() + 0.5, origin.getY() + 1.0,
                origin.getZ() + 0.5, 90, 2.0, 2.0, 2.0, 0.35);
        StarRedDebris.log("[crimson] 返回门已开启 @" + origin.toShortString() + " blocks=" + filled);
        return filled > 0;
    }

    /** 幂等包装。 */
    public static boolean ensureReturnPortal(ServerLevel level) {
        return isReturnPortalOpen(level) ? false : openReturnPortal(level);
    }

    /**
     * 清理旧版本在落点旁边生成的“回程门”（x≈10 一带）。
     * 只清离祭坛中心水平 4 格以外的暗红传送门方块，不会碰真正的返回门。
     *
     * @return 清掉几个方块
     */
    public static int sanitizeLegacyArrivalPortal(ServerLevel level) {
        BlockPos center = origin();
        int removed = 0;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -1; dy <= 3; dy++) {
                    BlockPos pos = arrivalPos().offset(dx, dy, dz);
                    if (!level.getBlockState(pos).is(StarRedDebris.CRIMSON_PORTAL.get())) {
                        continue;
                    }
                    double distSqr = pos.distSqr(center);
                    if (distSqr <= 16.0D) {
                        continue; // 属于祭坛返回门的范围
                    }
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    removed++;
                }
            }
        }
        return removed;
    }

    /** 只用 inactive 版拿结构形状：传送门方块由本模组自己填。 */
    private static boolean placePodium(ServerLevel level) {
        EndPodiumFeature podium = new EndPodiumFeature(false);
        boolean placed = podium.place(level, level.getChunkSource().getGenerator(),
                level.getRandom(), origin());
        if (placed) {
            StarRedDebris.log("[crimson] 末地式祭坛已铺好 @" + origin().toShortString());
        }
        return placed;
    }

    /** 鸟蛋放置点：基岩柱顶端（末影龙龙蛋的位置）。 */
    public static BlockPos eggPos() {
        return origin().above(EndPodiumFeature.PODIUM_PILLAR_HEIGHT);
    }

    /**
     * 把鸟蛋直接放到柱子顶端（照抄末影龙流程：先拿柱顶坐标，再放方块）。
     *
     * @return 放不下（被占）时返回 false，调用方退回掉物品
     */
    public static boolean placeEggOnAltar(ServerLevel level) {
        BlockPos pos = eggPos();
        if (!level.getBlockState(pos).isAir()) {
            return false;
        }
        level.setBlock(pos, StarRedDebris.BURNING_EGG.get().defaultBlockState(), 3);
        return true;
    }
}
