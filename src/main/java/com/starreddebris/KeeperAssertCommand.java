package com.starreddebris;

import com.mojang.brigadier.CommandDispatcher;
import com.starreddebris.monster.IceBallEntity;
import com.starreddebris.monster.TalismanKeeper;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * 全量断言：{@code /starreddebris assert}
 *
 * <p>包含两段：</p>
 * <ul>
 *   <li><b>旧测试</b> —— 直接调用 {@link SelfTestCommand#run}，锻造 / 数值 / 物品等原有断言一条不少</li>
 *   <li><b>新测试</b> —— 护符者属性与飞行、AI 选择器、冰球速度与方向、寒冰药水</li>
 * </ul>
 *
 * <p>原 {@code /starreddebris selftest} 仍然保留可单独跑旧测试。</p>
 */
public final class KeeperAssertCommand {
    private KeeperAssertCommand() {
    }

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("starreddebris")
                .then(Commands.literal("assert").executes(ctx -> run(ctx.getSource()))));
    }

    private static int run(CommandSourceStack source) {
        List<String> lines = new ArrayList<>();
        ServerLevel level = source.getLevel();
        ServerPlayer player = source.getPlayer();

        // ---------- 旧断言（一条不删） ----------
        lines.add("---- 旧测试：锻造 / 数值 / 物品 ----");
        lines.addAll(SelfTestCommand.run(source.registryAccess()));

        // ---------- 新断言：护符者 ----------
        lines.add("---- 新测试：护符者 / 冰球 / 冰霜 ----");
        lines.add(check("冰晶物品已注册", StarRedDebris.ICE_CRYSTAL.get() != null));
        lines.add(check("冰刺方块物品已注册", StarRedDebris.ICE_SPIKE_BLOCK_ITEM.get() != null));
        lines.add(check("护符者刷怪蛋已注册", StarRedDebris.TALISMAN_KEEPER_SPAWN_EGG.get() != null));
        lines.add(check("寒冰模式药水已注册", StarRedDebris.ICE_MODE_POTION.get() != null));
        lines.add(check("寒冰状态效果已注册", StarRedDebris.ICE_FREEZE.get() != null));

        TalismanKeeper keeper = StarRedDebris.TALISMAN_KEEPER.get().create(level, EntitySpawnReason.COMMAND);
        lines.add(check("护符者实体可创建", keeper != null));
        if (keeper != null) {
            lines.add(check("最大生命 = 96", Math.abs(keeper.getMaxHealth() - 96.0F) < 0.01F));
            lines.add(check("飞行属性已注册（flying_speed）",
                    keeper.getAttributes().hasAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FLYING_SPEED)));
            lines.add(check("飞行速度 > 0", keeper.getAttributeValue(
                    net.minecraft.world.entity.ai.attributes.Attributes.FLYING_SPEED) > 0.0));
            lines.add(check("AI 目标选择器已挂载", keeper.getGoalSelector() != null && keeper.targetSelector != null));
            lines.add(check("技能模式可切换", switchMode(keeper)));
            keeper.discard();
        }

        if (player != null) {
            lines.add(check("冰球速度 ≈ 1.2 格/tick", ballSpeedOk(level, player)));
            lines.add(check("冰球朝上方向正确", ballDirectionOk(level, player, new Vec3(0.0, 1.0, 0.0))));
            lines.add(check("冰球直射方向正确", ballDirectionOk(level, player, new Vec3(1.0, 0.0, 0.0))));
            lines.add(check("冰球撞墙会停（射线检测已接入）", ballStopsOnBlock(level, player)));
            lines.add(check("寒冰突爆模式存在（BURST）", hasBurstMode()));
            lines.add(check("火焰弹锻造武器判定为火属性", fireForgedWeaponIsFire()));
        } else {
            lines.add("跳过冰球断言：需要玩家执行");
        }

        for (String line : lines) {
            source.sendSuccess(() -> Component.literal(line), false);
        }
        boolean allOk = lines.stream().noneMatch(l -> l.startsWith("FAIL"));
        source.sendSuccess(() -> Component.literal(allOk ? "== 全部断言通过 ==" : "== 有断言失败 =="), false);
        return allOk ? 1 : 0;
    }

    private static boolean switchMode(TalismanKeeper keeper) {
        boolean ok = true;
        for (TalismanKeeper.SkillMode mode : TalismanKeeper.SkillMode.values()) {
            keeper.setSkillMode(mode);
            ok &= keeper.getSkillMode() == mode;
        }
        keeper.setSkillMode(TalismanKeeper.SkillMode.ALL);
        return ok;
    }

    private static boolean ballSpeedOk(ServerLevel level, ServerPlayer player) {
        IceBallEntity ball = newBuilder(level, player);
        ball.setLaunch(new Vec3(0.0, 1.0, 0.0), 1.2);
        double y0 = ball.getY();
        for (int i = 0; i < 5; i++) {
            ball.tick();
        }
        double moved = ball.getY() - y0;
        ball.discard();
        return moved >= 4.5 && moved <= 6.5;
    }

    private static boolean ballDirectionOk(ServerLevel level, ServerPlayer player, Vec3 direction) {
        IceBallEntity ball = newBuilder(level, player);
        ball.setLaunch(direction, 1.2);
        for (int i = 0; i < 3; i++) {
            ball.tick();
        }
        Vec3 movement = ball.getDeltaMovement();
        ball.discard();
        if (direction.y > 0.5) {
            return movement.y > 0.9;
        }
        return movement.x > 0.9 && Math.abs(movement.y) < 0.2;
    }

    /** 在玩家头顶 3 格放球，竖直向下打，应很快被方块拦截并消失。 */
    private static boolean ballStopsOnBlock(ServerLevel level, ServerPlayer player) {
        IceBallEntity ball = newBuilder(level, player);
        ball.setLaunch(new Vec3(0.0, -1.0, 0.0), 1.2);
        for (int i = 0; i < 6 && !ball.isRemoved(); i++) {
            ball.tick();
        }
        boolean removed = ball.isRemoved();
        ball.discard();
        return removed;
    }

    private static IceBallEntity newBuilder(ServerLevel level, ServerPlayer player) {
        IceBallEntity ball = new IceBallEntity(level, player, new ItemStack(StarRedDebris.ICE_BALL.get()));
        ball.snapTo(player.getX(), player.getY() + 3.0, player.getZ(), 0.0F, 0.0F);
        return ball;
    }

    /** 构造一把"用火焰弹锻造过"的武器，验证火属性克制白名单。 */
    private static boolean fireForgedWeaponIsFire() {
        net.minecraft.world.item.ItemStack stack =
                new net.minecraft.world.item.ItemStack(StarRedDebris.STAR_RED_BLOODLINE.get());
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        list.add(net.minecraft.nbt.StringTag.valueOf("minecraft:fire_charge"));
        tag.put("starreddebris:forgings", list);
        net.minecraft.world.item.component.CustomData.set(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA, stack, tag);
        return com.starreddebris.monster.KeeperFireWeakness.isFireForged(stack);
    }

    private static boolean hasBurstMode() {
        for (TalismanKeeper.SkillMode mode : TalismanKeeper.SkillMode.values()) {
            if (mode == TalismanKeeper.SkillMode.BURST) {
                return true;
            }
        }
        return false;
    }

    private static String check(String name, boolean ok) {
        return (ok ? "PASS " : "FAIL ") + name;
    }
}
