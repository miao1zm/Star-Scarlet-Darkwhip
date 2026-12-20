package com.starreddebris.crimson;

import com.starreddebris.crimson.monster.SunBirdEntity;
import com.starreddebris.crimson.worldgen.CrimsonChunkGenerator;
import java.util.List;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /starreddebris crimson ...} 调试命令（C 实现，PLAN §9.11）。
 *
 * <p>子命令：{@code tp | summon | state | reset | poem | assert}，权限 2 级。
 * 与现有的 {@code SelfTestCommand} / {@code DarkOreCommand} / {@code KeeperAssertCommand}
 * 共用 {@code /starreddebris} 根节点（Brigadier 会合并子节点）。</p>
 */
public final class CrimsonCommands {
    private CrimsonCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("starreddebris")
                .then(Commands.literal("crimson")
                        .requires(source -> source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                        .then(Commands.literal("tp").executes(ctx -> tp(ctx.getSource())))
                        .then(Commands.literal("summon").executes(ctx -> summon(ctx.getSource())))
                        .then(Commands.literal("state").executes(ctx -> state(ctx.getSource())))
                        .then(Commands.literal("reset").executes(ctx -> reset(ctx.getSource())))
                        .then(Commands.literal("poem").executes(ctx -> poem(ctx.getSource())))
                        .then(Commands.literal("assert").executes(ctx -> assertAll(ctx.getSource())))));
    }

    /** 传送到暗红维度主岛祭坛上方；维度未加载时给出提示。 */
    private static int tp(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("starreddebris.crimson.need_player"));
            return 0;
        }
        ServerLevel crimson = source.getServer().getLevel(CrimsonDimension.CRIMSON);
        if (crimson == null) {
            source.sendFailure(Component.translatable("starreddebris.crimson.no_dimension"));
            return 0;
        }
        BlockPos arrival = CrimsonChunkGenerator.arrivalPos();
        // 先保证中心岛/基岩祭坛环/返回门存在，避免 tp 到半空
        CrimsonEvents.ensureArena(crimson);
        // 用命令进场时没有“入口传送门”，记一个主世界的返回点，保证回程有落点。
        if (player.level() instanceof ServerLevel from) {
            CrimsonWorldData.get(crimson).setEntryPortal(player.getUUID(),
                    new CrimsonWorldData.EntryPortal(from.dimension().identifier().toString(),
                            player.getX(), player.getY(), player.getZ()));
        }
        player.teleportTo(crimson, arrival.getX() + 0.5, arrival.getY(), arrival.getZ() + 0.5,
                Set.<Relative>of(), player.getYRot(), player.getXRot(), false);
        source.sendSuccess(() -> Component.translatable("starreddebris.crimson.tp_done"), false);
        return 1;
    }

    /** 在玩家当前位置召唤太阳鸟（已有则提示）。 */
    private static int summon(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            source.sendFailure(Component.translatable("starreddebris.crimson.need_player"));
            return 0;
        }
        SunBirdEntity boss = CrimsonEvents.spawnBoss(level, player.getX(), player.getY() + 8.0, player.getZ());
        if (boss == null) {
            source.sendFailure(Component.translatable("starreddebris.crimson.boss_alive"));
            return 0;
        }
        CrimsonWorldData.get(level).setBossEverSpawned(true);
        source.sendSuccess(() -> Component.translatable("starreddebris.crimson.summoned"), false);
        return 1;
    }

    /** 打印 Boss / 太阳 / 存档状态。 */
    private static int state(CommandSourceStack source) {
        ServerLevel level = source.getServer().getLevel(CrimsonDimension.CRIMSON);
        CrimsonWorldData data = CrimsonWorldData.get(source.getServer().overworld());
        int suns = level == null ? 0 : CrimsonEvents.countSuns(level);
        boolean bossAlive = level != null && CrimsonEvents.findBoss(level) != null;
        String line = "[crimson] bossAlive=" + bossAlive
                + " suns=" + suns + "/" + CrimsonDimension.SUN_COUNT
                + " bossDefeated=" + data.isBossDefeated()
                + " poemShown=" + data.isPoemShown()
                + " bossEverSpawned=" + data.isBossEverSpawned()
                + " entries=" + data.getEntryPortals().size();
        source.sendSuccess(() -> Component.literal(line), false);
        return 1;
    }

    /** 重置维度状态（不删方块）。 */
    private static int reset(CommandSourceStack source) {
        CrimsonWorldData.get(source.getServer().overworld()).reset();
        source.sendSuccess(() -> Component.translatable("starreddebris.crimson.reset_done"), false);
        return 1;
    }

    /** 强制播放剧情文本（测试用）。 */
    private static int poem(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("starreddebris.crimson.need_player"));
            return 0;
        }
        CrimsonEvents.sendPoem(player);
        return 1;
    }

    /** 跑 {@link CrimsonSelfTest}，全过返回 1。 */
    private static int assertAll(CommandSourceStack source) {
        // 旧断言全部保留，再追加运行时断言（维度已加载时）
        List<String> lines = new java.util.ArrayList<>(CrimsonSelfTest.run());
        ServerLevel crimson = source.getServer().getLevel(CrimsonDimension.CRIMSON);
        if (crimson != null) {
            lines.addAll(CrimsonSelfTest.runRuntime(crimson));
        } else {
            lines.add("SKIP 运行时断言 | 暗红维度未加载");
        }
        boolean ok = true;
        for (String line : lines) {
            source.sendSuccess(() -> Component.literal(line), false);
            com.starreddebris.StarRedDebris.log("[crimson-assert] " + line);
            if (line.startsWith("FAIL")) {
                ok = false;
            }
        }
        boolean result = ok;
        source.sendSuccess(() -> Component.literal(result
                ? "[starreddebris] crimson assert: ALL PASS"
                : "[starreddebris] crimson assert: HAS FAILURE"), false);
        return ok ? 1 : 0;
    }
}
