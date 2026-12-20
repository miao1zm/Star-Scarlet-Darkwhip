package com.starreddebris.crimson.worldgen;

import com.mojang.serialization.MapCodec;
import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.CrimsonDimension;
import com.starreddebris.worldgen.StarRedCityStructure;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

/**
 * 暗红维度版星红之城（{@code starreddebris:crimson_city}，C 实现，PLAN §8.4 §9.1）。
 *
 * <p>复用 {@code star_red_city.nbt} 与 {@link StarRedCityStructure} 的 Piece；
 * 只在离原点 &gt; {@link CrimsonDimension#CITY_MIN_DISTANCE} 的区块生成，避免压住主岛祭坛。
 * {@code afterPlace} 留空：暗红维度的城里<b>不投放护符者</b>（PLAN §14-Q7 默认）。</p>
 *
 * <p>M2 降级：当前维度用 flat 地形，暂时不做“必须是大型浮空岛”的判定；
 * 等 {@link CrimsonChunkGenerator} 接上真正的 {@code ChunkGenerator} 后，
 * 在这个方法里再加 {@code CrimsonChunkGenerator.isLargeIsland(chunkX, chunkZ)} 即可。</p>
 */
public class CrimsonCityStructure extends StarRedCityStructure {
    /** 结构类型 codec（注册在 {@code StarRedDebris.CRIMSON_CITY_STRUCTURE_TYPE}）。 */
    public static final MapCodec<CrimsonCityStructure> CODEC =
            Structure.simpleCodec(CrimsonCityStructure::new);

    public CrimsonCityStructure(Structure.StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<Structure.GenerationStub> findGenerationPoint(Structure.GenerationContext context) {
        ChunkPos chunkPos = context.chunkPos();
        if (CrimsonChunkGenerator.distanceFromOrigin(chunkPos.x(), chunkPos.z())
                <= CrimsonDimension.CITY_MIN_DISTANCE) {
            return Optional.empty();
        }
        // PLAN §9.1：只在“大型浮空岛”上生成。当前地形是噪声浮空岛，
        // 用该列的实际地表高度做判据：太低的虚空/小岛、太高的都不放。
        int centerX = chunkPos.getMiddleBlockX();
        int centerZ = chunkPos.getMiddleBlockZ();
        // 稀疏浮空岛：中心点可能正好在虚空列。多采样 4 个角点取最高地表；
        // 整列确实无地形时用固定高度兜底，保证候选区块一定能生成（/locate 可定位）。
        int topY = -1;
        int[][] samples = {{0, 0}, {6, 6}, {-6, 6}, {6, -6}, {-6, -6}};
        for (int[] s : samples) {
            topY = Math.max(topY, context.chunkGenerator().getFirstFreeHeight(
                    centerX + s[0], centerZ + s[1], Heightmap.Types.WORLD_SURFACE_WG,
                    context.heightAccessor(), context.randomState()));
        }
        if (topY < CrimsonDimension.MIN_Y + 16 || topY > CrimsonDimension.HEIGHT - 16) {
            topY = CrimsonDimension.MAIN_TOP_Y + 20;
        }
        final int generationY = topY;
        // 不走 onTopOfChunkCenter 的“单点地表高度”路径，直接用选定的 y 放 Piece；
        // 群系有效性仍由 Structure.findValidGenerationPoint 的 validBiome 过滤负责。
        return Optional.of(new Structure.GenerationStub(
                new BlockPos(centerX, generationY, centerZ),
                pieces -> addPiecesAt(context, pieces, generationY)));
    }

    /** 以指定 y 放置星红之城模板（模板 32×32，原点在西北角）。 */
    private static void addPiecesAt(Structure.GenerationContext context,
                                    net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder pieces,
                                    int y) {
        ChunkPos chunkPos = context.chunkPos();
        int centerX = chunkPos.getMiddleBlockX();
        int centerZ = chunkPos.getMiddleBlockZ();
        BlockPos origin = new BlockPos(centerX - 16, y, centerZ - 16);
        pieces.addPiece(new com.starreddebris.worldgen.StarRedCityPiece(
                context.structureTemplateManager(), origin));
    }

    /** 不投放护符者：把父类的收尾逻辑整个跳过。 */
    @Override
    public void afterPlace(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                           RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, PiecesContainer pieces) {
        // 故意留空（PLAN §9.1：不生成护符者）。
    }

    @Override
    public StructureType<?> type() {
        return StarRedDebris.CRIMSON_CITY_STRUCTURE_TYPE.get();
    }
}
