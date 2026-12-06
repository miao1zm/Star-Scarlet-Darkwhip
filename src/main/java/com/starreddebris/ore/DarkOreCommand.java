package com.starreddebris.ore;

import com.mojang.brigadier.context.CommandContext;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * /darkore highlight —— 调试用矿石高光：把玩家周围 32 格内的黑暗矿石 / 深板岩黑暗矿石
 * 用「隐形 + 发光（Glowing）」盔甲架标出来，发光轮廓可穿墙，方便检查生成分布。
 * 再次执行 = 关闭（清掉所有标记）；标记 30 秒后发光自动消失。
 *
 * <p>只扫描已加载的区块（isLoaded 判定），绝不因为扫描而触发新区块生成。
 */
public final class DarkOreCommand {
    private DarkOreCommand() {
    }

    private static final String TAG = "starreddebris_darkore_highlight";
    private static final int RADIUS = 32;
    private static final int MAX_MARKERS = 512;
    private static final int GLOW_TICKS = 600;

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("darkore")
                .then(Commands.literal("highlight").executes(DarkOreCommand::highlight)));
    }

    private static int highlight(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        Player player = source.getPlayer();
        BlockPos center = player.blockPosition();

        AABB box = new AABB(
                center.getX() - (RADIUS + 8), center.getY() - 48, center.getZ() - (RADIUS + 8),
                center.getX() + (RADIUS + 8), center.getY() + 48, center.getZ() + (RADIUS + 8));
        List<ArmorStand> existing = level.getEntitiesOfClass(ArmorStand.class, box,
                stand -> stand.entityTags().contains(TAG));

        if (!existing.isEmpty()) {
            for (ArmorStand stand : existing) {
                stand.discard();
            }
            source.sendSuccess(() -> Component.literal("[darkore] 高光已关闭，清理 " + existing.size() + " 个标记"), false);
            return 1;
        }

        int found = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minY = Math.max(level.getMinY(), center.getY() - RADIUS);
        int maxY = Math.min(level.getMaxY(), center.getY() + RADIUS);
        outer:
        for (int x = center.getX() - RADIUS; x <= center.getX() + RADIUS; x++) {
            for (int z = center.getZ() - RADIUS; z <= center.getZ() + RADIUS; z++) {
                for (int y = minY; y <= maxY; y++) {
                    pos.set(x, y, z);
                    if (!level.isLoaded(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (!isDarkOre(state)) {
                        continue;
                    }
                    if (found >= MAX_MARKERS) {
                        break outer;
                    }
                    spawnMarker(level, pos);
                    found++;
                }
            }
        }

        int count = found;
        source.sendSuccess(() -> Component.literal("[darkore] 高光已开启：" + RADIUS + " 格内找到 " + count
                + " 个黑暗矿石，30 秒后自动消失（再执行一次立即关闭）"), false);
        return count;
    }

    private static boolean isDarkOre(BlockState state) {
        Block block = state.getBlock();
        return block == DarkOre.DARK_ORE.get() || block == DarkOre.DEEPSLATE_DARK_ORE.get();
    }

    private static void spawnMarker(ServerLevel level, BlockPos pos) {
        ArmorStand stand = new ArmorStand(level, pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5);
        stand.setInvisible(true);
        stand.setNoGravity(true);
        stand.setSilent(true);
        stand.setCustomNameVisible(false);
        stand.addTag(TAG);
        stand.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_TICKS, 0, false, false, false));
        level.addFreshEntity(stand);
    }
}
