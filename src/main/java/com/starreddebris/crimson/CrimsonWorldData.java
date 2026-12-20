package com.starreddebris.crimson;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.starreddebris.StarRedDebris;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * 暗红维度的存档级状态（26.3 真 SavedData + SavedDataType + Codec）。
 *
 * <p>26.3 的 {@code SavedData} 只剩 {@code setDirty*} / {@code isDirty}，序列化由
 * {@link SavedDataType} 携带的 {@link Codec} 负责（javap 核对：{@code SavedDataType(Identifier, Supplier, Codec[,
 * DataFixTypes])}）。数据落在<b>该维度自己的数据目录</b>：
 * {@code world/dimensions/starreddebris/crimson_dimension/data/starreddebris_crimson_state.dat}，
 * 因为 {@link ServerLevel#getDataStorage()} 属于该 ServerLevel。</p>
 *
 * <p>任何写入都必须 {@link #setDirty()}，否则 {@code SavedDataStorage.scheduleSave()} 会跳过它。</p>
 */
public class CrimsonWorldData extends SavedData {
    /** 文件名（identifier path），最终文件为 {@code data/starreddebris_crimson_state.dat}。 */
    public static final String DATA_NAME = "crimson_state";

    /** 26.3 的注册式存档类型：id + 构造器 + Codec。 */
    public static final SavedDataType<CrimsonWorldData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(StarRedDebris.MODID, DATA_NAME),
            CrimsonWorldData::new,
            codec());

    private boolean bossDefeated;
    private boolean poemShown;
    private boolean bossEverSpawned;
    /** 中心主岛是否已经铺过（用存档标记，而不是“看地形像不像”，避免噪声地形误判）。 */
    private boolean mainIslandBuilt;
    /** 主岛上空空气禁区是否已经清过一次（旧存档一次性修地形用）。 */
    private boolean airZoneCleared;
    private final Map<UUID, EntryPortal> entryPortals = new HashMap<>();

    public CrimsonWorldData() {
    }

    /** 一次进入维度的来源点：维度键 + 坐标。 */
    public record EntryPortal(String dimension, double x, double y, double z) {
        public static final Codec<EntryPortal> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("dimension").forGetter(EntryPortal::dimension),
                Codec.DOUBLE.fieldOf("x").forGetter(EntryPortal::x),
                Codec.DOUBLE.fieldOf("y").forGetter(EntryPortal::y),
                Codec.DOUBLE.fieldOf("z").forGetter(EntryPortal::z)
        ).apply(i, EntryPortal::new));
    }

    private static Codec<CrimsonWorldData> codec() {
        return RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("boss_defeated", false).forGetter(d -> d.bossDefeated),
                Codec.BOOL.optionalFieldOf("poem_shown", false).forGetter(d -> d.poemShown),
                Codec.BOOL.optionalFieldOf("boss_ever_spawned", false).forGetter(d -> d.bossEverSpawned),
                Codec.BOOL.optionalFieldOf("main_island_built", false).forGetter(d -> d.mainIslandBuilt),
                Codec.BOOL.optionalFieldOf("air_zone_v2", false).forGetter(d -> d.airZoneCleared),
                Codec.unboundedMap(Codec.STRING, EntryPortal.CODEC)
                        .optionalFieldOf("entry_portals", Map.<String, EntryPortal>of())
                        .forGetter(CrimsonWorldData::entryPortalsAsStrings)
        ).apply(i, CrimsonWorldData::fromCodec));
    }

    private static CrimsonWorldData fromCodec(boolean bossDefeated, boolean poemShown, boolean bossEverSpawned,
                                              boolean mainIslandBuilt, boolean airZoneCleared,
                                              Map<String, EntryPortal> portals) {
        CrimsonWorldData data = new CrimsonWorldData();
        data.bossDefeated = bossDefeated;
        data.poemShown = poemShown;
        data.bossEverSpawned = bossEverSpawned;
        data.mainIslandBuilt = mainIslandBuilt;
        data.airZoneCleared = airZoneCleared;
        portals.forEach((key, portal) -> {
            try {
                data.entryPortals.put(UUID.fromString(key), portal);
            } catch (IllegalArgumentException ignored) {
                // 手改存档写坏的 UUID：丢弃这一条，不影响整体加载
            }
        });
        return data;
    }

    private Map<String, EntryPortal> entryPortalsAsStrings() {
        Map<String, EntryPortal> out = new HashMap<>();
        this.entryPortals.forEach((uuid, portal) -> out.put(uuid.toString(), portal));
        return out;
    }

    /**
     * 取维度状态：优先用暗红维度自己的 {@code SavedDataStorage}（数据跟着维度走），
     * 维度没加载时退回主世界存储，保证同一服务器只存在一份实例。
     */
    public static CrimsonWorldData get(ServerLevel level) {
        if (level == null) {
            return new CrimsonWorldData();
        }
        MinecraftServer server = level.getServer();
        if (server == null) {
            return new CrimsonWorldData();
        }
        return get(server);
    }

    /** 同上，按服务器取。 */
    public static CrimsonWorldData get(MinecraftServer server) {
        ServerLevel crimson = server.getLevel(CrimsonDimension.CRIMSON);
        ServerLevel target = crimson != null ? crimson : server.overworld();
        return target.getDataStorage().computeIfAbsent(TYPE);
    }

    // ------------------------------------------------------------------ 状态

    public boolean isBossDefeated() {
        return this.bossDefeated;
    }

    /** 首杀结算：先读 {@link #isBossDefeated()} 判定是否首杀，再调用本方法置位。 */
    public void setBossDefeated(boolean value) {
        if (this.bossDefeated == value) {
            return;
        }
        this.bossDefeated = value;
        this.setDirty();
    }

    public boolean isMainIslandBuilt() {
        return this.mainIslandBuilt;
    }

    public void setMainIslandBuilt(boolean value) {
        if (this.mainIslandBuilt == value) {
            return;
        }
        this.mainIslandBuilt = value;
        this.setDirty();
    }

    public boolean isAirZoneCleared() {
        return this.airZoneCleared;
    }

    public void setAirZoneCleared(boolean value) {
        if (this.airZoneCleared == value) {
            return;
        }
        this.airZoneCleared = value;
        this.setDirty();
    }

    public boolean isPoemShown() {
        return this.poemShown;
    }

    public void setPoemShown(boolean value) {
        if (this.poemShown == value) {
            return;
        }
        this.poemShown = value;
        this.setDirty();
    }

    public boolean isBossEverSpawned() {
        return this.bossEverSpawned;
    }

    public void setBossEverSpawned(boolean value) {
        if (this.bossEverSpawned == value) {
            return;
        }
        this.bossEverSpawned = value;
        this.setDirty();
    }

    // ------------------------------------------------------------------ 入口传送门

    public Map<UUID, EntryPortal> getEntryPortals() {
        return this.entryPortals;
    }

    public void setEntryPortal(UUID player, EntryPortal portal) {
        this.entryPortals.put(player, portal);
        this.setDirty();
    }

    public EntryPortal getEntryPortal(UUID player) {
        return this.entryPortals.get(player);
    }

    public void clearEntryPortal(UUID player) {
        if (this.entryPortals.remove(player) != null) {
            this.setDirty();
        }
    }

    /**
     * 标记脏 + 立刻落盘（击杀 Boss 这类关键状态用）。
     *
     * <p>26.3：{@code setDirty()} 只是标记，真正写盘由 {@code SavedDataStorage.scheduleSave()}
     * 在自动保存时做；这里调 {@code saveAndJoin()} 同步写一次，
     * 保证“击杀那一刻断电/强退”也不会回档成没打过。</p>
     */
    public void flush(ServerLevel level) {
        this.setDirty();
        if (level != null) {
            level.getDataStorage().saveAndJoin();
        }
    }

    /** 命令 {@code /starreddebris crimson reset} 用：清状态但不动方块。 */
    public void reset() {        this.bossDefeated = false;
        this.poemShown = false;
        this.bossEverSpawned = false;
        this.mainIslandBuilt = false;
        this.airZoneCleared = false;
        if (!this.entryPortals.isEmpty()) {
            this.entryPortals.clear();
        }
        this.setDirty();
    }
}
