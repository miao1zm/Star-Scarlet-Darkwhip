package com.starreddebris;

import com.mojang.brigadier.CommandDispatcher;
import com.starreddebris.monster.TalismanKeeper;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.minecraft.util.RandomSource;

/**
 * 测试指令：原地不断放技能的护符者。
 *
 * <pre>
 * /starreddebris testfangs   只放尖牙
 * /starreddebris testballs   只朝玩家射冰球
 * /starreddebris testsky     只朝天上射冰球
 * /starreddebris keeper      普通护符者（对照）
 * </pre>
 */
public final class KeeperTestCommand {
    private KeeperTestCommand() {
    }

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("starreddebris")
                .then(Commands.literal("testfangs").executes(ctx -> spawn(ctx.getSource(), TalismanKeeper.SkillMode.FANGS)))
                .then(Commands.literal("testballs").executes(ctx -> spawn(ctx.getSource(), TalismanKeeper.SkillMode.BALLS)))
                .then(Commands.literal("testsky").executes(ctx -> spawn(ctx.getSource(), TalismanKeeper.SkillMode.SKY)))
                .then(Commands.literal("testburst").executes(ctx -> spawn(ctx.getSource(), TalismanKeeper.SkillMode.BURST)))
                .then(Commands.literal("keeper").executes(ctx -> spawn(ctx.getSource(), TalismanKeeper.SkillMode.ALL))));
    }

    private static int spawn(CommandSourceStack source, TalismanKeeper.SkillMode mode) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("只能由玩家执行"));
            return 0;
        }
        ServerLevel level = (ServerLevel) player.level();
        TalismanKeeper keeper = StarRedDebris.TALISMAN_KEEPER.get().create(level, EntitySpawnReason.COMMAND);
        if (keeper == null) {
            source.sendFailure(Component.literal("生成失败"));
            return 0;
        }
        keeper.setSkillMode(mode);
        keeper.setCityBox(null);
        keeper.setPersistenceRequired();
        keeper.snapTo(player.getX(), player.getY() + 1.0, player.getZ(), player.getYRot(), 0.0F);
        level.addFreshEntity(keeper);
        source.sendSuccess(() -> Component.literal("已生成护符者（模式 " + mode + "）"), false);
        return 1;
    }
}
