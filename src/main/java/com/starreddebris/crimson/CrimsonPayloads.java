package com.starreddebris.crimson;

import com.starreddebris.StarRedDebris;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C payload 定义（PLAN §5.2 §9.7）。
 *
 * <p>26.3 的签名已用 javap 核对（{@code build/javap.txt}）：
 * {@code CustomPacketPayload#type()}、{@code CustomPacketPayload.Type(Identifier)}、
 * {@code StreamCodec.of(StreamEncoder, StreamDecoder)}。26.x 的标识符类型是 {@code Identifier}。</p>
 */
public final class CrimsonPayloads {
    private CrimsonPayloads() {
    }

    /** 状态同步 channel：{@code starreddebris:crimson_state}。 */
    public static final String STATE_ID = StarRedDebris.MODID + ":crimson_state";

    /** 服务端 → 客户端：弹出 End Poem 剧情屏幕（PLAN §9.7 主方案，无字段）。 */
    public record OpenPoem() implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<OpenPoem> TYPE = new CustomPacketPayload.Type<>(
                Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "crimson_poem"));

        public static final StreamCodec<RegistryFriendlyByteBuf, OpenPoem> STREAM_CODEC =
                StreamCodec.unit(new OpenPoem());

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** 服务端 → 客户端：维度状态（击杀后天空变深蓝、雾变蓝）。 */
    public record State(boolean bossDefeated) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<State> TYPE = new CustomPacketPayload.Type<>(
                Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "crimson_state"));

        public static final StreamCodec<RegistryFriendlyByteBuf, State> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> buf.writeBoolean(value.bossDefeated()),
                buf -> new State(buf.readBoolean()));

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
