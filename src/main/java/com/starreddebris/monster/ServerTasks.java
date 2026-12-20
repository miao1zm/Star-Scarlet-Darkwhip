package com.starreddebris.monster;

import com.starreddebris.StarRedDebris;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 服务端轻量任务表：延迟执行 + 冰球/冰刺投放。
 *
 * <p>没有引入新的调度机制，靠 {@code ServerTickEvent.Post} 每 tick 驱动一次。</p>
 */
public final class ServerTasks {
    private static final List<ScheduledTask> TASKS = new ArrayList<>();

    private ServerTasks() {
    }

    public static void schedule(Runnable task, int delayTicks) {
        TASKS.add(new ScheduledTask(task, Math.max(1, delayTicks)));
    }

    public static void tick() {
        if (TASKS.isEmpty()) {
            return;
        }
        // 任务体里可能会再 schedule（陨石波、冰刺场），直接迭代原表会抛
        // ConcurrentModificationException 并把服务端 tick 打崩 —— 这里先拷贝一份再跑。
        List<ScheduledTask> snapshot = new ArrayList<>(TASKS);
        TASKS.clear();
        for (ScheduledTask task : snapshot) {
            if (--task.delay <= 0) {
                task.runnable.run();
            } else {
                TASKS.add(task);
            }
        }
    }

    public static void clear() {
        TASKS.clear();
    }

    /** 服务器关闭/退出存档时清空残留延迟任务，避免旧 ServerLevel 闭包在下一个存档执行。 */
    public static void onServerStopping(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        clear();
    }

    public static int pendingTasks() {
        return TASKS.size();
    }

    /** 生成一根冰刺实体。 */
    public static void spawnSpike(ServerLevel level, double x, double y, double z) {
        IceSpikeEntity spike = StarRedDebris.ICE_SPIKE.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (spike == null) {
            return;
        }
        spike.snapTo(x, y, z, 0.0F, 0.0F);
        level.addFreshEntity(spike);
    }

    /** 5x5 一圈尖刺（技能 1 近距离）。 */
    public static void spikeField(ServerLevel level, BlockPos center) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int x = center.getX() + dx;
                int z = center.getZ() + dz;
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
                int delay = Math.max(Math.abs(dx), Math.abs(dz));
                schedule(() -> spawnSpike(level, x + 0.5, y, z + 0.5), 1 + delay);
            }
        }
    }

    /** 沿方向每隔一格一根冰刺，共 length 根（技能 1 远距离）。 */
    public static void spikeLine(ServerLevel level, Vec3 from, Vec3 direction, int length) {
        for (int i = 1; i <= length; i++) {
            Vec3 at = from.add(direction.scale(i));
            int x = (int) Math.floor(at.x);
            int z = (int) Math.floor(at.z);
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
            schedule(() -> spawnSpike(level, x + 0.5, y, z + 0.5), i);
        }
    }

    /** 冰球：往 direction 连发 count 个（直线，固定速度）。 */
    public static void launchIceBalls(ServerLevel level, TalismanKeeper keeper, Vec3 origin, Vec3 direction, int count) {
        Vec3 dir = direction.normalize();
        for (int i = 0; i < count; i++) {
            final int index = i;
            schedule(() -> {
                IceBallEntity ball = new IceBallEntity(level, keeper, new ItemStack(StarRedDebris.ICE_BALL.get()));
                // 从眼前一小段距离出膛，避免生成在施法者身体里
                ball.snapTo(origin.x + dir.x * 0.9, origin.y + dir.y * 0.9, origin.z + dir.z * 0.9, 0.0F, 0.0F);
                ball.setLaunch(dir, ICE_BALL_SPEED);
                level.addFreshEntity(ball);
            }, 1 + index * 2);
        }
    }

    /** 冰球飞行速度（格/tick）：原版恶魂火球约 1.0，这里给 1.2 更跟手。 */
    public static final double ICE_BALL_SPEED = 1.0;

    /** 缝间水隙：延迟把细雪收掉。 */
    public static void scheduleSnowRemoval(ServerLevel level, BlockPos pos, int delayTicks) {
        schedule(() -> {
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.POWDER_SNOW)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }, delayTicks);
    }

    /** 给冰刺找落脚点：从给定点向下找到第一个非空气方块的上面。 */
    public static BlockPos surfaceAbove(ServerLevel level, BlockPos from) {
        BlockPos pos = from;
        for (int i = 0; i < 8 && level.getBlockState(pos).isAir(); i++) {
            pos = pos.below();
        }
        return pos.above();
    }

    /** 方向最近的水平朝向（未用到时保底）。 */
    public static Direction horizontal(Direction dir) {
        return dir.getAxis() == Direction.Axis.Y ? Direction.NORTH : dir;
    }

    private static final class ScheduledTask {
        private final Runnable runnable;
        private int delay;

        private ScheduledTask(Runnable runnable, int delay) {
            this.runnable = runnable;
            this.delay = delay;
        }
    }
}
