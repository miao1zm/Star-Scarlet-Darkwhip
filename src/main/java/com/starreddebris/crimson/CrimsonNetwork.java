package com.starreddebris.crimson;

import com.starreddebris.crimson.client.CrimsonClientState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * 网络层（PLAN §6.1 §9.7，26.3 签名已 javap 核对）。
 *
 * <p>为什么必须要有这一层：{@code dimension_type/crimson.json} 里的天空色/雾色是
 * <b>静态数据</b>，击杀太阳鸟不会让它变。客户端要知道“已击杀”才能把天空换成深蓝，
 * 所以需要一个 {@code crimson_state} 通道把布尔值推下来。</p>
 *
 * <p>发送时机：击杀瞬间（{@link #broadcastState}）、玩家登录、玩家进入维度。</p>
 */
public final class CrimsonNetwork {
    private CrimsonNetwork() {
    }

    /** 网络协议版本；改 payload 结构时同步 +1，避免版本不一致的客户端直接崩。 */
    private static final String PROTOCOL_VERSION = "1";

    /** 注册 payload 处理器（在 mod bus 上挂监听）。 */
    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(CrimsonNetwork::onRegisterPayloads);
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToClient(CrimsonPayloads.State.TYPE, CrimsonPayloads.State.STREAM_CODEC,
                CrimsonNetwork::handleState);
        registrar.playToClient(CrimsonPayloads.OpenPoem.TYPE, CrimsonPayloads.OpenPoem.STREAM_CODEC,
                CrimsonNetwork::handleOpenPoem);
    }

    /** 客户端收到状态：写进 {@link CrimsonClientState}，天空/雾的 Mixin 每帧读它。 */
    private static void handleState(CrimsonPayloads.State payload, IPayloadContext context) {
        context.enqueueWork(() -> CrimsonClientState.setBossDefeated(payload.bossDefeated()));
    }

    /** 客户端收到打开剧情：交给客户端屏幕（只在客户端执行）。 */
    private static void handleOpenPoem(CrimsonPayloads.OpenPoem payload, IPayloadContext context) {
        context.enqueueWork(com.starreddebris.crimson.client.CrimsonClientEvents::openPoemScreen);
    }

    /** 让某个玩家弹出剧情屏幕（PLAN §9.7 主方案）。 */
    public static void openPoem(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new CrimsonPayloads.OpenPoem());
    }

    /** 把状态同步给单个玩家（登录 / 进入维度时）。 */
    public static void sendState(ServerPlayer player, boolean bossDefeated) {
        PacketDistributor.sendToPlayer(player, new CrimsonPayloads.State(bossDefeated));
    }

    /** 把状态同步给整个维度（击杀瞬间）。 */
    public static void broadcastState(ServerLevel level, boolean bossDefeated) {
        PacketDistributor.sendToPlayersInDimension(level, new CrimsonPayloads.State(bossDefeated));
    }
}
