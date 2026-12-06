package com.starreddebris.monster;

import com.starreddebris.StarRedDebris;
import com.starreddebris.worldgen.StarRedCityStructure;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;

/**
 * 兜底投放：玩家走进星红之城且附近没有任何护符者时补刷。
 *
 * <p>正常路径是 {@link StarRedCityStructure#afterPlace} 里排到主线程的延迟投放；
 * 这一层保证"存档里早就有的城"和"护符者被清掉/刷没了的城"也能有怪可打。</p>
 *
 * <p>护符者不做持久化（{@code setPersistenceRequired} 不调用），走原版怪物自然消失规则，
 * 所以反复进出不会让实体在存档里越积越多。</p>
 */
public final class CityKeeperSpawner {
    private static final ResourceKey<Structure> CITY = ResourceKey.create(
            Registries.STRUCTURE, Identifier.fromNamespaceAndPath(StarRedDebris.MODID, "star_red_city"));

    private CityKeeperSpawner() {
    }

    public static void tick(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                trySpawnFor(level, player);
            }
        }
    }

    private static void trySpawnFor(ServerLevel level, ServerPlayer player) {
        StructureStart start = level.structureManager().getStructureWithPieceAt(player.blockPosition(),
                holder -> holder.is(CITY));
        if (start == null || !start.isValid()) {
            return;
        }
        BoundingBox box = start.getBoundingBox();
        if (box == null) {
            return;
        }
        AABB area = new AABB(box.minX(), box.minY(), box.minZ(),
                box.maxX() + 1.0, box.maxY() + 1.0, box.maxZ() + 1.0);
        List<TalismanKeeper> existing = level.getEntitiesOfClass(TalismanKeeper.class, area);
        if (!existing.isEmpty()) {
            return;
        }
        StarRedCityStructure.placeKeepers(level, box, RandomSource.create(level.getSeed() ^ (player.blockPosition().asLong())));
    }
}
